"""Text to speech using the Piper CLI. Returns WAV bytes, or None if unavailable."""
import os
import shutil
import subprocess
import tempfile

import config


def available() -> bool:
    return bool(config.PIPER_MODEL) and os.path.exists(config.PIPER_MODEL) and bool(
        shutil.which(config.PIPER_BIN)
    )


def synthesize(text: str):
    if not text or not available():
        return None
    fd, out = tempfile.mkstemp(suffix=".wav")
    os.close(fd)
    try:
        subprocess.run(
            [config.PIPER_BIN, "--model", config.PIPER_MODEL, "--output_file", out],
            input=text.encode("utf-8"),
            check=True,
            timeout=60,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        with open(out, "rb") as f:
            return f.read()
    except Exception:
        return None
    finally:
        try:
            os.remove(out)
        except OSError:
            pass
