"""Detect configured foreground game processes and notify paired phones."""
from __future__ import annotations

import json
import logging
import os
import threading
import time

from .config import config_dir

log = logging.getLogger("astra.games")

DEFAULT_GAMES = [
    "eldenring.exe", "cyberpunk2077.exe", "witcher3.exe", "gta5.exe",
    "rdr2.exe", "starfield.exe", "bg3.exe", "helldivers2.exe",
    "cs2.exe", "csgo.exe", "valorant-win64-shipping.exe", "fortniteclient-win64-shipping.exe",
    "apex_legends.exe", "overwatch.exe", "rocketleague.exe", "dota2.exe",
    "minecraft.exe", "fall guys_client_game.exe", "forzahorizon5.exe",
    "sekiro.exe", "dark souls iii.exe", "hades.exe", "hades2.exe",
]


def _foreground_process() -> str | None:
    if os.name != "nt":
        return None
    import ctypes
    from ctypes import wintypes
    user32 = ctypes.WinDLL("user32", use_last_error=True)
    user32.GetForegroundWindow.restype = wintypes.HWND
    user32.GetWindowThreadProcessId.argtypes = (wintypes.HWND, ctypes.POINTER(wintypes.DWORD))
    user32.GetWindowThreadProcessId.restype = wintypes.DWORD
    hwnd = user32.GetForegroundWindow()
    if not hwnd:
        return None
    pid = wintypes.DWORD()
    user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
    if not pid.value:
        return None
    try:
        import psutil
        return psutil.Process(pid.value).name().lower()
    except Exception:
        return None


class GameModeMonitor:
    def __init__(self, on_change):
        self.on_change = on_change
        self._stop = threading.Event()
        self._thread = None
        self._active = False
        self._games = self._load_games()

    @staticmethod
    def _load_games() -> set[str]:
        path = os.path.join(config_dir(), "games.json")
        if not os.path.exists(path):
            try:
                with open(path, "w", encoding="utf-8") as fh:
                    json.dump({"processes": DEFAULT_GAMES}, fh, ensure_ascii=False, indent=2)
            except OSError:
                pass
            return set(DEFAULT_GAMES)
        try:
            with open(path, "r", encoding="utf-8") as fh:
                data = json.load(fh)
            return {str(x).lower() for x in data.get("processes", []) if str(x).strip()}
        except (OSError, ValueError, AttributeError):
            log.exception("cannot read games.json")
            return set(DEFAULT_GAMES)

    def start(self):
        if self._thread and self._thread.is_alive():
            return
        self._thread = threading.Thread(target=self._run, name="astra-game-monitor", daemon=True)
        self._thread.start()

    def stop(self):
        self._stop.set()

    def _run(self):
        while not self._stop.wait(1.0):
            active = _foreground_process() in self._games
            if active != self._active:
                self._active = active
                try:
                    self.on_change(active)
                except Exception:
                    log.exception("game mode callback failed")
