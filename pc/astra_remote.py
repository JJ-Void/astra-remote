"""Astra Remote — PC side. Double-click to run; lives in the system tray."""
from __future__ import annotations

import argparse
import logging
import logging.handlers
import os
import socket
import sys
import threading

from astra import autostart
from astra.config import APP_NAME, Config, config_dir
from astra.game_monitor import GameModeMonitor
from astra.input_generic import create_backend
from astra.server import CONTROL_PORT, Server


def _setup_logging(debug: bool) -> None:
    handlers: list[logging.Handler] = []
    try:
        handlers.append(logging.handlers.RotatingFileHandler(
            os.path.join(config_dir(), "astra.log"), maxBytes=512_000, backupCount=1, encoding="utf-8"))
    except OSError:
        pass
    if sys.stderr is not None:
        handlers.append(logging.StreamHandler())
    logging.basicConfig(level=logging.DEBUG if debug else logging.INFO,
                        format="%(asctime)s %(name)s %(levelname)s %(message)s", handlers=handlers)


def _message_box(text: str) -> None:
    if sys.platform == "win32":
        import ctypes
        ctypes.windll.user32.MessageBoxW(None, text, APP_NAME, 0x40)
    else:
        print(text)


def _selftest(report: str) -> int:
    lines = []
    ok = True

    def check(name, fn):
        nonlocal ok
        try:
            lines.append(f"OK   {name}: {fn()}")
        except Exception as exc:  # noqa: BLE001
            ok = False
            lines.append(f"FAIL {name}: {exc!r}")

    check("backend", lambda: type(create_backend()).__name__)
    check("volume", lambda: create_backend().volume("get"))
    if sys.platform == "win32":
        def core_audio():
            from pycaw.pycaw import AudioUtilities, IAudioEndpointVolume  # noqa: F401
            import comtypes  # noqa: F401
            return "pycaw import ok"
        check("core-audio", core_audio)

        def gamepad():
            # "import vgamepad" needs the driver, so only check the bundled files.
            import ctypes
            root = os.path.join(sys._MEIPASS, "vgamepad", "win", "vigem")
            ctypes.CDLL(os.path.join(root, "client", "x64", "ViGEmClient.dll"))
            msi = os.path.join(root, "install", "x64", "ViGEmBusSetup_x64.msi")
            if not os.path.exists(msi):
                raise FileNotFoundError(msi)
            return "client dll and driver installer bundled"
        if getattr(sys, "frozen", False):
            check("gamepad", gamepad)
    check("pystray", lambda: __import__("pystray").Icon.__module__)
    check("PIL", lambda: __import__("PIL").__version__)

    def tk_window():
        import tkinter as tk
        root = tk.Tk()
        root.update()
        root.destroy()
        return tk.TkVersion
    check("tkinter", tk_window)

    def assets():
        from astra.ui import resource
        missing = [f for f in ("icon.png", "icon.ico", "unbounded.ttf", "onest.ttf") if not os.path.exists(resource(f))]
        if missing:
            raise FileNotFoundError(", ".join(missing))
        return "all bundled"
    check("assets", assets)
    with open(report, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    return 0 if ok else 1


def main() -> int:
    parser = argparse.ArgumentParser(description=APP_NAME)
    parser.add_argument("--minimized", action="store_true", help="start hidden in the tray")
    parser.add_argument("--headless", action="store_true", help="no window / tray")
    parser.add_argument("--debug", action="store_true")
    parser.add_argument("--selftest", metavar="REPORT", help="CI check: import everything, write report, exit")
    args = parser.parse_args()
    _setup_logging(args.debug)
    if args.selftest:
        return _selftest(args.selftest)

    cfg = Config()
    holder: dict = {}
    server = Server(cfg, create_backend(), on_show=lambda: holder["ui"].request("show") if "ui" in holder else None)
    try:
        server.bind()
    except OSError:
        # Already running: ask the running instance to show its window.
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.sendto(b"SHOW", ("127.0.0.1", CONTROL_PORT))
            s.close()
        except OSError:
            _message_box(f"{APP_NAME} уже запущен (порт {CONTROL_PORT} занят).")
        return 0
    server.start()
    if sys.platform == "win32":
        GameModeMonitor(lambda active: setattr(server, "game_mode", active)).start()

    first_run = cfg.first_run
    installed = getattr(sys, "frozen", False) and os.path.exists(
        os.path.join(os.path.dirname(sys.executable), "unins000.exe"))
    if first_run and autostart.supported() and not installed:
        # Portable run: enable autostart by default. Installed copy: the installer's checkbox decides.
        autostart.set_enabled(True)
    elif autostart.is_enabled():
        autostart.set_enabled(True)  # refresh path if the exe was moved
    cfg.mark_started()

    if args.headless:
        logging.info("headless mode, PIN %s", cfg.pin)
        threading.Event().wait()
        return 0
    try:
        from astra.ui import App
        ui = App(cfg, server, start_minimized=args.minimized and not first_run)
    except Exception:
        logging.exception("UI failed, running headless")
        threading.Event().wait()
        return 0
    holder["ui"] = ui
    ui.run()
    return 0


if __name__ == "__main__":
    sys.exit(main())
