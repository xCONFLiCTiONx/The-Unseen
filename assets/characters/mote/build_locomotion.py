import bpy
import math
import os
from mathutils import Vector

OUT_DIR = r"E:\Burrowbound\assets\characters\mote"
BLEND_IN = os.path.join(OUT_DIR, "mote.blend")
BLEND_OUT = os.path.join(OUT_DIR, "mote_locomotion.blend")


def parent_keep_world(child, parent):
    child.parent = parent
    child.matrix_parent_inverse = parent.matrix_world.inverted()


def clear_all_animation(objs):
    for o in objs:
        if o and o.animation_data:
            o.animation_data_clear()


def key(obj, prop, frame, val):
    setattr(obj, prop, val)
    obj.keyframe_insert(data_path=prop, frame=frame)


def setup_rig_pivots():
    """Ensure both legs and both arms have clean hip/shoulder/elbow pivots for walking & 4-limb landing."""
    body = bpy.data.objects["Mote_Body"]
    col_mote = bpy.data.collections["Mote"]

    # Create a Master Root empty at log surface center so Mote can move/turn cleanly in world space
    root = bpy.data.objects.new("Mote_Root", None)
    root.location = (0.0, 0.03, -0.45)
    col_mote.objects.link(root)
    parent_keep_world(body, root)

    # Create Hip Pivots for Left (+X) and Right (-X) legs
    leg_pivots = {}
    for side, sx in (("L", 0.22), ("R", -0.22)):
        piv = bpy.data.objects.new(f"Leg_{side}_Hip", None)
        piv.location = (sx, -0.06, -0.32)
        col_mote.objects.link(piv)
        parent_keep_world(piv, body)

        thigh = bpy.data.objects.get(f"Mote_Thigh_{side}")
        foot = bpy.data.objects.get(f"Mote_Foot_{side}")
        if thigh:
            parent_keep_world(thigh, piv)
        if foot:
            parent_keep_world(foot, piv)
        leg_pivots[side] = piv

    # Grab existing arm pivots & parts
    arm_l_shoulder = bpy.data.objects["Arm_L_Shoulder"]
    arm_l_elbow = bpy.data.objects["Arm_L_Elbow"]
    arm_r_shoulder = bpy.data.objects["Arm_R_Pivot"]

    # Reset transforms to neutral resting pose
    bpy.context.scene.frame_set(1)
    objs = [
        root, body,
        bpy.data.objects["Mote_Head"],
        bpy.data.objects["Mote_Ear_L"],
        bpy.data.objects["Mote_Ear_R"],
        bpy.data.objects["Mote_Wing_L"],
        bpy.data.objects["Mote_Wing_R"],
        bpy.data.objects["Mote_Eyelid_L"],
        bpy.data.objects["Mote_Eyelid_R"],
        bpy.data.objects["Mote_CrownTuft"],
        arm_l_shoulder, arm_l_elbow, arm_r_shoulder,
        leg_pivots["L"], leg_pivots["R"],
        bpy.data.objects["Companion_Moth"],
    ]
    clear_all_animation(objs)

    # Pull camera back slightly for side-scrolling walk/jump framing
    cam = bpy.data.objects["Hero_Camera"]
    cam.location = (0.0, -3.75, 0.08)
    cam.data.dof.focus_distance = 3.75

    return {
        "root": root,
        "body": body,
        "head": bpy.data.objects["Mote_Head"],
        "ear_l": bpy.data.objects["Mote_Ear_L"],
        "ear_r": bpy.data.objects["Mote_Ear_R"],
        "wing_l": bpy.data.objects["Mote_Wing_L"],
        "wing_r": bpy.data.objects["Mote_Wing_R"],
        "lid_l": bpy.data.objects["Mote_Eyelid_L"],
        "lid_r": bpy.data.objects["Mote_Eyelid_R"],
        "tuft": bpy.data.objects["Mote_CrownTuft"],
        "arm_l": arm_l_shoulder,
        "elbow_l": arm_l_elbow,
        "arm_r": arm_r_shoulder,
        "leg_l": leg_pivots["L"],
        "leg_r": leg_pivots["R"],
        "moth": bpy.data.objects["Companion_Moth"],
        "all": objs,
    }


def reset_neutral(r):
    r["root"].location = (0.0, 0.03, -0.45)
    r["root"].rotation_euler = (0.0, 0.0, 0.0)
    r["body"].location = (0.0, 0.0, 0.23)
    r["body"].rotation_euler = (0.0, 0.0, 0.0)
    r["body"].scale = (0.98, 0.86, 0.96)
    r["head"].rotation_euler = (0.0, 0.0, 0.0)
    r["ear_l"].rotation_euler = (0.0, 0.0, 0.0)
    r["ear_r"].rotation_euler = (0.0, 0.0, 0.0)
    r["wing_l"].rotation_euler = (0.0, 0.0, 0.0)
    r["wing_r"].rotation_euler = (0.0, 0.0, 0.0)
    r["lid_l"].rotation_euler = (math.radians(-48), 0.0, 0.0)
    r["lid_r"].rotation_euler = (math.radians(-48), 0.0, 0.0)
    r["tuft"].rotation_euler = (0.0, 0.0, 0.0)
    r["arm_l"].rotation_euler = (0.0, 0.0, 0.0)
    r["elbow_l"].rotation_euler = (0.0, 0.0, 0.0)
    r["arm_r"].rotation_euler = (0.0, 0.0, 0.0)
    r["leg_l"].rotation_euler = (0.0, 0.0, 0.0)
    r["leg_r"].rotation_euler = (0.0, 0.0, 0.0)


def configure_render(video_path, frame_start, frame_end):
    scene = bpy.context.scene
    scene.frame_start = frame_start
    scene.frame_end = frame_end
    scene.render.fps = 24
    scene.render.engine = 'CYCLES'
    scene.cycles.device = 'GPU'
    scene.cycles.samples = 16
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 3
    scene.render.resolution_x = 512
    scene.render.resolution_y = 512
    scene.render.resolution_percentage = 100
    scene.render.image_settings.media_type = 'VIDEO'
    scene.render.ffmpeg.format = 'MPEG4'
    scene.render.ffmpeg.codec = 'H264'
    scene.render.ffmpeg.constant_rate_factor = 'HIGH'
    scene.render.filepath = video_path


def animate_walk(r, direction="RIGHT"):
    """
    36-frame (1.5s @ 24fps) expressive side-scrolling walk along the mossy log.
    direction: 'RIGHT' (+X) or 'LEFT' (-X).
    """
    clear_all_animation(r["all"])
    reset_neutral(r)

    sign = 1.0 if direction == "RIGHT" else -1.0
    # 3/4 side-scroller profile facing right (+X -> yaw +68 deg) or left (-X -> yaw -68 deg)
    yaw = math.radians(68.0 * sign)
    start_x = -0.78 * sign
    end_x = 0.78 * sign

    frames = 36
    # 3 full stride steps across 36 frames (12 frames per step)
    for f in range(1, frames + 1, 3):
        t = (f - 1) / (frames - 1)
        phase = t * math.pi * 6.0  # 3 full cycles

        x = start_x + (end_x - start_x) * t
        # Double-frequency vertical bounce on each footstep
        bob_z = abs(math.sin(phase)) * 0.055
        # Subtle side-to-side waddle roll
        waddle_roll = math.sin(phase) * math.radians(6.5)

        key(r["root"], "location", f, (x, 0.03, -0.45 + bob_z))
        key(r["root"], "rotation_euler", f, (math.radians(-6.0), waddle_roll, yaw))

        # Alternating leg stride (X rotation swings leg forward/back in Mote's local -Y forward space)
        stride_l = math.sin(phase) * math.radians(34.0)
        stride_r = -math.sin(phase) * math.radians(34.0)
        key(r["leg_l"], "rotation_euler", f, (stride_l, 0.0, 0.0))
        key(r["leg_r"], "rotation_euler", f, (stride_r, 0.0, 0.0))

        # Opposite arm swing for natural balance
        arm_l_swing = -math.sin(phase) * math.radians(28.0)
        arm_r_swing = math.sin(phase) * math.radians(28.0)
        key(r["arm_l"], "rotation_euler", f, (arm_l_swing, math.radians(-10), 0.0))
        key(r["arm_r"], "rotation_euler", f, (arm_r_swing, math.radians(10), 0.0))

        # Head curiosity nod & follow-through
        head_pitch = math.radians(-5.0) + math.cos(phase * 2.0) * math.radians(4.0)
        key(r["head"], "rotation_euler", f, (head_pitch, -waddle_roll * 0.6, math.radians(-8.0 * sign)))

        # Translucent ears & crown tuft bounce with lag
        ear_bounce = math.sin(phase * 2.0 - 0.7) * math.radians(9.0)
        key(r["ear_l"], "rotation_euler", f, (0.0, ear_bounce, math.radians(8.0)))
        key(r["ear_r"], "rotation_euler", f, (0.0, -ear_bounce, math.radians(-8.0)))
        key(r["tuft"], "rotation_euler", f, (ear_bounce * 1.3, 0.0, 0.0))

        # Back winglets subtle rhythm
        wing_fl = math.sin(phase * 2.0) * math.radians(8.0)
        key(r["wing_l"], "rotation_euler", f, (0.0, -wing_fl, 0.0))
        key(r["wing_r"], "rotation_euler", f, (0.0, wing_fl, 0.0))

        # Companion moth gentle hover
        key(r["moth"], "location", f, (-0.86, -0.22, -0.14 + math.sin(t * math.pi * 2.0) * 0.035))

    # Natural blink mid-walk (frames 16-22)
    for lid in (r["lid_l"], r["lid_r"]):
        for f, ang in [(1, -48), (16, -48), (19, 16), (22, -48), (36, -48)]:
            key(lid, "rotation_euler", f, (math.radians(ang), 0.0, 0.0))


def animate_jump_soft_landing(r):
    """
    60-frame (2.5s @ 24fps) jump with a detailed 4-limb cushioned soft landing!
    Mote faces 3/4 right, crouches low, springs into the air, spots the log,
    extends ALL 4 LIMBS downward, catches himself softly on hands + feet to absorb
    the fall without getting hurt, then gently pushes back up into a relaxed crouch.
    """
    clear_all_animation(r["all"])
    reset_neutral(r)

    yaw = math.radians(42.0)  # 3/4 hero angle so all 4 limbs read crystal-clear!

    # Keyframe schedule:
    # 1: Resting upright
    # 10: Deep anticipation crouch
    # 16: Launch / takeoff stretch
    # 25: Apex / airborne tuck & winglet flutter
    # 34: Descent — extending all 4 limbs toward the log!
    # 39: Touchdown — hands & feet contact the log!
    # 44: Deep 4-limb cushioned impact absorption (elbows/knees bent, torso low, ears flop forward)
    # 52: Gentle push-up recovery
    # 60: Settled back into cozy resting pose

    root_keys = [
        (1,  (-0.35, 0.03, -0.45), (0.0, 0.0, yaw)),
        (10, (-0.35, 0.03, -0.54), (math.radians(-16), 0.0, yaw)),   # crouch down
        (16, (-0.22, 0.03, -0.18), (math.radians(14), 0.0, yaw)),    # spring upward!
        (25, (0.02,  0.03,  0.22), (math.radians(4), 0.0, yaw)),     # apex hang
        (34, (0.24,  0.03, -0.10), (math.radians(-22), 0.0, yaw)),   # reaching down for landing
        (39, (0.34,  0.03, -0.42), (math.radians(-28), 0.0, yaw)),   # 4-limb contact!
        (44, (0.38,  0.03, -0.57), (math.radians(-34), 0.0, yaw)),   # deep cushioned squash!
        (52, (0.38,  0.03, -0.48), (math.radians(-10), 0.0, yaw)),   # gentle push-up
        (60, (0.38,  0.03, -0.45), (0.0, 0.0, yaw)),                 # settled
    ]
    for f, loc, rot in root_keys:
        key(r["root"], "location", f, loc)
        key(r["root"], "rotation_euler", f, rot)

    # Subtle squash & stretch on torso for weight and softness
    scale_keys = [
        (1,  (0.98, 0.86, 0.96)),
        (10, (1.06, 0.92, 0.84)),  # coiled squash
        (16, (0.90, 0.82, 1.12)),  # takeoff stretch
        (25, (0.98, 0.86, 0.96)),  # apex neutral
        (39, (0.96, 0.86, 1.00)),  # contact
        (44, (1.08, 0.94, 0.82)),  # soft landing cushion squash!
        (52, (1.00, 0.88, 0.94)),
        (60, (0.98, 0.86, 0.96)),
    ]
    for f, sc in scale_keys:
        key(r["body"], "scale", f, sc)

    # Arms: pull back on crouch -> reach up on launch -> EXTEND FORWARD/DOWN on descent -> PLANT & BEND to cushion fall!
    arm_l_keys = [
        (1,  (0.0, 0.0, 0.0)),
        (10, (math.radians(32),  math.radians(-18), 0.0)),  # pull back
        (16, (math.radians(-55), math.radians(-22), 0.0)),  # reach up/forward
        (25, (math.radians(-42), math.radians(-15), 0.0)),  # air balance
        (34, (math.radians(-78), math.radians(-8),  0.0)),  # extend down to catch!
        (39, (math.radians(-85), math.radians(-12), 0.0)),  # hands plant on log!
        (44, (math.radians(-62), math.radians(-38), 0.0)),  # elbows flare/bend to cushion!
        (52, (math.radians(-28), math.radians(-14), 0.0)),  # push back up
        (60, (0.0, 0.0, 0.0)),
    ]
    arm_r_keys = [
        (1,  (0.0, 0.0, 0.0)),
        (10, (math.radians(32),  math.radians(18), 0.0)),
        (16, (math.radians(-55), math.radians(22), 0.0)),
        (25, (math.radians(-42), math.radians(15), 0.0)),
        (34, (math.radians(-78), math.radians(8),  0.0)),
        (39, (math.radians(-85), math.radians(12), 0.0)),
        (44, (math.radians(-62), math.radians(38), 0.0)),
        (52, (math.radians(-28), math.radians(14), 0.0)),
        (60, (0.0, 0.0, 0.0)),
    ]
    for f, rot in arm_l_keys:
        key(r["arm_l"], "rotation_euler", f, rot)
    for f, rot in arm_r_keys:
        key(r["arm_r"], "rotation_euler", f, rot)

    # Legs: compress on crouch -> extend on launch -> tuck at apex -> reach down -> bend to absorb landing!
    leg_keys = [
        (1,  0.0),
        (10, -28.0),   # coiled
        (16,  35.0),   # pushed off
        (25, -32.0),   # cute airborne tuck
        (34,  18.0),   # extending feet to meet log
        (39,  12.0),   # feet touch down with hands
        (44, -36.0),   # deep cushioned knee bend!
        (52, -12.0),
        (60,   0.0),
    ]
    for f, deg in leg_keys:
        key(r["leg_l"], "rotation_euler", f, (math.radians(deg), 0.0, 0.0))
        key(r["leg_r"], "rotation_euler", f, (math.radians(deg), 0.0, 0.0))

    # Head: looks up on takeoff, spots the log on descent, dips softly on impact
    head_keys = [
        (1,  (0.0, 0.0, 0.0)),
        (10, (math.radians(14), 0.0, 0.0)),    # looking up at target
        (16, (math.radians(18), 0.0, 0.0)),
        (25, (math.radians(-8), 0.0, 0.0)),    # spotting the landing
        (34, (math.radians(-16), 0.0, 0.0)),
        (44, (math.radians(-10), 0.0, 0.0)),   # cushioned head dip
        (52, (math.radians(4), 0.0, 0.0)),
        (60, (0.0, 0.0, 0.0)),
    ]
    for f, rot in head_keys:
        key(r["head"], "rotation_euler", f, rot)

    # Ears & Crown Tuft: pin back in air, flop forward softly on landing!
    ear_keys = [
        (1,  0.0),
        (10, -10.0),
        (16, -24.0),   # stream back on launch
        (25, -14.0),
        (34,  12.0),   # trail up during fall
        (44,  26.0),   # soft forward flop on landing!
        (52,  6.0),
        (60,  0.0),
    ]
    for f, deg in ear_keys:
        rad = math.radians(deg)
        key(r["ear_l"], "rotation_euler", f, (rad * 0.5, rad, -rad * 0.4))
        key(r["ear_r"], "rotation_euler", f, (rad * 0.5, -rad, rad * 0.4))
        key(r["tuft"], "rotation_euler", f, (rad * 1.1, 0.0, 0.0))

    # Back Winglets: rapid happy flutter in mid-air + braking flare on landing!
    for f, fl in [(1, 0), (10, -10), (16, 26), (20, -8), (24, 28), (28, -8), (32, 24), (39, 32), (46, 8), (60, 0)]:
        key(r["wing_l"], "rotation_euler", f, (0.0, math.radians(-fl), 0.0))
        key(r["wing_r"], "rotation_euler", f, (0.0, math.radians(fl), 0.0))

    # Focused eyes during jump + relieved blink after soft landing (frames 51-57)
    for lid in (r["lid_l"], r["lid_r"]):
        for f, ang in [(1, -48), (40, -48), (44, -22), (51, -48), (54, 18), (57, -48), (60, -48)]:
            key(lid, "rotation_euler", f, (math.radians(ang), 0.0, 0.0))

    # Companion moth watches Mote jump
    for f, dz in [(1, -0.14), (25, -0.04), (44, -0.16), (60, -0.14)]:
        key(r["moth"], "location", f, (-0.86, -0.22, dz))


def main():
    bpy.ops.wm.open_mainfile(filepath=BLEND_IN)
    r = setup_rig_pivots()

    # 1. Walk Right
    animate_walk(r, direction="RIGHT")
    walk_r_path = os.path.join(OUT_DIR, "mote_walk_right.mp4")
    configure_render(walk_r_path, 1, 36)
    bpy.ops.render.render(animation=True)
    print(f"Rendered {walk_r_path}")

    # 2. Walk Left
    animate_walk(r, direction="LEFT")
    walk_l_path = os.path.join(OUT_DIR, "mote_walk_left.mp4")
    configure_render(walk_l_path, 1, 36)
    bpy.ops.render.render(animation=True)
    print(f"Rendered {walk_l_path}")

    # 3. Jump with 4-Limb Cushioned Soft Landing
    animate_jump_soft_landing(r)
    jump_path = os.path.join(OUT_DIR, "mote_jump_soft_landing.mp4")
    configure_render(jump_path, 1, 60)
    bpy.ops.render.render(animation=True)
    print(f"Rendered {jump_path}")

    # Save locomotion blend file
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_OUT)
    print(f"Saved {BLEND_OUT}")


if __name__ == "__main__":
    main()
