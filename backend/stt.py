"""Speech to text using faster-whisper (CTranslate2 build of Whisper)."""
import os
import tempfile
import threading

import config

_model = None
_lock = threading.Lock()


def _get_model():
    global _model
    with _lock:
        if _model is None:
            from faster_whisper import WhisperModel

            _model = WhisperModel(
                config.WHISPER_MODEL,
                device=config.WHISPER_DEVICE,
                compute_type=config.WHISPER_COMPUTE,
            )
        return _model


def transcribe_bytes(data: bytes, suffix: str = ".m4a") -> str:
    """Transcribe an audio blob (m4a/wav/mp3/ogg...). Returns '' if nothing heard."""
    if not data:
        return ""
    fd, path = tempfile.mkstemp(suffix=suffix)
    try:
        with os.fdopen(fd, "wb") as f:
            f.write(data)
        segments, _info = _get_model().transcribe(
            path, beam_size=1, vad_filter=True, language=None
        )
        return " ".join(s.text.strip() for s in segments).strip()
    finally:
        try:
            os.remove(path)
        except OSError:
            pass
