"""Tell the server when the foreground window belongs to a game."""
from __future__ import annotations

import json
import logging
import os
import threading

from .config import config_dir

log = logging.getLogger("astra.games")

# A program started from one of these folders is treated as a game.
GAME_FOLDERS = (
    "\\steamapps\\common\\", "\\epic games\\", "\\gog games\\", "\\gog galaxy\\games\\",
    "\\xboxgames\\", "\\riot games\\", "\\ea games\\", "\\ubisoft game launcher\\games\\",
)
# ...except launchers and tools that live in the same folders.
NOT_GAMES = (
    "\\epic games\\launcher\\", "\\riot games\\riot client\\",
    "\\steamapps\\common\\wallpaper_engine\\", "\\steamapps\\common\\steamvr\\",
    "\\steamapps\\common\\steamworks shared\\",
)

# Programs that go fullscreen but are not games (video, slides, remote desktop, the shell).
FULLSCREEN_NOT_GAMES = {
    "explorer.exe", "searchhost.exe", "startmenuexperiencehost.exe", "shellexperiencehost.exe",
    "lockapp.exe", "applicationframehost.exe", "chrome.exe", "msedge.exe", "firefox.exe",
    "browser.exe", "opera.exe", "brave.exe", "vivaldi.exe", "vlc.exe", "mpc-hc64.exe", "mpc-be64.exe",
    "potplayermini64.exe", "mpv.exe", "powerpnt.exe", "acrobat.exe", "mstsc.exe", "zoom.exe",
    "teams.exe", "ms-teams.exe", "discord.exe", "telegram.exe", "obs64.exe", "astraremote.exe",
}


def is_game(path: str, games: set[str], ignore: set[str], fullscreen: bool = False) -> bool:
    path = path.lower().replace("/", "\\")
    name = path.rsplit("\\", 1)[-1]
    if not name or name in ignore:
        return False
    if name in games:
        return True
    if any(part in path for part in NOT_GAMES):
        return False
    if fullscreen and name not in FULLSCREEN_NOT_GAMES:
        return True
    return any(part in path for part in GAME_FOLDERS)


def load_lists() -> tuple[set[str], set[str]]:
    """games.json: {"games": ["game.exe"], "ignore": ["tool.exe"]}; created empty on first run."""
    path = os.path.join(config_dir(), "games.json")
    try:
        if not os.path.exists(path):
            with open(path, "w", encoding="utf-8") as fh:
                json.dump({"games": [], "ignore": []}, fh, indent=2)
        with open(path, "r", encoding="utf-8-sig") as fh:
            data = json.load(fh)
        return ({str(x).lower() for x in data.get("games", [])},
                {str(x).lower() for x in data.get("ignore", [])})
    except (OSError, ValueError, AttributeError, TypeError):
        log.exception("cannot read %s", path)
        return set(), set()


def _is_fullscreen(user32, hwnd) -> bool:
    """A window without a title bar that covers its whole monitor (exclusive or borderless)."""
    import ctypes
    from ctypes import wintypes

    class MonitorInfo(ctypes.Structure):
        _fields_ = [("cbSize", wintypes.DWORD), ("rcMonitor", wintypes.RECT),
                    ("rcWork", wintypes.RECT), ("dwFlags", wintypes.DWORD)]

    user32.MonitorFromWindow.restype = wintypes.HMONITOR
    user32.MonitorFromWindow.argtypes = (wintypes.HWND, wintypes.DWORD)
    user32.GetMonitorInfoW.argtypes = (wintypes.HMONITOR, ctypes.POINTER(MonitorInfo))
    user32.GetWindowRect.argtypes = (wintypes.HWND, ctypes.POINTER(wintypes.RECT))
    user32.GetWindowLongW.argtypes = (wintypes.HWND, ctypes.c_int)

    rect, info = wintypes.RECT(), MonitorInfo()
    info.cbSize = ctypes.sizeof(info)
    if not user32.GetWindowRect(hwnd, ctypes.byref(rect)):
        return False
    if not user32.GetMonitorInfoW(user32.MonitorFromWindow(hwnd, 2), ctypes.byref(info)):
        return False
    screen = info.rcMonitor
    covers = (rect.left <= screen.left and rect.top <= screen.top
              and rect.right >= screen.right and rect.bottom >= screen.bottom)
    has_title = user32.GetWindowLongW(hwnd, -16) & 0x00C00000 == 0x00C00000  # WS_CAPTION
    return covers and not has_title


def foreground_window() -> tuple[str, bool]:
    """(program path or "", is fullscreen) of the active window."""
    import ctypes
    from ctypes import wintypes

    user32 = ctypes.WinDLL("user32")
    kernel32 = ctypes.WinDLL("kernel32")
    user32.GetForegroundWindow.restype = wintypes.HWND
    user32.GetWindowThreadProcessId.argtypes = (wintypes.HWND, ctypes.POINTER(wintypes.DWORD))
    kernel32.OpenProcess.restype = wintypes.HANDLE
    kernel32.OpenProcess.argtypes = (wintypes.DWORD, wintypes.BOOL, wintypes.DWORD)
    kernel32.QueryFullProcessImageNameW.argtypes = (
        wintypes.HANDLE, wintypes.DWORD, wintypes.LPWSTR, ctypes.POINTER(wintypes.DWORD))
    kernel32.CloseHandle.argtypes = (wintypes.HANDLE,)

    hwnd = user32.GetForegroundWindow()
    if not hwnd:
        return "", False
    pid = wintypes.DWORD()
    user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
    handle = kernel32.OpenProcess(0x1000, False, pid.value)  # QUERY_LIMITED_INFORMATION
    if not handle:
        return "", False
    try:
        buf = ctypes.create_unicode_buffer(1024)
        size = wintypes.DWORD(len(buf))
        ok = kernel32.QueryFullProcessImageNameW(handle, 0, buf, ctypes.byref(size))
        return (buf.value, _is_fullscreen(user32, hwnd)) if ok else ("", False)
    finally:
        kernel32.CloseHandle(handle)


class GameModeMonitor:
    def __init__(self, on_change):
        self.on_change = on_change
        self._stop = threading.Event()

    def start(self) -> None:
        threading.Thread(target=self._run, name="astra-games", daemon=True).start()

    def stop(self) -> None:
        self._stop.set()

    def _run(self) -> None:
        games, ignore = load_lists()
        active, misses = False, 0
        self.on_change(False)
        if os.name == "nt":  # real pixel sizes on scaled screens
            import ctypes
            set_dpi = ctypes.windll.user32.SetThreadDpiAwarenessContext
            set_dpi.argtypes = (ctypes.c_void_p,)
            set_dpi(ctypes.c_void_p(-4))
        while not self._stop.wait(1.0):
            try:
                path, fullscreen = foreground_window()
                found = is_game(path, games, ignore, fullscreen)
            except OSError:
                log.exception("cannot read the foreground window")
                continue
            misses = 0 if found else misses + 1
            # Enter at once; leave after 2 s so overlays and popups don't flicker the phone.
            wanted = found or (active and misses < 2)
            if wanted != active:
                active = wanted
                log.info("game mode %s (%s)", "on" if active else "off", path.rsplit("\\", 1)[-1])
                self.on_change(active)
