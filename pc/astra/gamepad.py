"""Virtual Xbox 360 controller (vgamepad + the ViGEmBus driver, Windows)."""
from __future__ import annotations

# Bit number in the phone's button mask -> XUSB_BUTTON name.
BUTTONS = (
    "A", "B", "X", "Y", "LEFT_SHOULDER", "RIGHT_SHOULDER", "BACK", "START",
    "LEFT_THUMB", "RIGHT_THUMB", "DPAD_UP", "DPAD_DOWN", "DPAD_LEFT", "DPAD_RIGHT",
)


class VirtualGamepad:
    def __init__(self):
        # Importing vgamepad already connects to the driver, so this raises if it is missing.
        import vgamepad as vg

        self._codes = [getattr(vg.XUSB_BUTTON, "XUSB_GAMEPAD_" + n) for n in BUTTONS]
        self._pad = vg.VX360Gamepad()
        self._mask = 0

    def update(self, lx: int, ly: int, rx: int, ry: int, lt: int, rt: int, mask: int) -> None:
        p = self._pad
        p.left_joystick(x_value=_clamp(lx, -32768, 32767), y_value=_clamp(ly, -32768, 32767))
        p.right_joystick(x_value=_clamp(rx, -32768, 32767), y_value=_clamp(ry, -32768, 32767))
        p.left_trigger(value=_clamp(lt, 0, 255))
        p.right_trigger(value=_clamp(rt, 0, 255))
        for bit, code in enumerate(self._codes):
            now, before = mask >> bit & 1, self._mask >> bit & 1
            if now and not before:
                p.press_button(button=code)
            elif before and not now:
                p.release_button(button=code)
        self._mask = mask
        p.update()

    def reset(self) -> None:
        self._pad.reset()
        self._pad.update()
        self._mask = 0


def _clamp(value: int, low: int, high: int) -> int:
    return max(low, min(high, int(value)))
