# Game Jolt Setup & Publishing Kit — *The Unseen*

Everything below is ready to copy and paste straight into your Game Jolt developer dashboard (`https://gamejolt.com/dashboard`).

> **Security Note:** Never commit your real Game Jolt `private_key`, `user_token`, or account credentials to Git. Use the gitignored `gamejolt.local.properties` file locally or enter them inside the in-game **Game Jolt** screen.

---

## 1. Game Page Listing (Copy-Paste Ready)

- **Title:** `The Unseen`
- **Short Summary / Tagline:** A silent, atmospheric 2.5D stealth-escape adventure through Area 1051—possess machines, vanish into shadows, and rescue 50 captive specimens.
- **Category:** Adventure / Platformer / Stealth
- **Platform:** Android (`.apk`)
- **Maturity:** Teen (sci-fi peril, K9 pursuit, electricity hazards, mild violence/explosions)
- **Tags:** `stealth` `scifi` `atmospheric` `25d` `android` `limbo` `inside` `horror` `puzzle` `gamejolt-api`

### Full Description (Markdown)

```markdown
# THE UNSEEN — Area 1051

**You were never meant to survive containment.**

Wake inside the shattered glass of Containment Bay 01 and escape **Area 1051**—a dark, rain-swept underground facility haunted by sweeping cameras, search drones, heavy arc-enforcers, patrolling VOLT-MK3 robots, and unleashed K9 attack hounds.

Inspired by *LIMBO* and *INSIDE*, **The Unseen** tells its story silently through lighting, sound, posture, and consequence.

### Key Features
- **Adaptive Camouflage & Dynamic Shadow Stealth:** Blend into light-reactive darkness with a limited reserve, duck beneath laser gates and bulkheads, and hide behind machinery and observation desks.
- **Neural Link & Machine Possession:** Remotely link to facility consoles, alarm speakers, cameras, breakers, and door locks—trigger blackouts, lure guards away, overload equipment, or **hijack patrolling VOLT-MK3 robots** from within.
- **Electrical Outlet Warping:** Slip across rooms as a burst of plasma through linked wall circuits.
- **50-Specimen Rescue Registry:** Discover captive creatures across the facility, release them from containment pods, and catalog every organism—complete with classification, discovery location, encounter history, and archived field notes. **Specimens you rescue early can even reappear later to help you escape.**
- **Three Ways to Overcome Every Room:** Save life, overcome resistance, or move through Area 1051 like a ghost.

### Game Jolt Leaderboards (3 Separate Tables)
1. **Specimens Rescued** *(Descending)* — Highest number of unique specimens rescued (`X / 50`). Deduplicated by specimen ID so each life can only be saved once.
2. **Enemies Neutralized** *(Descending)* — Enemies defeated via blasts/rogue robots **plus** units disabled/powered down **plus** VOLT-MK3 robots hijacked. (Stealth-bypassed threats are tracked separately!)
3. **Ghost Performance** *(Descending)* — Unique rooms completed **without detection** (not time spent invisible).

### Milestone & Secret Trophies
Instead of 50 spammy achievements, *The Unseen* awards permanent milestone trophies:
- **First Contact** *(Bronze)* — Rescue your first specimen.
- **Liberator** *(Silver)* — Rescue 10 specimens.
- **Species Guardian** *(Gold)* — Rescue 25 specimens.
- **The Great Escape** *(Platinum)* — Rescue all 50 specimens.
- **3 Secret Trophies** — Rewarding anomalous discoveries, full-facility ghost runs, and machine-hijacking mastery.

### Controls
- **Touch:** 360° analog thumbpad + contextual Jump / Duck / Run / Blend / Link / Use buttons. Double-tap the floor to auto-walk.
- **Gamepad / Keyboard:** Full controller & keyboard support (`WASD`, `Space` Jump, `Shift` Run, `Q/C` Blend, `F/Tab` Link, `E` Use/Release).
```

---

## 2. Create the 3 Score Tables (`Dashboard → Game API → Scores`)

Create three separate **Primary / Extra** score tables, all **Descending** (higher score is better), with **Unique scores per user** enabled:

| # | Table Name | Sort Direction | Allow Guests | Score Display Example | Exact Scoring Rule |
|---|---|---|---|---|---|
| 01 | `Specimens Rescued` | Descending | Optional | `37 / 50 Rescued` | Unique rescued specimen IDs (`SP-001`..`SP-050`). Releasing the same chamber twice never inflates the score. |
| 02 | `Enemies Neutralized` | Descending | Optional | `126 Neutralized` | `Defeated (blasts / rogue robot zap) + Disabled (cameras, drones, lasers, breakers, robots powered down) + Hijacked (VOLT-MK3 possessed)`. Deduplicated per entity ID per run. Bypassed threats are tracked separately in Personal Stats. |
| 03 | `Ghost Performance` | Descending | Optional | `8 Rooms Undetected` | Unique rooms completed with zero stealth breach alerts (light exposure death, laser trip, camera/drone lock alarm, or guard/robot/heavy entering `ALERT`). |

*(Chapter 1: Area 1051 currently contains 8 playable rooms and 8 playable specimen chambers `SP-001`–`SP-008`, with all 50 registry entries `SP-001`–`SP-050` pre-cataloged across future facility chapters.)*

---

## 3. Create the 7 Trophies (`Dashboard → Game API → Trophies`)

Upload the matching 256×256 PNG icons from `docs/gamejolt/`:

| Local Key | Trophy Title | Tier | Secret? | Description | Icon File |
|---|---|---|---|---|---|
| `first_contact` | `First Contact` | Bronze | No | Rescue your first specimen. | `docs/gamejolt/trophy_first_contact.png` |
| `liberator` | `Liberator` | Silver | No | Rescue 10 specimens. | `docs/gamejolt/trophy_liberator.png` |
| `species_guardian` | `Species Guardian` | Gold | No | Rescue 25 specimens. | `docs/gamejolt/trophy_species_guardian.png` |
| `great_escape` | `The Great Escape` | Platinum | No | Rescue all 50 specimens. | `docs/gamejolt/trophy_great_escape.png` |
| `unusual_biology` | `Unusual Biology` | Silver | **Yes** | Rescue an anomalous secret specimen (`SP-004` or `SP-005`). | `docs/gamejolt/trophy_unusual_biology.png` |
| `phantom_subject` | `Phantom Subject` | Gold | **Yes** | Complete all 8 rooms of Area 1051 without detection. | `docs/gamejolt/trophy_phantom_subject.png` |
| `machine_whisperer` | `Machine Whisperer` | Silver | **Yes** | Hijack a VOLT-MK3 and bypass 3 threats alive in one escape. | `docs/gamejolt/trophy_machine_whisperer.png` |

---

## 4. Cloud Data Storage Schema (`Game API → Data Store`)

- **Scope:** User-scoped (requires player `username` + `user_token`)
- **Key:** `the_unseen_progress_v1`
- **Format:** JSON (automatically union-merged with local progress on sign-in so rescues and trophies are never lost or double-counted):
  - `schema`, `encountered[]`, `rescued[]`, `reEncountered[]`, `trophies[]`, `ghostRooms[]`, `clearedRooms[]`, `totalDefeated`, `totalDisabled`, `totalHijacked`, `totalBypassed`, `totalDetections`, `bestGhostRunRooms`, `runsCompleted`

---

## 5. Wiring Your New Game Jolt IDs into the Android Build

Once you create the game on Game Jolt, you have two easy options:

### Option A — Bake into Your Release APK (Recommended for Distribution)
1. Copy `gamejolt.local.properties.example` to `gamejolt.local.properties` (this file is already gitignored!).
2. Fill in your numeric `game_id`, `private_key`, 3 `table_*_id` values, and 7 `trophy_*` IDs from the Game Jolt dashboard.
3. Rebuild the APK using `.\.build.ps1`.
4. Players then only need to open **GAME JOLT → Sign In / Setup** inside the game and enter their Game Jolt **Username** and **Game Token**!

### Option B — Configure Live Inside the App
Open **Main Menu → GAME JOLT → SIGN IN / SETUP**, paste all IDs plus your Username and Game Token, and tap **Save & Sync**.

---

## 6. Visual Assets Ready to Upload (`docs/gamejolt/`)

- **Game Thumbnail:** `docs/gamejolt/thumbnail_1280x720.png`
- **Header Banner:** `docs/gamejolt/header_1200x400.png`
- **Trophy Icons (7):** `docs/gamejolt/trophy_*.png`
- **Screenshots:** `docs/gamejolt/screen_*.png` (captured directly from the live build on Android)
- **Android Build APK:** `app/build/outputs/apk/release/app-release.apk`
