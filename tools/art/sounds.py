"""Synthesises the sound effects as mono OGG files (mono is needed for 3D positioning)."""
import json
import subprocess
import wave
import tempfile
from pathlib import Path

import numpy as np

from common import ASSETS
from models import SUBTITLES

RATE = 44100


def time(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def noise(name, n):
    return np.random.default_rng(sum(ord(c) * 31 ** i for i, c in enumerate(name)) % 2 ** 32).uniform(-1, 1, n)


def band(x, low, high):
    """Band-pass with soft edges, done in the frequency domain."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    gain = 1 / (1 + (low / np.maximum(f, 1)) ** 4) / (1 + (f / high) ** 4)
    return np.fft.irfft(np.fft.rfft(x) * gain, len(x))


def ring(seconds, partials, attack=0.002):
    """Struck metal: (frequency, level, decay rate) partials."""
    t = time(seconds)
    out = sum(a * np.sin(2 * np.pi * f * t) * np.exp(-d * t) for f, a, d in partials)
    return out * np.minimum(1, t / attack)


def hit(name, seconds, low, high, decay):
    t = time(seconds)
    return band(noise(name, len(t)), low, high) * np.exp(-decay * t) * 3


def mix(seconds, *layers):
    """Place (start time, level, samples) layers on one track."""
    out = np.zeros(int(RATE * seconds))
    for start, level, x in layers:
        i = int(start * RATE)
        x = x[:len(out) - i]
        out[i:i + len(x)] += level * x
    return out


def tone(phase, harmonics=6):
    return sum(np.sin(k * phase) / k for k in range(1, harmonics + 1))


CLANK = [(311, 1, 9), (523, .8, 11), (847, .7, 13), (1290, .5, 17), (2130, .35, 24), (3410, .2, 32)]


def clank(pitch=1.0, seconds=0.9, name="clank"):
    metal = ring(seconds, [(f * pitch, a, d) for f, a, d in CLANK])
    return metal * 0.5 + np.pad(hit(name, 0.12, 300, 5000, 45), (0, len(metal) - int(RATE * 0.12)))


def slide(name, seconds):
    t = time(seconds)
    rattle = 0.6 + 0.4 * np.sign(np.sin(2 * np.pi * 27 * t))
    return band(noise(name, len(t)), 500, 3200) * rattle * np.sin(np.pi * t / seconds) ** 0.6 * 1.5


def siren():
    # The sweep starts and ends at the same pitch and phase, so repeats join cleanly.
    t = time(2.0)
    freq = 560 + 260 * np.sin(np.pi * t / 2.0) ** 2
    phase = 2 * np.pi * np.cumsum(freq) / RATE
    phase *= 2 * np.pi * round(phase[-1] / (2 * np.pi)) / phase[-1]
    return band(tone(phase, 9), 300, 4200)


def bell():
    strikes = [(i / 14, 0.5, ring(0.9, [(1180, 1, 6), (1770, .7, 8), (2960, .6, 10), (4310, .35, 15)]))
               for i in range(18)]
    return mix(2.2, *strikes)


def whistle():
    t = time(0.75)
    freq = 2550 + 130 * np.sign(np.sin(2 * np.pi * 34 * t)) * np.minimum(1, t * 12)
    freq = np.convolve(freq, np.ones(300) / 300, "same")
    freq[:300], freq[-300:] = freq[300], freq[-301]
    env = np.minimum(1, t / 0.02) * np.minimum(1, (0.75 - t) / 0.08)
    trill = 0.75 + 0.25 * np.sin(2 * np.pi * 34 * t)
    breath = band(noise("whistle", len(t)), 2000, 6000) * 0.5
    return (np.sin(2 * np.pi * np.cumsum(freq) / RATE) + breath) * env * trill


def buzzer(seconds):
    t = time(seconds)
    env = np.minimum(1, t / 0.01) * np.minimum(1, (seconds - t) / 0.02)
    return band(np.sign(np.sin(2 * np.pi * 118 * t)) + 0.4 * np.sin(2 * np.pi * 236 * t), 100, 2200) * env


def notes(seconds, sequence, harmonics, decay):
    layers = []
    for start, length, freq, level in sequence:
        t = time(length)
        env = np.minimum(1, t / 0.015) * np.exp(-decay * t) * np.minimum(1, (length - t) / 0.05)
        layers.append((start, level, tone(2 * np.pi * freq * t, harmonics) * env))
    return mix(seconds, *layers)


def rasp(name, pitch):
    t = time(0.34)
    teeth = 0.5 + 0.5 * np.sign(np.sin(2 * np.pi * (70 + 60 * t / 0.34) * t))
    return band(noise(name, len(t)), 1400 * pitch, 6500 * pitch) * teeth * np.sin(np.pi * t / 0.34) ** 0.7


def chip(name, pitch):
    crumbs = [(0.05 + 0.03 * i, 0.3 / (i + 1), hit(f"{name}{i}", 0.05, 900, 5000, 90)) for i in range(4)]
    return mix(0.32, (0, 1, hit(name, 0.2, 250 * pitch, 3200 * pitch, 38)),
               (0, 0.35, ring(0.25, [(2100 * pitch, 1, 38), (3300 * pitch, .6, 46)])), *crumbs)


def unscrew(name, pitch):
    clicks = [(0.045 * i, 0.7, hit(f"{name}{i}", 0.04, 1500 * pitch, 7000, 130)) for i in range(6)]
    t = time(0.3)
    squeak = np.sin(2 * np.pi * np.cumsum(1500 * pitch + 240 * np.sin(2 * np.pi * 9 * t)) / RATE)
    return mix(0.34, (0, 0.13, squeak * np.sin(np.pi * t / 0.3)), *clicks)


def snip(name, pitch):
    ping = ring(0.35, [(2700 * pitch, 1, 16), (4100 * pitch, .6, 21), (5900 * pitch, .3, 30)])
    return mix(0.42, (0, 0.5, hit(name, 0.05, 2000, 9000, 90)), (0.05, 1, hit(name + "b", 0.06, 900, 7000, 80)),
               (0.05, 0.4, ping))


def breach():
    r = np.random.default_rng(7)
    rubble = [(0.08 + 0.75 * r.random() ** 1.4, 0.5 * r.random(), hit(f"rubble{i}", 0.13, 200, 2600, 40))
              for i in range(24)]
    return mix(1.2, (0, 1.3, hit("breach", 0.6, 50, 700, 9)), (0, 0.7, hit("snap", 0.12, 400, 4000, 40)), *rubble)


def effects():
    third = 2 ** (4 / 12)
    fifth = 2 ** (7 / 12)
    c = 261.63
    win = [(0, .22, c, .6), (.14, .22, c * third, .6), (.28, .22, c * fifth, .6)]
    win += [(.44, 1.4, f, .45) for f in (c * 2, c * third, c * fifth, c / 2)]
    lose = [(0, .3, 233.08, .7), (.24, .3, 196.0, .7), (.48, 1.0, 138.59, .7), (.48, 1.0, 146.83, .35)]
    return {
        "alarm_siren": [siren()], "schedule_bell": [bell()], "guard_whistle": [whistle()],
        "cell_door_open": [mix(1.3, (0, .6, clank(1.5, .3, "latch")), (.1, .8, slide("open", .5)), (.55, .7, clank(1.1)))],
        "cell_door_close": [mix(1.4, (0, .8, slide("close", .4)), (.36, 1.2, clank(.8)), (.46, .4, clank(1.6, .4, "lock")))],
        "security_door_open": [mix(1.3, (0, .35, buzzer(.45)), (.47, .9, clank(.7)), (.56, .5, slide("bolt", .3)))],
        "security_door_close": [mix(1.3, (0, 1.4, hit("slab", .5, 50, 500, 11)), (.02, .9, clank(.55)),
                                    (.26, .5, clank(1.3, .4, "bolt")))],
        "tool_chip": [chip("chipa", 1), chip("chipb", 1.12), chip("chipc", .9)],
        "tool_unscrew": [unscrew("screwa", 1), unscrew("screwb", 1.1)],
        "tool_snip": [snip("snipa", 1), snip("snipb", 1.1)],
        "tool_file": [rasp("filea", 1), rasp("fileb", 1.15)],
        "block_breach": [breach()],
        "caught": [mix(1.6, (0, 1, notes(1.6, lose, 7, 1.6)), (.48, .8, clank(.6)))],
        "escape": [notes(1.95, win, 6, 1.7)],
    }


def main():
    index = {}
    (ASSETS / "sounds").mkdir(parents=True, exist_ok=True)
    for name, takes in effects().items():
        files = []
        for i, samples in enumerate(takes):
            file = name if len(takes) == 1 else f"{name}{i + 1}"
            files.append("mcprison:" + file)
            if name != "alarm_siren":
                fade = np.minimum(1, np.arange(len(samples))[::-1] / (0.02 * RATE))
                samples = samples * fade
            pcm = (samples / np.abs(samples).max() * 0.8 * 32767).astype("<i2")
            with tempfile.TemporaryDirectory() as tmp:
                wav = Path(tmp) / "take.wav"
                with wave.open(str(wav), "wb") as out:
                    out.setnchannels(1)
                    out.setsampwidth(2)
                    out.setframerate(RATE)
                    out.writeframes(pcm.tobytes())
                subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "4",
                                "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                                ASSETS / "sounds" / (file + ".ogg")], check=True)
        index[name] = {"subtitle": f"subtitles.mcprison.{name}", "sounds": files}
    assert index.keys() == SUBTITLES.keys()
    (ASSETS / "sounds.json").write_text(json.dumps(index, indent=2) + "\n")


if __name__ == "__main__":
    main()
