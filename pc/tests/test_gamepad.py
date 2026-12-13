import os
import sys
import tempfile
import time
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from astra.config import Config  # noqa: E402
from astra.game_monitor import is_game  # noqa: E402
from astra.input_generic import NullBackend  # noqa: E402
from astra.server import Server  # noqa: E402


class FakePad:
    def __init__(self):
        self.log = []

    def update(self, *values):
        self.log.append(values)

    def reset(self):
        self.log.append("reset")


class DetectTest(unittest.TestCase):
    def test_folders_and_lists(self):
        steam = r"D:\SteamLibrary\steamapps\common\Hades\Hades.exe"
        self.assertTrue(is_game(steam, set(), set()))
        self.assertFalse(is_game(steam, set(), {"hades.exe"}))
        self.assertTrue(is_game(r"C:\My\Game.exe", {"game.exe"}, set()))
        self.assertFalse(is_game(r"C:\Program Files\Epic Games\Launcher\x\EpicGamesLauncher.exe", set(), set()))
        self.assertFalse(is_game(r"C:\Windows\explorer.exe", set(), set()))
        self.assertFalse(is_game("", set(), set()))

    def test_fullscreen(self):
        self.assertTrue(is_game(r"E:\Any\thing.exe", set(), set(), True))
        self.assertFalse(is_game(r"C:\x\chrome.exe", set(), set(), True))
        self.assertFalse(is_game(r"E:\Any\thing.exe", set(), {"thing.exe"}, True))


class PadTest(unittest.TestCase):
    def setUp(self):
        cfg = Config(os.path.join(tempfile.mkdtemp(), "c.json"))
        self.srv = Server(cfg, NullBackend())
        self.pad = FakePad()
        self.srv.pad_factory = lambda: self.pad

    def test_state_and_watchdog(self):
        self.srv.dispatch("gp", "1 -2 3 -4 5 255 16", None)
        self.assertEqual(self.pad.log, [(1, -2, 3, -4, 5, 255, 16)])
        self.srv._pad_at = time.monotonic() - 1
        self.srv.tick()
        self.assertEqual(self.pad.log[-1], "reset")

    def test_leaving_game_releases(self):
        self.srv.game_mode = True
        self.srv.tick()
        self.srv.game_mode = False
        self.srv.tick()
        self.assertEqual(self.pad.log, ["reset"])

    def test_missing_driver_does_not_crash(self):
        def broken():
            raise RuntimeError("no driver")
        self.srv.pad_factory = broken
        self.srv.dispatch("gp", "0 0 0 0 0 0 1", None)

    def test_keyboard_mode(self):
        calls = self.srv.backend.calls
        self.srv.dispatch("gp", "0 32767 32767 0 0 255 1 1", None)
        for call in (("key", "w", True), ("key", "space", True), ("button", "l", True)):
            self.assertIn(call, calls)
        self.srv.keys.tick(0.05)
        self.assertIn(("move", 70, 0), calls)
        self.srv._pad_at = time.monotonic() - 1
        self.srv.tick()
        for call in (("key", "w", False), ("key", "space", False), ("button", "l", False)):
            self.assertIn(call, calls)
        self.assertEqual(self.pad.log, [])


if __name__ == "__main__":
    unittest.main()
