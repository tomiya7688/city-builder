# X の XTest で、マウスのドラッグとキー入力を送る（実機の操作の代わり）
import sys, time
from Xlib import display, X, XK
from Xlib.ext import xtest

d = display.Display(":99")

def move(x, y):
    xtest.fake_input(d, X.MotionNotify, x=x, y=y)
    d.sync()

def drag(x1, y1, x2, y2, steps=8):
    move(x1, y1)
    xtest.fake_input(d, X.ButtonPress, 1)
    d.sync()
    for i in range(1, steps + 1):
        move(x1 + (x2 - x1) * i // steps, y1 + (y2 - y1) * i // steps)
        time.sleep(0.02)
    xtest.fake_input(d, X.ButtonRelease, 1)
    d.sync()
    time.sleep(0.4)

def key(name):
    code = d.keysym_to_keycode(XK.string_to_keysym(name))
    xtest.fake_input(d, X.KeyPress, code)
    xtest.fake_input(d, X.KeyRelease, code)
    d.sync()
    time.sleep(0.3)

def type_text(text):
    for ch in text:
        ks = XK.string_to_keysym(ch) or XK.string_to_keysym("U%04X" % ord(ch))
        if ch == " ":
            ks = XK.string_to_keysym("space")
        code = d.keysym_to_keycode(ks)
        if code == 0:
            continue
        xtest.fake_input(d, X.KeyPress, code)
        xtest.fake_input(d, X.KeyRelease, code)
        d.sync()
        time.sleep(0.05)

if __name__ == "__main__":
    cmd = sys.argv[1]
    args = [int(a) for a in sys.argv[2:]]
    if cmd == "drag":
        drag(*args)
    elif cmd == "tab":
        key("Tab")
    elif cmd == "enter":
        key("Return")
