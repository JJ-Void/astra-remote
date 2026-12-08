import os
import socket
import sys
import tempfile
import time
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from astra.config import Config  # noqa: E402
from astra.input_generic import NullBackend  # noqa: E402
from astra.server import Server  # noqa: E402


def free_port():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.bind(("127.0.0.1", 0))
    p = s.getsockname()[1]
    s.close()
    return p


class ServerTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.cfg = Config(os.path.join(self.tmp, "c.json"))
        self.backend = NullBackend()
        self.port, self.dport = free_port(), free_port()
        self.srv = Server(self.cfg, self.backend, control_port=self.port, discovery_port=self.dport)
        self.srv.start()
        self.c = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self.c.settimeout(2)

    def tearDown(self):
        self.srv.stop()
        self.c.close()

    def ask(self, text, port=None):
        self.c.sendto(text.encode(), ("127.0.0.1", port or self.port))
        return self.c.recvfrom(1024)[0].decode()

    def pair(self):
        r = self.ask(f"H|{self.cfg.pin}|Pixel")
        self.assertTrue(r.startswith("OK|"), r)
        return r.split("|")[1]

    def test_discovery(self):
        r = self.ask("ASTRA?", self.dport)
        self.assertTrue(r.startswith("ASTRA!|"))
        self.assertEqual(r.split("|")[2], str(self.port))

    def test_wrong_pin_and_block(self):
        bad = "0000" if self.cfg.pin != "0000" else "1111"
        for _ in range(5):
            self.assertEqual(self.ask(f"H|{bad}|X"), "ERR|pin")
        self.assertEqual(self.ask(f"H|{self.cfg.pin}|X"), "ERR|blocked")

    def test_auth_and_commands(self):
        tok = self.pair()
        self.assertTrue(self.ask(f"A|{tok}").startswith("OK|"))
        self.assertEqual(self.ask("A|nope"), "ERR|auth")
        # persisted
        self.assertTrue(Config(self.cfg.path).is_valid(tok))
        # unreliable move with fractional accumulation
        for _ in range(4):
            self.c.sendto(f"{tok} 0 m 0.5 -0.25".encode(), ("127.0.0.1", self.port))
        # reliable click + duplicate
        self.assertEqual(self.ask(f"{tok} 7 c r"), "ack 7")
        self.assertEqual(self.ask(f"{tok} 7 c r"), "ack 7")
        self.assertEqual(self.ask(f"{tok} 8 k ctrl+c"), "ack 8")
        self.assertEqual(self.ask(f"{tok} 9 t Привет мир"), "ack 9")
        self.assertEqual(self.ask(f"{tok} 0 ping 123"), "pong 123")
        self.c.sendto(f"{tok} 10 v get".encode(), ("127.0.0.1", self.port))
        replies = {self.c.recvfrom(1024)[0].decode() for _ in range(2)}
        self.assertEqual(replies, {"ack 10", "vol 50 0"})
        time.sleep(0.1)
        calls = self.backend.calls
        self.assertEqual(calls.count(("click", "r")), 1)
        self.assertIn(("combo", ["ctrl", "c"]), calls)
        self.assertIn(("type_text", "Привет мир"), calls)
        moves = [c for c in calls if c[0] == "move"]
        self.assertEqual(sum(m[1] for m in moves), 2)
        self.assertEqual(sum(m[2] for m in moves), -1)
        self.assertEqual(self.srv.connected_devices(), ["Pixel"])

    def test_3d_chord(self):
        tok = self.pair()
        self.assertEqual(self.ask(f"{tok} 1 g b shift m"), "ack 1")
        self.c.sendto(f"{tok} 0 m 5 0".encode(), ("127.0.0.1", self.port))
        self.assertEqual(self.ask(f"{tok} 2 g e"), "ack 2")
        time.sleep(0.05)
        calls = [c for c in self.backend.calls if c[0] in ("cursor_pos", "key", "button", "move", "set_cursor")]
        self.assertEqual(calls, [
            ("cursor_pos",), ("key", "shift", True), ("button", "m", True),
            ("move", 5, 0),
            ("button", "m", False), ("key", "shift", False), ("set_cursor", (100, 200)),
        ])

    def test_chord_watchdog_releases(self):
        import astra.server as srv
        srv.CHORD_TIMEOUT = 0.3
        tok = self.pair()
        self.assertEqual(self.ask(f"{tok} 1 g b - m"), "ack 1")
        time.sleep(1.2)  # phone went silent
        self.assertIn(("button", "m", False), self.backend.calls)
        self.assertIsNone(self.srv._chord)
        srv.CHORD_TIMEOUT = 2.5

    def test_unauthorized_command(self):
        self.assertEqual(self.ask("deadbeef 1 c l"), "ERR|auth")
        self.assertEqual(self.backend.calls, [])


if __name__ == "__main__":
    unittest.main()
