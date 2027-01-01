# Burrowbound — Project & Character Outline

## 1. High-Level Vision
**Burrowbound** is a silent, atmospheric 2.5D side-scrolling puzzle-platformer built for **Android**, drawing inspiration from *LIMBO*, *Inside*, and *Little Nightmares 1 & 2*.

- **Platform**: Android (touch-first, responsive controls + optional controller support).
- **Narrative Style**: **Completely silent** — no dialogue, no text exposition. Story, danger, and companionship are told purely through animation, posture, eye contact, lighting, and environmental audio.
- **Movement Philosophy**: **Free Bidirectional Exploration** — players can walk, crouch, climb, and backtrack freely (never locked into a one-way forced-forward runner). Backtracking rewards curiosity, puzzle-solving, and returning to earlier paths with new awareness.

---

## 2. Main Character: **Mote**
> *A tiny speck of warmth and curiosity navigating a vast, shadowy subterranean world.*

### Visual Identity (Faithful to Concept Art)
- **Silhouette**: Compact, round-headed subterranean creature (~35–40 cm tall) with oversized translucent finned ears and a hunched, expressive posture.
- **Fur & Color Palette**:
  - Soft, tufted **slate-teal / misty blue-grey fur** (`#5C8694` base, `#3A5560` shadow roots, warm `#F2D29B` sunlit rim highlights).
  - **Glowing mint-green bioluminescent scales/speckles** cascading down the forehead bridge between the eyes.
- **Face & Expression**:
  - Huge, glossy, dark-navy/black eyes with warm taupe-brown eyelids and crisp twin specular highlights — Mote's primary vehicle for silent emotion.
  - Small flat button nose with twin nostrils and a shy, slightly downturned resting mouth that shifts subtly during curiosity, fear, or warmth.
- **Signature Details**:
  - **Golden Wispy Crown Tuft**: 3–4 delicate, curling golden-cream hair strands sprouting from the crown of the head (secondary physics/bounce!).
  - **Translucent Finned Ears**: Large, wide, webbed bat/axolotl-like ears with subsurface amber/peach backlight glow and tiny pale speckles.
  - **Shoulder Winglets**: Small translucent fin-like back winglets that flutter when Mote jumps, lands, or gets startled.
  - **Hands & Feet**: Four-fingered hands and four-toed feet with tiny curved claws for gripping mossy logs, ledges, and roots.
- **Companion Detail**: A tiny glowing-eyed cave moth/sprite that occasionally perches nearby and guides attention without words.

---

## 3. World & Visual Direction
Matching the mood of the concept art:
- **Foreground**: Dark, weathered mossy logs, wet pebbles, curled broad leaves, and silhouettes framing the camera (*Little Nightmares* depth).
- **Midground (Playable Plane)**: Tactile subterranean ledges, root bridges, damp stone caverns, and interactive puzzle elements.
- **Background**: Deep layered cave stalactites, swaying tall subterranean reeds/grass, misty depth fog, and dramatic **two-tone lighting**:
  - **Cool Teal Overhead Light Shafts** filtering down from cracks far above.
  - **Warm Golden-Amber Rim & Ground Glow** illuminating Mote's ears, fur edges, and nearby foliage.

---

## 4. Development Roadmap
### Phase 1: Hero Character & Demo (Current)
- [x] Establish project outline and character identity (**Mote**).
- [ ] Sculpt, shade, and groom **Mote** in Blender to match the concept art.
- [ ] Build the atmospheric cave log diorama, lighting, volumetric mist, and shaders.
- [ ] Rig Mote (head, ears, crown tuft, torso, arms/hands, legs, winglets, eyes/eyelids) and animate a **friendly greeting wave** (idle breathing, ear twitch, blink, head tilt, and wave).
- [ ] Render a high-quality demo preview + animation clip.

### Phase 2: Game-Ready Export & Android Prototype
- [ ] Retopologize / bake textures (albedo, normal, roughness, subsurface/emission masks) and export lightweight GLB/FBX for mobile real-time rendering.
- [ ] Set up the Android 2.5D engine project (Godot 4 / Unity — TBD based on preference).
- [ ] Implement bidirectional side-scroller movement (walk left/right, run, crouch, jump, ledge-grab) with smooth camera look-ahead in both directions.

### Phase 3: Vertical Slice (Chapter 1: *The Mossy Hollow*)
- [ ] Build the first playable subterranean sequence with parallax cave layers, volumetric-style light shafts, and ambient cave audio.
- [ ] Add Mote's first environmental puzzle (requiring backtracking/exploration) and the cave-moth companion interaction.
- [ ] Optimize for 60 FPS on Android with touch controls and haptic feedback.
