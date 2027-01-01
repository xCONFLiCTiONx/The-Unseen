"""
THE UNSEEN (AREA 1051) — AAA ALIEN SPECIMEN ("SUBJECT 1051")
Sleek, unsettling, graceful-yet-dangerous extraterrestrial escapee inspired by
INSIDE, Arrival, and classic bio-thrillers. Features elongated sculpted cranium,
deep orbital hollows with glossy amber-cyan slit eyes, dermal bioluminescent nodes,
defined clavicle/ribcage/scapulae anatomy, articulated 4-fingered hands, digitigrade
legs with clawed toes, rich mid-tone slate-teal wet skin shader, real normal atlas,
and clean emissive bio-glow atlas.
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
    make_pbr_material, make_emissive_material, add_sphere, add_cyl,
    setup_studio_lighting, bind_rigid, bake_sprite_atlas
)

CHAR_DIR = r"E:\Burrowbound\assets\characters\unseen_alien"
SPRITE_DIR = r"E:\Burrowbound\app\src\main\assets\sprites"
TMP_FRAMES = os.path.join(CHAR_DIR, "_tmp_frames")
os.makedirs(CHAR_DIR, exist_ok=True)
os.makedirs(SPRITE_DIR, exist_ok=True)

BLEND_PATH = os.path.join(CHAR_DIR, "alien_creature.blend")
PREVIEW_SIDE = os.path.join(CHAR_DIR, "preview_alien_side.png")
PREVIEW_34 = os.path.join(CHAR_DIR, "preview_alien_34.png")
PREVIEW_CRAWL = os.path.join(CHAR_DIR, "preview_alien_crawl.png")

ALBEDO_ATLAS = os.path.join(SPRITE_DIR, "alien_albedo.png")
NORMAL_ATLAS = os.path.join(SPRITE_DIR, "alien_normal.png")
EMISSIVE_ATLAS = os.path.join(SPRITE_DIR, "alien_emissive.png")
SHEET_JSON = os.path.join(SPRITE_DIR, "alien_sheet.json")

FRAME_SIZE = 256
COLS = 8
ROWS = 9
PREVIEWS_ONLY = ("--previews-only" in sys.argv)

JOINTS = {
    "pelvis":    (0.00, 0.00, 0.37),
    "spine1":    (0.03, 0.00, 0.47),
    "spine2":    (0.08, 0.00, 0.56),
    "neck":      (0.14, 0.00, 0.63),
    "head_base": (0.19, 0.00, 0.67),
    "head_tip":  (0.29, 0.00, 0.72),
}


def build_alien_body(col, skin_mat):
    bm = bmesh.new()
    def v(co): return bm.verts.new(Vector(co))

    v_pel = v(JOINTS["pelvis"])
    v_sp1 = v(JOINTS["spine1"])
    v_sp2 = v(JOINTS["spine2"])
    v_nck = v(JOINTS["neck"])
    v_hbs = v(JOINTS["head_base"])

    for a, b in ((v_pel, v_sp1), (v_sp1, v_sp2), (v_sp2, v_nck), (v_nck, v_hbs)):
        bm.edges.new((a, b))

    radii = {
        v_pel: (0.048, 0.046),
        v_sp1: (0.038, 0.036),  # lean narrow waist
        v_sp2: (0.062, 0.064),  # broader expressive ribcage & scapulae
        v_nck: (0.026, 0.024),
        v_hbs: (0.028, 0.026),
    }

    # Long graceful muscular-gaunt arms + palms + 4 slender grasping fingers
    for sy in (-1, 1):
        v_sh = v((0.09, sy * 0.080, 0.555))
        v_el = v((0.04, sy * 0.094, 0.385))
        v_wr = v((0.125, sy * 0.082, 0.220))
        v_pm = v((0.145, sy * 0.078, 0.180))
        for a, b in ((v_sp2, v_sh), (v_sh, v_el), (v_el, v_wr), (v_wr, v_pm)):
            bm.edges.new((a, b))
        radii[v_sh] = (0.032, 0.029)
        radii[v_el] = (0.022, 0.020)
        radii[v_wr] = (0.015, 0.014)
        radii[v_pm] = (0.020, 0.014)
        # 3 long forward digits + subtle rear thumb
        for fx, fz, fr in ((0.020, -0.056, 0.0052), (0.006, -0.062, 0.0055), (-0.010, -0.056, 0.0052), (0.022, -0.032, 0.0050)):
            vf = v((0.145 + fx, sy * (0.078 + (0.004 if fx < 0 else -0.002)), 0.180 + fz))
            bm.edges.new((v_pm, vf))
            radii[vf] = (fr, fr)

    # Athletic digitigrade legs with proper thighs, knee caps, calves, heels & clawed toes
    for sy in (-1, 1):
        v_hip = v((-0.005, sy * 0.054, 0.355))
        v_kn  = v((0.068, sy * 0.056, 0.230))
        v_an  = v((-0.022, sy * 0.052, 0.105))
        v_hl  = v((-0.038, sy * 0.052, 0.018))
        v_ft  = v((0.032, sy * 0.052, 0.018))
        bm.edges.new((v_pel, v_hip))
        bm.edges.new((v_hip, v_kn))
        bm.edges.new((v_kn, v_an))
        bm.edges.new((v_an, v_ft))
        bm.edges.new((v_an, v_hl))
        radii[v_hip] = (0.038, 0.034)
        radii[v_kn]  = (0.023, 0.022)
        radii[v_an]  = (0.016, 0.015)
        radii[v_hl]  = (0.013, 0.012)
        radii[v_ft]  = (0.019, 0.016)
        # 3 sculpted clawed toes grounded at floor plane
        for ty in (-0.011, 0.0, 0.011):
            vt = v((0.098 if ty == 0.0 else 0.088, sy * 0.052 + ty, 0.013))
            bm.edges.new((v_ft, vt))
            radii[vt] = (0.0072, 0.0065)

    mesh = bpy.data.meshes.new("Alien_Body_Mesh")
    bm.verts.ensure_lookup_table()
    ordered_r = [radii[vt] for vt in bm.verts]
    bm.to_mesh(mesh)
    bm.free()

    body = bpy.data.objects.new("Alien_Body", mesh)
    link_obj(body, col)

    sk = body.modifiers.new("Skin", 'SKIN')
    sk.use_smooth_shade = True
    sk.branch_smoothing = 0.42
    for i, (rx, ry) in enumerate(ordered_r):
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

    # Sculpted elegant extraterrestrial cranium (NO duck-bill tip!)
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=5, radius=1.0, location=(0, 0, 0))
    head = bpy.context.active_object
    link_obj(head, col)
    bm_h = bmesh.new()
    bm_h.from_mesh(head.data)
    for vt in bm_h.verts:
        x, y, z = vt.co.x, vt.co.y, vt.co.z
        px = x * 0.098
        py = y * 0.056
        pz = z * 0.064

        # Graceful swept-back hydro-dynamic cranium
        if x < 0.0:
            t = -x
            px -= (t ** 1.12) * 0.090
            pz += (t ** 1.25) * 0.044
            py *= (1.0 - 0.36 * t)

        # Smooth gaunt cheekbones & sculpted brow (recessed nose/mouth, zero duck beak!)
        if x > 0.0:
            t = x
            py *= (1.0 - 0.42 * (t ** 1.25))
            if z < -0.15:
                # Tapered smooth chin
                pz -= 0.024 * t * (-z)
                px -= 0.020 * (-z)
            if 0.08 < z < 0.50:
                brow = math.exp(-(((z - 0.25) / 0.14) ** 2))
                px += 0.008 * brow * t
                py += math.copysign(0.008 * brow * t, y)
            # Flattened ethereal upper face (subtle nasal bridge)
            if -0.15 < z < 0.16 and abs(y) < 0.22:
                px -= 0.010 * (t ** 1.4)

        # Deep almond eye sockets positioned forward-sideways so they read powerfully in profile!
        if x > 0.15 and abs(y) > 0.16 and -0.22 < z < 0.24:
            ox = (x - 0.56) / 0.30
            oz = (z - 0.01) / 0.19
            d2 = ox * ox + oz * oz
            if d2 < 1.25:
                hollow = math.exp(-d2 * 2.4)
                py -= math.copysign(0.020 * hollow, y)
                px -= 0.014 * hollow

        # Sleek subtle sagittal cranial fin-ridge running back along skull crown (tapered off at brow!)
        if z > 0.25 and x < 0.32:
            front_fade = max(0.0, min(1.0, (0.32 - x) / 0.45))
            crest = math.exp(-((y / 0.16) ** 2)) * ((z - 0.25) / 0.75) * front_fade
            pz += 0.015 * crest
            if x < -0.1:
                px -= 0.016 * crest * (-x)

        vt.co = Vector((px + 0.198, py, pz + 0.675))
    bm_h.to_mesh(head.data)
    bm_h.free()

    # Join & voxel remesh into ONE seamless sculpted organic mesh
    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    head.select_set(True)
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.join()

    remesh = body.modifiers.new("Remesh", 'REMESH')
    remesh.mode = 'VOXEL'
    remesh.voxel_size = 0.0044
    remesh.use_smooth_shade = True
    bpy.ops.object.modifier_apply(modifier=remesh.name)

    sm = body.modifiers.new("Smooth", 'SMOOTH')
    sm.factor = 0.52
    sm.iterations = 5
    bpy.ops.object.modifier_apply(modifier=sm.name)

    # Fine anatomical sculpting: dorsal fin-spines, subtle rib ridges, pectoral/scapula curves
    bm_s = bmesh.new()
    bm_s.from_mesh(body.data)
    for vt in bm_s.verts:
        p = vt.co
        # Dorsal vertebrae / bio-fin nodules along upper spine
        if p.x < 0.10 and 0.39 < p.z < 0.62 and abs(p.y) < 0.024:
            for i, vz in enumerate((0.415, 0.455, 0.495, 0.535, 0.575, 0.610)):
                d2 = ((p.z - vz) / 0.013) ** 2 + (p.y / 0.013) ** 2
                if d2 < 1.5:
                    b = math.exp(-d2 * 2.4)
                    h_scale = 1.0 - abs(i - 2.5) * 0.12
                    p.x -= 0.014 * b * h_scale
                    p.z += 0.006 * b * h_scale
        # Subtle lateral gill/rib indentations along flanks
        if 0.01 < p.x < 0.12 and 0.44 < p.z < 0.54 and abs(p.y) > 0.028:
            rib = math.sin((p.z - 0.44) * 140.0)
            p.y += math.copysign(0.0024 * rib, p.y)

    min_z = min(vt.co.z for vt in bm_s.verts)
    for vt in bm_s.verts:
        vt.co.z -= min_z
    bm_s.to_mesh(body.data)
    bm_s.free()

    set_smooth(body)
    body.data.materials.append(skin_mat)
    return body, -min_z


def build_eyes_and_bionodes(col, dz, eye_mat, glow_mat):
    """Add glossy obsidian almond eyes + glowing cyan-mint bioluminescent dermal nodes."""
    head_parts = []
    spine_parts = []
    emissive_parts = []

    # Sculpted glossy obsidian almond eyes + subtle glowing bio-iris flecks
    for sy in (-1, 1):
        eye = add_sphere(col, f"Eye_{sy}", (0.242, sy * 0.030, 0.676 + dz), 0.024, scale=(1.32, 0.58, 0.80), rot=(0, math.radians(-10), sy * math.radians(24)), segs=20, rings=14, mat=eye_mat)
        head_parts.append(eye)
        # Subtle glowing cyan catch-slit inside eye so specimen reads dramatically in shadows
        iris = add_sphere(col, f"Iris_{sy}", (0.256, sy * 0.037, 0.676 + dz), 0.0075, scale=(0.8, 0.35, 1.15), rot=(0, math.radians(-10), sy * math.radians(24)), segs=12, rings=8, mat=glow_mat)
        head_parts.append(iris)
        emissive_parts.append(iris)

        # Temple bioluminescent crest speckles (inspired by deep-sea fauna / Area 1051 aesthetic)
        for ti, (tx, ty, tz, tr) in enumerate((
            (0.215, sy * 0.044, 0.704, 0.0052),
            (0.186, sy * 0.046, 0.715, 0.0058),
            (0.154, sy * 0.043, 0.722, 0.0050),
            (0.122, sy * 0.036, 0.726, 0.0042),
            (0.094, sy * 0.026, 0.728, 0.0036),
        )):
            nd = add_sphere(col, f"TempleNode_{sy}_{ti}", (tx, ty, tz + dz), tr, scale=(1.3, 0.6, 0.9), segs=10, rings=8, mat=glow_mat)
            head_parts.append(nd)
            emissive_parts.append(nd)

    # Dorsal spine bioluminescent nodes embedded flush into skin (split Spine vs Pelvis!)
    spine_nodes = []
    pelvis_nodes = []
    for si, (sx, sz, sr) in enumerate((
        (0.118, 0.606, 0.0062),
        (0.088, 0.572, 0.0074),
        (0.064, 0.535, 0.0078),
        (0.044, 0.496, 0.0068),
        (0.028, 0.456, 0.0058),
        (0.016, 0.415, 0.0050),
    )):
        nd = add_sphere(col, f"SpineNode_{si}", (sx - 0.032, 0.0, sz + dz), sr, scale=(0.9, 1.15, 1.35), segs=10, rings=8, mat=glow_mat)
        if si < 4:
            spine_nodes.append(nd)
        else:
            pelvis_nodes.append(nd)
        emissive_parts.append(nd)

    return head_parts, spine_nodes, pelvis_nodes, emissive_parts


def build_armature(col, body, dz, head_parts, spine_nodes, pelvis_nodes):
    arm_data = bpy.data.armatures.new("Unseen_Rig_Data")
    arm = bpy.data.objects.new("Unseen_Rig", arm_data)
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

    root = add_b("Root", (0, 0, -dz), (0.12, 0, -dz))
    pelvis = add_b("Pelvis", JOINTS["pelvis"], JOINTS["spine1"], root, False)
    spine = add_b("Spine", JOINTS["spine1"], JOINTS["spine2"], pelvis, True)
    neck = add_b("Neck", JOINTS["spine2"], JOINTS["head_base"], spine, True)
    add_b("Head", JOINTS["head_base"], JOINTS["head_tip"], neck, True)

    for sy, side in ((-1, "R"), (1, "L")):
        sh = (0.09, sy * 0.080, 0.555)
        el = (0.04, sy * 0.094, 0.385)
        wr = (0.125, sy * 0.082, 0.220)
        ha = (0.145, sy * 0.078, 0.120)
        ua = add_b(f"UpperArm.{side}", sh, el, spine, False)
        fa = add_b(f"Forearm.{side}", el, wr, ua, True)
        add_b(f"Hand.{side}", wr, ha, fa, True)

        hip = (-0.005, sy * 0.054, 0.355)
        kn  = (0.068, sy * 0.056, 0.230)
        an  = (-0.022, sy * 0.052, 0.105)
        ft  = (0.098, sy * 0.052, 0.014)
        th = add_b(f"Thigh.{side}", hip, kn, pelvis, False)
        sn = add_b(f"Shin.{side}", kn, an, th, True)
        add_b(f"Foot.{side}", an, ft, sn, True)

    bpy.ops.object.mode_set(mode='OBJECT')

    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')

    bind_rigid(arm, head_parts, "Head")
    bind_rigid(arm, spine_nodes, "Spine")
    bind_rigid(arm, pelvis_nodes, "Pelvis")
    return arm


CLIPS = [
    ("idle",         0, 6,  8, True,  []),
    ("walk",         6, 8, 12, True,  [2, 6]),
    ("run",         14, 8, 16, True,  [1, 5]),
    ("crouch_idle", 22, 4,  6, True,  []),
    ("hide",        26, 2,  4, True,  []),
    ("crawl",       28, 8, 12, True,  [2, 6]),
    ("jump",        36, 4, 12, False, []),
    ("fall_land",   40, 4, 12, False, [3]),
    ("climb",       44, 6, 10, True,  [1, 4]),
    ("hang",        50, 2,  4, True,  []),
    ("swim",        52, 6, 10, True,  []),
    ("captured",    58, 6, 10, False, []),
    ("push_idle",   64, 2,  4, True,  []),
    ("push",        66, 6, 10, True,  [1, 4]),
]


def reset_pose(arm):
    for pb in arm.pose.bones:
        pb.rotation_mode = 'XYZ'
        pb.rotation_euler = (0.0, 0.0, 0.0)
        pb.location = (0.0, 0.0, 0.0)


def set_pitch(arm, name, deg_ccw):
    pb = arm.pose.bones.get(name)
    if pb:
        pb.rotation_euler = (0.0, 0.0, math.radians(deg_ccw))


def move_bone_w(arm, name, world_delta):
    pb = arm.pose.bones.get(name)
    if pb:
        pb.location = pb.bone.matrix_local.to_3x3().inverted() @ Vector(world_delta)


def apply_pose(arm, clip, t):
    reset_pose(arm)
    p = t * 2.0 * math.pi
    s = math.sin(p)
    c = math.cos(p)

    if clip == "idle":
        move_bone_w(arm, "Pelvis", (0, 0, s * 0.008))
        set_pitch(arm, "Spine", -s * 3.5)
        set_pitch(arm, "Head", s * 5.0 - 4.0)
        set_pitch(arm, "UpperArm.L", 5 + s * 3)
        set_pitch(arm, "UpperArm.R", -3 - s * 3)
    elif clip == "walk":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.018 - 0.01))
        set_pitch(arm, "Spine", -11 - s * 4)
        set_pitch(arm, "Head", 10 + s * 3)
        set_pitch(arm, "Thigh.L", s * 34)
        set_pitch(arm, "Shin.L", -max(0, -c) * 30)
        set_pitch(arm, "Thigh.R", -s * 34)
        set_pitch(arm, "Shin.R", -max(0, c) * 30)
        set_pitch(arm, "UpperArm.L", -s * 24)
        set_pitch(arm, "Forearm.L", 16)
        set_pitch(arm, "UpperArm.R", s * 24)
        set_pitch(arm, "Forearm.R", 16)
    elif clip == "run":
        move_bone_w(arm, "Pelvis", (0, 0, abs(c) * 0.030 - 0.034))
        set_pitch(arm, "Pelvis", -20)
        set_pitch(arm, "Spine", -22 - s * 7)
        set_pitch(arm, "Head", 30)
        set_pitch(arm, "Thigh.L", s * 52)
        set_pitch(arm, "Shin.L", -max(0, -c) * 52)
        set_pitch(arm, "Thigh.R", -s * 52)
        set_pitch(arm, "Shin.R", -max(0, c) * 52)
        set_pitch(arm, "UpperArm.L", -s * 42)
        set_pitch(arm, "Forearm.L", 32)
        set_pitch(arm, "UpperArm.R", s * 42)
        set_pitch(arm, "Forearm.R", 32)
    elif clip == "crouch_idle":
        # Kept comfortably inside frame (never clipped below Z=0!)
        move_bone_w(arm, "Pelvis", (0, 0, -0.105 + s * 0.006))
        set_pitch(arm, "Pelvis", -24)
        set_pitch(arm, "Spine", -20 - s * 3)
        set_pitch(arm, "Head", 34)
        set_pitch(arm, "Thigh.L", 52)
        set_pitch(arm, "Shin.L", -64)
        set_pitch(arm, "Thigh.R", 46)
        set_pitch(arm, "Shin.R", -58)
        set_pitch(arm, "UpperArm.L", 38)
        set_pitch(arm, "Forearm.L", 16)
        set_pitch(arm, "UpperArm.R", 30)
        set_pitch(arm, "Forearm.R", 14)
    elif clip == "hide":
        move_bone_w(arm, "Pelvis", (0, 0, -0.135))
        set_pitch(arm, "Pelvis", -40)
        set_pitch(arm, "Spine", -24)
        set_pitch(arm, "Head", 42)
        set_pitch(arm, "Thigh.L", 64)
        set_pitch(arm, "Shin.L", -78)
        set_pitch(arm, "Thigh.R", 64)
        set_pitch(arm, "Shin.R", -78)
        set_pitch(arm, "UpperArm.L", 54)
        set_pitch(arm, "UpperArm.R", 54)
    elif clip == "crawl":
        # Grounded low stealth crawl staying cleanly above Z=0!
        move_bone_w(arm, "Pelvis", (-0.04, 0, -0.055 + abs(s) * 0.012))
        set_pitch(arm, "Pelvis", -48)
        set_pitch(arm, "Spine", -14 - s * 5)
        set_pitch(arm, "Head", 48)
        set_pitch(arm, "Thigh.L", 48 + s * 22)
        set_pitch(arm, "Shin.L", -52 - s * 14)
        set_pitch(arm, "Thigh.R", 48 - s * 22)
        set_pitch(arm, "Shin.R", -52 + s * 14)
        set_pitch(arm, "UpperArm.L", 50 - s * 22)
        set_pitch(arm, "Forearm.L", 22)
        set_pitch(arm, "UpperArm.R", 50 + s * 22)
        set_pitch(arm, "Forearm.R", 22)
    elif clip == "jump":
        move_bone_w(arm, "Pelvis", (0, 0, 0.075 * math.sin(t * math.pi)))
        set_pitch(arm, "Spine", 10 - t * 22)
        set_pitch(arm, "Head", 6 + t * 8)
        set_pitch(arm, "Thigh.L", 44 * t)
        set_pitch(arm, "Shin.L", -56 * t)
        set_pitch(arm, "Thigh.R", 18 * t)
        set_pitch(arm, "Shin.R", -28 * t)
        set_pitch(arm, "UpperArm.L", 52 * t)
        set_pitch(arm, "UpperArm.R", 30 * t)
    elif clip == "fall_land":
        move_bone_w(arm, "Pelvis", (0, 0, -0.09 * t))
        set_pitch(arm, "Spine", -18 * t)
        set_pitch(arm, "Thigh.L", 42 * t)
        set_pitch(arm, "Shin.L", -58 * t)
        set_pitch(arm, "Thigh.R", 34 * t)
        set_pitch(arm, "Shin.R", -50 * t)
        set_pitch(arm, "UpperArm.L", 34 * t)
        set_pitch(arm, "UpperArm.R", 24 * t)
    elif clip == "climb":
        # Fixed bug (p was undefined before!) — clean hand-over-hand climbing
        move_bone_w(arm, "Pelvis", (0.04, 0, abs(s) * 0.028 - 0.01))
        set_pitch(arm, "Pelvis", -6 + s * 4)
        set_pitch(arm, "Spine", -8 - s * 4)
        set_pitch(arm, "Head", 18 + c * 4)
        set_pitch(arm, "UpperArm.L", 108 + s * 38)
        set_pitch(arm, "Forearm.L", 48 - s * 28)
        set_pitch(arm, "UpperArm.R", 108 - s * 38)
        set_pitch(arm, "Forearm.R", 48 + s * 28)
        set_pitch(arm, "Thigh.L", 42 - s * 32)
        set_pitch(arm, "Shin.L", -54 + s * 30)
        set_pitch(arm, "Thigh.R", 42 + s * 32)
        set_pitch(arm, "Shin.R", -54 - s * 30)
    elif clip == "hang":
        move_bone_w(arm, "Pelvis", (0, 0, -0.08))
        set_pitch(arm, "UpperArm.L", 132)
        set_pitch(arm, "UpperArm.R", 128)
        set_pitch(arm, "Thigh.L", 16 + s * 6)
        set_pitch(arm, "Thigh.R", -12 - s * 6)
    elif clip == "swim":
        move_bone_w(arm, "Pelvis", (0, 0, -0.04 + s * 0.02))
        set_pitch(arm, "Pelvis", -68 - s * 8)
        set_pitch(arm, "Spine", -s * 12)
        set_pitch(arm, "Head", 50)
        set_pitch(arm, "UpperArm.L", 82 + s * 32)
        set_pitch(arm, "UpperArm.R", 82 - s * 32)
        set_pitch(arm, "Thigh.L", -s * 24)
        set_pitch(arm, "Thigh.R", s * 24)
    elif clip == "captured":
        move_bone_w(arm, "Pelvis", (0, 0, -0.10 * t))
        set_pitch(arm, "Pelvis", 24 * t)
        set_pitch(arm, "Spine", 20 * t)
        set_pitch(arm, "Head", -28 * t)
        set_pitch(arm, "UpperArm.L", 98 * t)
        set_pitch(arm, "UpperArm.R", 85 * t)
        set_pitch(arm, "Thigh.L", 32 * t)
        set_pitch(arm, "Thigh.R", -22 * t)
    elif clip == "push_idle":
        move_bone_w(arm, "Pelvis", (-0.10, 0.0, -0.056 + s * 0.005))
        set_pitch(arm, "Pelvis", -24 - s * 1.2)
        set_pitch(arm, "Spine", -14 - s * 1.8)
        set_pitch(arm, "Neck", 12)
        set_pitch(arm, "Head", 22 + s * 1.5)
        set_pitch(arm, "UpperArm.L", 124 + s * 1.5)
        set_pitch(arm, "Forearm.L", 22 - s * 1.5)
        set_pitch(arm, "Hand.L", 58)
        set_pitch(arm, "UpperArm.R", 114 - s * 1.5)
        set_pitch(arm, "Forearm.R", 30 + s * 1.5)
        set_pitch(arm, "Hand.R", 54)
        set_pitch(arm, "Thigh.L", 44)
        set_pitch(arm, "Shin.L", -46)
        set_pitch(arm, "Foot.L", 24)
        set_pitch(arm, "Thigh.R", 12)
        set_pitch(arm, "Shin.R", -26)
        set_pitch(arm, "Foot.R", 32)
    elif clip == "push":
        heave = 0.5 + 0.5 * c
        move_bone_w(arm, "Pelvis", (-0.095 + c * 0.016, 0.0, -0.068 + abs(s) * 0.014))
        set_pitch(arm, "Pelvis", -30 - heave * 5.0)
        set_pitch(arm, "Spine", -16 - heave * 4.0)
        set_pitch(arm, "Neck", 12 + heave * 2.0)
        set_pitch(arm, "Head", 26 + heave * 3.0)
        set_pitch(arm, "UpperArm.L", 132 + c * 3.5)
        set_pitch(arm, "Forearm.L", 16 - c * 2.5)
        set_pitch(arm, "Hand.L", 62)
        set_pitch(arm, "UpperArm.R", 122 - c * 3.5)
        set_pitch(arm, "Forearm.R", 24 + c * 2.5)
        set_pitch(arm, "Hand.R", 58)
        set_pitch(arm, "Thigh.L", 30 + s * 28.0)
        set_pitch(arm, "Shin.L", -34 - max(0.0, -c) * 24.0)
        set_pitch(arm, "Foot.L", 22 + s * 10.0)
        set_pitch(arm, "Thigh.R", 30 - s * 28.0)
        set_pitch(arm, "Shin.R", -34 - max(0.0, c) * 24.0)
        set_pitch(arm, "Foot.R", 22 - s * 10.0)

    bpy.context.view_layer.update()


def main():
    clear_scene()
    scene = bpy.context.scene
    col_char = get_col("Alien")
    col_cam = get_col("Cameras_Lights")

    # Rich mid-tone damp slate-teal alien hide (reads dramatically under BOTH shadow and light!)
    skin_mat = make_pbr_material(
        "Alien_Skin_V3",
        color_low=(0.14, 0.21, 0.24),
        color_high=(0.42, 0.56, 0.60),
        rough=0.34,
        metal=0.04,
        noise_scale=11.0,
        bump_strength=0.22,
        ao_dist=0.10,
        ao_factor=0.72,
        coat=0.45,
        coat_rough=0.18,
        voronoi_scale=130.0,
    )
    eye_mat = make_pbr_material(
        "Alien_ObsidianEye",
        color_low=(0.01, 0.015, 0.025),
        color_high=(0.03, 0.045, 0.065),
        rough=0.05,
        metal=0.15,
        bump_strength=0.0,
        coat=1.0,
        coat_rough=0.02,
    )
    glow_mat = make_emissive_material("Alien_BioGlow", (0.28, 0.96, 0.88), strength=2.6)

    body, dz = build_alien_body(col_char, skin_mat)
    head_parts, spine_nodes, pelvis_nodes, emissive_parts = build_eyes_and_bionodes(col_char, dz, eye_mat, glow_mat)
    arm = build_armature(col_char, body, dz, head_parts, spine_nodes, pelvis_nodes)
    all_meshes = [body] + head_parts + spine_nodes + pelvis_nodes

    setup_studio_lighting(col_cam, target=(0.06, 0.0, 0.42), dist=2.2, energy_scale=0.85)

    # Generous ortho framing (1.28m, centered at Z=0.40) so crouch, crawl, jump & climb NEVER clip!
    cam_d = bpy.data.cameras.new("Ortho_Side")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = 1.28
    cam_ortho = bpy.data.objects.new("Ortho_Side", cam_d)
    cam_ortho.location = Vector((0.06, -2.6, 0.40))
    cam_ortho.rotation_euler = (math.radians(90), 0.0, 0.0)
    link_obj(cam_ortho, col_cam)

    cam34_d = bpy.data.cameras.new("Persp_34")
    cam34_d.lens = 58.0
    cam34 = bpy.data.objects.new("Persp_34", cam34_d)
    cam34.location = Vector((1.10, -1.20, 0.62))
    cam34.rotation_euler = (Vector((0.08, 0.0, 0.42)) - cam34.location).to_track_quat('-Z', 'Y').to_euler()
    link_obj(cam34, col_cam)

    scene.camera = cam_ortho
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)

    # Render crisp inspection previews
    configure_cycles(scene, samples=32, res_x=512, res_y=512, transparent=False, denoise=True)
    scene.view_settings.view_transform = 'AgX'

    apply_pose(arm, "idle", 0.0)
    scene.camera = cam_ortho
    scene.render.filepath = PREVIEW_SIDE
    bpy.ops.render.render(write_still=True)

    scene.camera = cam34
    scene.render.filepath = PREVIEW_34
    bpy.ops.render.render(write_still=True)

    apply_pose(arm, "crawl", 0.25)
    scene.camera = cam_ortho
    scene.render.filepath = PREVIEW_CRAWL
    bpy.ops.render.render(write_still=True)

    if PREVIEWS_ONLY:
        return

    scene.camera = cam_ortho
    bake_sprite_atlas(
        scene, arm, all_meshes, emissive_parts, CLIPS, apply_pose,
        COLS, ROWS, FRAME_SIZE, FRAME_SIZE, TMP_FRAMES,
        ALBEDO_ATLAS, NORMAL_ATLAS, EMISSIVE_ATLAS, albedo_samples=14
    )

    meta = {
        "frameWidth": FRAME_SIZE,
        "frameHeight": FRAME_SIZE,
        "cols": COLS,
        "rows": ROWS,
        "emissive": "sprites/alien_emissive.png",
        "clips": {
            name: {"start": s, "count": c, "fps": fps, "loop": lp, "footFrames": ff}
            for (name, s, c, fps, lp, ff) in CLIPS
        }
    }
    with open(SHEET_JSON, "w") as f:
        json.dump(meta, f, indent=2)
    print("Alien V3 complete!")


if __name__ == "__main__":
    main()
