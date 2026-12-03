package com.owahid.jarvis

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

/**
 * Phone side of the pipeline:  mic -> (server: Whisper -> Ollama/n8n -> tools -> Piper) -> speaker.
 * Hold the big button to talk, release to send.
 *
 * This activity also handles the Accessibility Service for lock screen and home screen interactions.
 */
class MainActivity : Activity(), ActivityCompat.OnRequestPermissionsResultCallback {

    private lateinit var urlBox: EditText
    private lateinit var tokenBox: EditText
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var talk: Button

    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var accessibilityServiceIntent: Intent? = null

    private val prefs by lazy { getSharedPreferences("jarvis", MODE_PRIVATE) }

    private val REQUEST_RECORD_AUDIO = 1
    private val REQUEST_SYSTEM_ALERT = 2
    private val REQUEST_CALL_PHONE = 3
    private val REQUEST_ACCESSIBILITY = 4

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                ttsReady = true
            }
        }

        // Check and request permissions
        checkAndRequestPermissions()

        // Check accessibility service
        checkAccessibilityService()

        say("Server example: http://192.168.0.10:8765\nHold the button and speak.")
    }

    /** Check and request all required permissions */
    private fun checkAndRequestPermissions() {
        // Record audio
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_AUDIO)
        }

        // System alert window for lock screen overlays
        if (checkSelfPermission(Manifest.permission.SYSTEM_ALERT_WINDOW) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.SYSTEM_ALERT_WINDOW), REQUEST_SYSTEM_ALERT)
        }

        // Call phone permission
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQUEST_CALL_PHONE)
        }
    }

    /** Check if accessibility service is enabled */
    private fun checkAccessibilityService() {
        val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as android.accessibilityservice.AccessibilityManager
        if (!accessibilityManager.isEnabledServiceComponent(
            android.componentName(this, JarvisAccessibilityService::class.java)
        )) {
            // Prompt user to enable accessibility service
            say("For lock screen and home screen functionality, please enable the Jarvis Accessibility Service in Settings → Accessibility.")
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1220"))
            setPadding(32, 48, 32, 32)
        }
        fun label(t: String) = TextView(this).apply {
            text = t; setTextColor(Color.parseColor("#8FA3BF")); textSize = 12f
        }
        urlBox = EditText(this).apply {
            setText(prefs.getString("url", "http://192.168.0.10:8765"))
            setTextColor(Color.WHITE); setSingleLine()
        }
        tokenBox = EditText(this).apply {
            setText(prefs.getString("token", ""))
            hint = "(optional)"; setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE); setSingleLine()
        }
        log = TextView(this).apply { setTextColor(Color.WHITE); textSize = 15f; setPadding(0, 16, 0, 16) }
        scroll = ScrollView(this).apply { addView(log) }
        talk = Button(this).apply {
            text = "HOLD TO TALK"; textSize = 18f
            setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#2563EB"))
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { startRecording(); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { stopAndSend(); true }
                    else -> false
                }
            }
        }
        root.addView(label("SERVER URL"))
        root.addView(urlBox)
        root.addView(label("TOKEN"))
        root.addView(tokenBox)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(talk, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 220).apply {
            gravity = Gravity.BOTTOM
        })
        setContentView(root)
    }

    // ------------------------------------------------------------ recording
    private fun startRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_AUDIO)
            say("Microphone permission is needed.")
            return
        }
        player?.release(); player = null
        tts?.stop()
        try {
            val f = File(cacheDir, "rec_${UUID.randomUUID()}.m4a")
            @Suppress("DEPRECATION")
            val r = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setOutputFile(f.absolutePath)
                prepare()
                start()
            }
            recorder = r; recFile = f
            talk.text = "LISTENING..."
            talk.setBackgroundColor(Color.parseColor("#DC2626"))
            Log.d("Jarvis", "Recording started")
        } catch (e: Exception) {
            recorder = null
            say("Could not start the microphone: ${e.message}")
            Log.e("Jarvis", "Recording start failed", e)
        }
    }

    private fun stopAndSend() {
        talk.text = "HOLD TO TALK"
        talk.setBackgroundColor(Color.parseColor("#2563EB"))
        val r = recorder ?: return
        val f = recFile
        recorder = null
        var ok = true
        try { r.stop() } catch (e: RuntimeException) { ok = false } // too short
        r.release()
        if (!ok || f == null || !f.exists() || f.length() < 2000) {
            f?.delete()
            say("That was too short. Hold the button while you speak.")
            return
        }
        prefs.edit().putString("url", urlBox.text.toString().trim())
            .putString("token", tokenBox.text.toString().trim()).apply()
        say("... thinking")
        val base = urlBox.text.toString().trim().trimEnd('/')
        val token = tokenBox.text.toString().trim()
        Thread {
            try {
                val json = postAudio("$base/voice", token, f)
                f.delete()
                runOnUiThread { handleReply(json) }
            } catch (e: Exception) {
                f.delete()
                runOnUiThread {
                    say("Cannot reach the server at $base\n(${e.javaClass.simpleName}: ${e.message})\n" +
                        "Check Wi-Fi, the URL, and that the server is running.")
                }
            }
        }.start()
    }

    // ------------------------------------------------------------ network
    private fun postAudio(endpoint: String, token: String, file: File): JSONObject {
        val boundary = "----jarvis" + System.currentTimeMillis()
        val conn = URL(endpoint).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 8000
            conn.readTimeout = 180000
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            if (token.isNotEmpty()) conn.setRequestProperty("X-Token", token)
            conn.outputStream.use { out ->
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"voice.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n".toByteArray())
                file.inputStream().use { it.copyTo(out) }
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.readBytes()?.toString(Charsets.UTF_8) ?: ""
            if (code == 401) throw RuntimeException("Wrong token")
            if (code !in 200..299) throw RuntimeException("Server error $code")
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------ reply
    private fun handleReply(j: JSONObject) {
        val heard = j.optString("text")
        val reply = j.optString("reply")
        val b64 = j.optString("audio_b64")
        say((if (heard.isNotEmpty()) "You: $heard\n" else "") + "Jarvis: $reply")
        if (b64.isNotEmpty()) {
            try {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val f = File(cacheDir, "reply.wav")
                f.writeBytes(bytes)
                player?.release()
                player = MediaPlayer().apply {
                    setDataSource(f.absolutePath)
                    setOnCompletionListener { it.release() }
                    prepare(); start()
                }
                return
            } catch (_: Exception) { /* fall through to Android TTS */ }
        }
        if (ttsReady && reply.isNotEmpty()) {
            tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "reply")
        }
    }

    private fun say(s: String) {
        log.append(s + "\n\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        recorder?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
        player?.release()
        tts?.shutdown()
        super.onDestroy()
    }

    /** Open the accessibility settings */
    private fun openAccessibilitySettings() {
        val intent = Intent(android.settings.ACTION_ACCESSIBILITY_SETTINGS)
        startActivity(intent)
    }

    /** Handle permission result */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_RECORD_AUDIO -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    say("Microphone permission granted.")
                } else {
                    say("Microphone permission denied. Some features may not work.")
                }
            }
            REQUEST_SYSTEM_ALERT -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    say("System alert window permission granted. This enables lock screen overlays.")
                } else {
                    say("System alert window permission denied. Lock screen overlay will not work.")
                }
            }
            REQUEST_CALL_PHONE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    say("Call phone permission granted.")
                } else {
                    say("Call phone permission denied.")
                }
            }
        }
    }
}