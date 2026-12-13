"""Gamepad screen -> keyboard and mouse, for games without controller support."""
from __future__ import annotations

# Button bit -> key held while the button is held (Minecraft-friendly defaults).
KEYS = {0: "space", 1: "shift", 2: "e", 3: "f", 6: "tab", 7: "esc", 8: "ctrl", 9: "q",
        10: "up", 11: "down", 12: "left", 13: "right"}
WHEEL = {4: 120, 5: -120}  # LB / RB: previous / next item
DEAD = 0.35                # left stick travel before W, A, S, D press
SPEED = 1400.0             # mouse pixels per second at full right stick


class KeyMapper:
    def __init__(self, backend):
        self.b = backend
        self._keys: set[str] = set()
        self._mouse: set[str] = set()
        self._mask = 0
        self._vx = self._vy = self._x = self._y = 0.0

    @property
    def moving(self) -> bool:
        return bool(self._vx or self._vy)

    def update(self, lx: int, ly: int, rx: int, ry: int, lt: int, rt: int, mask: int) -> None:
        x, y = lx / 32767, ly / 32767
        keys = {key for key, on in (("w", y > DEAD), ("s", y < -DEAD),
                                    ("d", x > DEAD), ("a", x < -DEAD)) if on}
        keys |= {key for bit, key in KEYS.items() if mask >> bit & 1}
        self._hold(keys, {btn for btn, value in (("l", rt), ("r", lt)) if value > 100})
        for bit, step in WHEEL.items():
            if mask >> bit & 1 and not self._mask >> bit & 1:
                self.b.scroll(step, 0)
        self._mask = mask
        # Squared response: small tilts aim precisely. Screen y grows downwards.
        self._vx = rx / 32767 * abs(rx / 32767)
        self._vy = -ry / 32767 * abs(ry / 32767)

    def tick(self, dt: float) -> None:
        self._x += self._vx * SPEED * dt
        self._y += self._vy * SPEED * dt
        dx, dy = int(self._x), int(self._y)
        self._x -= dx
        self._y -= dy
        if dx or dy:
            self.b.move(dx, dy)

    def release(self) -> None:
        self._hold(set(), set())
        self._mask = 0
        self._vx = self._vy = self._x = self._y = 0.0

    def _hold(self, keys: set[str], mouse: set[str]) -> None:
        for key in self._keys - keys:
            self.b.key(key, False)
        for key in keys - self._keys:
            self.b.key(key, True)
        for btn in self._mouse - mouse:
            self.b.button(btn, False)
        for btn in mouse - self._mouse:
            self.b.button(btn, True)
        self._keys, self._mouse = keys, mouse
