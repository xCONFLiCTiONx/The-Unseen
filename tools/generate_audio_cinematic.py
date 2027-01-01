import os
import wave
import numpy as np
from scipy.signal import butter, filtfilt

AUDIO_DIR = r"E:\Burrowbound\app\src\main\assets\audio"
os.makedirs(AUDIO_DIR, exist_ok=True)
SR = 22050
rng = np.random.default_rng(1337)


def write_wav(name, sig):
    sig = np.nan_to_num(sig)
    peak = np.max(np.abs(sig))
    if peak > 0.95:
        sig = sig * (0.92 / peak)
    pcm = (np.clip(sig, -1.0, 1.0) * 32767.0).astype(np.int16)
    with wave.open(os.path.join(AUDIO_DIR, name), "w") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


def lowpass(x, cutoff, order=4):
    b, a = butter(order, min(0.99, cutoff / (SR * 0.5)), btype='low')
    return filtfilt(b, a, x)


def bandpass(x, low, high, order=3):
    b, a = butter(order, [max(0.001, low / (SR * 0.5)), min(0.99, high / (SR * 0.5))], btype='band')
    return filtfilt(b, a, x)


def cavern_reverb(x, decay=0.45):
    """Multi-tap Schroeder-style concrete facility reverb."""
    out = x.copy()
    delays = [int(SR * d) for d in (0.043, 0.089, 0.147, 0.231, 0.341)]
    for i, d in enumerate(delays):
        g = decay * (0.72 ** i)
        if d < len(out):
            out[d:] += x[:-d] * g
    return lowpass(out, 3200.0, 2)


def make_loopable(x, fade_sec=0.4):
    n = int(SR * fade_sec)
    if n * 2 >= len(x):
        return x
    fade = np.linspace(0, 1, n)
    out = x.copy()
    out[:n] = out[:n] * fade + out[-n:] * (1.0 - fade)
    return out[:-n]


def main():
    # 1. Ambient Facility Loop (16s deep industrial rumble + ventilation + 60Hz hum)
    t = np.linspace(0, 16.4, int(SR * 16.4), endpoint=False)
    noise = rng.standard_normal(len(t))
    vent = lowpass(noise, 140.0, 3) * 0.42
    drone = (
        0.24 * np.sin(2 * np.pi * 38.0 * t)
        + 0.16 * np.sin(2 * np.pi * 57.2 * t + 0.7)
        + 0.08 * np.sin(2 * np.pi * 60.0 * t) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.18 * t))
        + 0.06 * np.sin(2 * np.pi * 114.0 * t) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.11 * t))
    )
    write_wav("ambient_facility_loop.wav", make_loopable((vent + drone) * 0.75))

    # 2. Tension Drone Loop (12s dark bowed-steel dissonance)
    t = np.linspace(0, 12.4, int(SR * 12.4), endpoint=False)
    bow = (
        0.28 * np.sin(2 * np.pi * 55.0 * t)
        + 0.24 * np.sin(2 * np.pi * 58.3 * t)  # eerie minor-second beat
        + 0.14 * np.sin(2 * np.pi * 110.5 * t) * (0.4 + 0.6 * np.sin(2 * np.pi * 0.25 * t))
    )
    air = bandpass(rng.standard_normal(len(t)), 220.0, 750.0) * 0.12
    write_wav("tension_drone_loop.wav", make_loopable((bow + air) * 0.8))

    # 3. Pursuit Pulse Loop (8s oppressive sub-bass panic pulse)
    t = np.linspace(0, 8.4, int(SR * 8.4), endpoint=False)
    beat = np.exp(-((t % 0.5) * 9.0))
    pulse = beat * (0.55 * np.sin(2 * np.pi * 48.0 * t) + 0.30 * np.sin(2 * np.pi * 96.0 * t))
    write_wav("pursuit_pulse_loop.wav", make_loopable(pulse * 0.85))

    # 4. Distant Reverb Lockdown Alarm (2.8s)
    t = np.linspace(0, 2.8, int(SR * 2.8), endpoint=False)
    freq = np.where((t % 1.4) < 0.65, 370.0, 295.0)
    env = np.sin(np.pi * np.clip((t % 1.4) / 1.0, 0, 1)) * np.exp(-t * 0.35)
    sig = env * (0.4 * np.sin(2 * np.pi * np.cumsum(freq) / SR) + 0.15 * np.sin(3 * np.pi * np.cumsum(freq) / SR))
    write_wav("alarm_distant.wav", cavern_reverb(lowpass(sig, 1100.0), 0.55) * 0.55)

    # 5. Water Drip Echo (0.9s)
    t = np.linspace(0, 0.9, int(SR * 0.9), endpoint=False)
    f_drip = 820.0 + 1800.0 * t * np.exp(-t * 18.0)
    drip = np.exp(-t * 32.0) * np.sin(2 * np.pi * f_drip * t)
    write_wav("drip_echo.wav", cavern_reverb(drip, 0.6) * 0.6)

    # 6. Metal Creak (1.6s)
    t = np.linspace(0, 1.6, int(SR * 1.6), endpoint=False)
    env = np.sin(np.pi * t / 1.6)
    cr = env * (np.sin(2 * np.pi * (145 + 35 * np.sin(4 * t)) * t) * 0.35 + bandpass(rng.standard_normal(len(t)), 300, 900) * 0.25)
    write_wav("metal_creak.wav", cavern_reverb(cr, 0.5) * 0.5)

    # 7. Electrical Spark Zap (0.35s)
    t = np.linspace(0, 0.35, int(SR * 0.35), endpoint=False)
    burst = (rng.random(len(t)) > 0.72).astype(float) * rng.standard_normal(len(t))
    zap = bandpass(burst, 900, 6500) * np.exp(-t * 11.0)
    write_wav("spark_zap.wav", zap * 0.75)

    # 8. Alien Soft Organic Step / Crawl / Land / Breath / Water Splash
    t = np.linspace(0, 0.14, int(SR * 0.14), endpoint=False)
    write_wav("alien_step.wav", np.exp(-t * 32.0) * (0.35 * np.sin(2 * np.pi * 95 * t) + lowpass(rng.standard_normal(len(t)), 650) * 0.35))
    t = np.linspace(0, 0.18, int(SR * 0.18), endpoint=False)
    write_wav("alien_crawl.wav", np.sin(np.pi * t / 0.18) * bandpass(rng.standard_normal(len(t)), 250, 1200) * 0.3)
    t = np.linspace(0, 0.24, int(SR * 0.24), endpoint=False)
    write_wav("alien_land.wav", cavern_reverb(np.exp(-t * 18.0) * (0.65 * np.sin(2 * np.pi * 68 * t) + lowpass(rng.standard_normal(len(t)), 420) * 0.45), 0.3))
    t = np.linspace(0, 0.65, int(SR * 0.65), endpoint=False)
    write_wav("alien_breath.wav", np.sin(np.pi * t / 0.65) * bandpass(rng.standard_normal(len(t)), 300, 950) * 0.35)
    t = np.linspace(0, 0.55, int(SR * 0.55), endpoint=False)
    write_wav("water_splash.wav", cavern_reverb(np.exp(-t * 5.5) * bandpass(rng.standard_normal(len(t)), 280, 2600), 0.4) * 0.7)

    # 9. Soldier Boot / Radio Squelch / Flashlight Click
    t = np.linspace(0, 0.22, int(SR * 0.22), endpoint=False)
    boot = np.exp(-t * 22.0) * (0.7 * np.sin(2 * np.pi * 72 * t) + lowpass(rng.standard_normal(len(t)), 550) * 0.4)
    write_wav("soldier_boot.wav", cavern_reverb(boot, 0.38) * 0.75)

    t = np.linspace(0, 0.55, int(SR * 0.55), endpoint=False)
    mod = 0.5 + 0.5 * np.sin(2 * np.pi * 14 * t) * np.sin(2 * np.pi * 5.3 * t)
    radio = bandpass(rng.standard_normal(len(t)), 650, 2400) * mod * np.sin(np.pi * t / 0.55)
    write_wav("soldier_radio.wav", radio * 0.65)

    t = np.linspace(0, 0.08, int(SR * 0.08), endpoint=False)
    write_wav("flashlight_click.wav", np.exp(-t * 75.0) * bandpass(rng.standard_normal(len(t)), 1400, 5000) * 0.8)

    # 10. Breaker Switch Throw / Hydraulic Bulkhead Door / Crate Scrape
    t = np.linspace(0, 0.65, int(SR * 0.65), endpoint=False)
    clunk = np.exp(-t * 45.0) * lowpass(rng.standard_normal(len(t)), 900)
    pdown = np.exp(-t * 3.8) * 0.45 * np.sin(2 * np.pi * (160 - 110 * t) * t)
    write_wav("switch_throw.wav", cavern_reverb(clunk + pdown, 0.4) * 0.8)

    t = np.linspace(0, 1.3, int(SR * 1.3), endpoint=False)
    env = np.sin(np.pi * t / 1.3)
    door = env * (0.45 * np.sin(2 * np.pi * 64 * t) + bandpass(rng.standard_normal(len(t)), 180, 1400) * 0.35)
    write_wav("door_hydraulic.wav", cavern_reverb(door, 0.45) * 0.75)

    t = np.linspace(0, 0.45, int(SR * 0.45), endpoint=False)
    scrape = np.sin(np.pi * t / 0.45) * bandpass(rng.standard_normal(len(t)), 350, 1900) * (0.6 + 0.4 * np.sin(2 * np.pi * 28 * t))
    write_wav("crate_scrape.wav", cavern_reverb(scrape, 0.35) * 0.7)

    # 11. Alert Sting & Capture Death
    t = np.linspace(0, 1.1, int(SR * 1.1), endpoint=False)
    env = np.minimum(1.0, t * 24.0) * np.exp(-t * 2.2)
    sting = env * (0.55 * np.sin(2 * np.pi * 52 * t) + 0.40 * np.sin(2 * np.pi * 104 * t) + 0.28 * np.sin(2 * np.pi * 110.5 * t))
    write_wav("alert_sting.wav", cavern_reverb(sting, 0.5) * 0.85)

    t = np.linspace(0, 0.9, int(SR * 0.9), endpoint=False)
    cap = np.exp(-t * 4.5) * (0.65 * np.sin(2 * np.pi * 44 * t) + bandpass(rng.standard_normal(len(t)), 200, 3200) * 0.55)
    write_wav("capture_death.wav", cavern_reverb(cap, 0.45) * 0.9)

    # 12. Subtle Bio-Sonar Echolocation Ping & Distant Strobe Ballast Buzz
    t = np.linspace(0, 1.1, int(SR * 1.1), endpoint=False)
    f_sonar = 260.0 - 55.0 * t
    ping = np.exp(-t * 5.2) * (0.45 * np.sin(2 * np.pi * f_sonar * t) + 0.18 * np.sin(4 * np.pi * f_sonar * t))
    write_wav("sonar_ping.wav", cavern_reverb(lowpass(ping, 900.0), 0.58) * 0.55)

    t = np.linspace(0, 0.55, int(SR * 0.55), endpoint=False)
    buzz = np.exp(-t * 7.5) * (0.35 * np.sin(2 * np.pi * 120.0 * t) + bandpass(rng.standard_normal(len(t)), 800, 2800) * 0.25 * np.exp(-t * 28.0))
    write_wav("strobe_buzz.wav", cavern_reverb(buzz, 0.35) * 0.45)

    print("Synthesized 21 cinema-grade dark sci-fi horror WAV audio files!")


if __name__ == "__main__":
    main()
