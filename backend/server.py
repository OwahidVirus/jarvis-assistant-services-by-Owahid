"""HTTP server the phone (and later the Windows app) talks to.

POST /voice  multipart 'audio' file -> {"text","reply","audio_b64"}
POST /text   json {"text": "..."}   -> {"text","reply","audio_b64"}
GET  /health
"""
import base64
import hmac

from fastapi import Depends, FastAPI, File, Header, HTTPException, UploadFile
from pydantic import BaseModel

import agent
import config
import stt
import tts

app = FastAPI(title="Jarvis")


def check_token(x_token: str = Header(default="")):
    if config.API_TOKEN and not hmac.compare_digest(x_token, config.API_TOKEN):
        raise HTTPException(status_code=401, detail="bad token")


class TextIn(BaseModel):
    text: str


def _pack(heard: str):
    reply = agent.respond(heard)
    wav = tts.synthesize(reply)
    return {
        "text": heard,
        "reply": reply,
        "audio_b64": base64.b64encode(wav).decode() if wav else "",
    }


@app.get("/health")
def health():
    return {"ok": True, "name": config.ASSISTANT_NAME, "piper": tts.available(),
            "model": config.OLLAMA_MODEL, "n8n": bool(config.N8N_WEBHOOK_URL)}


@app.post("/text", dependencies=[Depends(check_token)])
def text_endpoint(body: TextIn):
    return _pack(body.text)


@app.post("/voice", dependencies=[Depends(check_token)])
async def voice_endpoint(audio: UploadFile = File(...)):
    data = await audio.read()
    if len(data) > 25 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="audio too large")
    name = (audio.filename or "").lower()
    suffix = name[name.rfind("."):] if "." in name else ".m4a"
    try:
        heard = stt.transcribe_bytes(data, suffix)
    except Exception as e:  # noqa: BLE001
        return {"text": "", "reply": f"I could not understand the audio: {e}", "audio_b64": ""}
    if not heard:
        return {"text": "", "reply": "I did not hear anything, sir.", "audio_b64": ""}
    return _pack(heard)


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host=config.HOST, port=config.PORT)
