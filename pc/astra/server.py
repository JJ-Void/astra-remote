"""UDP protocol server.

Wire format (UTF-8 text, one command per datagram):

  Discovery (port DISCOVERY_PORT, broadcast):
      phone  -> "ASTRA?"
      server -> "ASTRA!|<pc name>|<control port>|<version>"

  Pairing / auth (port CONTROL_PORT):
      "H|<pin>|<device name>"   -> "OK|<token>|<pc name>" | "ERR|pin" | "ERR|blocked"
      "A|<token>"               -> "OK|<token>|<pc name>" | "ERR|auth"

  Commands:
      "<token> <seq> <cmd> [args]"
      seq == 0  -> fire-and-forget (pointer moves, scroll)
      seq  > 0  -> server answers "ack <seq>" and ignores duplicates (resends)

      m dx dy          relative pointer move (float px)
      s v h            scroll in wheel units (120 = one notch), floats
      c l|r|m          click
      d l|r|m / u ...  button down / up
      k ctrl+shift+esc key combo
      t <text>         type unicode text (rest of datagram)
      v up|down|mute|get|set N   -> "vol <0..100|-1> <0|1>"
      media play|next|prev|stop
      p lock|sleep|shutdown|restart|cancel
      g b <mods|-> <l|r|m>   begin a held drag chord (e.g. "g b shift m" = Shift+middle drag,
                             used for 3D orbit/pan); cursor position is remembered
      g e              end the chord: release button + modifiers, put the cursor back
                       (auto-released if the phone goes silent for CHORD_TIMEOUT s)
      ping <x>         -> "pong <x>"
      gp lx ly rx ry lt rt buttons [keys]
                       gamepad screen state, resent while held; keys=1 -> keyboard and mouse
      bye

  After each "pong" the server also sends "mode gamepad [nopad]" or "mode remote".
"""
from __future__ import annotations

import collections
import logging
import socket
import threading
import time

from .config import VERSION, Config
from .gamepad import VirtualGamepad
from .keymap import KeyMapper

CONTROL_PORT = 39500
DISCOVERY_PORT = 39501
CHORD_TIMEOUT = 2.5

log = logging.getLogger("astra.server")


def pc_name() -> str:
    name = socket.gethostname() or "PC"
    return name.replace("|", " ")[:40]


class Session:
    __slots__ = ("token", "device", "addr", "last_seen", "seen", "seen_order")

    def __init__(self, token: str, device: str):
        self.token = token
        self.device = device
        self.addr = None
        self.last_seen = 0.0
        self.seen: set[int] = set()
        self.seen_order: collections.deque[int] = collections.deque()

    def is_duplicate(self, seq: int) -> bool:
        if seq in self.seen:
            return True
        self.seen.add(seq)
        self.seen_order.append(seq)
        if len(self.seen_order) > 512:
            self.seen.discard(self.seen_order.popleft())
        return False


class Server:
    def __init__(self, config: Config, backend, on_show=None,
                 control_port: int = CONTROL_PORT, discovery_port: int = DISCOVERY_PORT):
        self.cfg = config
        self.backend = backend
        self.on_show = on_show
        self.control_port = control_port
        self.discovery_port = discovery_port
        self.name = pc_name()
        self.sessions: dict[str, Session] = {}
        self._fails: dict[str, list[float]] = {}
        self._mx = 0.0
        self._my = 0.0
        self._sv = 0.0
        self._sh = 0.0
        # active 3D chord: (token, mods, button, saved cursor pos)
        self._chord: tuple | None = None
        self._token = ""
        self.game_mode: bool | None = None  # set by GameModeMonitor; None = no monitor
        self._game_seen = False
        self._pad = None
        self._pad_dirty = False
        self._pad_retry = 0.0
        self._pad_at = 0.0  # last non-neutral state, 0 = neutral
        self.pad_factory = VirtualGamepad
        self.keys = KeyMapper(backend)
        self._tick_at = time.monotonic()
        self._stop = threading.Event()
        self.sock: socket.socket | None = None
        self.dsock: socket.socket | None = None

    # ------------------------------------------------------------ lifecycle
    def bind(self) -> None:
        """Bind sockets. Raises OSError if another instance already runs."""
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        if hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
            s.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        s.bind(("0.0.0.0", self.control_port))
        s.settimeout(0.5)
        self.sock = s
        d = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            d.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        except OSError:
            pass
        d.bind(("", self.discovery_port))
        d.settimeout(0.5)
        self.dsock = d

    def start(self) -> None:
        if self.sock is None:
            self.bind()
        threading.Thread(target=self._control_loop, name="astra-control", daemon=True).start()
        threading.Thread(target=self._discovery_loop, name="astra-discovery", daemon=True).start()

    def stop(self) -> None:
        self._stop.set()

    def connected_devices(self, within: float = 6.0) -> list[str]:
        now = time.monotonic()
        return sorted({s.device for s in self.sessions.values() if now - s.last_seen < within})

    # ---------------------------------------------------------------- loops
    def _discovery_loop(self) -> None:
        assert self.dsock is not None
        while not self._stop.is_set():
            try:
                data, addr = self.dsock.recvfrom(256)
            except socket.timeout:
                continue
            except OSError:
                continue
            if data.strip() == b"ASTRA?":
                reply = f"ASTRA!|{self.name}|{self.control_port}|{VERSION}".encode()
                try:
                    self.dsock.sendto(reply, addr)
                except OSError:
                    pass

    def _control_loop(self) -> None:
        assert self.sock is not None
        self.backend.thread_init()
        while not self._stop.is_set():
            try:
                self.tick()
            except Exception:
                log.exception("gamepad update failed")
            try:
                data, addr = self.sock.recvfrom(4096)
            except socket.timeout:
                self._chord_watchdog()
                continue
            except OSError:
                # Windows raises WSAECONNRESET on UDP when a peer went away
                continue
            try:
                self.handle(data, addr)
            except Exception:  # never let a bad packet kill the server
                log.exception("failed to handle packet %r", data[:80])

    # -------------------------------------------------------------- protocol
    def _send(self, text: str, addr) -> None:
        if self.sock is not None and addr is not None:
            try:
                self.sock.sendto(text.encode("utf-8"), addr)
            except OSError:
                pass

    def _blocked(self, ip: str) -> bool:
        now = time.monotonic()
        fails = [t for t in self._fails.get(ip, []) if now - t < 60]
        self._fails[ip] = fails
        return len(fails) >= 5

    def handle(self, data: bytes, addr) -> None:
        text = data.decode("utf-8", "replace")
        if not text:
            return
        if text.startswith("H|"):
            _, pin, *rest = text.split("|", 2)
            device = rest[0].strip() if rest else "Телефон"
            ip = addr[0]
            if self._blocked(ip):
                self._send("ERR|blocked", addr)
                return
            if pin.strip() == self.cfg.pin:
                token = self.cfg.pair(device)
                self._session(token).addr = addr
                self._send(f"OK|{token}|{self.name}", addr)
                log.info("paired %s (%s)", device, ip)
            else:
                self._fails.setdefault(ip, []).append(time.monotonic())
                self._send("ERR|pin", addr)
            return
        if text.startswith("A|"):
            token = text[2:].strip()
            if self.cfg.is_valid(token):
                sess = self._session(token)
                sess.addr = addr
                sess.last_seen = time.monotonic()
                self._send(f"OK|{token}|{self.name}", addr)
            else:
                self._send("ERR|auth", addr)
            return
        if text == "SHOW":
            if addr[0] == "127.0.0.1" and self.on_show:
                self.on_show()
            return

        parts = text.split(" ", 3)
        if len(parts) < 3:
            return
        token, seq_s, cmd = parts[0], parts[1], parts[2]
        arg = parts[3] if len(parts) > 3 else ""
        if not self.cfg.is_valid(token):
            self._send("ERR|auth", addr)
            return
        sess = self._session(token)
        sess.addr = addr
        sess.last_seen = time.monotonic()
        self._token = token
        try:
            seq = int(seq_s)
        except ValueError:
            return
        if seq > 0:
            self._send(f"ack {seq}", addr)
            if sess.is_duplicate(seq):
                return
        self.dispatch(cmd, arg, addr)
        self._chord_watchdog()

    def _session(self, token: str) -> Session:
        sess = self.sessions.get(token)
        if sess is None:
            sess = Session(token, self.cfg.device_name(token))
            self.sessions[token] = sess
        return sess

    # -------------------------------------------------------------- gamepad
    def _gamepad(self):
        """The virtual controller, or None while the driver is unavailable."""
        if self._pad is None and time.monotonic() >= self._pad_retry:
            try:
                self._pad = self.pad_factory()
            except Exception as exc:
                self._pad_retry = time.monotonic() + 5.0
                log.warning("virtual gamepad unavailable: %s", exc)
        return self._pad

    def _release_pad(self) -> None:
        self._pad_at = 0.0
        self.keys.release()
        if self._pad is not None:
            self._pad.reset()

    def tick(self) -> None:
        """Runs on the control thread: twice a second, much faster while the mouse moves."""
        now = time.monotonic()
        self.keys.tick(min(now - self._tick_at, 0.05))
        self._tick_at = now
        if self.sock is not None:
            self.sock.settimeout(0.01 if self.keys.moving else 0.5)
        active = bool(self.game_mode)
        if active != self._game_seen:
            self._game_seen = active
            if active:
                self._gamepad()  # plug it in before the player touches anything
            else:
                self._release_pad()
        # The phone resends held input; silence means it is gone, so nothing stays stuck.
        if self._pad_at and time.monotonic() - self._pad_at > 0.7:
            self._release_pad()

    # -------------------------------------------------------------- commands
    def dispatch(self, cmd: str, arg: str, addr) -> None:
        b = self.backend
        if cmd == "m":
            dx, dy = _floats(arg, 2)
            self._mx += dx
            self._my += dy
            ix, iy = int(self._mx), int(self._my)
            self._mx -= ix
            self._my -= iy
            if ix or iy:
                b.move(ix, iy)
        elif cmd == "s":
            v, h = _floats(arg, 2)
            self._sv += v
            self._sh += h
            iv, ih = int(self._sv), int(self._sh)
            self._sv -= iv
            self._sh -= ih
            if iv or ih:
                b.scroll(iv, ih)
        elif cmd == "c":
            b.click(_button(arg))
        elif cmd == "d":
            b.button(_button(arg), True)
        elif cmd == "u":
            b.button(_button(arg), False)
        elif cmd == "k":
            keys = [k for k in arg.strip().lower().split("+") if k]
            if keys:
                b.combo(keys)
        elif cmd == "t":
            if arg:
                b.type_text(arg)
        elif cmd == "v":
            action, _, value = arg.strip().partition(" ")
            level, muted = b.volume(action, value)
            self._send(f"vol {level} {1 if muted else 0}", addr)
        elif cmd == "media":
            b.media(arg.strip())
        elif cmd == "p":
            b.power(arg.strip())
        elif cmd == "g":
            parts = arg.split()
            if parts and parts[0] == "b":
                mods = [] if len(parts) < 2 or parts[1] == "-" else [k for k in parts[1].lower().split("+") if k]
                self.chord_begin(mods, _button(parts[2] if len(parts) > 2 else "m"))
            elif parts and parts[0] == "e":
                self.chord_end()
        elif cmd == "ping":
            self._send(f"pong {arg}", addr)
            if self.game_mode is not None:
                mode = "remote"
                if self.game_mode:
                    mode = "gamepad" if self._pad is not None else "gamepad nopad"
                self._send(f"mode {mode}", addr)
        elif cmd == "gp":
            values = [int(v) for v in _floats(arg, 8)]
            state, use_keys = values[:7], values[7]
            if use_keys:
                if self._pad_dirty:
                    self._pad.reset()
                    self._pad_dirty = False
                self.keys.update(*state)
            else:
                self.keys.release()
                pad = self._gamepad()
                if pad is None:
                    return
                pad.update(*state)
                self._pad_dirty = any(state)
            self._pad_at = time.monotonic() if any(state) else 0.0
        elif cmd == "bye":
            self._release_pad()
            self.chord_end()
            for s in self.sessions.values():
                if s.addr == addr:
                    s.last_seen = 0.0

    # ------------------------------------------------------------ 3D chords
    def chord_begin(self, mods: list[str], btn: str) -> None:
        if self._chord is not None:
            self.chord_end()
        b = self.backend
        try:
            pos = b.cursor_pos()
        except Exception:
            pos = None
        pressed = []
        for m in mods:
            try:
                b.key(m, True)
                pressed.append(m)
            except Exception:
                log.warning("unknown modifier %s", m)
        b.button(btn, True)
        self._chord = (self._token, pressed, btn, pos)

    def chord_end(self) -> None:
        chord, self._chord = self._chord, None
        if chord is None:
            return
        _token, mods, btn, pos = chord
        b = self.backend
        b.button(btn, False)
        for m in reversed(mods):
            try:
                b.key(m, False)
            except Exception:
                pass
        if pos is not None:
            try:
                b.set_cursor(pos)
            except Exception:
                pass

    def _chord_watchdog(self) -> None:
        """Never leave Shift/middle-button stuck if the phone dropped off mid-gesture."""
        if self._chord is None:
            return
        sess = self.sessions.get(self._chord[0])
        if sess is None or time.monotonic() - sess.last_seen > CHORD_TIMEOUT:
            log.info("releasing stale 3D chord")
            self.chord_end()


def _floats(arg: str, n: int) -> list[float]:
    out = []
    for piece in arg.split()[:n]:
        try:
            val = float(piece)
        except ValueError:
            val = 0.0
        if val != val or abs(val) > 1e5:  # NaN / garbage guard
            val = 0.0
        out.append(val)
    while len(out) < n:
        out.append(0.0)
    return out


def _button(arg: str) -> str:
    arg = arg.strip()[:1]
    return arg if arg in ("l", "r", "m") else "l"
