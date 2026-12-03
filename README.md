# Jarvis voice assistant (Phase 1: Android APK + PC server)

```
Phone mic -> APK -> Wi-Fi -> PC server: Whisper -> Ollama (or n8n) -> tools -> Piper -> APK speaker
                                                     tools = PC control (Python) / Android (ADB) / Web
```

The APK is only the microphone and speaker. The heavy parts (Whisper, Ollama, ADB, PC control) run on your PC,
because a phone cannot run them and ADB is a PC tool. The same server becomes the core of the Windows .exe in Phase 2.

## 1. Run the server on your PC

1. Install Python 3.10+, [Ollama](https://ollama.com), and ADB (Android platform-tools).
2. `ollama pull qwen2.5:7b` (any tool-calling model works; set `OLLAMA_MODEL`).
3. ```
   cd backend
   pip install -r requirements.txt
   set JARVIS_TOKEN=choose-a-secret        (Windows)   /  export JARVIS_TOKEN=...   (Linux/Mac)
   python server.py
   ```
   First voice request downloads the Whisper model (one time).
4. Open `http://<PC-IP>:8765/health` from your phone browser. You should see `{"ok":true,...}`.
   If not, allow port 8765 in Windows Firewall and make sure both devices are on the same Wi-Fi.

## 2. Phone control through ADB (optional)

Enable Developer options + USB debugging on the phone, connect by USB (or `adb pair` / `adb connect` for Wi-Fi),
and check `adb devices` shows it as `device`.

## 3. Optional: Piper voice

Download a voice (.onnx + .json) from the Piper project, then set
`PIPER_BIN` (path to piper) and `PIPER_MODEL` (path to the .onnx). Without Piper the app speaks with Android's built-in voice.

## 4. Optional: n8n

Create a Webhook node (POST) that receives `{"text": "..."}`, runs your agent, and responds with `{"reply": "..."}`.
Set `N8N_WEBHOOK_URL` to its production URL. When set, n8n replaces the built-in agent.

## 5. Get the APK

Android SDK is not available in the build sandbox, so the APK is built by GitHub:
1. Create a new GitHub repository and upload this whole folder (keep `.github/workflows`).
2. Open the Actions tab, run "Build APK" (it also runs on every push).
3. Download the `jarvis-apk` artifact, unzip, copy `app-debug.apk` to the phone, install it
   (allow "install unknown apps").
4. In the app, enter `http://<PC-IP>:8765` and your token, hold the button, speak.

## Safety notes

- Always set `JARVIS_TOKEN`; the server can control your PC.
- Set `ALLOW_PC_CONTROL=0` to disable PC actions.
- Only the listed tools exist; there is no arbitrary shell command.
