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


def is_game(path: str, games: set[str], ignore: set[str]) -> bool:
    path = path.lower().replace("/", "\\")
    name = path.rsplit("\\", 1)[-1]
    if not name or name in ignore:
        return False
    if name in games:
        return True
    if any(part in path for part in NOT_GAMES):
        return False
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


def foreground_path() -> str:
    """Full path of the program that owns the active window ("" if unknown)."""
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

    pid = wintypes.DWORD()
    user32.GetWindowThreadProcessId(user32.GetForegroundWindow(), ctypes.byref(pid))
    handle = kernel32.OpenProcess(0x1000, False, pid.value)  # QUERY_LIMITED_INFORMATION
    if not handle:
        return ""
    try:
        buf = ctypes.create_unicode_buffer(1024)
        size = wintypes.DWORD(len(buf))
        ok = kernel32.QueryFullProcessImageNameW(handle, 0, buf, ctypes.byref(size))
        return buf.value if ok else ""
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
        while not self._stop.wait(1.0):
            try:
                found = is_game(foreground_path(), games, ignore)
            except OSError:
                log.exception("cannot read the foreground window")
                continue
            misses = 0 if found else misses + 1
            # Enter at once; leave after 2 s so overlays and popups don't flicker the phone.
            wanted = found or (active and misses < 2)
            if wanted != active:
                active = wanted
                log.info("game mode %s", "on" if active else "off")
                self.on_change(active)
