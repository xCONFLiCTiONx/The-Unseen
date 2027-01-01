import math
import os
import random
import struct
import wave
from PIL import Image, ImageDraw, ImageFilter

TEX_DIR = r"E:\Burrowbound\app\src\main\assets\textures"
AUDIO_DIR = r"E:\Burrowbound\app\src\main\assets\audio"
os.makedirs(TEX_DIR, exist_ok=True)
os.makedirs(AUDIO_DIR, exist_ok=True)

random.seed(42)


# ==============================================================================
# MONOCHROMATIC INDUSTRIAL TEXTURES & PROPS
# ==============================================================================

def gen_concrete_wall():
    w, h = 512, 512
    img = Image.new("RGB", (w, h), (22, 24, 26))
    px = img.load()
    for y in range(h):
        for x in range(w):
            n = (
                math.sin(x * 0.03) * 4
                + math.cos(y * 0.025) * 4
                + random.randint(-7, 7)
            )
            # Subtle vertical water grime streaks
            streak = int(6 * math.sin(x * 0.08 + math.sin(y * 0.01)))
            v = max(8, min(48, int(24 + n - max(0, streak))))
            px[x, y] = (v, v + 1, v + 2)
    draw = ImageDraw.Draw(img)
    # Concrete slab seams
    for sy in (0, 256):
        draw.line([(0, sy), (w, sy)], fill=(10, 11, 12), width=3)
    for sx in (0, 256):
        draw.line([(sx, 0), (sx, h)], fill=(10, 11, 12), width=2)
    # Hairline cracks
    for _ in range(5):
        cx, cy = random.randint(20, w - 20), random.randint(20, h - 20)
        for _ in range(18):
            nx = cx + random.randint(-12, 12)
            ny = cy + random.randint(2, 14)
            draw.line([(cx, cy), (nx, ny)], fill=(9, 10, 11), width=1)
            cx, cy = nx, ny
    img = img.filter(ImageFilter.GaussianBlur(0.5))
    img.save(os.path.join(TEX_DIR, "concrete_wall.png"))


def gen_metal_panel():
    w, h = 512, 512
    img = Image.new("RGB", (w, h), (28, 30, 33))
    draw = ImageDraw.Draw(img)
    # Brushed horizontal metal grain
    for y in range(h):
        v = 26 + int(4 * math.sin(y * 0.15)) + random.randint(-4, 4)
        draw.line([(0, y), (w, y)], fill=(v, v + 1, v + 3))
    # Panel borders & rivets
    for py in (0, 256):
        for px0 in (0, 256):
            draw.rectangle([px0 + 3, py + 3, px0 + 252, py + 252], outline=(12, 13, 15), width=3)
            draw.rectangle([px0 + 6, py + 6, px0 + 249, py + 249], outline=(42, 45, 48), width=1)
            for rx in (px0 + 16, px0 + 240):
                for ry in (py + 16, py + 128, py + 240):
                    draw.ellipse([rx - 3, ry - 3, rx + 3, ry + 3], fill=(48, 50, 54), outline=(10, 10, 12))
    img.save(os.path.join(TEX_DIR, "metal_panel.png"))


def gen_containment_pod():
    w, h = 256, 384
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Heavy base & top cap
    d.rectangle([28, 320, 228, 380], fill=(28, 30, 34, 255), outline=(55, 58, 62, 255), width=2)
    d.rectangle([38, 12, 218, 62], fill=(26, 28, 32, 255), outline=(55, 58, 62, 255), width=2)
    # Vertical steel struts
    d.rectangle([42, 62, 56, 320], fill=(22, 24, 28, 255))
    d.rectangle([200, 62, 214, 320], fill=(22, 24, 28, 255))
    # Shattered dark glass cylinder interior
    d.rectangle([56, 62, 200, 320], fill=(14, 18, 20, 185))
    # Jagged broken glass opening (escaped!)
    d.polygon([(70, 140), (145, 115), (188, 165), (175, 290), (85, 305), (62, 225)], fill=(4, 5, 6, 235))
    d.line([(70, 140), (145, 115), (188, 165), (175, 290), (85, 305), (62, 225), (70, 140)], fill=(95, 105, 110, 220), width=2)
    # Dangling cables from top
    d.line([(95, 62), (90, 120), (102, 165)], fill=(18, 18, 20, 255), width=3)
    d.line([(162, 62), (170, 110), (156, 148)], fill=(18, 18, 20, 255), width=2)
    img.save(os.path.join(TEX_DIR, "containment_pod.png"))


def gen_machinery_unit():
    w, h = 320, 256
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Main industrial housing (hollow underneath so alien can hide beneath!)
    d.rectangle([20, 20, 300, 182], fill=(26, 28, 30, 255), outline=(52, 55, 58, 255), width=2)
    # Heavy legs creating dark hiding gap underneath (y = 182..256)
    d.rectangle([26, 182, 52, 256], fill=(18, 20, 22, 255))
    d.rectangle([268, 182, 294, 256], fill=(18, 20, 22, 255))
    # Cooling vents
    for vy in range(44, 156, 14):
        d.rectangle([48, vy, 168, vy + 6], fill=(12, 13, 14, 255))
    # Pressure gauge & pipes
    d.ellipse([205, 50, 265, 110], fill=(18, 20, 22, 255), outline=(70, 74, 78, 255), width=3)
    d.line([(235, 80), (252, 66)], fill=(140, 145, 150, 255), width=2)
    d.rectangle([210, 128, 275, 160], fill=(16, 18, 20, 255), outline=(45, 48, 52, 255))
    img.save(os.path.join(TEX_DIR, "machinery_unit.png"))


def gen_crate():
    w, h = 128, 128
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([4, 4, 123, 123], fill=(34, 36, 39, 255), outline=(68, 72, 76, 255), width=3)
    d.line([(10, 10), (117, 117)], fill=(20, 22, 24, 255), width=4)
    d.line([(117, 10), (10, 117)], fill=(20, 22, 24, 255), width=4)
    d.rectangle([16, 16, 111, 111], outline=(50, 54, 58, 255), width=2)
    img.save(os.path.join(TEX_DIR, "crate_metal.png"))


def gen_film_grain():
    w, h = 256, 256
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            v = random.randint(0, 255)
            px[x, y] = (v, v, v, 18)
    img.save(os.path.join(TEX_DIR, "film_grain.png"))


# ==============================================================================
# ORIGINAL ATMOSPHERIC SCI-FI HORROR AUDIO (WAV)
# ==============================================================================

def write_wav(filename, samples, sr=22050):
    path = os.path.join(AUDIO_DIR, filename)
    with wave.open(path, "w") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sr)
        frames = bytearray()
        for s in samples:
            clamped = max(-0.98, min(0.98, s))
            frames.extend(struct.pack("<h", int(clamped * 32767)))
        wf.writeframes(bytes(frames))


def gen_audio():
    sr = 22050

    # 1. Deep industrial facility drone (loopable 6s)
    n = sr * 6
    drone = []
    for i in range(n):
        t = i / sr
        env = 1.0
        s = (
            0.32 * math.sin(2 * math.pi * 42.0 * t)
            + 0.22 * math.sin(2 * math.pi * 63.0 * t + 0.5)
            + 0.14 * math.sin(2 * math.pi * 84.5 * t)
            + 0.05 * math.sin(2 * math.pi * 126.0 * t) * (0.5 + 0.5 * math.sin(2 * math.pi * 0.33 * t))
            + 0.03 * random.uniform(-1, 1)
        )
        drone.append(s * env * 0.65)
    write_wav("ambient_facility.wav", drone, sr)

    # 2. Distant muffled lockdown alarm (2.4s)
    n = int(sr * 2.4)
    alarm = []
    for i in range(n):
        t = i / sr
        # Two-tone descending eerie klaxon
        freq = 390.0 if (t % 1.2) < 0.55 else 310.0
        pulse = math.sin(math.pi * min(1.0, (t % 1.2) / 0.85))
        s = pulse * (0.35 * math.sin(2 * math.pi * freq * t) + 0.12 * math.sin(2 * math.pi * freq * 1.5 * t))
        alarm.append(s * 0.45)
    write_wav("alarm_distant.wav", alarm, sr)

    # 3. Alien soft organic footstep (0.14s)
    n = int(sr * 0.14)
    step_a = []
    for i in range(n):
        t = i / sr
        env = math.exp(-t * 28.0)
        s = env * (0.4 * math.sin(2 * math.pi * (110 - 300 * t) * t) + 0.25 * random.uniform(-1, 1))
        step_a.append(s * 0.45)
    write_wav("footstep_alien.wav", step_a, sr)

    # 4. Soldier heavy boot step (0.18s)
    n = int(sr * 0.18)
    step_s = []
    for i in range(n):
        t = i / sr
        env = math.exp(-t * 20.0)
        s = env * (0.65 * math.sin(2 * math.pi * (78 - 140 * t) * t) + 0.3 * random.uniform(-1, 1))
        step_s.append(s * 0.75)
    write_wav("footstep_soldier.wav", step_s, sr)

    # 5. Heavy electrical switch clunk (0.32s)
    n = int(sr * 0.32)
    sw = []
    for i in range(n):
        t = i / sr
        click = math.exp(-t * 60.0) * random.uniform(-1, 1) * 0.8
        hum = math.exp(-t * 7.0) * math.sin(2 * math.pi * (180 - 240 * t) * t) * 0.45
        sw.append((click + hum) * 0.7)
    write_wav("switch_click.wav", sw, sr)

    # 6. Pneumatic door slide (0.9s)
    n = int(sr * 0.9)
    door = []
    for i in range(n):
        t = i / sr
        env = math.sin(math.pi * t / 0.9)
        s = env * (0.35 * math.sin(2 * math.pi * 95 * t) + 0.28 * random.uniform(-1, 1))
        door.append(s * 0.55)
    write_wav("door_slide.wav", door, sr)

    # 7. Alert detection sting (0.85s)
    n = int(sr * 0.85)
    sting = []
    for i in range(n):
        t = i / sr
        env = min(1.0, t * 25.0) * math.exp(-t * 2.8)
        s = env * (
            0.55 * math.sin(2 * math.pi * 58 * t)
            + 0.35 * math.sin(2 * math.pi * 116.5 * t)
            + 0.22 * math.sin(2 * math.pi * 123.0 * t)  # dissonant minor-second tension!
        )
        sting.append(s * 0.8)
    write_wav("alert_sting.wav", sting, sr)

    # 8. Heartbeat tension thump (0.55s)
    n = int(sr * 0.55)
    hb = []
    for i in range(n):
        t = i / sr
        b1 = math.exp(-((t - 0.08) / 0.035) ** 2) * math.sin(2 * math.pi * 52 * t)
        b2 = 0.75 * math.exp(-((t - 0.24) / 0.04) ** 2) * math.sin(2 * math.pi * 46 * t)
        hb.append((b1 + b2) * 0.75)
    write_wav("heartbeat.wav", hb, sr)

    # 9. Capture / death static impact (0.7s)
    n = int(sr * 0.7)
    cap = []
    for i in range(n):
        t = i / sr
        env = math.exp(-t * 4.2)
        s = env * (0.6 * math.sin(2 * math.pi * 48 * t) + 0.55 * random.uniform(-1, 1))
        cap.append(s * 0.85)
    write_wav("capture_death.wav", cap, sr)


if __name__ == "__main__":
    gen_concrete_wall()
    gen_metal_panel()
    gen_containment_pod()
    gen_machinery_unit()
    gen_crate()
    gen_film_grain()
    gen_audio()
    print("Generated all monochromatic textures and original horror audio assets!")
