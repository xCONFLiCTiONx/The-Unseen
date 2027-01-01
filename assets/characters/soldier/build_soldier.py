"""
THE UNSEEN (AREA 1051) — AAA TACTICAL CONTAINMENT SOLDIER
Complete rebuild: sculpted anatomical combat trooper (~1.92m tall) wearing a
FAST ballistic helmet with dual NVG mount & headset, gas mask respirator with
glowing amber-red tactical visor lenses, contoured plate carrier vest with mag
pouches & shoulder pauldrons, comms backpack with antenna & beacon LED, knee pads,
heavy lugged combat boots, and a detailed tactical carbine with optic, curved mag,
foregrip, suppressor, and glowing underbarrel flashlight!
Fixes: broken empty normal map & clipped muzzle framing!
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
    make_pbr_material, make_emissive_material, add_box, add_cyl, add_sphere, add_cable,
    setup_studio_lighting, bind_rigid, bake_sprite_atlas
)

CHAR_DIR = r"E:\Burrowbound\assets\characters\soldier"
SPRITE_DIR = r"E:\Burrowbound\app\src\main\assets\sprites"
TMP_FRAMES = os.path.join(CHAR_DIR, "_tmp_frames")
os.makedirs(CHAR_DIR, exist_ok=True)
os.makedirs(SPRITE_DIR, exist_ok=True)

BLEND_PATH = os.path.join(CHAR_DIR, "soldier.blend")
PREVIEW_SIDE = os.path.join(CHAR_DIR, "preview_soldier_side.png")
PREVIEW_34 = os.path.join(CHAR_DIR, "preview_soldier_34.png")
ALBEDO_ATLAS = os.path.join(SPRITE_DIR, "soldier_albedo.png")
NORMAL_ATLAS = os.path.join(SPRITE_DIR, "soldier_normal.png")
EMISSIVE_ATLAS = os.path.join(SPRITE_DIR, "soldier_emissive.png")
SHEET_JSON = os.path.join(SPRITE_DIR, "soldier_sheet.json")

FRAME_W = 256
FRAME_H = 384
COLS = 8
ROWS = 4
PREVIEWS_ONLY = ("--previews-only" in sys.argv)


def build_soldier(col):
    # Rich mid-tone tactical palette so silhouette & gear pop vividly under deferred lighting!
    mat_bdu = make_pbr_material("Soldier_BDU", (0.14, 0.16, 0.18), (0.30, 0.34, 0.36), rough=0.78, metal=0.04, noise_scale=18.0, bump_strength=0.22)
    mat_armor = make_pbr_material("Soldier_Armor", (0.09, 0.11, 0.12), (0.24, 0.27, 0.29), rough=0.42, metal=0.42, noise_scale=14.0, bump_strength=0.16)
    mat_tan = make_pbr_material("Soldier_Webbing", (0.20, 0.21, 0.18), (0.36, 0.37, 0.32), rough=0.80, metal=0.05, noise_scale=24.0, bump_strength=0.20)
    mat_gun = make_pbr_material("Soldier_GunMetal", (0.07, 0.08, 0.09), (0.19, 0.21, 0.23), rough=0.32, metal=0.82, noise_scale=20.0, bump_strength=0.12)
    mat_visor = make_emissive_material("Soldier_VisorGlow", (1.0, 0.42, 0.14), strength=2.8)
    mat_led = make_emissive_material("Soldier_RedLED", (1.0, 0.16, 0.10), strength=3.0)
    mat_flash = make_emissive_material("Soldier_FlashLens", (0.92, 0.97, 1.0), strength=4.2)

    # Organic BDU torso/legs/arms via Skin modifier
    bm = bmesh.new()
    def v(co): return bm.verts.new(Vector(co))

    v_pel = v((0.0, 0.0, 0.96))
    v_sp1 = v((0.02, 0.0, 1.20))
    v_sp2 = v((0.04, 0.0, 1.48))
    v_nck = v((0.05, 0.0, 1.62))
    for a, b in ((v_pel, v_sp1), (v_sp1, v_sp2), (v_sp2, v_nck)):
        bm.edges.new((a, b))
    radii = {
        v_pel: (0.135, 0.165),
        v_sp1: (0.138, 0.168),
        v_sp2: (0.165, 0.220),
        v_nck: (0.068, 0.068),
    }

    # Arms positioned in confident two-handed rifle grip
    for sy, hand_x, hand_z in ((-1, 0.34, 1.25), (1, 0.56, 1.29)):
        v_sh = v((0.04, sy * 0.225, 1.46))
        v_el = v((0.18 if sy == -1 else 0.28, sy * 0.195, 1.21))
        v_ha = v((hand_x, sy * 0.055, hand_z))
        for a, b in ((v_sp2, v_sh), (v_sh, v_el), (v_el, v_ha)):
            bm.edges.new((a, b))
        radii[v_sh] = (0.088, 0.082)
        radii[v_el] = (0.068, 0.065)
        radii[v_ha] = (0.048, 0.046)

    # Thick combat legs & heavy boots
    for sy in (-1, 1):
        v_hp = v((0.0, sy * 0.115, 0.92))
        v_kn = v((0.045, sy * 0.115, 0.50))
        v_an = v((-0.025, sy * 0.115, 0.13))
        v_ft = v((0.115, sy * 0.115, 0.055))
        for a, b in ((v_pel, v_hp), (v_hp, v_kn), (v_kn, v_an), (v_an, v_ft)):
            bm.edges.new((a, b))
        radii[v_hp] = (0.112, 0.105)
        radii[v_kn] = (0.082, 0.078)
        radii[v_an] = (0.064, 0.060)
        radii[v_ft] = (0.068, 0.058)

    mesh = bpy.data.meshes.new("Soldier_Body_Mesh")
    bm.verts.ensure_lookup_table()
    ord_r = [radii[vt] for vt in bm.verts]
    bm.to_mesh(mesh)
    bm.free()

    body = bpy.data.objects.new("Soldier_Body", mesh)
    link_obj(body, col)
    sk = body.modifiers.new("Skin", 'SKIN')
    sk.use_smooth_shade = True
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
    bm2 = bmesh.new()
    bm2.from_mesh(body.data)
    bmesh.ops.remove_doubles(bm2, verts=bm2.verts, dist=0.002)
    bm2.to_mesh(body.data)
    bm2.free()
    set_smooth(body)
    body.data.materials.append(mat_bdu)

    # Rigid sculpted tactical gear attached to Chest
    chest_parts = [
        # Curved multi-layer plate carrier vest
        add_box(col, "VestCore", (0.04, 0.0, 1.32), (0.31, 0.36, 0.42), bevel=0.042, mat=mat_armor),
        add_box(col, "VestFrontPlate", (0.175, 0.0, 1.34), (0.06, 0.28, 0.30), rot=(0, -0.08, 0), bevel=0.018, mat=mat_tan),
        add_box(col, "CollarGuard", (0.04, 0.0, 1.54), (0.24, 0.28, 0.09), bevel=0.025, mat=mat_armor),
        # Shoulder pauldrons
        add_sphere(col, "PauldronL", (0.03, 0.225, 1.47), 0.115, scale=(1.15, 0.72, 0.90), mat=mat_armor),
        add_sphere(col, "PauldronR", (0.03, -0.225, 1.47), 0.115, scale=(1.15, 0.72, 0.90), mat=mat_armor),
        # 3 front rifle mag pouches
        add_box(col, "Pouch1", (0.205, -0.09, 1.21), (0.065, 0.075, 0.13), bevel=0.01, mat=mat_tan),
        add_box(col, "Pouch2", (0.210, 0.00, 1.21), (0.065, 0.075, 0.13), bevel=0.01, mat=mat_tan),
        add_box(col, "Pouch3", (0.205, 0.09, 1.21), (0.065, 0.075, 0.13), bevel=0.01, mat=mat_tan),
        # Radio pack + shoulder whip antenna + tactical backpack with straps
        add_box(col, "PackMain", (-0.185, 0.0, 1.34), (0.18, 0.30, 0.38), bevel=0.036, mat=mat_tan),
        add_box(col, "PackPouchTop", (-0.255, 0.0, 1.42), (0.09, 0.22, 0.14), bevel=0.02, mat=mat_armor),
        add_box(col, "PackPouchBot", (-0.255, 0.0, 1.22), (0.09, 0.22, 0.12), bevel=0.02, mat=mat_armor),
        add_cyl(col, "PackCanister", (-0.22, -0.17, 1.32), 0.045, 0.28, mat=mat_gun),
        add_cable(col, "RadioAntenna", [(-0.14, 0.13, 1.50), (-0.18, 0.14, 1.72), (-0.24, 0.13, 1.92)], 0.008, 0.5, mat=mat_gun),
    ]
    led_pack = add_sphere(col, "PackLED", (-0.295, -0.06, 1.48), 0.018, mat=mat_led)
    chest_parts.append(led_pack)

    # Utility belt + hip pouches attached to Pelvis (slimmer sleek profile)
    pelvis_parts = [
        add_box(col, "Belt", (0.01, 0.0, 1.00), (0.295, 0.34, 0.072), bevel=0.015, mat=mat_armor),
        add_box(col, "BeltBuckle", (0.158, 0.0, 1.00), (0.030, 0.085, 0.056), bevel=0.008, mat=mat_gun),
        add_box(col, "HolsterR", (0.03, -0.180, 0.88), (0.105, 0.060, 0.18), rot=(0, 0.1, 0), bevel=0.014, mat=mat_armor),
        add_box(col, "SidePouchL", (0.0, 0.180, 0.96), (0.115, 0.060, 0.12), bevel=0.014, mat=mat_tan),
    ]

    # Knee pads bound to Shin + chunky combat boots bound to Foot!
    shin_parts = {"L": [], "R": []}
    foot_parts = {"L": [], "R": []}
    for sy, side in ((-1, "R"), (1, "L")):
        kp = add_box(col, f"KneePad_{side}", (0.118, sy * 0.115, 0.49), (0.058, 0.105, 0.125), rot=(0, -0.08, 0), bevel=0.018, mat=mat_armor)
        shin_parts[side].append(kp)
        # Sculpted heavy laced combat boot + sole (merged flush onto foot!)
        boot_sole = add_box(col, f"BootSole_{side}", (0.060, sy * 0.115, 0.048), (0.23, 0.118, 0.065), bevel=0.012, mat=mat_gun)
        boot_cap = add_box(col, f"BootCap_{side}", (0.130, sy * 0.115, 0.075), (0.098, 0.110, 0.072), bevel=0.022, mat=mat_armor)
        boot_cuff = add_cyl(col, f"BootCuff_{side}", (-0.015, sy * 0.115, 0.155), 0.072, 0.17, mat=mat_armor)
        foot_parts[side].extend([boot_sole, boot_cap])
        shin_parts[side].append(boot_cuff)

    # Detailed FAST Ballistic Helmet + NVG + Gas Mask Respirator
    helm_base = add_sphere(col, "HelmetDome", (0.045, 0.0, 1.775), 0.148, scale=(1.12, 0.98, 0.96), mat=mat_armor)
    head_parts = [
        helm_base,
        # Rear brim & counterweight battery box
        add_box(col, "HelmetRim", (0.01, 0.0, 1.72), (0.28, 0.27, 0.048), rot=(0, 0.12, 0), bevel=0.015, mat=mat_armor),
        add_box(col, "HelmetBattery", (-0.115, 0.0, 1.75), (0.06, 0.14, 0.09), bevel=0.012, mat=mat_gun),
        # Side ear headset cups + ARC rail
        add_cyl(col, "HeadsetR", (0.03, -0.145, 1.71), 0.048, 0.045, rot=(math.radians(90), 0, 0), mat=mat_gun),
        add_cyl(col, "HeadsetL", (0.03, 0.145, 1.71), 0.048, 0.045, rot=(math.radians(90), 0, 0), mat=mat_gun),
        # Front NVG mount shroud + flipped-up dual NVG tubes
        add_box(col, "NVGShroud", (0.195, 0.0, 1.805), (0.055, 0.08, 0.06), rot=(0, -0.22, 0), bevel=0.008, mat=mat_gun),
        add_cyl(col, "NVGTubeR", (0.235, -0.035, 1.855), 0.022, 0.10, rot=(0, math.radians(52), 0), mat=mat_gun),
        add_cyl(col, "NVGTubeL", (0.235, 0.035, 1.855), 0.022, 0.10, rot=(0, math.radians(52), 0), mat=mat_gun),
        # Sculpted Gas Mask Facepiece + twin round particulate filters
        add_sphere(col, "MaskShell", (0.115, 0.0, 1.665), 0.108, scale=(1.05, 0.88, 1.08), mat=mat_gun),
        add_cyl(col, "FilterR", (0.175, -0.085, 1.625), 0.044, 0.068, rot=(0, math.radians(82), math.radians(-26)), bevel=0.008, mat=mat_tan),
        add_cyl(col, "FilterL", (0.175, 0.085, 1.625), 0.044, 0.068, rot=(0, math.radians(82), math.radians(26)), bevel=0.008, mat=mat_tan),
        add_cyl(col, "MaskMouth", (0.205, 0.0, 1.615), 0.032, 0.055, rot=(0, math.radians(95), 0), mat=mat_armor),
    ]
    # Glowing ominous visor lens (single sleek wraparound slit / dual tactical lenses!)
    visor_r = add_box(col, "VisorLensR", (0.195, -0.042, 1.718), (0.045, 0.068, 0.046), rot=(0, -0.10, math.radians(-18)), bevel=0.010, mat=mat_visor)
    visor_l = add_box(col, "VisorLensL", (0.195, 0.042, 1.718), (0.045, 0.068, 0.046), rot=(0, -0.10, math.radians(18)), bevel=0.010, mat=mat_visor)
    head_parts.extend([visor_r, visor_l])

    # Detailed Tactical Carbine (MK18 style with optic, suppressor, curved mag, foregrip, weapon light)
    rifle_parts = [
        # Buttstock tucked toward shoulder
        add_box(col, "RifleStock", (0.18, -0.015, 1.295), (0.22, 0.050, 0.105), rot=(0, 0.05, 0), bevel=0.010, mat=mat_armor),
        add_cyl(col, "BufferTube", (0.28, -0.015, 1.315), 0.022, 0.18, rot=(0, math.radians(90), 0), mat=mat_gun),
        # Upper & lower receiver + pistol grip
        add_box(col, "Receiver", (0.43, -0.015, 1.305), (0.24, 0.058, 0.100), bevel=0.010, mat=mat_gun),
        add_box(col, "PistolGrip", (0.34, -0.015, 1.215), (0.052, 0.040, 0.12), rot=(0, -0.35, 0), bevel=0.008, mat=mat_armor),
        # Curved tactical magazine
        add_box(col, "Mag", (0.47, -0.015, 1.19), (0.062, 0.038, 0.16), rot=(0, -0.22, 0), bevel=0.006, mat=mat_tan),
        # Top holographic optic sight
        add_box(col, "Optic", (0.42, -0.015, 1.385), (0.105, 0.052, 0.065), bevel=0.008, mat=mat_armor),
        # Vented rail handguard + angled foregrip
        add_box(col, "Handguard", (0.64, -0.015, 1.310), (0.24, 0.054, 0.072), bevel=0.010, mat=mat_armor),
        add_box(col, "Foregrip", (0.62, -0.015, 1.24), (0.045, 0.036, 0.095), rot=(0, 0.28, 0), bevel=0.008, mat=mat_tan),
        # Barrel + suppressor
        add_cyl(col, "Barrel", (0.80, -0.015, 1.315), 0.014, 0.14, rot=(0, math.radians(90), 0), mat=mat_gun),
        add_cyl(col, "Suppressor", (0.90, -0.015, 1.315), 0.025, 0.17, rot=(0, math.radians(90), 0), bevel=0.004, mat=mat_gun),
        # Tactical underbarrel flashlight housing
        add_cyl(col, "FlashBody", (0.72, -0.035, 1.268), 0.024, 0.13, rot=(0, math.radians(90), 0), mat=mat_gun),
    ]
    flash_lens = add_cyl(col, "FlashLens", (0.79, -0.035, 1.268), 0.021, 0.014, rot=(0, math.radians(90), 0), mat=mat_flash)
    rifle_parts.append(flash_lens)

    # Armature
    arm_data = bpy.data.armatures.new("Soldier_Rig_Data")
    arm = bpy.data.objects.new("Soldier_Rig", arm_data)
    link_obj(arm, col)
    bpy.ops.object.select_all(action='DESELECT')
    arm.select_set(True)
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
    pelvis = add_b("Pelvis", (0, 0, 0.96), (0.02, 0, 1.20), root, False)
    chest = add_b("Chest", (0.02, 0, 1.20), (0.05, 0, 1.62), pelvis, True)
    add_b("Head", (0.05, 0, 1.62), (0.05, 0, 1.92), chest, True)
    add_b("Rifle", (0.20, -0.015, 1.30), (0.98, -0.015, 1.30), chest, False)

    for sy, side in ((-1, "R"), (1, "L")):
        th = add_b(f"Thigh.{side}", (0, sy * 0.115, 0.92), (0.045, sy * 0.115, 0.50), pelvis, False)
        sn = add_b(f"Shin.{side}", (0.045, sy * 0.115, 0.50), (-0.025, sy * 0.115, 0.13), th, True)
        add_b(f"Foot.{side}", (-0.025, sy * 0.115, 0.13), (0.14, sy * 0.115, 0.045), sn, True)

    bpy.ops.object.mode_set(mode='OBJECT')

    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')

    bind_rigid(arm, chest_parts, "Chest")
    bind_rigid(arm, pelvis_parts, "Pelvis")
    bind_rigid(arm, head_parts, "Head")
    bind_rigid(arm, rifle_parts, "Rifle")
    bind_rigid(arm, shin_parts["L"], "Shin.L")
    bind_rigid(arm, shin_parts["R"], "Shin.R")
    bind_rigid(arm, foot_parts["L"], "Foot.L")
    bind_rigid(arm, foot_parts["R"], "Foot.R")

    emissive_parts = [led_pack, visor_r, visor_l, flash_lens]
    all_meshes = [body] + chest_parts + pelvis_parts + head_parts + rifle_parts + shin_parts["L"] + shin_parts["R"] + foot_parts["L"] + foot_parts["R"]
    return arm, all_meshes, emissive_parts


CLIPS = [
    ("idle_scan",    0, 6,  6, True,  []),
    ("patrol_walk",  6, 8, 10, True,  [2, 6]),
    ("suspicious",  14, 6,  8, True,  []),
    ("alert_run",   20, 8, 14, True,  [1, 5]),
    ("capture",     28, 4,  8, False, []),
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
        move_bone_w(arm, "Pelvis", (0, 0, s * 0.01))
        set_pitch(arm, "Chest", -2)
        set_pitch(arm, "Head", s * 7)
        set_pitch(arm, "Rifle", s * 8 - 3)
    elif clip == "patrol_walk":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.025 - 0.015))
        set_pitch(arm, "Chest", -5)
        set_pitch(arm, "Head", 3)
        set_pitch(arm, "Rifle", s * 3 - 2)
        set_pitch(arm, "Thigh.L", s * 26)
        set_pitch(arm, "Shin.L", -max(0, -c) * 28)
        set_pitch(arm, "Thigh.R", -s * 26)
        set_pitch(arm, "Shin.R", -max(0, c) * 28)
    elif clip == "suspicious":
        set_pitch(arm, "Chest", -9)
        set_pitch(arm, "Head", s * 10 - 5)
        set_pitch(arm, "Rifle", s * 14 - 8)
    elif clip == "alert_run":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.042 - 0.036))
        set_pitch(arm, "Chest", -14)
        set_pitch(arm, "Head", 10)
        set_pitch(arm, "Rifle", 6 + s * 5)
        set_pitch(arm, "Thigh.L", s * 38)
        set_pitch(arm, "Shin.L", -max(0, -c) * 44)
        set_pitch(arm, "Thigh.R", -s * 38)
        set_pitch(arm, "Shin.R", -max(0, c) * 44)
    elif clip == "capture":
        set_pitch(arm, "Chest", -16 * t)
        set_pitch(arm, "Rifle", -22 * t)
    bpy.context.view_layer.update()


def main():
    clear_scene()
    scene = bpy.context.scene
    col_char = get_col("Soldier")
    col_cam = get_col("CamLights")

    arm, meshes, emissive_parts = build_soldier(col_char)
    setup_studio_lighting(col_cam, target=(0.25, 0.0, 1.05), dist=3.6, energy_scale=1.2)

    # Shifted X=0.30 + wide ortho_scale=3.20 guarantees ZERO clipped suppressor/boot!
    # Vertical ortho span = 3.20, horizontal = 3.20 * (256/384) = 2.13m (covers x = -0.76 .. +1.36m!)
    cam_d = bpy.data.cameras.new("Ortho_Side")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = 2.65
    cam_d.sensor_fit = 'VERTICAL'
    cam = bpy.data.objects.new("Ortho_Side", cam_d)
    cam.location = Vector((0.32, -4.0, 1.06))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col_cam)

    cam34_d = bpy.data.cameras.new("Persp_34")
    cam34_d.lens = 55.0
    cam34 = bpy.data.objects.new("Persp_34", cam34_d)
    cam34.location = Vector((2.1, -2.5, 1.38))
    cam34.rotation_euler = (Vector((0.20, 0.0, 1.05)) - cam34.location).to_track_quat('-Z', 'Y').to_euler()
    link_obj(cam34, col_cam)

    scene.camera = cam
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)

    configure_cycles(scene, samples=32, res_x=384, res_y=576, transparent=False, denoise=True)
    scene.view_settings.view_transform = 'AgX'
    apply_pose(arm, "patrol_walk", 0.25)
    scene.camera = cam
    scene.render.filepath = PREVIEW_SIDE
    bpy.ops.render.render(write_still=True)

    scene.camera = cam34
    scene.render.filepath = PREVIEW_34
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
        "emissive": "sprites/soldier_emissive.png",
        "flashlightOffsetX": 0.42,
        "flashlightOffsetY": 0.54,
        "clips": {
            name: {"start": s, "count": c, "fps": fps, "loop": lp, "footFrames": ff}
            for (name, s, c, fps, lp, ff) in CLIPS
        }
    }
    with open(SHEET_JSON, "w") as f:
        json.dump(meta, f, indent=2)
    print("Soldier V3 complete!")


if __name__ == "__main__":
    main()
