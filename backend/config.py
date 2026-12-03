"""All settings come from environment variables so nothing is hard-coded."""
import os

OLLAMA_URL = os.getenv("OLLAMA_URL", "http://127.0.0.1:11434")
OLLAMA_MODEL = os.getenv("OLLAMA_MODEL", "qwen2.5:7b")  # must support tool calling

WHISPER_MODEL = os.getenv("WHISPER_MODEL", "base")  # tiny / base / small / medium
WHISPER_DEVICE = os.getenv("WHISPER_DEVICE", "cpu")
WHISPER_COMPUTE = os.getenv("WHISPER_COMPUTE", "int8")

# Optional: if set, the transcript is sent to this n8n webhook and the
# JSON reply {"reply": "..."} is used instead of the built-in agent.
N8N_WEBHOOK_URL = os.getenv("N8N_WEBHOOK_URL", "")

# Optional Piper TTS. If missing, the app falls back to Android's own TTS.
PIPER_BIN = os.getenv("PIPER_BIN", "piper")
PIPER_MODEL = os.getenv("PIPER_MODEL", "")  # path to .onnx voice

# Shared secret between app and server. Strongly recommended on a LAN.
API_TOKEN = os.getenv("JARVIS_TOKEN", "")

# Tool safety
ALLOW_PC_CONTROL = os.getenv("ALLOW_PC_CONTROL", "1") == "1"
ADB_BIN = os.getenv("ADB_BIN", "adb")
ADB_SERIAL = os.getenv("ADB_SERIAL", "")  # leave empty if one device

HOST = os.getenv("HOST", "0.0.0.0")
PORT = int(os.getenv("PORT", "8765"))

ASSISTANT_NAME = os.getenv("ASSISTANT_NAME", "Jarvis")
SYSTEM_PROMPT = (
    f"You are {ASSISTANT_NAME}, a concise voice assistant. Address the user as 'sir'. "
    "Use the provided tools to control the PC, the Android phone, or open web pages "
    "whenever the user asks for an action. After acting, reply in one short spoken "
    "sentence. Never use markdown, lists, or emojis, because your reply is read aloud."
)
