"""Actions the agent can take: PC control, Android (ADB), web.

Every tool returns a short string. Errors are returned as text, never raised,
so one failing action can not crash the assistant.
"""
import os
import platform
import shlex
import subprocess
import urllib.parse
import webbrowser

import config

IS_WIN = platform.system() == "Windows"
IS_MAC = platform.system() == "Darwin"

# Friendly app names -> launch command per OS.
WIN_APPS = {
    "chrome": "chrome", "notepad": "notepad", "calculator": "calc", "calc": "calc",
    "explorer": "explorer", "cmd": "cmd", "paint": "mspaint", "spotify": "spotify",
    "vscode": "code", "code": "code", "edge": "msedge", "word": "winword",
    "excel": "excel", "task manager": "taskmgr",
}
LINUX_APPS = {
    "chrome": "google-chrome", "firefox": "firefox", "calculator": "gnome-calculator",
    "terminal": "x-terminal-emulator", "files": "xdg-open .", "vscode": "code",
}
MAC_APPS = {"chrome": "Google Chrome", "safari": "Safari", "calculator": "Calculator",
            "terminal": "Terminal", "vscode": "Visual Studio Code", "notes": "Notes"}

# Android apps: friendly name -> package
ANDROID_APPS = {
    "youtube": "com.google.android.youtube", "chrome": "com.android.chrome",
    "whatsapp": "com.whatsapp", "camera": "com.android.camera",
    "settings": "com.android.settings", "maps": "com.google.android.apps.maps",
    "gmail": "com.google.android.gm", "play store": "com.android.vending",
    "spotify": "com.spotify.music", "facebook": "com.facebook.katana",
    "instagram": "com.instagram.android", "telegram": "org.telegram.messenger",
    "messenger": "com.facebook.orca",
}

ANDROID_KEYS = {
    "home": 3, "back": 4, "recent": 187, "power": 26, "volume_up": 24,
    "volume_down": 25, "mute": 164, "play_pause": 85, "next": 87, "previous": 88,
    "enter": 66, "lock": 223, "wake": 224,
}


def _pc_guard():
    if not config.ALLOW_PC_CONTROL:
        return "PC control is disabled."
    return None


# ---------------------------------------------------------------- web / PC
def open_url(url: str) -> str:
    url = (url or "").strip()
    if not url:
        return "No URL given."
    if "://" not in url:
        url = "https://" + url
    if urllib.parse.urlparse(url).scheme not in ("http", "https"):
        return "Only http and https links are allowed."
    g = _pc_guard()
    if g:
        return g
    ok = webbrowser.open(url)
    return f"Opened {url}" if ok else "Could not open the browser."


def web_search(query: str) -> str:
    return open_url("https://www.google.com/search?q=" + urllib.parse.quote_plus(query or ""))


def open_app(name: str) -> str:
    g = _pc_guard()
    if g:
        return g
    key = (name or "").strip().lower()
    if not key:
        return "No app name given."
    try:
        if IS_WIN:
            cmd = WIN_APPS.get(key, key)
            subprocess.Popen(["cmd", "/c", "start", "", cmd], shell=False)
        elif IS_MAC:
            subprocess.Popen(["open", "-a", MAC_APPS.get(key, name)])
        else:
            cmd = LINUX_APPS.get(key, key)
            subprocess.Popen(shlex.split(cmd))
        return f"Opened {name}"
    except Exception as e:  # noqa: BLE001
        return f"Could not open {name}: {e}"


def type_text(text: str) -> str:
    g = _pc_guard()
    if g:
        return g
    try:
        import pyautogui

        pyautogui.write(text or "", interval=0.02)
        return "Typed the text."
    except Exception as e:  # noqa: BLE001
        return f"Typing failed: {e}"


def press_key(key: str) -> str:
    g = _pc_guard()
    if g:
        return g
    try:
        import pyautogui

        parts = [k.strip() for k in (key or "").lower().split("+") if k.strip()]
        if not parts:
            return "No key given."
        pyautogui.hotkey(*parts)
        return f"Pressed {key}"
    except Exception as e:  # noqa: BLE001
        return f"Key press failed: {e}"


def set_volume(percent: int) -> str:
    g = _pc_guard()
    if g:
        return g
    try:
        percent = max(0, min(100, int(percent)))
    except (TypeError, ValueError):
        return "Volume must be a number from 0 to 100."
    try:
        if IS_WIN:
            from ctypes import POINTER, cast

            from comtypes import CLSCTX_ALL
            from pycaw.pycaw import AudioUtilities, IAudioEndpointVolume

            dev = AudioUtilities.GetSpeakers()
            iface = dev.Activate(IAudioEndpointVolume._iid_, CLSCTX_ALL, None)
            vol = cast(iface, POINTER(IAudioEndpointVolume))
            vol.SetMasterVolumeLevelScalar(percent / 100.0, None)
        elif IS_MAC:
            subprocess.run(["osascript", "-e", f"set volume output volume {percent}"], check=True)
        else:
            subprocess.run(["amixer", "-q", "sset", "Master", f"{percent}%"], check=True)
        return f"Volume set to {percent} percent."
    except Exception as e:  # noqa: BLE001
        return f"Volume change failed: {e}"


# ---------------------------------------------------------------- Android
def _adb(*args, timeout=15):
    cmd = [config.ADB_BIN]
    if config.ADB_SERIAL:
        cmd += ["-s", config.ADB_SERIAL]
    cmd += list(args)
    try:
        r = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
    except FileNotFoundError:
        return False, "adb is not installed or not on PATH."
    except subprocess.TimeoutExpired:
        return False, "adb timed out."
    out = (r.stdout + r.stderr).strip()
    if r.returncode != 0 or "error:" in out.lower() and "no devices" in out.lower():
        return False, out or "adb failed."
    return True, out


def android_open_app(name: str) -> str:
    key = (name or "").strip().lower()
    pkg = ANDROID_APPS.get(key, key)
    if "." not in pkg:
        return f"I do not know the package for {name}."
    ok, out = _adb("shell", "monkey", "-p", pkg, "-c",
                   "android.intent.category.LAUNCHER", "1")
    if ok and "No activities found" in out:
        return f"{name} is not installed on the phone."
    return f"Opened {name} on the phone." if ok else out


def android_open_url(url: str) -> str:
    url = (url or "").strip()
    if "://" not in url:
        url = "https://" + url
    if urllib.parse.urlparse(url).scheme not in ("http", "https"):
        return "Only http and https links are allowed."
    ok, out = _adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", url)
    return "Opened the link on the phone." if ok else out


def android_key(key: str) -> str:
    code = ANDROID_KEYS.get((key or "").strip().lower())
    if code is None:
        return "Unknown key. Options: " + ", ".join(sorted(ANDROID_KEYS))
    ok, out = _adb("shell", "input", "keyevent", str(code))
    return f"Sent {key}." if ok else out


def android_type(text: str) -> str:
    # adb input needs spaces as %s and shell-special characters removed.
    safe = "".join(c for c in (text or "") if c.isalnum() or c in " .,@-_")
    if not safe:
        return "Nothing safe to type."
    ok, out = _adb("shell", "input", "text", safe.replace(" ", "%s"))
    return "Typed on the phone." if ok else out


def android_call(number: str) -> str:
    digits = "".join(c for c in (number or "") if c.isdigit() or c == "+")
    if len(digits) < 3:
        return "Invalid number."
    ok, out = _adb("shell", "am", "start", "-a", "android.intent.action.DIAL",
                   "-d", "tel:" + digits)
    return f"Opened the dialer for {digits}." if ok else out


# ---------------------------------------------------------------- registry
def _fn(name, desc, props, required):
    return {"type": "function", "function": {
        "name": name, "description": desc,
        "parameters": {"type": "object", "properties": props, "required": required}}}


S = {"type": "string"}
TOOL_SCHEMAS = [
    _fn("open_url", "Open a web page in the PC browser.", {"url": S}, ["url"]),
    _fn("web_search", "Search Google on the PC.", {"query": S}, ["query"]),
    _fn("open_app", "Open an application on the PC.", {"name": S}, ["name"]),
    _fn("type_text", "Type text on the PC keyboard into the focused window.", {"text": S}, ["text"]),
    _fn("press_key", "Press a key or combo on the PC, e.g. 'enter' or 'ctrl+c'.", {"key": S}, ["key"]),
    _fn("set_volume", "Set PC volume 0-100.", {"percent": {"type": "integer"}}, ["percent"]),
    _fn("android_open_app", "Open an app on the Android phone.", {"name": S}, ["name"]),
    _fn("android_open_url", "Open a link on the Android phone.", {"url": S}, ["url"]),
    _fn("android_key", "Press a phone key: home, back, recent, power, volume_up, volume_down, mute, play_pause, next, previous, enter, lock, wake.", {"key": S}, ["key"]),
    _fn("android_type", "Type text on the phone.", {"text": S}, ["text"]),
    _fn("android_call", "Open the phone dialer with a number.", {"number": S}, ["number"]),
]

REGISTRY = {
    "open_url": open_url, "web_search": web_search, "open_app": open_app,
    "type_text": type_text, "press_key": press_key, "set_volume": set_volume,
    "android_open_app": android_open_app, "android_open_url": android_open_url,
    "android_key": android_key, "android_type": android_type,
    "android_call": android_call,
}


def run_tool(name: str, args) -> str:
    fn = REGISTRY.get(name)
    if fn is None:
        return f"Unknown tool {name}."
    if not isinstance(args, dict):
        args = {}
    try:
        return str(fn(**args))
    except TypeError as e:
        return f"Bad arguments for {name}: {e}"
    except Exception as e:  # noqa: BLE001
        return f"{name} failed: {e}"
