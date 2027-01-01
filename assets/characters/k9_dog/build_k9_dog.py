"""
THE UNSEEN (AREA 1051) — K9 ATTACK DOG V2 (MUSCULAR BELGIAN MALINOIS / SHEPHERD)
Fixes: snug chest-hugging ballistic harness, collar bound to Neck, organic tapered
wolf-shepherd muzzle (no rectangle bars!), muscular chest/haunches, fierce recessed
amber eyes under dark brow, sculpted splayed paws, sharp fangs, and clean gallop/bark!
"""
import bpy
import bmesh
import json
import math
import os
import sys
from mathutils import Vector

sys.path.insert(0, r"E:\Burrowbound\tools")
from blender_common import (
    clear_scene, get_col, link_obj, set_smooth, configure_cycles,
    make_pbr_material, make_emissive_material, add_box, add_cyl, add_cone, add_sphere,
    setup_studio_lighting, bind_rigid, bake_sprite_atlas
)

CHAR_DIR = r"E:\Burrowbound\assets\characters\k9_dog"
SPRITE_DIR = r"E:\Burrowbound\app\src\main\assets\sprites"
TMP_FRAMES = os.path.join(CHAR_DIR, "_tmp_frames")
os.makedirs(CHAR_DIR, exist_ok=True)
os.makedirs(SPRITE_DIR, exist_ok=True)

BLEND_PATH = os.path.join(CHAR_DIR, "k9_dog.blend")
PREVIEW_SIDE = os.path.join(CHAR_DIR, "preview_dog_side.png")
PREVIEW_34 = os.path.join(CHAR_DIR, "preview_dog_34.png")
PREVIEW_RUN = os.path.join(CHAR_DIR, "preview_dog_gallop.png")
ALBEDO_ATLAS = os.path.join(SPRITE_DIR, "dog_albedo.png")
NORMAL_ATLAS = os.path.join(SPRITE_DIR, "dog_normal.png")
EMISSIVE_ATLAS = os.path.join(SPRITE_DIR, "dog_emissive.png")
SHEET_JSON = os.path.join(SPRITE_DIR, "dog_sheet.json")

FRAME_W = 256
FRAME_H = 192
COLS = 8
ROWS = 5
PREVIEWS_ONLY = ("--previews-only" in sys.argv)


def build_k9_dog(col):
    # Rich dark sable shepherd coat with warm tan sheen
    mat_fur = make_pbr_material(
        "Dog_SableFur",
        color_low=(0.09, 0.075, 0.065),
        color_high=(0.34, 0.25, 0.18),
        rough=0.82,
        noise_scale=30.0,
        detail=12.0,
        bump_strength=0.36,
        ao_dist=0.14,
        ao_factor=0.72,
        streak_z=0.40,
    )
    mat_dark = make_pbr_material("Dog_DarkMask", (0.04, 0.04, 0.045), (0.12, 0.11, 0.10), rough=0.62, noise_scale=24.0, bump_strength=0.20)
    mat_harness = make_pbr_material("Dog_Harness", (0.11, 0.13, 0.15), (0.26, 0.29, 0.32), rough=0.48, metal=0.34, noise_scale=18.0, bump_strength=0.16)
    mat_teeth = make_pbr_material("Dog_Fangs", (0.80, 0.76, 0.66), (0.96, 0.92, 0.84), rough=0.20, bump_strength=0.04)
    mat_tongue = make_pbr_material("Dog_Mouth", (0.36, 0.09, 0.10), (0.58, 0.16, 0.17), rough=0.24, coat=0.55)
    mat_eye = make_emissive_material("Dog_FeralEye", (1.0, 0.58, 0.12), strength=3.6)
    mat_led = make_emissive_material("Dog_BeaconLED", (1.0, 0.14, 0.08), strength=4.0)

    bm = bmesh.new()
    def v(co): return bm.verts.new(Vector(co))

    # Muscular athletic shepherd proportions (deep barrel chest, strong hind haunches!)
    v_rump = v((-0.44, 0.0, 0.57))
    v_loin = v((-0.16, 0.0, 0.59))
    v_ribs = v((0.14, 0.0, 0.59))
    v_shld = v((0.36, 0.0, 0.66))
    v_neck = v((0.52, 0.0, 0.80))
    v_head = v((0.63, 0.0, 0.86))
    for a, b in ((v_rump, v_loin), (v_loin, v_ribs), (v_ribs, v_shld), (v_shld, v_neck), (v_neck, v_head)):
        bm.edges.new((a, b))

    radii = {
        v_rump: (0.162, 0.142),
        v_loin: (0.118, 0.108),
        v_ribs: (0.205, 0.162),
        v_shld: (0.178, 0.150),
        v_neck: (0.118, 0.105),
        v_head: (0.108, 0.098),
    }

    # Bushy curved saber tail
    v_t1 = v((-0.62, 0.0, 0.52))
    v_t2 = v((-0.80, 0.0, 0.42))
    v_t3 = v((-0.96, 0.0, 0.44))
    for a, b in ((v_rump, v_t1), (v_t1, v_t2), (v_t2, v_t3)):
        bm.edges.new((a, b))
    radii[v_t1] = (0.062, 0.052)
    radii[v_t2] = (0.048, 0.040)
    radii[v_t3] = (0.024, 0.020)

    # Strong front legs + splayed paws
    for sy in (-1, 1):
        v_fsh = v((0.34, sy * 0.115, 0.56))
        v_fel = v((0.25, sy * 0.118, 0.36))
        v_fwr = v((0.32, sy * 0.108, 0.11))
        v_fpw = v((0.41, sy * 0.108, 0.036))
        for a, b in ((v_shld, v_fsh), (v_fsh, v_fel), (v_fel, v_fwr), (v_fwr, v_fpw)):
            bm.edges.new((a, b))
        radii[v_fsh] = (0.082, 0.068)
        radii[v_fel] = (0.056, 0.048)
        radii[v_fwr] = (0.038, 0.034)
        radii[v_fpw] = (0.048, 0.040)

    # Muscular digitigrade hind legs
    for sy in (-1, 1):
        v_hhp = v((-0.42, sy * 0.118, 0.55))
        v_hkn = v((-0.28, sy * 0.122, 0.36))
        v_hhk = v((-0.55, sy * 0.112, 0.21))
        v_hpw = v((-0.43, sy * 0.108, 0.036))
        for a, b in ((v_rump, v_hhp), (v_hhp, v_hkn), (v_hkn, v_hhk), (v_hhk, v_hpw)):
            bm.edges.new((a, b))
        radii[v_hhp] = (0.105, 0.078)
        radii[v_hkn] = (0.068, 0.055)
        radii[v_hhk] = (0.044, 0.036)
        radii[v_hpw] = (0.048, 0.040)

    mesh = bpy.data.meshes.new("Dog_Body_Mesh")
    bm.verts.ensure_lookup_table()
    ord_r = [radii[vt] for vt in bm.verts]
    bm.to_mesh(mesh)
    bm.free()

    body = bpy.data.objects.new("Dog_Body", mesh)
    link_obj(body, col)
    sk = body.modifiers.new("Skin", 'SKIN')
    sk.use_smooth_shade = True
    sk.branch_smoothing = 0.40
    for i, (rx, ry) in enumerate(ord_r):
        body.data.skin_vertices[0].data[i].radius = (rx, ry)
    body.data.skin_vertices[0].data[0].use_root = True
    sub = body.modifiers.new("Subsurf", 'SUBSURF')
    sub.levels = 2
    sub.render_levels = 2
    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.modifier_apply(modifier=sk.name)
    bpy.ops.object.modifier_apply(modifier=sub.name)

    remesh = body.modifiers.new("Remesh", 'REMESH')
    remesh.mode = 'VOXEL'
    remesh.voxel_size = 0.011
    remesh.use_smooth_shade = True
    bpy.ops.object.modifier_apply(modifier=remesh.name)
    sm = body.modifiers.new("Smooth", 'SMOOTH')
    sm.factor = 0.5
    sm.iterations = 3
    bpy.ops.object.modifier_apply(modifier=sm.name)

    bm_g = bmesh.new()
    bm_g.from_mesh(body.data)
    min_z = min(vt.co.z for vt in bm_g.verts)
    for vt in bm_g.verts:
        vt.co.z -= min_z
    bm_g.to_mesh(body.data)
    bm_g.free()
    dz = -min_z
    set_smooth(body)
    body.data.materials.append(mat_fur)

    # Snug oval tactical K9 vest hugged tight to barrel chest!
    chest_parts = [
        add_sphere(col, "HarnessSaddle", (0.15, 0.0, 0.61 + dz), 0.195, scale=(1.15, 0.88, 0.94), mat=mat_harness),
        add_cyl(col, "HarnessStrap",  (0.14, 0.0, 0.61 + dz), 0.198, 0.060, rot=(0, math.radians(88), 0), verts=24, mat=mat_dark),
        add_box(col, "HarnessTopPad", (0.15, 0.0, 0.795 + dz), (0.18, 0.12, 0.040), bevel=0.014, mat=mat_dark),
    ]
    led_beacon = add_sphere(col, "HarnessLED", (0.18, -0.176, 0.68 + dz), 0.018, mat=mat_led)
    chest_parts.append(led_beacon)

    # Tactical collar bound rigidly to NECK (never floats away from throat!)
    neck_parts = [
        add_cyl(col, "Collar", (0.48, 0.0, 0.76 + dz), 0.130, 0.075, rot=(0, math.radians(52), 0), verts=20, mat=mat_dark),
        add_box(col, "CollarTag", (0.55, 0.0, 0.66 + dz), (0.045, 0.036, 0.052), bevel=0.008, mat=mat_harness),
    ]

    # Sculpted Organic Shepherd Skull, Tapered Muzzle (cone-frustum wedge, NOT boxy bars!), Ears & Eyes
    head_parts = [
        add_sphere(col, "Skull", (0.64, 0.0, 0.865 + dz), 0.118, scale=(1.22, 0.96, 0.94), mat=mat_fur),
        # Organic tapered upper muzzle blended flush into skull stop
        add_cone(col, "UpperMuzzle", (0.805, 0.0, 0.842 + dz), 0.088, 0.044, 0.26, rot=(0, math.radians(96), 0), verts=16, mat=mat_dark),
        add_sphere(col, "Nose", (0.935, 0.0, 0.836 + dz), 0.032, scale=(1.0, 1.15, 0.82), mat=mat_dark),
        # Sculpted heavy brows overhanging piercing recessed eyes
        add_sphere(col, "BrowL", (0.715, 0.056, 0.916 + dz), 0.038, scale=(1.35, 0.65, 0.55), rot=(0, 0.22, 0), mat=mat_dark),
        add_sphere(col, "BrowR", (0.715, -0.056, 0.916 + dz), 0.038, scale=(1.35, 0.65, 0.55), rot=(0, 0.22, 0), mat=mat_dark),
        # Sleek swept alert shepherd ears
        add_cone(col, "EarL", (0.585, 0.078, 1.005 + dz), 0.052, 0.009, 0.175, rot=(-0.20, -0.22, 0.08), verts=12, mat=mat_dark),
        add_cone(col, "EarR", (0.585, -0.078, 1.005 + dz), 0.052, 0.009, 0.175, rot=(0.20, -0.22, -0.08), verts=12, mat=mat_dark),
        # Upper sharp canine fangs
        add_cone(col, "FangUL", (0.885, 0.030, 0.790 + dz), 0.012, 0.002, 0.044, rot=(math.pi, 0, 0), verts=8, mat=mat_teeth),
        add_cone(col, "FangUR", (0.885, -0.030, 0.790 + dz), 0.012, 0.002, 0.044, rot=(math.pi, 0, 0), verts=8, mat=mat_teeth),
        add_cone(col, "FangUL2", (0.825, 0.034, 0.795 + dz), 0.008, 0.002, 0.026, rot=(math.pi, 0, 0), verts=8, mat=mat_teeth),
        add_cone(col, "FangUR2", (0.825, -0.034, 0.795 + dz), 0.008, 0.002, 0.026, rot=(math.pi, 0, 0), verts=8, mat=mat_teeth),
    ]
    # Fierce glowing amber feral eyes tucked under brows (clearly visible in profile!)
    eye_l = add_sphere(col, "EyeL", (0.715, 0.078, 0.892 + dz), 0.0135, mat=mat_eye)
    eye_r = add_sphere(col, "EyeR", (0.715, -0.078, 0.892 + dz), 0.0135, mat=mat_eye)
    head_parts.extend([eye_l, eye_r])

    # Tapered organic lower jaw + tongue + lower fangs
    jaw_parts = [
        add_cone(col, "LowerJaw", (0.795, 0.0, 0.785 + dz), 0.062, 0.028, 0.22, rot=(0, math.radians(92), 0), verts=14, mat=mat_dark),
        add_box(col, "Tongue", (0.79, 0.0, 0.806 + dz), (0.14, 0.046, 0.020), bevel=0.009, mat=mat_tongue),
        add_cone(col, "FangLL", (0.865, 0.022, 0.816 + dz), 0.010, 0.002, 0.036, verts=8, mat=mat_teeth),
        add_cone(col, "FangLR", (0.865, -0.022, 0.816 + dz), 0.010, 0.002, 0.036, verts=8, mat=mat_teeth),
    ]

    arm_data = bpy.data.armatures.new("Dog_Rig_Data")
    arm = bpy.data.objects.new("Dog_Rig", arm_data)
    link_obj(arm, col)
    bpy.ops.object.select_all(action='DESELECT')
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.mode_set(mode='EDIT')
    eb = arm_data.edit_bones

    def add_b(name, h, t, parent=None, conn=False):
        b = eb.new(name)
        b.head = Vector(h) + Vector((0, 0, dz))
        b.tail = Vector(t) + Vector((0, 0, dz))
        b.align_roll(Vector((0, -1, 0)))
        if parent:
            b.parent = parent
            b.use_connect = conn
        return b

    root = add_b("Root", (0, 0, -dz), (0.2, 0, -dz))
    pelvis = add_b("Pelvis", (-0.44, 0, 0.57), (-0.16, 0, 0.59), root, False)
    spine = add_b("Spine", (-0.16, 0, 0.59), (0.14, 0, 0.59), pelvis, True)
    chest = add_b("Chest", (0.14, 0, 0.59), (0.36, 0, 0.66), spine, True)
    neck = add_b("Neck", (0.36, 0, 0.66), (0.52, 0, 0.80), chest, True)
    head_b = add_b("Head", (0.52, 0, 0.80), (0.85, 0, 0.86), neck, True)
    add_b("Jaw", (0.68, 0, 0.79), (0.90, 0, 0.78), head_b, False)

    t1 = add_b("Tail1", (-0.44, 0, 0.57), (-0.70, 0, 0.46), pelvis, False)
    add_b("Tail2", (-0.70, 0, 0.46), (-0.96, 0, 0.44), t1, True)

    for sy, side in ((-1, "R"), (1, "L")):
        fu = add_b(f"FrontUp.{side}", (0.34, sy * 0.115, 0.56), (0.25, sy * 0.118, 0.36), chest, False)
        fl = add_b(f"FrontLo.{side}", (0.25, sy * 0.118, 0.36), (0.32, sy * 0.108, 0.11), fu, True)
        add_b(f"FrontPaw.{side}", (0.32, sy * 0.108, 0.11), (0.41, sy * 0.108, 0.03), fl, True)

        hu = add_b(f"HindUp.{side}", (-0.42, sy * 0.118, 0.55), (-0.28, sy * 0.122, 0.36), pelvis, False)
        hl = add_b(f"HindLo.{side}", (-0.28, sy * 0.122, 0.36), (-0.55, sy * 0.112, 0.21), hu, True)
        add_b(f"HindPaw.{side}", (-0.55, sy * 0.112, 0.21), (-0.43, sy * 0.108, 0.03), hl, True)

    bpy.ops.object.mode_set(mode='OBJECT')

    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')

    bind_rigid(arm, chest_parts, "Chest")
    bind_rigid(arm, neck_parts, "Neck")
    bind_rigid(arm, head_parts, "Head")
    bind_rigid(arm, jaw_parts, "Jaw")

    emissive_parts = [led_beacon, eye_l, eye_r]
    all_meshes = [body] + chest_parts + neck_parts + head_parts + jaw_parts
    return arm, all_meshes, emissive_parts


CLIPS = [
    ("idle_growl",     0, 6,  8, True,  []),
    ("patrol_trot",    6, 8, 12, True,  [1, 5]),
    ("alert_bark",    14, 6, 12, True,  []),
    ("sprint_gallop", 20, 8, 18, True,  [2, 6]),
    ("leap_lunge",    28, 6, 12, False, []),
    ("skid_snap",     34, 6, 12, True,  []),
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

    if clip == "idle_growl":
        move_bone_w(arm, "Pelvis", (0, 0, -0.05 + s * 0.012))
        set_pitch(arm, "Neck", -16 + s * 3)
        set_pitch(arm, "Head", 16)
        set_pitch(arm, "Jaw", -14 - abs(s) * 8)
        set_pitch(arm, "Tail1", -10 + s * 8)
        set_pitch(arm, "FrontUp.L", -12); set_pitch(arm, "FrontLo.L", 16)
        set_pitch(arm, "FrontUp.R", -12); set_pitch(arm, "FrontLo.R", 16)
    elif clip == "patrol_trot":
        move_bone_w(arm, "Pelvis", (0, 0, abs(s) * 0.025 - 0.01))
        set_pitch(arm, "Spine", s * 3)
        set_pitch(arm, "Neck", -6 + c * 3)
        set_pitch(arm, "Head", 6)
        set_pitch(arm, "Jaw", -6)
        set_pitch(arm, "Tail1", 10 + s * 10)
        set_pitch(arm, "FrontUp.L", s * 28); set_pitch(arm, "FrontLo.L", -max(0, -c) * 26)
        set_pitch(arm, "HindUp.R", s * 26); set_pitch(arm, "HindLo.R", max(0, -c) * 24)
        set_pitch(arm, "FrontUp.R", -s * 28); set_pitch(arm, "FrontLo.R", -max(0, c) * 26)
        set_pitch(arm, "HindUp.L", -s * 26); set_pitch(arm, "HindLo.L", max(0, c) * 24)
    elif clip == "alert_bark":
        bark = max(0.0, s)
        move_bone_w(arm, "Pelvis", (bark * 0.04, 0, -0.02 + bark * 0.03))
        set_pitch(arm, "Chest", bark * 10)
        set_pitch(arm, "Neck", 6 + bark * 12)
        set_pitch(arm, "Head", -10 + bark * 6)
        set_pitch(arm, "Jaw", -8 - bark * 32)
        set_pitch(arm, "Tail1", 24 + bark * 12)
        set_pitch(arm, "FrontUp.L", 16 * bark)
        set_pitch(arm, "FrontUp.R", 16 * bark)
    elif clip == "sprint_gallop":
        move_bone_w(arm, "Pelvis", (0, 0, c * 0.055 + 0.03))
        set_pitch(arm, "Pelvis", s * 16)
        set_pitch(arm, "Spine", -s * 14)
        set_pitch(arm, "Neck", -20 + c * 6)
        set_pitch(arm, "Head", 20)
        set_pitch(arm, "Jaw", -24 - abs(s) * 14)
        set_pitch(arm, "Tail1", -12 + c * 16)
        set_pitch(arm, "Tail2", -8)
        set_pitch(arm, "FrontUp.L", s * 52 + 12); set_pitch(arm, "FrontLo.L", -max(0, -s) * 56)
        set_pitch(arm, "FrontUp.R", s * 48 - 6);  set_pitch(arm, "FrontLo.R", -max(0, -s) * 50)
        set_pitch(arm, "HindUp.L", -s * 52 - 8);  set_pitch(arm, "HindLo.L", max(0, s) * 48)
        set_pitch(arm, "HindUp.R", -s * 46 + 8);  set_pitch(arm, "HindLo.R", max(0, s) * 44)
    elif clip == "leap_lunge":
        arc = math.sin(t * math.pi)
        move_bone_w(arm, "Pelvis", (0.04, 0, 0.08 * arc))
        set_pitch(arm, "Pelvis", 16 - t * 22)
        set_pitch(arm, "Spine", 10 * arc)
        set_pitch(arm, "Neck", -14)
        set_pitch(arm, "Head", 12)
        set_pitch(arm, "Jaw", -38)
        set_pitch(arm, "Tail1", -12)
        set_pitch(arm, "FrontUp.L", 56); set_pitch(arm, "FrontLo.L", -12)
        set_pitch(arm, "FrontUp.R", 46); set_pitch(arm, "FrontLo.R", -16)
        set_pitch(arm, "HindUp.L", -54); set_pitch(arm, "HindLo.L", 16)
        set_pitch(arm, "HindUp.R", -46); set_pitch(arm, "HindLo.R", 12)
    elif clip == "skid_snap":
        snap = abs(s)
        move_bone_w(arm, "Pelvis", (-0.02, 0, -0.05 + snap * 0.09))
        set_pitch(arm, "Pelvis", 18 + snap * 18)
        set_pitch(arm, "Neck", 12 + snap * 10)
        set_pitch(arm, "Head", -12)
        set_pitch(arm, "Jaw", -10 - snap * 36)
        set_pitch(arm, "Tail1", 18 + snap * 18)
        set_pitch(arm, "FrontUp.L", 32 + snap * 26)
        set_pitch(arm, "FrontUp.R", 24 + snap * 20)
        set_pitch(arm, "HindUp.L", -24)
        set_pitch(arm, "HindUp.R", -18)
    bpy.context.view_layer.update()


def main():
    clear_scene()
    scene = bpy.context.scene
    col_char = get_col("K9Dog")
    col_cam = get_col("CamLights")

    arm, meshes, emissive_parts = build_k9_dog(col_char)
    setup_studio_lighting(col_cam, target=(0.0, 0.0, 0.56), dist=2.8, energy_scale=1.15)

    cam_d = bpy.data.cameras.new("Ortho_Side")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = 2.38
    cam_d.sensor_fit = 'HORIZONTAL'
    cam = bpy.data.objects.new("Ortho_Side", cam_d)
    cam.location = Vector((-0.02, -3.4, 0.62))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col_cam)

    cam34_d = bpy.data.cameras.new("Persp_34")
    cam34_d.lens = 55.0
    cam34 = bpy.data.objects.new("Persp_34", cam34_d)
    cam34.location = Vector((1.75, -1.95, 0.92))
    cam34.rotation_euler = (Vector((0.12, 0.0, 0.58)) - cam34.location).to_track_quat('-Z', 'Y').to_euler()
    link_obj(cam34, col_cam)

    scene.camera = cam
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)

    configure_cycles(scene, samples=28, res_x=512, res_y=384, transparent=False, denoise=True)
    scene.view_settings.view_transform = 'AgX'

    apply_pose(arm, "alert_bark", 0.25)
    scene.camera = cam
    scene.render.filepath = PREVIEW_SIDE
    bpy.ops.render.render(write_still=True)

    scene.camera = cam34
    scene.render.filepath = PREVIEW_34
    bpy.ops.render.render(write_still=True)

    apply_pose(arm, "sprint_gallop", 0.20)
    scene.camera = cam
    scene.render.filepath = PREVIEW_RUN
    bpy.ops.render.render(write_still=True)

    if PREVIEWS_ONLY:
        return

    scene.camera = cam
    bake_sprite_atlas(
        scene, arm, meshes, emissive_parts, CLIPS, apply_pose,
        COLS, ROWS, FRAME_W, FRAME_H, TMP_FRAMES,
        ALBEDO_ATLAS, NORMAL_ATLAS, EMISSIVE_ATLAS, albedo_samples=14
    )

    meta = {
        "frameWidth": FRAME_W,
        "frameHeight": FRAME_H,
        "cols": COLS,
        "rows": ROWS,
        "emissive": "sprites/dog_emissive.png",
        "clips": {
            name: {"start": s, "count": c, "fps": fps, "loop": lp, "footFrames": ff}
            for (name, s, c, fps, lp, ff) in CLIPS
        }
    }
    with open(SHEET_JSON, "w") as f:
        json.dump(meta, f, indent=2)
    print("K9 Dog V2 complete!")


if __name__ == "__main__":
    main()
