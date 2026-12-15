"""Windows input backend: SendInput via ctypes, volume via Core Audio (pycaw)."""
from __future__ import annotations

import ctypes
import logging
import subprocess
import threading
import time
from ctypes import wintypes

log = logging.getLogger("astra.win")

user32 = ctypes.WinDLL("user32", use_last_error=True)

INPUT_MOUSE = 0
INPUT_KEYBOARD = 1

KEYEVENTF_EXTENDEDKEY = 0x0001
KEYEVENTF_KEYUP = 0x0002
KEYEVENTF_UNICODE = 0x0004

MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040
MOUSEEVENTF_WHEEL = 0x0800
MOUSEEVENTF_HWHEEL = 0x1000

ULONG_PTR = ctypes.c_size_t


class MOUSEINPUT(ctypes.Structure):
    _fields_ = [("dx", wintypes.LONG), ("dy", wintypes.LONG), ("mouseData", ctypes.c_int32),
                ("dwFlags", wintypes.DWORD), ("time", wintypes.DWORD), ("dwExtraInfo", ULONG_PTR)]


class KEYBDINPUT(ctypes.Structure):
    _fields_ = [("wVk", wintypes.WORD), ("wScan", wintypes.WORD), ("dwFlags", wintypes.DWORD),
                ("time", wintypes.DWORD), ("dwExtraInfo", ULONG_PTR)]


class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [("uMsg", wintypes.DWORD), ("wParamL", wintypes.WORD), ("wParamH", wintypes.WORD)]


class _INPUTUNION(ctypes.Union):
    _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT), ("hi", HARDWAREINPUT)]


class INPUT(ctypes.Structure):
    _anonymous_ = ("u",)
    _fields_ = [("type", wintypes.DWORD), ("u", _INPUTUNION)]


user32.SendInput.argtypes = (wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int)
user32.SendInput.restype = wintypes.UINT

VK = {
    "backspace": 0x08, "tab": 0x09, "enter": 0x0D, "shift": 0x10, "ctrl": 0x11, "alt": 0x12,
    "pause": 0x13, "capslock": 0x14, "esc": 0x1B, "space": 0x20, "pageup": 0x21,
    "pagedown": 0x22, "end": 0x23, "home": 0x24, "left": 0x25, "up": 0x26, "right": 0x27,
    "down": 0x28, "printscreen": 0x2C, "insert": 0x2D, "delete": 0x2E, "win": 0x5B,
    "menu": 0x5D, "numlock": 0x90, "scrolllock": 0x91,
    "volumemute": 0xAD, "volumedown": 0xAE, "volumeup": 0xAF,
    "next": 0xB0, "prev": 0xB1, "stop": 0xB2, "play": 0xB3,
    "browserback": 0xA6, "browserforward": 0xA7, "browserrefresh": 0xA8,
    ";": 0xBA, "=": 0xBB, ",": 0xBC, "-": 0xBD, ".": 0xBE, "/": 0xBF, "`": 0xC0,
    "[": 0xDB, "\\": 0xDC, "]": 0xDD, "'": 0xDE,
}
for i in range(1, 25):
    VK[f"f{i}"] = 0x6F + i
for c in "abcdefghijklmnopqrstuvwxyz":
    VK[c] = ord(c.upper())
for c in "0123456789":
    VK[c] = ord(c)
ALIASES = {"control": "ctrl", "escape": "esc", "return": "enter", "del": "delete",
           "pgup": "pageup", "pgdn": "pagedown", "super": "win", "meta": "win", "cmd": "win",
           "option": "alt", "prtsc": "printscreen", "apps": "menu"}
EXTENDED = {0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x28, 0x2D, 0x2E, 0x5B, 0x5D, 0x2C}


_blocked_logged = 0


def _send(*inputs: INPUT) -> int:
    """Inject events one by one (like real hardware) and log if Windows refuses them.

    Batched SendInput calls are what security software (and some drivers) tend to drop, and a
    refusal is otherwise silent: UIPI (elevated foreground window) or an AV hook returns 0.
    """
    global _blocked_logged
    done = 0
    for inp in inputs:
        arr = (INPUT * 1)(inp)
        if user32.SendInput(1, arr, ctypes.sizeof(INPUT)) == 1:
            done += 1
        elif _blocked_logged < 20:
            _blocked_logged += 1
            err = ctypes.get_last_error()
            hint = " (access denied: elevated window or antivirus input protection)" if err == 5 else ""
            log.warning("SendInput refused type=%s err=%s%s", inp.type, err, hint)
    return done


def _gap(seconds: float = 0.012) -> None:
    time.sleep(seconds)


def _mouse(flags: int, dx: int = 0, dy: int = 0, data: int = 0) -> INPUT:
    inp = INPUT(type=INPUT_MOUSE)
    inp.mi = MOUSEINPUT(dx, dy, data, flags, 0, 0)
    return inp


def _key(vk: int, up: bool) -> INPUT:
    flags = KEYEVENTF_KEYUP if up else 0
    if vk in EXTENDED:
        flags |= KEYEVENTF_EXTENDEDKEY
    inp = INPUT(type=INPUT_KEYBOARD)
    inp.ki = KEYBDINPUT(vk, 0, flags, 0, 0)
    return inp


def _unicode(code_unit: int, up: bool) -> INPUT:
    inp = INPUT(type=INPUT_KEYBOARD)
    inp.ki = KEYBDINPUT(0, code_unit, KEYEVENTF_UNICODE | (KEYEVENTF_KEYUP if up else 0), 0, 0)
    return inp


_BTN = {
    "l": (MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP),
    "r": (MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP),
    "m": (MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP),
}

_NO_WINDOW = 0x08000000


# Programs where every wheel message is a whole zoom step (smooth/partial deltas make them "fly away").
NOTCH_APPS = {"acad.exe", "acadlt.exe", "bricscad.exe", "ncad.exe", "zwcad.exe", "gcad.exe", "accoreconsole.exe"}


class WindowsBackend:
    def __init__(self):
        self._local = threading.local()
        self._fg_time = 0.0
        self._fg_exe = ""
        self._notch = 0

    def thread_init(self) -> None:
        try:
            import comtypes  # noqa: F401
            from comtypes import CoInitialize
            CoInitialize()
        except Exception:
            pass

    # mouse ----------------------------------------------------------------
    def move(self, dx: int, dy: int) -> None:
        _send(_mouse(MOUSEEVENTF_MOVE, dx, dy))

    def _foreground_exe(self) -> str:
        now = time.monotonic()
        if now - self._fg_time < 0.4:
            return self._fg_exe
        self._fg_time = now
        name = ""
        try:
            hwnd = user32.GetForegroundWindow()
            pid = wintypes.DWORD()
            user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
            h = ctypes.windll.kernel32.OpenProcess(0x1000, False, pid.value)  # QUERY_LIMITED_INFORMATION
            if h:
                buf = ctypes.create_unicode_buffer(520)
                size = wintypes.DWORD(520)
                if ctypes.windll.kernel32.QueryFullProcessImageNameW(h, 0, buf, ctypes.byref(size)):
                    name = buf.value.rsplit("\\", 1)[-1].lower()
                ctypes.windll.kernel32.CloseHandle(h)
        except Exception:
            pass
        self._fg_exe = name
        return name

    def scroll(self, v: int, h: int) -> None:
        if v and self._foreground_exe() in NOTCH_APPS:
            # CAD apps zoom one full step per wheel message whatever its size: send whole notches only.
            self._notch += v
            while abs(self._notch) >= 120:
                step = 120 if self._notch > 0 else -120
                _send(_mouse(MOUSEEVENTF_WHEEL, data=step))
                self._notch -= step
                _gap(0.008)
            v = 0
        events = []
        if v:
            events.append(_mouse(MOUSEEVENTF_WHEEL, data=v))
        if h:
            events.append(_mouse(MOUSEEVENTF_HWHEEL, data=h))
        if events:
            _send(*events)

    def button(self, btn: str, down: bool) -> None:
        d, u = _BTN[btn]
        _send(_mouse(d if down else u))

    def click(self, btn: str) -> None:
        d, u = _BTN[btn]
        _send(_mouse(d))
        _gap(0.018)  # zero-length clicks are ignored by some drivers/apps
        _send(_mouse(u))

    def cursor_pos(self):
        pt = wintypes.POINT()
        user32.GetCursorPos(ctypes.byref(pt))
        return pt.x, pt.y

    def set_cursor(self, pos) -> None:
        user32.SetCursorPos(int(pos[0]), int(pos[1]))

    # keyboard ---------------------------------------------------------------
    def key(self, name: str, down: bool) -> None:
        name = ALIASES.get(name, name)
        vk = VK.get(name)
        if vk is None:
            raise KeyError(name)
        _send(_key(vk, not down))

    def combo(self, keys: list[str]) -> None:
        vks = []
        for k in keys:
            k = ALIASES.get(k, k)
            vk = VK.get(k)
            if vk is None:
                if len(k) == 1:
                    self.type_text(k)
                return
            vks.append(vk)
        down = [_key(vk, False) for vk in vks]
        up = [_key(vk, True) for vk in reversed(vks)]
        for ev in down:
            _send(ev)
            _gap(0.006)
        for ev in up:
            _send(ev)
            _gap(0.004)

    def type_text(self, text: str) -> None:
        events = []
        for ch in text:
            if ch == "\n":
                events += [_key(VK["enter"], False), _key(VK["enter"], True)]
                continue
            data = ch.encode("utf-16-le")
            for i in range(0, len(data), 2):
                unit = int.from_bytes(data[i:i + 2], "little")
                events += [_unicode(unit, False), _unicode(unit, True)]
        for i in range(0, len(events), 2):
            _send(*events[i:i + 2])
            _gap(0.003)

    # volume -----------------------------------------------------------------
    def _endpoint(self):
        ep = getattr(self._local, "ep", None)
        if ep is not None:
            return ep
        try:
            from pycaw.pycaw import AudioUtilities, IAudioEndpointVolume
            speakers = AudioUtilities.GetSpeakers()
            ep = getattr(speakers, "EndpointVolume", None)
            if ep is None:
                from ctypes import POINTER, cast
                from comtypes import CLSCTX_ALL
                iface = speakers.Activate(IAudioEndpointVolume._iid_, CLSCTX_ALL, None)
                ep = cast(iface, POINTER(IAudioEndpointVolume))
            self._local.ep = ep
            return ep
        except Exception as exc:  # pycaw missing or no audio device
            log.warning("Core Audio unavailable: %s", exc)
            self._local.ep = None
            return None

    def volume(self, action: str, value: str = ""):
        ep = self._endpoint()
        if ep is None:
            key = {"up": "volumeup", "down": "volumedown", "mute": "volumemute"}.get(action)
            if key:
                self.combo([key])
            return -1, False
        try:
            level = ep.GetMasterVolumeLevelScalar()
            muted = bool(ep.GetMute())
            if action == "up":
                level = min(1.0, level + 0.02)
                ep.SetMasterVolumeLevelScalar(level, None)
                if muted:
                    ep.SetMute(0, None)
                    muted = False
            elif action == "down":
                level = max(0.0, level - 0.02)
                ep.SetMasterVolumeLevelScalar(level, None)
            elif action == "mute":
                muted = not muted
                ep.SetMute(1 if muted else 0, None)
            elif action == "set":
                level = max(0.0, min(1.0, float(value) / 100.0))
                ep.SetMasterVolumeLevelScalar(level, None)
                if muted and level > 0:
                    ep.SetMute(0, None)
                    muted = False
            return int(round(level * 100)), muted
        except Exception as exc:
            log.warning("volume op failed: %s", exc)
            self._local.ep = None
            return -1, False

    # media / power ----------------------------------------------------------
    def media(self, action: str) -> None:
        key = {"play": "play", "next": "next", "prev": "prev", "stop": "stop"}.get(action)
        if key:
            self.combo([key])

    def power(self, action: str) -> None:
        if action == "lock":
            user32.LockWorkStation()
        elif action == "sleep":
            ctypes.WinDLL("powrprof").SetSuspendState(0, 0, 0)
        elif action == "shutdown":
            subprocess.Popen(["shutdown", "/s", "/t", "15"], creationflags=_NO_WINDOW)
        elif action == "restart":
            subprocess.Popen(["shutdown", "/r", "/t", "15"], creationflags=_NO_WINDOW)
        elif action == "cancel":
            subprocess.Popen(["shutdown", "/a"], creationflags=_NO_WINDOW)
        elif action == "off":  # turn the display off
            user32.PostMessageW(0xFFFF, 0x0112, 0xF170, 2)
