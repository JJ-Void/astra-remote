"""Small branded status window (Tk canvas) + system tray icon (pystray)."""
from __future__ import annotations

import logging
import os
import queue
import socket
import sys

from . import autostart
from .config import APP_NAME, Config

log = logging.getLogger("astra.ui")

# Brand palette (brandbook p.6)
GRAPHITE = "#141414"
DARK = "#1E1E1E"
SURFACE = "#262626"
LINE = "#343432"
BONE = "#ECECE6"
GREY = "#9A9A92"
ACCENT = "#95B700"
ACCENT_LIGHT = "#B3D400"


def resource(name: str) -> str:
    base = getattr(sys, "_MEIPASS", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets"))
    if getattr(sys, "_MEIPASS", None):
        base = os.path.join(base, "assets")
    return os.path.normpath(os.path.join(base, name))


def local_ips() -> list[str]:
    ips: list[str] = []
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("10.255.255.255", 1))  # no packet is sent
        ips.append(s.getsockname()[0])
        s.close()
    except OSError:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip not in ips and not ip.startswith("127."):
                ips.append(ip)
    except OSError:
        pass
    return ips or ["127.0.0.1"]


def _load_fonts() -> tuple[str, str]:
    head, body = "Segoe UI Semibold", "Segoe UI"
    if sys.platform != "win32":
        return "Helvetica", "Helvetica"
    try:
        import ctypes
        gdi = ctypes.WinDLL("gdi32")
        ok = 0
        for f in ("unbounded.ttf", "onest.ttf"):
            path = resource(f)
            if os.path.exists(path):
                ok += gdi.AddFontResourceExW(path, 0x10, 0) > 0
        if ok == 2:
            head, body = "Unbounded", "Onest"
    except Exception:
        pass
    return head, body


class App:
    W, H = 380, 572

    def __init__(self, cfg: Config, server, start_minimized: bool = False):
        self.cfg = cfg
        self.server = server
        self.q: queue.Queue[str] = queue.Queue()
        self.tray = None

        if sys.platform == "win32":
            try:
                import ctypes
                ctypes.windll.shcore.SetProcessDpiAwareness(1)
            except Exception:
                pass
            try:
                import ctypes
                ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("Astra.Remote")
            except Exception:
                pass

        import tkinter as tk
        self.tk = tk
        self.root = tk.Tk()
        self.root.withdraw()
        self.k = max(1.0, self.root.winfo_fpixels("1i") / 96.0)
        self.head, self.body = _load_fonts()
        self.root.title(APP_NAME)
        self.root.configure(bg=GRAPHITE)
        self.root.resizable(False, False)
        self.root.geometry(f"{self.s(self.W)}x{self.s(self.H)}")
        try:
            ico = resource("icon.ico")
            if os.path.exists(ico) and sys.platform == "win32":
                self.root.iconbitmap(ico)
        except Exception:
            pass
        self.root.protocol("WM_DELETE_WINDOW", self.hide)
        self.c = tk.Canvas(self.root, width=self.s(self.W), height=self.s(self.H), bg=GRAPHITE,
                           highlightthickness=0, bd=0)
        self.c.pack(fill="both", expand=True)
        self._draw()
        self._start_tray()
        if not start_minimized:
            self.show()
        self.root.after(200, self._tick)

    # ------------------------------------------------------------ helpers
    def s(self, v: float) -> int:
        return int(round(v * self.k))

    def font(self, family: str, size: int, bold: bool = False):
        return (family, size, "bold") if bold else (family, size)

    def rrect(self, x1, y1, x2, y2, r, **kw):
        x1, y1, x2, y2, r = map(self.s, (x1, y1, x2, y2, r))
        pts = [x1 + r, y1, x2 - r, y1, x2, y1, x2, y1 + r, x2, y2 - r, x2, y2,
               x2 - r, y2, x1 + r, y2, x1, y2, x1, y2 - r, x1, y1 + r, x1, y1]
        return self.c.create_polygon(pts, smooth=True, splinesteps=24, **kw)

    def text(self, x, y, txt, font, fill, anchor="w", **kw):
        return self.c.create_text(self.s(x), self.s(y), text=txt, font=font, fill=fill,
                                  anchor=anchor, **kw)

    # -------------------------------------------------------------- layout
    def _draw(self):
        c = self.c
        c.delete("all")
        self.text(24, 34, "01", self.font(self.head, 9, True), ACCENT)
        self.text(48, 34, "Astra Remote · компьютер", self.font(self.body, 9), GREY)
        self.text(24, 70, "Пульт для ПК", self.font(self.head, 17, True), BONE)

        # PIN card (accent)
        self.rrect(24, 102, 356, 242, 24, fill=ACCENT, outline="")
        self.text(46, 128, "PIN для нового телефона", self.font(self.body, 10), GRAPHITE)
        self.pin_id = self.text(44, 184, " ".join(self.cfg.pin), self.font(self.head, 34, True), GRAPHITE)
        self.text(46, 222, "Вводится один раз при первом подключении", self.font(self.body, 9), "#2A3300")

        # network card
        self.rrect(24, 256, 356, 384, 24, fill=DARK, outline="")
        self.text(46, 282, "Адрес в сети", self.font(self.body, 9), GREY)
        self.ip_id = self.text(46, 306, "  ·  ".join(local_ips()[:2]), self.font(self.body, 12), BONE)
        self.text(46, 338, "Статус", self.font(self.body, 9), GREY)
        self.dot_id = c.create_oval(self.s(46), self.s(356), self.s(56), self.s(366), fill=GREY, outline="")
        self.status_id = self.text(64, 361, "Ожидание телефона…", self.font(self.body, 11), BONE)

        # autostart toggle
        self.rrect(24, 398, 356, 450, 20, fill=DARK, outline="", tags=("auto",))
        self.text(46, 424, "Запускать при входе в систему", self.font(self.body, 11), BONE, tags=("auto",))
        self.sw_bg = self.rrect(296, 412, 336, 436, 12, fill=LINE, outline="", tags=("auto",))
        self.sw_knob = c.create_oval(0, 0, 1, 1, fill=GREY, outline="", tags=("auto",))
        c.tag_bind("auto", "<Button-1>", lambda e: self.toggle_autostart())
        c.tag_bind("auto", "<Enter>", lambda e: c.config(cursor="hand2"))
        c.tag_bind("auto", "<Leave>", lambda e: c.config(cursor=""))
        if not autostart.supported():
            c.itemconfigure("auto", state="hidden")
        self._update_switch()

        # buttons
        self._button(24, 464, 186, 512, "Новый PIN", SURFACE, BONE, "#303030", self.regenerate_pin, "b1")
        self._button(194, 464, 356, 512, "Свернуть в трей", ACCENT, GRAPHITE, ACCENT_LIGHT, self.hide, "b2")

        self.text(24, 540, "Откройте Astra Remote на телефоне в той же Wi‑Fi сети —\n"
                           "компьютер найдётся автоматически.", self.font(self.body, 9), GREY)

    def _button(self, x1, y1, x2, y2, label, bg, fg, hover, cmd, tag):
        shape = self.rrect(x1, y1, x2, y2, 18, fill=bg, outline="", tags=(tag,))
        self.text((x1 + x2) / 2, (y1 + y2) / 2, label, self.font(self.body, 11, True), fg,
                  anchor="center", tags=(tag,))
        self.c.tag_bind(tag, "<Button-1>", lambda e: cmd())
        self.c.tag_bind(tag, "<Enter>", lambda e: (self.c.itemconfigure(shape, fill=hover),
                                                   self.c.config(cursor="hand2")))
        self.c.tag_bind(tag, "<Leave>", lambda e: (self.c.itemconfigure(shape, fill=bg),
                                                   self.c.config(cursor="")))

    def _update_switch(self):
        on = autostart.is_enabled()
        self.c.itemconfigure(self.sw_bg, fill=ACCENT if on else LINE)
        x = 316 if on else 296
        self.c.coords(self.sw_knob, self.s(x + 3), self.s(415), self.s(x + 21), self.s(433))
        self.c.itemconfigure(self.sw_knob, fill=GRAPHITE if on else GREY)

    # ------------------------------------------------------------- actions
    def show(self):
        self.root.deiconify()
        self.root.lift()
        self.root.attributes("-topmost", True)
        self.root.after(300, lambda: self.root.attributes("-topmost", False))
        self.root.focus_force()

    def hide(self):
        if self.tray is None:
            self.root.iconify()
        else:
            self.root.withdraw()

    def toggle_autostart(self):
        autostart.set_enabled(not autostart.is_enabled())
        self._update_switch()
        if self.tray is not None:
            self.tray.update_menu()

    def regenerate_pin(self):
        self.cfg.regenerate_pin()
        self.c.itemconfigure(self.pin_id, text=" ".join(self.cfg.pin))
        if self.tray is not None:
            self.tray.update_menu()

    def forget_devices(self):
        self.cfg.forget_all()
        self.server.sessions.clear()

    def open_log(self):
        from .config import config_dir
        path = os.path.join(config_dir(), "astra.log")
        try:
            if sys.platform == "win32":
                os.startfile(path if os.path.exists(path) else config_dir())
            else:
                import subprocess
                subprocess.Popen(["xdg-open" if sys.platform.startswith("linux") else "open", config_dir()])
        except OSError:
            pass

    def quit(self):
        try:
            if self.tray is not None:
                self.tray.stop()
        finally:
            self.server.stop()
            self.root.destroy()

    def request(self, action: str):
        """Thread-safe entry point (tray thread / network thread)."""
        self.q.put(action)

    def _tick(self):
        try:
            while True:
                action = self.q.get_nowait()
                {"show": self.show, "quit": self.quit, "pin": self.regenerate_pin,
                 "autostart": self.toggle_autostart, "forget": self.forget_devices,
                 "log": self.open_log}.get(action, lambda: None)()
                if action == "quit":
                    return
        except queue.Empty:
            pass
        devices = self.server.connected_devices()
        if devices:
            self.c.itemconfigure(self.status_id, text="Подключено: " + ", ".join(devices))
            self.c.itemconfigure(self.dot_id, fill=ACCENT)
        else:
            self.c.itemconfigure(self.status_id, text="Ожидание телефона…")
            self.c.itemconfigure(self.dot_id, fill=GREY)
        self.root.after(400, self._tick)

    # ---------------------------------------------------------------- tray
    def _start_tray(self):
        try:
            import pystray
            from PIL import Image
        except Exception as exc:
            log.warning("tray unavailable: %s", exc)
            return
        path = resource("icon.png")
        image = Image.open(path) if os.path.exists(path) else Image.new("RGBA", (64, 64), ACCENT)
        R = self.request
        menu = pystray.Menu(
            pystray.MenuItem("Открыть", lambda: R("show"), default=True),
            pystray.MenuItem(lambda item: f"PIN: {self.cfg.pin}", lambda: R("show"), enabled=False),
            pystray.Menu.SEPARATOR,
            pystray.MenuItem("Запускать при входе в систему", lambda: R("autostart"),
                             checked=lambda item: autostart.is_enabled(),
                             visible=autostart.supported()),
            pystray.MenuItem("Новый PIN", lambda: R("pin")),
            pystray.MenuItem("Забыть все телефоны", lambda: R("forget")),
            pystray.MenuItem("Открыть журнал", lambda: R("log")),
            pystray.Menu.SEPARATOR,
            pystray.MenuItem("Выход", lambda: R("quit")),
        )
        self.tray = pystray.Icon("astra-remote", image, APP_NAME, menu)
        try:
            self.tray.run_detached()
        except Exception as exc:  # e.g. macOS requires main thread
            log.warning("tray failed: %s", exc)
            self.tray = None

    def run(self):
        self.root.mainloop()
