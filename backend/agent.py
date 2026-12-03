"""The 'brain': Ollama with tool calling, or an n8n webhook if configured."""
import json
import threading

import requests

import config
import tools

_history = []
_hist_lock = threading.Lock()
MAX_TURNS = 8        # remembered user/assistant pairs
MAX_TOOL_ROUNDS = 5  # safety cap on tool loops


def _ollama_chat(messages):
    r = requests.post(
        f"{config.OLLAMA_URL}/api/chat",
        json={"model": config.OLLAMA_MODEL, "messages": messages,
              "tools": tools.TOOL_SCHEMAS, "stream": False},
        timeout=120,
    )
    r.raise_for_status()
    return r.json()["message"]


def _via_n8n(text: str) -> str:
    r = requests.post(config.N8N_WEBHOOK_URL, json={"text": text}, timeout=120)
    r.raise_for_status()
    try:
        data = r.json()
    except ValueError:
        return r.text.strip()
    if isinstance(data, list) and data:
        data = data[0]
    if isinstance(data, dict):
        for k in ("reply", "output", "text", "message"):
            if data.get(k):
                return str(data[k])
    return "Done, sir."


def respond(text: str) -> str:
    text = (text or "").strip()
    if not text:
        return "I did not catch that, sir."
    try:
        if config.N8N_WEBHOOK_URL:
            return _via_n8n(text)

        with _hist_lock:
            messages = [{"role": "system", "content": config.SYSTEM_PROMPT}] + _history[-MAX_TURNS * 2:]
            messages.append({"role": "user", "content": text})

        reply = ""
        for _ in range(MAX_TOOL_ROUNDS):
            msg = _ollama_chat(messages)
            calls = msg.get("tool_calls") or []
            messages.append(msg)
            if not calls:
                reply = (msg.get("content") or "").strip()
                break
            for c in calls:
                fn = c.get("function", {})
                args = fn.get("arguments", {})
                if isinstance(args, str):
                    try:
                        args = json.loads(args)
                    except ValueError:
                        args = {}
                result = tools.run_tool(fn.get("name", ""), args)
                messages.append({"role": "tool", "content": result,
                                 "name": fn.get("name", "")})
        if not reply:
            reply = "Done, sir."

        with _hist_lock:
            _history.append({"role": "user", "content": text})
            _history.append({"role": "assistant", "content": reply})
            del _history[:-MAX_TURNS * 2]
        return reply
    except requests.exceptions.ConnectionError:
        return "I cannot reach my language model. Please check that Ollama is running."
    except Exception as e:  # noqa: BLE001
        return f"Something went wrong: {e}"
