<div align="center">

<img src="docs/gamejolt/header_1200x400.png" alt="The Unseen — Area 1051 Banner" width="100%" />

# THE UNSEEN — Area 1051

**A silent, atmospheric 2.5D stealth-escape adventure for Android.**  
Wake inside shattered glass. Blend into shadows. Hijack the machines watching you.

![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Renderer](https://img.shields.io/badge/Renderer-OpenGL%20ES%203.0-5586A4)
![Status](https://img.shields.io/badge/Release-Public%20Beta%20v1.1.0-F38020)
![License](https://img.shields.io/badge/License-GPL--3.0-blue)

[Player & Release Guide](GUIDE.md) · [Game Jolt Setup Kit](docs/GAMEJOLT_SETUP.md) · [Issues & Feedback](https://github.com/xCONFLiCTiONx/The-Unseen/issues)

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

- **Silent Atmospheric Storytelling:** Inspired by *LIMBO* and *INSIDE*—zero dialogue, conveyed through lighting, posture, sound, and consequence.
- **Custom OpenGL ES 3.0 Deferred 2.5D Engine:** Real-time normal-mapped sprites, shadow-casting volumetric light cones, multi-tap emissive bloom, ACES filmic tone mapping, FXAA, wet floor puddle reflections, spinning backlit exhaust fans, swaying storm grass, forest fireflies, and a 3-layer camera-locked floating dust-mote & bokeh overlay that catches active light beams.
- **Adaptive Camouflage & Dynamic Shadow Stealth:** Blend into darkness using a recharging optical cloak, duck behind machinery/alcoves, slip under shutters and cycling lasers, and stay out of active spotlights and sweeping cones.
- **Neural Link & Machine Possession:** Remotely link to consoles, alarm speakers, relays, cameras, drones, breakers, and door locks—trigger temporary blackouts, distract guards with remote lures, overload equipment, or **hijack patrolling VOLT-MK3 robots** from within.
- **VOLT-MK3 Robot Stealth & Physics:** Robots only detect you when you are physically illuminated inside their headlamp cone (not through floors or behind them), feature real gravity to walk off elevated catwalks, and communicate sparingly with muffled, *Oddworld*-inspired procedural radio murmurs.
- **Electrical Outlet Plasma Warping:** Travel across connected wall circuits in a burst of high-voltage plasma.
- **50-Specimen Rescue Registry & Returning Allies:** Release captive organisms across Area 1051 to unlock field entries and permanent progress—early rescues can even return later in the perimeter forest to help you escape.
- **Procedural Audio & Original Soundtrack:** Dynamic stereo cavern ping-pong echo, heartbeat proximity swells, rain/storm ambience, CC0 canine audio, and 11 original dark-industrial tracks.
- **Game Jolt Cloud Integration (Optional):** User-scoped cloud save sync, 3 separate score tables (`Specimens Rescued`, `Enemies Neutralized`, `Ghost Performance`), and 7 milestone/secret trophies.

---

## Quick Controls

| Action | Touch HUD | Gamepad | Keyboard |
| :--- | :--- | :--- | :--- |
| Move / Climb / Cycle Link | Left 360° Thumbpad | Left Stick / D-Pad | `WASD` / Arrow Keys |
| Jump / Robot Zap | `JUMP` (`ZAP`) | `A` | `Space` |
| Duck / Exit Link | `DUCK` / `BACK` | `B` / `L3` | `S` / `Down` |
| Run (Hold) | `RUN` | `RB` / `RT` | `Left Shift` |
| Adaptive Camouflage (Hold) | `BLEND` | `LB` | `Q` / `C` |
| Interact / Release / Warp | `USE` | `X` | `E` |
| Neural Link / Release Robot | `LINK` / `BACK` | `Y` | `F` / `Tab` |
| Pause / Back | Pause icon (top-right) | `Start` | `Esc` |

> Tip: Double-tap the floor on touchscreens to auto-walk to a spot or nearby switch. See **[GUIDE.md](GUIDE.md)** for full Device Link controls, stealth mechanics, and beta tips.

---

## Installing the Beta (Android)

1. Download the latest `app-release.apk` from the Game Jolt page (or GitHub Releases).
2. Enable **Install unknown apps** for your browser or file manager if Android prompts you.
3. Install and launch **The Unseen** (landscape, Android 8.0 / API 26 or higher recommended).
4. Optional: Open **Main Menu → Game Jolt** to sign in with your Game Jolt username and **Game Token** for cloud saves, leaderboards, and trophies.

---

## Building from Source

### Requirements
- **JDK 17** (Android Studio bundled JBR or Temurin 17)
- **Android SDK** (`compileSdk 35`, `minSdk 26`, `targetSdk 35`)
- **Gradle 9.3.1** (installed in your Gradle wrapper cache or Android Studio)

### 1. Clone the Repo
```powershell
git clone https://github.com/xCONFLiCTiONx/The-Unseen.git
cd The-Unseen
```

### 2. Optional: Configure Game Jolt API Build Defaults
Copy `gamejolt.local.properties.example` to `gamejolt.local.properties` (already gitignored) and fill in your own IDs from the Game Jolt dashboard—or leave it absent and configure everything in-game under **Main Menu → Game Jolt**.

```powershell
Copy-Item gamejolt.local.properties.example gamejolt.local.properties
```

> **Security:** Never commit `gamejolt.local.properties`, `local.properties`, `*.jks`, `*.keystore`, or your Game Jolt `private_key` / `user_token`.

### 3. Build the Release APK
Using the included PowerShell script (builds `Release`, and installs/launches automatically if an Android device/emulator is attached):
```powershell
.\.build.ps1
```

Or run Gradle directly:
```powershell
gradle assembleRelease --console=plain --no-configuration-cache
```

Output APK:
```text
app/build/outputs/apk/release/app-release.apk
```

---

## Repository Structure

```text
app/
  src/main/
    assets/
      audio/      # Original ambient/industrial soundtrack (11 MP3 tracks)
      env/        # Environment textures & normal maps
      sfx/        # CC0 canine audio clips & CREDITS.txt
      shaders/    # OpenGL ES 3.0 GLSL shaders (G-buffer, lighting, volumetrics, composite)
      sprites/    # Sprite atlases, normal/emissive maps & frame metadata
    java/com/burrowbound/theunseen/
      engine/     # AudioEngine, Math2D/raycasting, SpriteAnimator
      game/       # AlienPlayer, Chapter1Containment, AI systems, AtmosphereSystem, GameJoltClient, Progression
      gl/         # GBufferFBO, Renderer2D, ShaderProgram, TextureManager
assets/           # Blender source files & Python character/animation builders
docs/
  gamejolt/       # Store banners, trophy icons & captured screenshots
  GAMEJOLT_SETUP.md
tools/            # Asset generation & audio scripts
GUIDE.md          # Player guide + Game Jolt & public GitHub beta launch checklist
```

---

## Credits & License

- **Design, Code, Art & Original Music:** `xCONFLiCTiONx` (11 original tracks in `app/src/main/assets/audio/`).
- **Canine Foley SFX (CC0 Public Domain):** OpenGameArt contributors listed in [`app/src/main/assets/sfx/CREDITS.txt`](app/src/main/assets/sfx/CREDITS.txt).
- **License:** Distributed under the **GNU General Public License v3.0** — see [`LICENSE`](LICENSE).

---

## Beta Feedback & Bug Reports

Found a bug, visual glitch, collision issue, or control annoyance? Please open an issue on [GitHub Issues](https://github.com/xCONFLiCTiONx/The-Unseen/issues) (or comment on the Game Jolt beta page) with:
- Device model & Android version
- Room/sector name and what happened
- Touch, gamepad, or keyboard controls
- Screenshot or short clip if possible
