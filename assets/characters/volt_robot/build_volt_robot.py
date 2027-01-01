"""
THE UNSEEN (AREA 1051) — VOLT-MK3 ARC AUTOMATON ("VOLT ROBOT")
Industrial bipedal security robot that patrols corridors back and forth and
electrocutes intruders with a twin-prong Tesla Arc Emitter.
Possessable by the alien via bio-electric neural link!
"""
import bpy
import json
import math
import os
import sys
from mathutils import Vector

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO_ROOT, "tools"))
from blender_common import (
    clear_scene, get_col, link_obj, configure_cycles,
    make_pbr_material, make_emissive_material,
    add_box, add_cyl, add_sphere, add_cable, add_cone,
    setup_studio_lighting, bind_rigid, bake_sprite_atlas
)

CHAR_DIR = os.path.join(REPO_ROOT, "assets", "characters", "volt_robot")
SPRITE_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sprites")
TMP_FRAMES = os.path.join(CHAR_DIR, "_tmp_frames")
os.makedirs(CHAR_DIR, exist_ok=True)
os.makedirs(SPRITE_DIR, exist_ok=True)

BLEND_PATH = os.path.join(CHAR_DIR, "volt_robot.blend")
PREVIEW_SIDE = os.path.join(CHAR_DIR, "preview_volt_side.png")
PREVIEW_34 = os.path.join(CHAR_DIR, "preview_volt_34.png")
ALBEDO_ATLAS = os.path.join(SPRITE_DIR, "volt_robot_albedo.png")
NORMAL_ATLAS = os.path.join(SPRITE_DIR, "volt_robot_normal.png")
EMISSIVE_ATLAS = os.path.join(SPRITE_DIR, "volt_robot_emissive.png")
SHEET_JSON = os.path.join(SPRITE_DIR, "volt_robot_sheet.json")

FRAME_W = 256
FRAME_H = 320
COLS = 8
ROWS = 4  # 32 frames -> 2048x1280


def build_volt_robot(col):
    mat_chassis = make_pbr_material(
        "Volt_Chassis", (0.14, 0.17, 0.21), (0.30, 0.35, 0.40),
        rough=0.38, metal=0.72, noise_scale=16.0, bump_strength=0.18
    )
    mat_dark = make_pbr_material(
        "Volt_DarkJoint", (0.06, 0.07, 0.09), (0.14, 0.16, 0.19),
        rough=0.34, metal=0.86, noise_scale=20.0, bump_strength=0.12
    )
    mat_haz = make_pbr_material(
        "Volt_HazOrange", (0.58, 0.30, 0.07), (0.82, 0.46, 0.10),
        rough=0.48, metal=0.22, noise_scale=14.0, bump_strength=0.16
    )
    mat_copper = make_pbr_material(
        "Volt_Copper", (0.56, 0.26, 0.12), (0.78, 0.40, 0.18),
        rough=0.28, metal=0.92, noise_scale=22.0, bump_strength=0.10
    )
    mat_ceramic = make_pbr_material(
        "Volt_Ceramic", (0.48, 0.52, 0.56), (0.68, 0.72, 0.76),
        rough=0.24, metal=0.05, noise_scale=18.0, bump_strength=0.08
    )
    mat_visor = make_emissive_material("Volt_VisorCyan", (0.20, 0.90, 1.0), strength=4.2)
    mat_core = make_emissive_material("Volt_ArcCore", (0.45, 0.95, 1.0), strength=4.8)
    mat_led = make_emissive_material("Volt_RearLED", (1.0, 0.52, 0.10), strength=3.2)

    # --- Pelvis & Hip Frame ---
    pelvis_parts = [
        add_box(col, "PelvisBlock", (0.0, 0.0, 0.92), (0.34, 0.42, 0.20), bevel=0.03, mat=mat_dark),
        add_cyl(col, "HipAxle", (0.0, 0.0, 0.88), 0.075, 0.56, rot=(math.radians(90), 0, 0), mat=mat_chassis),
        add_box(col, "PelvisGuard", (0.14, 0.0, 0.94), (0.10, 0.30, 0.16), bevel=0.02, mat=mat_haz),
    ]

    # --- Armored Torso & Rear Battery Core ---
    torso_parts = [
        add_box(col, "TorsoCore", (0.02, 0.0, 1.24), (0.42, 0.50, 0.48), bevel=0.05, mat=mat_chassis),
        add_box(col, "ChestPlate", (0.20, 0.0, 1.28), (0.14, 0.40, 0.34), bevel=0.03, mat=mat_dark),
        add_box(col, "ChestHazBand", (0.25, 0.0, 1.15), (0.08, 0.38, 0.075), bevel=0.015, mat=mat_haz),
        add_box(col, "ShoulderTrimL", (0.04, 0.27, 1.42), (0.28, 0.12, 0.16), bevel=0.025, mat=mat_haz),
        add_box(col, "ShoulderTrimR", (0.04, -0.27, 1.42), (0.28, 0.12, 0.16), bevel=0.025, mat=mat_haz),
        # Rear high-voltage capacitor pack
        add_box(col, "BackPack", (-0.25, 0.0, 1.24), (0.22, 0.38, 0.42), bevel=0.035, mat=mat_dark),
        add_cyl(col, "BatteryCellL", (-0.29, 0.11, 1.28), 0.075, 0.38, mat=mat_copper),
        add_cyl(col, "BatteryCellR", (-0.29, -0.11, 1.28), 0.075, 0.38, mat=mat_copper),
        add_cyl(col, "RearPipe", (-0.20, 0.0, 1.50), 0.032, 0.28, rot=(0, math.radians(24), 0), mat=mat_chassis),
    ]
    core_bulb = add_sphere(col, "ChestCore", (0.265, 0.0, 1.32), 0.075, scale=(0.65, 1.15, 0.85), mat=mat_core)
    rear_led = add_sphere(col, "RearLED", (-0.365, 0.0, 1.38), 0.038, mat=mat_led)
    torso_parts += [core_bulb, rear_led]

    # --- Sensor Head Dome + Glowing Cyan Optic Visor + Twin Antennae ---
    head_parts = [
        add_cyl(col, "NeckRing", (0.06, 0.0, 1.52), 0.11, 0.12, mat=mat_dark),
        add_box(col, "HeadHousing", (0.10, 0.0, 1.69), (0.34, 0.36, 0.26), bevel=0.055, mat=mat_chassis),
        add_box(col, "HeadBrow", (0.23, 0.0, 1.77), (0.14, 0.32, 0.07), bevel=0.02, mat=mat_dark),
        add_cyl(col, "AntennaL", (-0.02, 0.14, 1.94), 0.014, 0.34, rot=(0, math.radians(-16), 0), mat=mat_dark),
        add_cyl(col, "AntennaR", (-0.04, -0.14, 1.89), 0.012, 0.24, rot=(0, math.radians(-22), 0), mat=mat_dark),
        add_box(col, "EarPodL", (0.04, 0.19, 1.69), (0.14, 0.07, 0.14), bevel=0.02, mat=mat_haz),
        add_box(col, "EarPodR", (0.04, -0.19, 1.69), (0.14, 0.07, 0.14), bevel=0.02, mat=mat_haz),
    ]
    visor = add_box(col, "OpticVisor", (0.265, 0.0, 1.69), (0.06, 0.28, 0.085), bevel=0.02, mat=mat_visor)
    ant_tip = add_sphere(col, "AntennaTip", (-0.07, 0.14, 2.11), 0.028, mat=mat_visor)
    head_parts += [visor, ant_tip]

    # --- Forward-Mounted Twin-Prong Tesla Arc Emitter Arm (Right/Camera side) ---
    arm_parts = [
        add_sphere(col, "ShoulderR", (0.08, -0.31, 1.33), 0.10, mat=mat_dark),
        add_box(col, "ArmStrut", (0.34, -0.28, 1.24), (0.50, 0.14, 0.16), bevel=0.025, mat=mat_chassis),
        add_box(col, "CoilBody", (0.58, -0.24, 1.24), (0.34, 0.22, 0.22), bevel=0.03, mat=mat_dark),
        # Copper induction coils around barrel
        add_cyl(col, "CoilRing1", (0.52, -0.24, 1.24), 0.125, 0.04, rot=(0, math.radians(90), 0), mat=mat_copper),
        add_cyl(col, "CoilRing2", (0.60, -0.24, 1.24), 0.125, 0.04, rot=(0, math.radians(90), 0), mat=mat_copper),
        add_cyl(col, "CoilRing3", (0.68, -0.24, 1.24), 0.115, 0.04, rot=(0, math.radians(90), 0), mat=mat_ceramic),
        # Twin forward Tesla prongs
        add_cone(col, "ProngTop", (0.86, -0.24, 1.31), 0.032, 0.010, 0.30, rot=(0, math.radians(90), 0), mat=mat_copper),
        add_cone(col, "ProngBot", (0.86, -0.24, 1.17), 0.032, 0.010, 0.30, rot=(0, math.radians(90), 0), mat=mat_copper),
        # Power cable looping from backpack to arc emitter
        add_cable(col, "ArcCable", [(-0.22, -0.22, 1.20), (-0.06, -0.35, 1.02), (0.28, -0.34, 1.08), (0.50, -0.28, 1.18)], radius=0.024, mat=mat_dark),
    ]
    prong_tip_top = add_sphere(col, "ArcTipTop", (1.00, -0.24, 1.31), 0.032, mat=mat_core)
    prong_tip_bot = add_sphere(col, "ArcTipBot", (1.00, -0.24, 1.17), 0.032, mat=mat_core)
    arc_orb = add_sphere(col, "ArcOrb", (0.89, -0.24, 1.24), 0.052, mat=mat_core)
    arm_parts += [prong_tip_top, prong_tip_bot, arc_orb]

    # --- Secondary Balance Stabilizer Arm (Left side) ---
    arm_l_parts = [
        add_sphere(col, "ShoulderL", (0.06, 0.31, 1.32), 0.095, mat=mat_dark),
        add_box(col, "ArmLStrut", (0.18, 0.31, 1.12), (0.15, 0.12, 0.42), bevel=0.02, mat=mat_chassis),
        add_box(col, "ArmLClaw", (0.26, 0.31, 0.89), (0.16, 0.10, 0.14), bevel=0.02, mat=mat_dark),
    ]

    # --- Articulated Bipedal Industrial Legs ---
    thigh_parts = {"L": [], "R": []}
    shin_parts = {"L": [], "R": []}
    foot_parts = {"L": [], "R": []}
    for sy, side in ((1, "L"), (-1, "R")):
        y = sy * 0.22
        thigh_parts[side] += [
            add_sphere(col, f"HipBall_{side}", (0.0, y, 0.88), 0.09, mat=mat_dark),
            add_box(col, f"Thigh_{side}", (0.02, y, 0.67), (0.16, 0.14, 0.38), bevel=0.025, mat=mat_chassis),
            add_cyl(col, f"ThighPiston_{side}", (-0.07, y, 0.66), 0.032, 0.34, mat=mat_copper),
        ]
        shin_parts[side] += [
            add_sphere(col, f"Knee_{side}", (0.05, y, 0.48), 0.082, mat=mat_dark),
            add_box(col, f"Shin_{side}", (0.01, y, 0.28), (0.14, 0.13, 0.38), bevel=0.022, mat=mat_chassis),
            add_box(col, f"ShinGuard_{side}", (0.09, y, 0.29), (0.06, 0.12, 0.24), bevel=0.015, mat=mat_haz),
        ]
        foot_parts[side] += [
            add_box(col, f"FootBase_{side}", (0.07, y, 0.055), (0.34, 0.18, 0.11), bevel=0.02, mat=mat_dark),
            add_box(col, f"ToeCap_{side}", (0.20, y, 0.055), (0.12, 0.16, 0.09), bevel=0.018, mat=mat_chassis),
        ]

    # --- Build Armature ---
    arm_data = bpy.data.armatures.new("Volt_Armature_Data")
    arm = bpy.data.objects.new("Volt_Armature", arm_data)
    link_obj(arm, col)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.mode_set(mode='EDIT')
    eb = arm_data.edit_bones

    def add_b(name, h, t, parent=None, conn=False):
        b = eb.new(name)
        b.head = Vector(h)
        b.tail = Vector(t)
        b.align_roll(Vector((0, -1, 0)))
        if parent:
            b.parent = parent
            b.use_connect = conn
        return b

    root = add_b("Root", (0, 0, 0), (0.2, 0, 0))
    pelvis = add_b("Pelvis", (0, 0, 0.92), (0.02, 0, 1.12), root, False)
    torso = add_b("Torso", (0.02, 0, 1.12), (0.06, 0, 1.50), pelvis, True)
    add_b("Head", (0.06, 0, 1.50), (0.08, 0, 1.90), torso, True)
    add_b("ArcArm", (0.08, -0.26, 1.33), (0.92, -0.24, 1.24), torso, False)
    add_b("ArmL", (0.06, 0.31, 1.32), (0.26, 0.31, 0.90), torso, False)

    for sy, side in ((1, "L"), (-1, "R")):
        y = sy * 0.22
        th = add_b(f"Thigh.{side}", (0.0, y, 0.88), (0.05, y, 0.48), pelvis, False)
        sn = add_b(f"Shin.{side}", (0.05, y, 0.48), (0.0, y, 0.11), th, True)
        add_b(f"Foot.{side}", (0.0, y, 0.11), (0.20, y, 0.04), sn, True)

    bpy.ops.object.mode_set(mode='OBJECT')

    bind_rigid(arm, pelvis_parts, "Pelvis")
    bind_rigid(arm, torso_parts, "Torso")
    bind_rigid(arm, head_parts, "Head")
    bind_rigid(arm, arm_parts, "ArcArm")
    bind_rigid(arm, arm_l_parts, "ArmL")
    for side in ("L", "R"):
        bind_rigid(arm, thigh_parts[side], f"Thigh.{side}")
        bind_rigid(arm, shin_parts[side], f"Shin.{side}")
        bind_rigid(arm, foot_parts[side], f"Foot.{side}")

    emissive_parts = [core_bulb, rear_led, visor, ant_tip, prong_tip_top, prong_tip_bot, arc_orb]
    all_meshes = (
        pelvis_parts + torso_parts + head_parts + arm_parts + arm_l_parts
        + thigh_parts["L"] + thigh_parts["R"]
        + shin_parts["L"] + shin_parts["R"]
        + foot_parts["L"] + foot_parts["R"]
    )
    return arm, all_meshes, emissive_parts


CLIPS = [
    ("idle_scan",     0, 6,  6, True,  []),
    ("patrol_walk",   6, 8, 10, True,  [2, 6]),
    ("suspicious",   14, 6,  8, True,  []),
    ("alert_run",    20, 6, 12, True,  [1, 4]),
    ("electrocute",  26, 3, 10, False, []),
    ("short_circuit",29, 3,  6, False, []),
]


def set_pitch(arm, name, deg_ccw):
    pb = arm.pose.bones.get(name)
    if pb:
        pb.rotation_mode = 'XYZ'
        pb.rotation_euler = (0.0, 0.0, math.radians(deg_ccw))


def move_bone_w(arm, name, world_delta):
    pb = arm.pose.bones.get(name)
    if pb:
        pb.location = pb.bone.matrix_local.to_3x3().inverted() @ Vector(world_delta)


def apply_pose(arm, clip, t):
    for pb in arm.pose.bones:
        pb.rotation_mode = 'XYZ'
        pb.rotation_euler = (0, 0, 0)
        pb.location = (0, 0, 0)
    p = t * 2.0 * math.pi
    s = math.sin(p)
    c = math.cos(p)

    if clip == "idle_scan":
        move_bone_w(arm, "Pelvis", (0, 0, s * 0.015))
        set_pitch(arm, "Head", s * 8)
        set_pitch(arm, "ArcArm", s * 6 - 2)
        set_pitch(arm, "ArmL", -s * 5)
    elif clip == "patrol_walk":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.032 - 0.020))
        set_pitch(arm, "Torso", -5)
        set_pitch(arm, "ArcArm", s * 4 - 2)
        set_pitch(arm, "ArmL", -s * 14)
        set_pitch(arm, "Thigh.L", s * 25)
        set_pitch(arm, "Shin.L", -max(0, -c) * 24)
        set_pitch(arm, "Thigh.R", -s * 25)
        set_pitch(arm, "Shin.R", -max(0, c) * 24)
    elif clip == "suspicious":
        set_pitch(arm, "Torso", -8)
        set_pitch(arm, "Head", s * 14)
        set_pitch(arm, "ArcArm", s * 12 - 4)
    elif clip == "alert_run":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.045 - 0.030))
        set_pitch(arm, "Torso", -12)
        set_pitch(arm, "ArcArm", 5 + s * 4)
        set_pitch(arm, "ArmL", -s * 24)
        set_pitch(arm, "Thigh.L", s * 34)
        set_pitch(arm, "Shin.L", -max(0, -c) * 32)
        set_pitch(arm, "Thigh.R", -s * 34)
        set_pitch(arm, "Shin.R", -max(0, c) * 32)
    elif clip == "electrocute":
        thrust = math.sin(min(1.0, t * 1.4) * math.pi * 0.5)
        set_pitch(arm, "Torso", -10 * thrust)
        set_pitch(arm, "ArcArm", 6 * thrust)
        move_bone_w(arm, "ArcArm", (0.14 * thrust, 0, 0))
        set_pitch(arm, "Thigh.L", 16 * thrust)
        set_pitch(arm, "Thigh.R", -14 * thrust)
    elif clip == "short_circuit":
        k = min(1.0, t * 1.2)
        move_bone_w(arm, "Pelvis", (0, 0, -0.46 * k))
        set_pitch(arm, "Torso", 28 * k + (5 if t < 0.7 else 0) * math.sin(t * 25.0))
        set_pitch(arm, "Head", 22 * k)
        set_pitch(arm, "ArcArm", -36 * k)
        set_pitch(arm, "Thigh.L", 46 * k)
        set_pitch(arm, "Shin.L", -82 * k)
        set_pitch(arm, "Thigh.R", -28 * k)
        set_pitch(arm, "Shin.R", -68 * k)
    bpy.context.view_layer.update()


def main():
    clear_scene()
    scene = bpy.context.scene
    col_char = get_col("VoltRobot")
    col_cam = get_col("CamLights")

    arm, meshes, emissive_parts = build_volt_robot(col_char)
    setup_studio_lighting(col_cam, target=(0.24, 0.0, 1.02), dist=3.8, energy_scale=1.35)

    cam_d = bpy.data.cameras.new("Ortho_Side")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = 2.68
    cam_d.sensor_fit = 'VERTICAL'
    cam = bpy.data.objects.new("Ortho_Side", cam_d)
    cam.location = Vector((0.26, -4.4, 1.05))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col_cam)

    cam34_d = bpy.data.cameras.new("Persp_34")
    cam34_d.lens = 52.0
    cam34 = bpy.data.objects.new("Persp_34", cam34_d)
    cam34.location = Vector((2.2, -2.7, 1.48))
    cam34.rotation_euler = (Vector((0.20, 0.0, 1.02)) - cam34.location).to_track_quat('-Z', 'Y').to_euler()
    link_obj(cam34, col_cam)

    scene.camera = cam
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)

    configure_cycles(scene, samples=16, res_x=384, res_y=480, transparent=False, denoise=True)
    scene.view_settings.view_transform = 'AgX'
    apply_pose(arm, "patrol_walk", 0.25)
    scene.render.filepath = PREVIEW_SIDE
    bpy.ops.render.render(write_still=True)

    scene.camera = cam34
    apply_pose(arm, "electrocute", 0.7)
    scene.render.filepath = PREVIEW_34
    bpy.ops.render.render(write_still=True)

    scene.camera = cam
    bake_sprite_atlas(
        scene, arm, meshes, emissive_parts, CLIPS, apply_pose,
        COLS, ROWS, FRAME_W, FRAME_H, TMP_FRAMES,
        ALBEDO_ATLAS, NORMAL_ATLAS, EMISSIVE_ATLAS,
        albedo_samples=12,
    )

    meta = {
        "frameWidth": FRAME_W,
        "frameHeight": FRAME_H,
        "cols": COLS,
        "rows": ROWS,
        "emissive": "sprites/volt_robot_emissive.png",
        "clips": {
            name: {
                "start": start,
                "count": count,
                "fps": fps,
                "loop": loop,
                "footFrames": ff,
            }
            for name, start, count, fps, loop, ff in CLIPS
        },
    }
    with open(SHEET_JSON, "w", encoding="utf-8") as f:
        json.dump(meta, f, indent=2)
    print(f"WROTE SHEET META -> {SHEET_JSON}")


if __name__ == "__main__":
    main()
