"""Linux / macOS backend (best effort) based on pynput + system tools."""
from __future__ import annotations

import logging
import re
import shutil
import subprocess
import sys

log = logging.getLogger("astra.generic")


class NullBackend:
    """Used in tests and when no input library is available."""

    def __init__(self):
        self.calls: list[tuple] = []

    def thread_init(self):
        pass

    def __getattr__(self, name):
        def record(*args):
            self.calls.append((name, *args))
            if name == "volume":
                return 50, False
            if name == "cursor_pos":
                return (100, 200)
        return record


class GenericBackend:
    def __init__(self):
        from pynput.keyboard import Controller as KController, Key
        from pynput.mouse import Button, Controller as MController
        self.mouse = MController()
        self.kb = KController()
        self.Key = Key
        self.Button = Button
        self._buttons = {"l": Button.left, "r": Button.right, "m": Button.middle}
        self._keys = {
            "ctrl": Key.ctrl, "control": Key.ctrl, "shift": Key.shift, "alt": Key.alt,
            "win": Key.cmd, "cmd": Key.cmd, "super": Key.cmd, "esc": Key.esc, "tab": Key.tab,
            "enter": Key.enter, "backspace": Key.backspace, "delete": Key.delete,
            "space": Key.space, "up": Key.up, "down": Key.down, "left": Key.left,
            "right": Key.right, "home": Key.home, "end": Key.end, "pageup": Key.page_up,
            "pagedown": Key.page_down, "insert": getattr(Key, "insert", Key.home),
            "capslock": Key.caps_lock, "menu": getattr(Key, "menu", Key.cmd),
            "printscreen": getattr(Key, "print_screen", Key.home),
            "volumeup": Key.media_volume_up, "volumedown": Key.media_volume_down,
            "volumemute": Key.media_volume_mute, "play": Key.media_play_pause,
            "next": Key.media_next, "prev": Key.media_previous,
        }
        for i in range(1, 21):
            k = getattr(Key, f"f{i}", None)
            if k is not None:
                self._keys[f"f{i}"] = k
        self._sv = 0
        self._sh = 0

    def thread_init(self):
        pass

    def move(self, dx, dy):
        self.mouse.move(dx, dy)

    def scroll(self, v, h):
        self._sv += v
        self._sh += h
        sv = int(self._sv / 120)
        sh = int(self._sh / 120)
        self._sv -= sv * 120
        self._sh -= sh * 120
        if sv or sh:
            self.mouse.scroll(sh, sv)

    def button(self, btn, down):
        b = self._buttons[btn]
        (self.mouse.press if down else self.mouse.release)(b)

    def click(self, btn):
        self.mouse.click(self._buttons[btn])

    def cursor_pos(self):
        return self.mouse.position

    def set_cursor(self, pos):
        self.mouse.position = (int(pos[0]), int(pos[1]))

    def key(self, name, down):
        k = self._keys.get(name) or (name if len(name) == 1 else None)
        if k is None:
            raise KeyError(name)
        (self.kb.press if down else self.kb.release)(k)

    def combo(self, keys):
        resolved = []
        for k in keys:
            if k in self._keys:
                resolved.append(self._keys[k])
            elif len(k) == 1:
                resolved.append(k)
            else:
                return
        for k in resolved:
            self.kb.press(k)
        for k in reversed(resolved):
            self.kb.release(k)

    def type_text(self, text):
        self.kb.type(text)

    def volume(self, action, value=""):
        try:
            if sys.platform == "darwin":
                return self._volume_mac(action, value)
            if shutil.which("pactl"):
                return self._volume_pactl(action, value)
        except Exception as exc:
            log.warning("volume failed: %s", exc)
        key = {"up": "volumeup", "down": "volumedown", "mute": "volumemute"}.get(action)
        if key:
            self.combo([key])
        return -1, False

    def _volume_pactl(self, action, value):
        sink = "@DEFAULT_SINK@"
        if action == "up":
            subprocess.run(["pactl", "set-sink-volume", sink, "+2%"], check=False)
        elif action == "down":
            subprocess.run(["pactl", "set-sink-volume", sink, "-2%"], check=False)
        elif action == "mute":
            subprocess.run(["pactl", "set-sink-mute", sink, "toggle"], check=False)
        elif action == "set":
            subprocess.run(["pactl", "set-sink-volume", sink, f"{int(float(value))}%"], check=False)
        out = subprocess.run(["pactl", "get-sink-volume", sink], capture_output=True, text=True).stdout
        m = re.search(r"(\d+)%", out)
        mute = subprocess.run(["pactl", "get-sink-mute", sink], capture_output=True, text=True).stdout
        return (int(m.group(1)) if m else -1), ("yes" in mute)

    def _volume_mac(self, action, value):
        def osa(script):
            return subprocess.run(["osascript", "-e", script], capture_output=True, text=True).stdout.strip()
        if action == "up":
            osa("set volume output volume ((output volume of (get volume settings)) + 2)")
        elif action == "down":
            osa("set volume output volume ((output volume of (get volume settings)) - 2)")
        elif action == "mute":
            osa("set volume output muted (not (output muted of (get volume settings)))")
        elif action == "set":
            osa(f"set volume output volume {int(float(value))}")
        level = osa("output volume of (get volume settings)")
        muted = osa("output muted of (get volume settings)")
        return (int(level) if level.isdigit() else -1), muted == "true"

    def media(self, action):
        key = {"play": "play", "next": "next", "prev": "prev"}.get(action)
        if key:
            self.combo([key])

    def power(self, action):
        if sys.platform == "darwin":
            cmds = {"lock": ["pmset", "displaysleepnow"], "sleep": ["pmset", "sleepnow"],
                    "shutdown": ["osascript", "-e", 'tell app "System Events" to shut down'],
                    "restart": ["osascript", "-e", 'tell app "System Events" to restart']}
        else:
            cmds = {"lock": ["loginctl", "lock-session"], "sleep": ["systemctl", "suspend"],
                    "shutdown": ["shutdown", "-h", "+1"], "restart": ["shutdown", "-r", "+1"],
                    "cancel": ["shutdown", "-c"]}
        cmd = cmds.get(action)
        if cmd:
            subprocess.Popen(cmd)


def create_backend():
    if sys.platform == "win32":
        from .input_win import WindowsBackend
        return WindowsBackend()
    try:
        return GenericBackend()
    except Exception as exc:
        log.error("pynput unavailable (%s); input disabled", exc)
        return NullBackend()
