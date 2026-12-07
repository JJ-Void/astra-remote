"""Persistent settings of the PC side: pairing PIN and paired phones."""
from __future__ import annotations

import json
import os
import secrets
import sys
import threading
import time

APP_NAME = "Astra Remote"
APP_ID = "AstraRemote"
VERSION = "1.0"


def config_dir() -> str:
    if sys.platform == "win32":
        base = os.environ.get("APPDATA") or os.path.expanduser("~")
    elif sys.platform == "darwin":
        base = os.path.expanduser("~/Library/Application Support")
    else:
        base = os.environ.get("XDG_CONFIG_HOME") or os.path.expanduser("~/.config")
    path = os.path.join(base, APP_ID)
    os.makedirs(path, exist_ok=True)
    return path


def new_pin() -> str:
    return f"{secrets.randbelow(10000):04d}"


class Config:
    def __init__(self, path: str | None = None):
        self.path = path or os.path.join(config_dir(), "config.json")
        self._lock = threading.RLock()
        self.pin: str = new_pin()
        # token -> {"device": str, "paired": ts}
        self.tokens: dict[str, dict] = {}
        self.first_run: bool = True
        self._load()

    # ---------------------------------------------------------------- io
    def _load(self) -> None:
        try:
            with open(self.path, "r", encoding="utf-8") as fh:
                data = json.load(fh)
        except (OSError, ValueError):
            self.save()
            return
        pin = str(data.get("pin", ""))
        if len(pin) == 4 and pin.isdigit():
            self.pin = pin
        tokens = data.get("tokens")
        if isinstance(tokens, dict):
            self.tokens = {str(k): v for k, v in tokens.items() if isinstance(v, dict)}
        self.first_run = bool(data.get("first_run", False))

    def save(self) -> None:
        with self._lock:
            data = {"pin": self.pin, "tokens": self.tokens, "first_run": self.first_run}
            tmp = self.path + ".tmp"
            with open(tmp, "w", encoding="utf-8") as fh:
                json.dump(data, fh, ensure_ascii=False, indent=2)
            os.replace(tmp, self.path)

    # ----------------------------------------------------------- pairing
    def regenerate_pin(self) -> str:
        with self._lock:
            self.pin = new_pin()
            self.save()
            return self.pin

    def pair(self, device: str) -> str:
        with self._lock:
            token = secrets.token_hex(8)
            self.tokens[token] = {"device": device[:64] or "Телефон", "paired": int(time.time())}
            self.save()
            return token

    def is_valid(self, token: str) -> bool:
        with self._lock:
            return token in self.tokens

    def device_name(self, token: str) -> str:
        with self._lock:
            return self.tokens.get(token, {}).get("device", "Телефон")

    def forget_all(self) -> None:
        with self._lock:
            self.tokens.clear()
            self.save()

    def mark_started(self) -> None:
        with self._lock:
            if self.first_run:
                self.first_run = False
                self.save()
