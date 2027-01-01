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

### Normal Mode (`ALIEN`)
| Action | Touch HUD | Xbox / Gamepad | Keyboard |
| :--- | :--- | :--- | :--- |
| Move / Climb | Left 360° Thumbpad | Left Stick / D-Pad | `WASD` / Arrow Keys |
| Peek Camera | — | Right Stick | — |
| Jump | `JUMP` | `A` | `Space` |
| Duck Toggle | `DUCK` | `B` / `L3` | `S` / `Down` |
| Run (Hold) | `RUN` | `RB` / `RT` | `Left Shift` |
| Adaptive Camouflage (Hold) | `BLEND` | `LB` / `LT` | `Q` / `C` |
| Interact / Release / Warp | `USE` | `X` / `R3` | `E` |
| Neural Link | `LINK` | `Y` | `F` / `Tab` |
| Specimen Registry | Main Menu / Pause | `View (Select)` | — |
| Pause | Pause icon (top-right) | `Menu (Start)` / `Xbox` | `Esc` |

### Neural Link (`DEVICE_LINK`) & Robot Possess (`ROBOT_POSSESS`)
| Action | Neural Link | Robot Possess |
| :--- | :--- | :--- |
| Cycle Target / Move | Left Stick / D-Pad `L/R` | Left Stick / D-Pad |
| Peek Camera | Right Stick | Right Stick |
| Primary (`UNLOCK` / `BECOME` / `WARP` / `ZAP`) | `A` / `4` | `A` / `X` / `E` |
| Shut Off / Blackout / Restore | `X` / `1` | — |
| Lure | `LB` / `LT` / `2` | — |
| Run (Hold) | — | `RB` / `RT` / `Shift` |
| Explode / Overload / Self-Destruct | `RB` / `RT` / `R3` / `3` | `LT` / `R3` / `3` |
| Disconnect / Release Robot | `B` / `Y` / `L3` / `Start` / `F` / `Esc` | `B` / `Y` / `L3` / `Start` / `F` / `Esc` |
| Registry / Pause | `View` (Registry) · `Xbox` (Pause) | `View` (Registry) · `Xbox` (Pause) |

### Menus & Overlays
- **Navigate:** Left Stick / Right Stick / D-Pad (`Main Menu` includes the `REGISTRY`, `STATS & TROPHIES`, and `GAME JOLT` pills).
- **Confirm / Back:** `A` confirms · `B` / `L3` / `Start` / `Xbox` goes back or resumes.
- **Quick Shortcuts:** `X` opens Registry (`Main Menu` / `Chapter Complete`), Game Jolt (`Stats`), or Sign In (`Game Jolt`); `Y` opens Stats (`Main Menu`) or Syncs (`Game Jolt`); `R3` opens Game Jolt (`Main Menu` / `Stats`) or Signs Out (`Game Jolt`); `LB`/`RB`/`LT`/`RT` switch Registry pages.

> Tip: Double-tap the floor on touchscreens to auto-walk to a spot or nearby switch. See **[GUIDE.md](GUIDE.md)** for gameplay tips and stealth mechanics.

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
