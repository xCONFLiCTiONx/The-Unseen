# The Unseen — Beta Player Guide & Release Playbook

This guide has two parts:
1. **[Beta Player Guide](#part-1--beta-player-guide)** — Everything players need to know about stealth, possession, specimens, and controls.
2. **[Game Jolt & Public GitHub Beta Launch Checklist](#part-2--game-jolt--public-github-beta-launch-checklist)** — Copy-paste-ready steps to publish the beta on Game Jolt and flip this repository public safely.

---

## Part 1 — Beta Player Guide

### Objective
Escape **Area 1051** across the 8 seamless rooms of **Chapter 1**:

1. **Containment Bay 01** — Movement, ducking, lasers, adaptive camouflage, and your first specimen (`SP-001`).
2. **Observation Chamber (Sector 02)** — First introduction to **Device Possession** via the monitoring console (`SP-002`).
3. **Research Wing (Sector 03)** — Patrolling VOLT-MK3 robots, aerial search drone, cameras, and electrical outlet warping (`SP-003`).
4. **Security Wing (Sector 04)** — Blackout breaker puzzle, laser grid, and the Heavy Enforcer (`SP-004`, secret anomaly).
5. **Coolant Conduit 05** — Elevated catwalk patrol, turbine cover, and bio-growth (`SP-005`, secret anomaly).
6. **K9 Holding Airlock** — Teaser attack hound, heavy enforcer catwalk, and airlock exit (`SP-006`).
7. **Containment Yard Chase** — Stormy outdoor K9 pursuit through slamming blast gates (`SP-007`).
8. **Perimeter Forest** — Final rain-swept searchlight run to freedom (`SP-008` + returning rescued ally cameo).

---

### Core Mechanics & Survival Tips

#### Stealth, Light & Detection
- **Light kills your cover:** Overhead spotlights, security cameras, search drones, and enemy flashlights expose you. Standing in bright detection cones fills your exposure gauge.
- **Cover & Crouching:** Hold/toggle **DUCK** behind consoles, machinery racks, boulders, barriers, trucks, or barrels. Being crouched inside a hiding zone hides you completely from distant threats and camera cones.
- **Adaptive Camouflage (`BLEND`):** Hold `BLEND` (or `Q`/`C`/`LB`) while grounded to bend light around yourself.
  - **Important:** Once you release `BLEND` or run out of energy, it **locks until it recharges back to 100%** (amber ring around the button). Time your blends deliberately.
- **Cycling Lasers:** Lasers flicker dimly just before turning back on. Use pushed steel crates or power breakers/relays to block or disable them.

#### Neural Link & Device Possession (`LINK` / `F` / `Tab` / `Y`)
While linked, your alien body crouches safely in concentration and the camera focuses on the linked device:
- **Cycle Targets:** Push left/right on the thumbpad (or `A`/`D`) or tap directly on any nearby reachable device, robot, or outlet.
- **Device Actions:**
  - `UNLOCK` (`4` / `E`): Unlocks sealed doors (some consoles like the Observation Console require holding the link for a few seconds).
  - `LURE` (`2`): Pings the device or remote wall alarm speaker to draw guards and robots away from doors.
  - `BLACKOUT` / `SHUT OFF` (`1`): Temporarily cuts lights/lasers/cameras (watch for backup emergency scanners!).
  - `OVERLOAD` / `EXPLODE` (`3`): Heats up and detonates a device, neutralizing nearby threats and forcing magnetic door locks open on a surge.
- **Observation Console:** Requires walking right up next to it and pressing `USE` (`E`/`X`) or `LINK`.

#### Hijacking VOLT-MK3 Robots
- Link to a patrolling **VOLT-MK3** and press `BECOME` (`4`) to pilot it directly.
- You can walk straight past enemies in disguise, **walk off elevated catwalk ledges** onto the floor below, trigger `ZAP` (`Space` / `X`), or arm `BLOW UP` (`3`) to detonate it.
- **No cheap game-overs when exposed:** If another surviving enemy witnesses you attack while piloting a robot, they destroy the robot and safely return control to your body unharmed.
- **Strict Headlamp Vision:** When you are *not* piloting a robot, VOLT-MK3 units can only detect you if you are physically illuminated inside the beam their headlamp emits—sneak underneath catwalks, behind them, or behind walls safely.

#### Electrical Outlet Warping
- Stand beside any glowing wall outlet (`OUTLET 3A/3B`, `4A/4B`, etc.) and press `USE` (`E`/`X`) to travel instantly as plasma to the linked outlet in the same circuit.
- You can also pick a target outlet directly while in **Neural Link** mode if you are standing next to a source outlet.

#### Specimens, Ghost Runs & Scoring
- **Rescuing Specimens:** Approach any glowing containment pod and press `USE` (`E`/`X`). Rescued entries are saved permanently in your **Registry (`X / 50`)**.
- **Returning Allies:** Rescuing early anomalies (`SP-001` or `SP-005`) lets them reappear in **Room 8 (Perimeter Forest)** to disrupt nearby tracking.
- **Three Playstyles:**
  - **Specimens Rescued:** Unique creatures freed (`SP-001`–`SP-050`).
  - **Enemies Neutralized:** Defeated + disabled + hijacked threats (deduplicated per entity per run).
  - **Ghost Performance:** Unique rooms cleared with zero detections/alerts.

#### Full Control Reference
- **Normal Mode:** `Left Stick / WASD` Move & Climb · `Space / A` Jump · `B / L3 / S` Duck · `Shift / RB / RT` Hold to Run · `Q / C / LB` Hold to Blend · `E / X` Use/Release/Warp · `F / Tab / Y` Neural Link · `Esc / Start` Pause.
- **Device Link Mode:** `Left/Right` Cycle Target · `1` Shut Off / Blackout · `2` Lure · `3` Explode / Overload · `4` Unlock / Become / Warp · `F / B / Esc` Disconnect.
- **Robot Possess Mode:** `Left/Right` Walk (walk off ledges freely) · `Shift / RB` Run · `Space / E / X` Zap · `3` Self-Destruct · `F / B / Esc` Release Robot.

#### Signing In to Game Jolt (Optional)
1. Open **Main Menu → Game Jolt**.
2. Tap **Sign In / Setup**.
3. Enter your **Game Jolt Username** and your **Game Token** (found on Game Jolt under *your profile icon → Game Token* — **not** your account password).
4. Tap **Save & Sync** to enable cloud saves, leaderboards, and trophies.

---

## Part 2 — Game Jolt & Public GitHub Beta Launch Checklist

Everything you need to take the current build (`v1.1.0`, `app/build/outputs/apk/release/app-release.apk`) live today.

### A. Before Making the GitHub Repo Public
I already audited tracked files in this repo for secrets and private config:
- `.gitignore` already excludes `gamejolt.local.properties`, `local.properties`, `*.jks`, `*.keystore`, `*.apk`, `*.aab`, `.env*`, `settings.json`, `*.db`, `*.log`, `*.pfx`, `*.key`, `build/`, `app/build/`, and Blender `.blend1` / `_tmp_frames/`.
- Zero hardcoded API keys, private keys, or personal emails exist in tracked source files.
- `gamejolt.local.properties` does **not** exist on disk right now (only `gamejolt.local.properties.example`).

Steps to publish cleanly on GitHub:
1. Review your pending changes and commit them:
   ```powershell
   git status
   git add -A
   git commit -m "feat: robot ledge/headlamp fixes, dust-mote overlay, ambient robot chatter, and beta docs"
   ```
2. Push **only** to your public GitHub remote (verify the remote URL first):
   ```powershell
   git remote -v
   git push github HEAD:main
   git tag v1.1.0-beta
   git push github v1.1.0-beta
   ```
3. On GitHub (`Settings` of `xCONFLiCTiONx/The-Unseen`):
   - Set **Visibility → Public**.
   - **Description:** `Silent, atmospheric 2.5D stealth-escape game for Android (Kotlin + OpenGL ES 3.0). Inspired by LIMBO & INSIDE.`
   - **Topics:** `android`, `kotlin`, `opengl-es`, `game`, `stealth`, `platformer`, `2-5d`, `indie-game`, `gamejolt`, `atmospheric`
   - Ensure **Issues** is enabled so beta testers can file bugs.
4. *(Optional)* Create a GitHub Release for tag `v1.1.0-beta` and attach `app/build/outputs/apk/release/app-release.apk`.

---

### B. Publishing the Beta on Game Jolt

Full copy-paste descriptions, exact score-table specs, trophy descriptions, and cloud-save schema live in **[`docs/GAMEJOLT_SETUP.md`](docs/GAMEJOLT_SETUP.md)**. Here is the fast ordered checklist:

1. **Create the Game Page** at `https://gamejolt.com/dashboard`
   - Paste the **Title, Tagline, Category, Maturity, Tags, and Description** from `docs/GAMEJOLT_SETUP.md`.
   - Upload `docs/gamejolt/thumbnail_1280x720.png` (thumbnail) and `docs/gamejolt/header_1200x400.png` (header banner).
   - Upload screenshots from `docs/gamejolt/screen_*.png` and `docs/screenshots/`.
2. **Create the 3 Score Tables** (*Dashboard → Game API → Scores*) — all **Descending**, **Unique per user**:
   - `Specimens Rescued`
   - `Enemies Neutralized`
   - `Ghost Performance`
3. **Create the 7 Trophies** (*Dashboard → Game API → Trophies*) and upload matching icons from `docs/gamejolt/trophy_*.png`:
   - `First Contact` · `Liberator` · `Species Guardian` · `The Great Escape`
   - Secret: `Unusual Biology` · `Phantom Subject` · `Machine Whisperer`
4. **Wire Your Game Jolt IDs Into the APK** *(recommended before uploading)*:
   - Copy `gamejolt.local.properties.example` → `gamejolt.local.properties` (gitignored — never commit it!).
   - Paste your `game_id`, `private_key`, 3 `table_*_id`s, and 7 `trophy_*` IDs.
   - Rebuild: `gradle assembleRelease --console=plain --no-configuration-cache` (or `.\.build.ps1`).
   - *Note:* Game Jolt's v1 API signs requests with `private_key`; keeping it in gitignored `gamejolt.local.properties` keeps your GitHub repo completely clean while letting players sign in with only their username and Game Token.
5. **Android Signing Key (Recommended Before Wide Updates):**
   - Right now `app/build.gradle.kts` signs `release` with the `debug` keystore (fine for initial beta sideloading).
   - Before pushing repeat beta updates, generate a real release keystore (gitignored via `*.jks`) so testers can update in-place without losing saved progress:
     ```powershell
     keytool -genkey -v -keystore the-unseen-release.jks -alias theunseen -keyalg RSA -keysize 2048 -validity 10000
     ```
   - Store the `.jks` and passwords safely **outside Git** (never commit them!).
6. **Upload the Beta Package** (*Dashboard → Packages → Add Package*):
   - Platform: **Android**
   - Upload `app/build/outputs/apk/release/app-release.apk`
   - Release version: `1.1.0-beta`
   - Set visibility/status to **Beta** / **Published**.

---

### C. Copy-Paste Game Jolt Beta Devlog Post

```markdown
# The Unseen — Public Beta (v1.1.0-beta) Is Live!

Welcome to **Area 1051**.

I'm opening up the first playable **Android beta** of **The Unseen**—a silent, atmospheric 2.5D stealth-escape game inspired by *LIMBO* and *INSIDE*.

### What's in This Beta
- **Chapter 1: Area 1051** (all 8 rooms, start to finish)
- **8 playable specimen chambers (`SP-001`–`SP-008`)** out of the 50-entry Rescue Registry
- **Neural Link device possession**, blackout consoles, remote alarm lures & **electrical outlet warping**
- **Hijackable VOLT-MK3 patrol robots** (strict headlamp-only vision, ledge drop physics, and subtle radio chatter)
- **Custom OpenGL ES 3.0 lighting & atmosphere** (floating dust motes/bokeh catching light beams, wet floor reflections, spinning exhaust fans, storm rain & lightning)
- **Full Touch, Gamepad & Keyboard support**
- **Optional Game Jolt integration** (3 leaderboards, 7 trophies, cloud save sync)

### Help Shape the Game
This is a beta, so feedback is gold! Let me know in the comments (or on GitHub Issues):
- How the touch/controller feel is on your phone
- Any rooms that feel too easy, unfair, or confusing
- Any bugs, audio glitches, or lighting quirks (device model + Android version helps a ton!)

Thanks for playing—and don't step into the light.
```

---

### D. Troubleshooting & Notes

| Issue | Fix |
| :--- | :--- |
| Android warns *"App blocked"* / *"Unknown source"* | Normal for sideloaded beta APKs outside Google Play. Allow install from your browser/file manager once. |
| Game Jolt sign-in fails | Confirm you entered your **Game Token** (not your Game Jolt login password), and check your internet connection. |
| Stuck or spotted too quickly | Toggle **DUCK** in shadows/alcoves, hold **BLEND** only when crossing lit gaps (wait for full recharge ring), or lure enemies away via **Neural Link**. |
| Audio too loud/quiet or scene too dark | Open **Pause → Settings** for independent Master, Music, SFX, and Brightness sliders. |
| Gradle `ConcurrentModificationException` on config cache | Pass `--no-configuration-cache` when running `gradle assembleRelease`. |
| Future updates say *"App not installed / conflicting signature"* | Testers must uninstall an older debug-signed build once if you later switch to a dedicated `.jks` release keystore. |
