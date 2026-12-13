import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from astra.config import Config  # noqa: E402
from astra.game_monitor import is_game  # noqa: E402
from astra.input_generic import NullBackend  # noqa: E402
from astra.server import Server  # noqa: E402


class GameTest(unittest.TestCase):
    def test_detection(self):
        self.assertTrue(is_game(r"E:\\Any\\thing.exe", set(), set(), True))
        self.assertFalse(is_game(r"C:\\x\\chrome.exe", set(), set(), True))
        self.assertFalse(is_game(r"C:\\Windows\\notepad.exe", set(), set()))

    def test_held_keys_are_released(self):
        srv = Server(Config(os.path.join(tempfile.mkdtemp(), "c.json")), NullBackend())
        srv.dispatch("kd", "w", None)
        srv.dispatch("d", "l", None)
        srv.release_held()
        self.assertIn(("key", "w", False), srv.backend.calls)
        self.assertIn(("button", "l", False), srv.backend.calls)


if __name__ == "__main__":
    unittest.main()
