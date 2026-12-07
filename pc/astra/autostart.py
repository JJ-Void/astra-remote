"""Launch-at-login support (Windows registry Run key, Linux XDG autostart)."""
from __future__ import annotations

import os
import sys

from .config import APP_ID, APP_NAME

RUN_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"


def launch_command() -> str:
    if getattr(sys, "frozen", False):
        return f'"{sys.executable}" --minimized'
    exe = sys.executable
    if sys.platform == "win32" and exe.lower().endswith("python.exe"):
        exe = exe[:-10] + "pythonw.exe"
    main = os.path.abspath(sys.argv[0])
    return f'"{exe}" "{main}" --minimized'


def _desktop_file() -> str:
    base = os.environ.get("XDG_CONFIG_HOME") or os.path.expanduser("~/.config")
    return os.path.join(base, "autostart", f"{APP_ID}.desktop")


def is_enabled() -> bool:
    if sys.platform == "win32":
        import winreg
        try:
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY) as key:
                value, _ = winreg.QueryValueEx(key, APP_ID)
                return bool(value)
        except OSError:
            return False
    if sys.platform.startswith("linux"):
        return os.path.exists(_desktop_file())
    return False


def set_enabled(enabled: bool) -> bool:
    try:
        if sys.platform == "win32":
            import winreg
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY, 0, winreg.KEY_SET_VALUE) as key:
                if enabled:
                    winreg.SetValueEx(key, APP_ID, 0, winreg.REG_SZ, launch_command())
                else:
                    try:
                        winreg.DeleteValue(key, APP_ID)
                    except FileNotFoundError:
                        pass
            return True
        if sys.platform.startswith("linux"):
            path = _desktop_file()
            if enabled:
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", encoding="utf-8") as fh:
                    fh.write("[Desktop Entry]\nType=Application\n"
                             f"Name={APP_NAME}\nExec={launch_command()}\n"
                             "X-GNOME-Autostart-enabled=true\n")
            elif os.path.exists(path):
                os.remove(path)
            return True
    except OSError:
        return False
    return False


def supported() -> bool:
    return sys.platform == "win32" or sys.platform.startswith("linux")
