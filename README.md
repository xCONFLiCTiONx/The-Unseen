<div align="center">

<img src="docs/gamejolt/header_1200x400.png" alt="The Unseen — Area 1051 Banner" width="100%" />

# THE UNSEEN — Area 1051

**A silent, atmospheric 2.5D stealth-escape adventure for Android.**  
Wake inside shattered glass. Blend into shadows. Hijack the machines watching you.

![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)
![Status](https://img.shields.io/badge/Release-Public%20Beta%20v1.1.0-F38020)
![License](https://img.shields.io/badge/License-GPL--3.0-blue)

[Player Guide](GUIDE.md) · [Issues & Feedback](https://github.com/xCONFLiCTiONx/The-Unseen/issues)

</div>

---

> **Beta Notice:** This is a playable **public beta** featuring **Chapter 1: Area 1051** (8 seamless rooms and 8 playable specimen containment chambers, `SP-001`–`SP-008`, with all 50 registry entries cataloged for future chapters). Expect active polish, balance tuning, and new chapters as feedback comes in.

---

## Screenshots

| Main Menu | Specimen Chamber (`SP-001`) |
| :---: | :---: |
| ![Main Menu](docs/gamejolt/screen_main_menu.png) | ![Specimen Chamber SP-001](docs/gamejolt/screen_chamber_sp001.png) |

| Specimen Registry | Touch HUD & Controls |
| :---: | :---: |
| ![Specimen Registry](docs/gamejolt/screen_registry.png) | ![Mobile HUD Controls](docs/screenshots/07_mobile_hud_controls.png) |

---

## Features

- **Silent Atmospheric Storytelling:** Inspired by *LIMBO* and *INSIDE* — zero dialogue, conveyed through lighting, posture, sound, and consequence.
- **Custom OpenGL ES 3.0 Deferred 2.5D Engine:** Real-time normal-mapped sprites, shadow-casting volumetric light cones, multi-tap emissive bloom, ACES filmic tone mapping, FXAA, wet floor puddle reflections, spinning backlit exhaust fans, swaying storm grass, forest fireflies, and a 3-layer camera-locked floating dust-mote & bokeh overlay that catches active light beams.
- **Adaptive Camouflage & Dynamic Shadow Stealth:** Blend into darkness using a recharging optical cloak, duck behind machinery/alcoves, slip under shutters and cycling lasers, and stay out of active spotlights and sweeping cones.
- **Neural Link & Machine Possession:** Remotely link to consoles, alarm speakers, relays, cameras, drones, breakers, and door locks — trigger temporary blackouts, distract guards with remote lures, overload equipment, or **hijack patrolling VOLT-MK3 robots** from within. Your body remains exposed (and cannot blend) while linked or piloting a robot.
- **VOLT-MK3 Robot Stealth & Physics:** Robots feature real gravity to walk off elevated catwalks, headlamp beams, and muffled procedural radio murmurs.
- **Electrical Outlet Plasma Warping:** Travel across connected wall circuits in a burst of high-voltage plasma.
- **50-Specimen Rescue Registry & Returning Allies:** Release captive organisms across Area 1051 to unlock field entries and permanent progress — early rescues can even return later in the perimeter forest to help you escape.
- **Procedural Audio & Original Soundtrack:** Dynamic stereo cavern ping-pong echo, heartbeat proximity swells, rain/storm ambience, CC0 canine audio, and 11 original dark-industrial tracks.
- **Game Jolt Cloud Integration (Optional):** Players can sign in with their own Game Jolt account in-game for cloud saves, leaderboards (`Specimens Rescued`, `Enemies Neutralized`, `Ghost Performance`), and 7 trophies.

---

## Controls

Every gameplay mode shares the exact same **gamepad diamond + shoulder layout** on both controllers and the touch HUD:

| Position / Button | Normal (`ALIEN`) | Neural Link (`DEVICE_LINK` — all devices, cameras, drones, robots) | Robot Possess (`ROBOT_POSSESS`) |
| :--- | :--- | :--- | :--- |
| Left Stick / D-Pad / `WASD` | Move & Climb | Cycle Target (`L/R`) | Walk |
| Right Stick | Camera Peek | Camera Peek | Camera Peek |
| Bottom — `A` / `✕` / `Space` | Jump | Primary (`UNLOCK` / `BECOME` / `WARP`) | `ZAP` |
| Right — `B` / `○` / `L3` | Duck Toggle | Back / Disconnect | Back / Release Robot |
| Left — `X` / `□` / `E` | Use / Release / Warp | `LURE` (always here) | `LURE` (always here) |
| Top — `Y` / `△` / `F` / `Tab` | Neural Link | Unlink / Disconnect | Unlink / Release Robot |
| Top-Left — `LB` / `L1` | Blend (Hold) | `SHUT OFF` / `BLACKOUT` / `RESTORE` | `PWR OFF` (shuts down & exits) |
| Left Trigger — `LT` / `L2` | Blend (Hold) | — | — |
| Top-Right — `RB` / `R1` / `R3` | — (`R3`: Use) | **`EXPLODE` / `OVERLOAD`** (always here) | **`BLOW UP`** (always here) |
| Right Trigger — `RT` / `R2` / `Shift` | **Run (Hold)** | — | **Run (Hold)** |
| `View (Select)` | Specimen Registry | Specimen Registry | Specimen Registry |
| `Menu (Start)` / `Xbox` / `Esc` | Pause | Back (`Start`) / Pause (`Xbox`) | Back (`Start`) / Pause (`Xbox`) |

> Keyboard quick keys inside `DEVICE_LINK`: `1` Power · `2` Lure · `3` Explode · `4` Unlock/Become/Warp (and `3` arms Self-Destruct while piloting a robot). Double-tap the floor on touchscreens to auto-walk to a spot or switch.

---

## How to Play (Android Beta)

1. Download the official `app-release.apk` release from the game's official **Game Jolt** page or **GitHub Releases**.
2. If Android prompts you, allow **Install unknown apps** for your browser or file manager.
3. Install and launch **The Unseen** (landscape, Android 8.0 / API 26 or higher recommended).
4. *(Optional)* Open **Main Menu → Game Jolt** and sign in with your own **Game Jolt Username** and **Game Token** (found under your Game Jolt profile menu — *not* your account password) to sync your personal saves, leaderboard scores, and trophies.

---

## Credits & License

- **Design, Code, Art & Original Music:** `xCONFLiCTiONx` (11 original tracks in `app/src/main/assets/audio/`).
- **Canine Foley SFX (CC0 Public Domain):** OpenGameArt contributors listed in [`app/src/main/assets/sfx/CREDITS.txt`](app/src/main/assets/sfx/CREDITS.txt).
- **License:** Distributed under the **GNU General Public License v3.0** — see [`LICENSE`](LICENSE).

---

## Feedback & Bug Reports

Found a bug, visual glitch, collision issue, or control annoyance? Please open an issue on [GitHub Issues](https://github.com/xCONFLiCTiONx/The-Unseen/issues) with:
- Device model & Android version
- Room/sector name and what happened
- Touch, gamepad, or keyboard controls
- Screenshot or short clip if possible
