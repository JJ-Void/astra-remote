"""Virtual Xbox 360 controller backend (requires ViGEmBus + vgamepad)."""
from __future__ import annotations

import logging

log = logging.getLogger("astra.gamepad")

BUTTONS = {
    0: "XUSB_GAMEPAD_A", 1: "XUSB_GAMEPAD_B",
    2: "XUSB_GAMEPAD_X", 3: "XUSB_GAMEPAD_Y",
    4: "XUSB_GAMEPAD_LEFT_SHOULDER", 5: "XUSB_GAMEPAD_RIGHT_SHOULDER",
    6: "XUSB_GAMEPAD_BACK", 7: "XUSB_GAMEPAD_START",
    8: "XUSB_GAMEPAD_LEFT_THUMB", 9: "XUSB_GAMEPAD_RIGHT_THUMB",
    10: "XUSB_GAMEPAD_DPAD_UP", 11: "XUSB_GAMEPAD_DPAD_DOWN",
    12: "XUSB_GAMEPAD_DPAD_LEFT", 13: "XUSB_GAMEPAD_DPAD_RIGHT",
}


class VirtualGamepad:
    """Owns one virtual Xbox 360 controller and applies complete controller state."""

    def __init__(self):
        try:
            import vgamepad as vg
        except ImportError as exc:
            raise RuntimeError("Не установлен пакет vgamepad. Переустановите Astra Remote.") from exc
        try:
            self._vg = vg
            self._pad = vg.VX360Gamepad()
        except Exception as exc:
            raise RuntimeError(
                "Не найден драйвер ViGEmBus. Установите драйвер виртуального Xbox-контроллера "
                "и перезапустите Astra Remote."
            ) from exc
        self._buttons = vg.XUSB_BUTTON
        self._pressed: set[int] = set()

    def update(self, lx: int, ly: int, rx: int, ry: int,
               lt: int, rt: int, mask: int) -> None:
        p = self._pad
        p.left_joystick(x_value=_axis(lx), y_value=_axis(ly))
        p.right_joystick(x_value=_axis(rx), y_value=_axis(ry))
        p.left_trigger(value=max(0, min(255, lt)))
        p.right_trigger(value=max(0, min(255, rt)))
        wanted = {bit for bit in BUTTONS if mask & (1 << bit)}
        for bit in self._pressed - wanted:
            p.release_button(button=getattr(self._buttons, BUTTONS[bit]))
        for bit in wanted - self._pressed:
            p.press_button(button=getattr(self._buttons, BUTTONS[bit]))
        self._pressed = wanted
        p.update()

    def reset(self) -> None:
        self._pad.reset()
        self._pressed.clear()
        self._pad.update()


def _axis(value: int) -> int:
    return max(-32768, min(32767, int(value)))
