"""
THE UNSEEN (AREA 1051) — HEAVY CONTAINMENT ENFORCER ("AEGIS JUGGERNAUT")
Towering ~2.18m sealed bio-hazard shock trooper: bulbous armored exo-dome helmet
with blazing amber visor slit, oversized pauldrons, dual pressurized oxygen tanks
with yellow hazard stripes & glowing pressure gauges on back, thick insulated hazmat
arms/legs, heavy riot greaves, and a massive shoulder-slung Arc-Shock Floodlight Cannon
with a bright glowing electric capacitor core!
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

CHAR_DIR = r"E:\Burrowbound\assets\characters\heavy_enforcer"
SPRITE_DIR = r"E:\Burrowbound\app\src\main\assets\sprites"
TMP_FRAMES = os.path.join(CHAR_DIR, "_tmp_frames")
os.makedirs(CHAR_DIR, exist_ok=True)
os.makedirs(SPRITE_DIR, exist_ok=True)

BLEND_PATH = os.path.join(CHAR_DIR, "heavy.blend")
PREVIEW_SIDE = os.path.join(CHAR_DIR, "preview_heavy_side.png")
PREVIEW_34 = os.path.join(CHAR_DIR, "preview_heavy_34.png")
ALBEDO_ATLAS = os.path.join(SPRITE_DIR, "heavy_albedo.png")
NORMAL_ATLAS = os.path.join(SPRITE_DIR, "heavy_normal.png")
EMISSIVE_ATLAS = os.path.join(SPRITE_DIR, "heavy_emissive.png")
SHEET_JSON = os.path.join(SPRITE_DIR, "heavy_sheet.json")

FRAME_W = 288
FRAME_H = 384
COLS = 8
ROWS = 4  # 32 frames -> 2304x1536
PREVIEWS_ONLY = ("--previews-only" in sys.argv)


def build_heavy(col):
    # Weathered industrial hazmat-slate + muted yellow warning panels (classic Area 1051 aesthetic!)
    mat_suit = make_pbr_material("Heavy_Suit", (0.14, 0.16, 0.18), (0.28, 0.31, 0.33), rough=0.68, metal=0.14, noise_scale=12.0, bump_strength=0.26)
    mat_armor = make_pbr_material("Heavy_Plate", (0.10, 0.11, 0.13), (0.24, 0.27, 0.30), rough=0.38, metal=0.68, noise_scale=15.0, bump_strength=0.18)
    mat_haz = make_pbr_material("Heavy_HazYellow", (0.50, 0.34, 0.10), (0.72, 0.50, 0.14), rough=0.52, metal=0.20, noise_scale=14.0, bump_strength=0.20)
    mat_metal = make_pbr_material("Heavy_DarkMetal", (0.06, 0.07, 0.08), (0.17, 0.19, 0.22), rough=0.30, metal=0.88, noise_scale=18.0, bump_strength=0.14)
    mat_visor = make_emissive_material("Heavy_AmberVisor", (1.0, 0.54, 0.12), strength=3.6)
    mat_arc = make_emissive_material("Heavy_ArcCore", (0.38, 0.86, 1.0), strength=4.2)
    mat_led = make_emissive_material("Heavy_TankLED", (1.0, 0.22, 0.10), strength=3.0)

    # Massive bulked torso, thick limbs & armored boots
    bm = bmesh.new()
    def v(co): return bm.verts.new(Vector(co))

    v_pel = v((0.0, 0.0, 1.04))
    v_sp1 = v((0.02, 0.0, 1.32))
    v_sp2 = v((0.06, 0.0, 1.66))
    v_nck = v((0.08, 0.0, 1.84))
    for a, b in ((v_pel, v_sp1), (v_sp1, v_sp2), (v_sp2, v_nck)):
        bm.edges.new((a, b))
    radii = {
        v_pel: (0.20, 0.24),
        v_sp1: (0.22, 0.26),
        v_sp2: (0.26, 0.34),
        v_nck: (0.14, 0.15),
    }

    for sy, hx, hz in ((-1, 0.38, 1.24), (1, 0.60, 1.28)):
        v_sh = v((0.05, sy * 0.32, 1.64))
        v_el = v((0.18 if sy == -1 else 0.30, sy * 0.30, 1.32))
        v_ha = v((hx, sy * 0.12, hz))
        for a, b in ((v_sp2, v_sh), (v_sh, v_el), (v_el, v_ha)):
            bm.edges.new((a, b))
        radii[v_sh] = (0.125, 0.12)
        radii[v_el] = (0.105, 0.10)
        radii[v_ha] = (0.075, 0.07)

    for sy in (-1, 1):
        v_hp = v((0.0, sy * 0.16, 1.00))
        v_kn = v((0.05, sy * 0.16, 0.56))
        v_an = v((-0.03, sy * 0.16, 0.15))
        v_ft = v((0.16, sy * 0.16, 0.065))
        for a, b in ((v_pel, v_hp), (v_hp, v_kn), (v_kn, v_an), (v_an, v_ft)):
            bm.edges.new((a, b))
        radii[v_hp] = (0.15, 0.14)
        radii[v_kn] = (0.115, 0.11)
        radii[v_an] = (0.095, 0.088)
        radii[v_ft] = (0.098, 0.082)

    mesh = bpy.data.meshes.new("Heavy_Body_Mesh")
    bm.verts.ensure_lookup_table()
    ord_r = [radii[vt] for vt in bm.verts]
    bm.to_mesh(mesh)
    bm.free()

    body = bpy.data.objects.new("Heavy_Body", mesh)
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
    set_smooth(body)
    body.data.materials.append(mat_suit)

    # Heavy chest plating, oversized pauldrons, dual pressurized O2 tanks
    chest_parts = [
        add_box(col, "TorsoPlate", (0.06, 0.0, 1.48), (0.48, 0.56, 0.56), bevel=0.06, mat=mat_armor),
        add_box(col, "ChestHazard", (0.29, 0.0, 1.56), (0.08, 0.42, 0.18), rot=(0, -0.08, 0), bevel=0.015, mat=mat_haz),
        add_box(col, "GorGet", (0.06, 0.0, 1.79), (0.38, 0.44, 0.16), bevel=0.04, mat=mat_armor),
        # Sleek armored shoulder pauldrons with hazard trim band
        add_sphere(col, "PauldronL", (0.04, 0.31, 1.66), 0.165, scale=(1.08, 0.68, 0.80), mat=mat_armor),
        add_sphere(col, "PauldronR", (0.04, -0.31, 1.66), 0.165, scale=(1.08, 0.68, 0.80), mat=mat_armor),
        add_box(col, "PauldStripeL", (0.04, 0.405, 1.64), (0.24, 0.04, 0.055), bevel=0.008, mat=mat_haz),
        add_box(col, "PauldStripeR", (0.04, -0.405, 1.64), (0.24, 0.04, 0.055), bevel=0.008, mat=mat_haz),
        # Dual pressurized O2 / coolant tanks on back
        add_cyl(col, "TankL", (-0.28, 0.14, 1.52), 0.115, 0.62, bevel=0.03, mat=mat_haz),
        add_cyl(col, "TankR", (-0.28, -0.14, 1.52), 0.115, 0.62, bevel=0.03, mat=mat_haz),
        add_box(col, "TankRack", (-0.20, 0.0, 1.50), (0.14, 0.46, 0.52), bevel=0.025, mat=mat_metal),
        add_cable(col, "HoseL", [(-0.28, 0.14, 1.84), (-0.18, 0.24, 1.94), (0.02, 0.20, 1.82)], 0.022, 1.0, mat=mat_metal),
        add_cable(col, "HoseR", [(-0.28, -0.14, 1.84), (-0.18, -0.24, 1.94), (0.02, -0.20, 1.82)], 0.022, 1.0, mat=mat_metal),
    ]
    tank_led = add_sphere(col, "TankLED", (-0.39, 0.0, 1.72), 0.028, mat=mat_led)
    chest_parts.append(tank_led)

    # Sealed Dome Riot-Hazmat Helmet with continuous glowing amber wraparound slit visor
    head_parts = [
        add_sphere(col, "DomeHelm", (0.08, 0.0, 1.95), 0.225, scale=(1.12, 0.98, 1.04), mat=mat_armor),
        add_box(col, "HelmBrow", (0.16, 0.0, 2.045), (0.26, 0.36, 0.075), rot=(0, -0.14, 0), bevel=0.018, mat=mat_haz),
        add_box(col, "VisorFrame", (0.255, 0.0, 1.945), (0.09, 0.33, 0.115), bevel=0.02, mat=mat_metal),
        add_cyl(col, "BreathPort", (0.275, 0.0, 1.835), 0.078, 0.095, rot=(0, math.radians(98), 0), bevel=0.012, mat=mat_metal),
    ]
    visor = add_box(col, "SlitVisor", (0.312, 0.0, 1.945), (0.036, 0.305, 0.060), bevel=0.012, mat=mat_visor)
    head_parts.append(visor)

    # Massive Arc-Shock Floodlight Cannon
    cannon_parts = [
        add_box(col, "CannonBody", (0.46, -0.05, 1.26), (0.68, 0.16, 0.22), bevel=0.025, mat=mat_metal),
        add_box(col, "CannonShroud", (0.76, -0.05, 1.28), (0.34, 0.19, 0.25), bevel=0.022, mat=mat_haz),
        add_cyl(col, "ArcBarrel", (0.98, -0.05, 1.28), 0.078, 0.24, rot=(0, math.radians(90), 0), bevel=0.01, mat=mat_metal),
        add_box(col, "PowerHandle", (0.26, -0.05, 1.15), (0.18, 0.08, 0.18), bevel=0.015, mat=mat_armor),
        add_cable(col, "PowerFeed", [(-0.22, -0.18, 1.25), (0.04, -0.26, 1.12), (0.34, -0.14, 1.16)], 0.026, 1.0, mat=mat_metal),
    ]
    arc_core = add_cyl(col, "ArcCore", (0.58, -0.05, 1.38), 0.048, 0.28, rot=(0, math.radians(90), 0), mat=mat_arc)
    arc_lens = add_cyl(col, "ArcLens", (1.10, -0.05, 1.28), 0.062, 0.025, rot=(0, math.radians(90), 0), mat=mat_arc)
    cannon_parts.extend([arc_core, arc_lens])

    shin_parts = {"L": [], "R": []}
    foot_parts = {"L": [], "R": []}
    for sy, side in ((-1, "R"), (1, "L")):
        shin_parts[side].append(add_box(col, f"Greave_{side}", (0.095, sy * 0.16, 0.39), (0.115, 0.165, 0.36), bevel=0.025, mat=mat_armor))
        foot_parts[side].append(add_box(col, f"BootSole_{side}", (0.075, sy * 0.16, 0.058), (0.29, 0.17, 0.082), bevel=0.015, mat=mat_metal))
        foot_parts[side].append(add_box(col, f"BootCap_{side}", (0.175, sy * 0.16, 0.092), (0.13, 0.16, 0.090), bevel=0.025, mat=mat_haz))

    # Armature
    arm_data = bpy.data.armatures.new("Heavy_Rig_Data")
    arm = bpy.data.objects.new("Heavy_Rig", arm_data)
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
    pelvis = add_b("Pelvis", (0, 0, 1.04), (0.02, 0, 1.32), root, False)
    chest = add_b("Chest", (0.02, 0, 1.32), (0.08, 0, 1.84), pelvis, True)
    add_b("Head", (0.08, 0, 1.84), (0.08, 0, 2.20), chest, True)
    add_b("Cannon", (0.22, -0.05, 1.26), (1.12, -0.05, 1.26), chest, False)

    for sy, side in ((-1, "R"), (1, "L")):
        th = add_b(f"Thigh.{side}", (0, sy * 0.16, 1.00), (0.05, sy * 0.16, 0.56), pelvis, False)
        sn = add_b(f"Shin.{side}", (0.05, sy * 0.16, 0.56), (-0.03, sy * 0.16, 0.15), th, True)
        add_b(f"Foot.{side}", (-0.03, sy * 0.16, 0.15), (0.18, sy * 0.16, 0.05), sn, True)

    bpy.ops.object.mode_set(mode='OBJECT')

    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')

    bind_rigid(arm, chest_parts, "Chest")
    bind_rigid(arm, head_parts, "Head")
    bind_rigid(arm, cannon_parts, "Cannon")
    bind_rigid(arm, shin_parts["L"], "Shin.L")
    bind_rigid(arm, shin_parts["R"], "Shin.R")
    bind_rigid(arm, foot_parts["L"], "Foot.L")
    bind_rigid(arm, foot_parts["R"], "Foot.R")

    emissive_parts = [tank_led, visor, arc_core, arc_lens]
    all_meshes = [body] + chest_parts + head_parts + cannon_parts + shin_parts["L"] + shin_parts["R"] + foot_parts["L"] + foot_parts["R"]
    return arm, all_meshes, emissive_parts


CLIPS = [
    ("idle_scan",    0, 6,  6, True,  []),
    ("patrol_walk",  6, 8,  8, True,  [2, 6]),
    ("suspicious",  14, 6,  7, True,  []),
    ("alert_march", 20, 8, 11, True,  [2, 6]),
    ("arc_fire",    28, 4,  8, False, []),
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
        move_bone_w(arm, "Pelvis", (0, 0, s * 0.012))
        set_pitch(arm, "Head", s * 5)
        set_pitch(arm, "Cannon", s * 7 - 2)
    elif clip == "patrol_walk":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.025 - 0.018))
        set_pitch(arm, "Chest", -4)
        set_pitch(arm, "Cannon", s * 3 - 2)
        set_pitch(arm, "Thigh.L", s * 22)
        set_pitch(arm, "Shin.L", -max(0, -c) * 20)
        set_pitch(arm, "Thigh.R", -s * 22)
        set_pitch(arm, "Shin.R", -max(0, c) * 20)
    elif clip == "suspicious":
        set_pitch(arm, "Chest", -7)
        set_pitch(arm, "Cannon", s * 14 - 6)
    elif clip == "alert_march":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.036 - 0.028))
        set_pitch(arm, "Chest", -9)
        set_pitch(arm, "Cannon", 4 + s * 4)
        set_pitch(arm, "Thigh.L", s * 29)
        set_pitch(arm, "Shin.L", -max(0, -c) * 28)
        set_pitch(arm, "Thigh.R", -s * 29)
        set_pitch(arm, "Shin.R", -max(0, c) * 28)
    elif clip == "arc_fire":
        set_pitch(arm, "Chest", 6 * math.sin(t * math.pi))
        set_pitch(arm, "Cannon", 4 * math.sin(t * math.pi))
    bpy.context.view_layer.update()


def main():
    clear_scene()
    scene = bpy.context.scene
    col_char = get_col("Heavy")
    col_cam = get_col("CamLights")

    arm, meshes, emissive_parts = build_heavy(col_char)
    setup_studio_lighting(col_cam, target=(0.28, 0.0, 1.15), dist=4.0, energy_scale=1.35)

    cam_d = bpy.data.cameras.new("Ortho_Side")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = 2.95
    cam_d.sensor_fit = 'VERTICAL'
    cam = bpy.data.objects.new("Ortho_Side", cam_d)
    cam.location = Vector((0.36, -4.4, 1.18))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col_cam)

    cam34_d = bpy.data.cameras.new("Persp_34")
    cam34_d.lens = 55.0
    cam34 = bpy.data.objects.new("Persp_34", cam34_d)
    cam34.location = Vector((2.5, -2.9, 1.55))
    cam34.rotation_euler = (Vector((0.25, 0.0, 1.15)) - cam34.location).to_track_quat('-Z', 'Y').to_euler()
    link_obj(cam34, col_cam)

    scene.camera = cam
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)

    configure_cycles(scene, samples=28, res_x=432, res_y=576, transparent=False, denoise=True)
    scene.view_settings.view_transform = 'AgX'
    apply_pose(arm, "patrol_walk", 0.25)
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
        "emissive": "sprites/heavy_emissive.png",
        "clips": {
            name: {"start": s, "count": c, "fps": fps, "loop": lp, "footFrames": ff}
            for (name, s, c, fps, lp, ff) in CLIPS
        }
    }
    with open(SHEET_JSON, "w") as f:
        json.dump(meta, f, indent=2)
    print("Heavy Enforcer complete!")


if __name__ == "__main__":
    main()
