#!/usr/bin/env python3
"""Makes data/alarm.wav: two short pips every second, like a wristwatch, a little louder each time.
One single tone – never bells, chimes or a melody. 48 kHz.   python3 tools/make_alarm.py data/alarm.wav"""
import sys, wave
import numpy as np
R, TONE, SECONDS = 48000, 2048, 5

t = np.arange(int(.07 * R)) / R
pip = np.sin(2 * np.pi * TONE * t) + .25 * np.sin(2 * np.pi * 3 * TONE * t) + .1 * np.sin(2 * np.pi * 5 * TONE * t)
a, b = int(.003 * R), int(.005 * R)                           # soft edges, so it never clicks
pip[:a] *= np.sin(np.linspace(0, np.pi / 2, a)) ** 2
pip[-b:] *= np.cos(np.linspace(0, np.pi / 2, b)) ** 2
x = np.zeros(int((SECONDS - .7) * R))
for s in range(SECONDS):
    for k in (0, 1):
        i = int((s + k * .14) * R)
        x[i:i + len(pip)] += pip * min(1, .5 + .15 * s)
x *= 10 ** (-6 / 20) / np.abs(x).max()
with wave.open(sys.argv[1], "wb") as w:
    w.setnchannels(1)
    w.setsampwidth(2)
    w.setframerate(R)
    w.writeframes(np.round(x * 32767).astype("<i2").tobytes())
