"""
THE UNSEEN (AREA 1051) — AAA 3D INDUSTRIAL ENVIRONMENT ASSET BAKER (V3)
Bakes rich mid-tone Cycles PBR albedo + real non-denoised tangent-space normal maps
with multi-layered geometry, weathering, grime streaks, bolts, hazard stripes,
shattered glass triangles, fans, dials, and stenciled AREA 1051 signage!
"""
import bpy
import bmesh
import math
import os
import sys
import random
import numpy as np
from mathutils import Vector

sys.path.insert(0, r"E:\Burrowbound\tools")
from blender_common import (
    clear_scene, get_col, link_obj, set_smooth, configure_cycles,
    make_normal_bake_material, make_pbr_material, make_emissive_material,
    add_box, add_cyl, add_cone, add_sphere, add_cable, save_atlas_png
)

ENV_DIR = r"E:\Burrowbound\app\src\main\assets\env"
os.makedirs(ENV_DIR, exist_ok=True)
random.seed(1051)


def setup_ortho_bake(res_x, res_y, ortho_scale, center_z=0.0, transparent=True, sensor_fit='HORIZONTAL', bg=(0.30, 0.34, 0.38)):
    scene = bpy.context.scene
    configure_cycles(scene, samples=22, res_x=res_x, res_y=res_y, transparent=transparent, denoise=True)
    world = bpy.data.worlds.new("EnvWorld")
    scene.world = world
    bg_node = world.node_tree.nodes.get("Background")
    bg_node.inputs["Color"].default_value = (*bg, 1.0)
    bg_node.inputs["Strength"].default_value = 0.90

    col = get_col("EnvLights")
    for name, loc, en, col_rgb, sz in (
        ("Key",  (1.6, -3.4, center_z + 2.4), 140.0, (0.90, 0.96, 1.0), 2.4),
        ("Fill", (-2.0, -2.6, center_z + 0.8), 68.0, (0.68, 0.80, 0.90), 2.6),
        ("Rim",  (0.0, 2.2, center_z + 2.0),   55.0, (1.0, 0.92, 0.78), 2.0),
    ):
        ld = bpy.data.lights.new(name, type='AREA')
        ld.energy = en
        ld.color = col_rgb
        ld.size = sz
        lo = bpy.data.objects.new(name, ld)
        lo.location = Vector(loc)
        lo.rotation_euler = (Vector((0, 0, center_z)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
        link_obj(lo, col)

    cd = bpy.data.cameras.new("Cam")
    cd.type = 'ORTHO'
    cd.ortho_scale = ortho_scale
    cd.sensor_fit = sensor_fit
    cam = bpy.data.objects.new("Cam", cd)
    cam.location = Vector((0.0, -4.5, center_z))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col)
    scene.camera = cam


def render_pair(name, res_x, res_y, ortho_scale, center_z, build_fn, transparent=True, bake_normal=True, sensor_fit='HORIZONTAL', samples=20):
    clear_scene()
    setup_ortho_bake(res_x, res_y, ortho_scale, center_z, transparent, sensor_fit=sensor_fit)
    col = get_col("Prop")
    meshes = build_fn(col)
    scene = bpy.context.scene

    # Albedo
    configure_cycles(scene, samples=samples, res_x=res_x, res_y=res_y, transparent=transparent, denoise=True)
    scene.view_settings.view_transform = 'AgX'
    alb_path = os.path.join(ENV_DIR, f"{name}_albedo.png")
    scene.render.filepath = alb_path
    bpy.ops.render.render(write_still=True)

    # Normal (NO denoising, Raw, background filled with neutral tangent normal!)
    if bake_normal:
        norm_mat = make_normal_bake_material()
        for m in meshes:
            if m and m.type == 'MESH':
                m.data.materials.clear()
                m.data.materials.append(norm_mat)
        bg_node = scene.world.node_tree.nodes.get("Background")
        if bg_node:
            bg_node.inputs["Strength"].default_value = 0.0
        configure_cycles(scene, samples=4, res_x=res_x, res_y=res_y, transparent=transparent, denoise=False)
        scene.view_settings.view_transform = 'Raw'
        nrm_tmp = os.path.join(ENV_DIR, f"__tmp_{name}_n.png")
        scene.render.filepath = nrm_tmp
        bpy.ops.render.render(write_still=True)
        im = bpy.data.images.load(nrm_tmp, check_existing=False)
        px = np.array(im.pixels[:], dtype=np.float32).reshape((res_y, res_x, 4))
        bpy.data.images.remove(im)
        os.remove(nrm_tmp)
        if transparent:
            a = px[:, :, 3:4]
            px[:, :, :3] = px[:, :, :3] * a + np.array([0.5, 0.5, 1.0], dtype=np.float32) * (1.0 - a)
        save_atlas_png(px, os.path.join(ENV_DIR, f"{name}_normal.png"), raw=True)
    print(f"BAKED ENV: {name}")


def add_shard(col, name, pts, depth=0.025, mat=None):
    """Build jagged triangular/polygon glass shard instead of flat squares!"""
    bm = bmesh.new()
    front = [bm.verts.new(Vector((x, y - depth * 0.5, z))) for (x, y, z) in pts]
    back = [bm.verts.new(Vector((x, y + depth * 0.5, z))) for (x, y, z) in pts]
    bm.faces.new(front)
    bm.faces.new(list(reversed(back)))
    n = len(pts)
    for i in range(n):
        j = (i + 1) % n
        bm.faces.new([front[i], back[i], back[j], front[j]])
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = bpy.data.objects.new(name, me)
    link_obj(o, col)
    o.data.materials.append(mat)
    return o


# ==============================================================================
# AAA INDUSTRIAL ASSETS
# ==============================================================================

def build_wall_concrete(col):
    """Brutalist poured-concrete laboratory wall with formwork grooves, conduit & wainscoting."""
    m_conc = make_pbr_material("WConc", (0.20, 0.22, 0.24), (0.38, 0.41, 0.44), rough=0.80, noise_scale=7.5, bump_strength=0.38, streak_z=2.4)
    m_dark = make_pbr_material("WConcDark", (0.11, 0.13, 0.14), (0.22, 0.25, 0.27), rough=0.84, noise_scale=9.0, bump_strength=0.34, streak_z=3.0)
    m_steel = make_pbr_material("WSteel", (0.18, 0.20, 0.22), (0.36, 0.39, 0.42), rough=0.42, metal=0.78, noise_scale=14.0, bump_strength=0.16)
    ms = [
        add_box(col, "BackSlab", (0, 0.18, 0), (2.2, 0.12, 2.2), bevel=0.0, mat=m_dark),
        # Tall vertical brutalist architectural slabs (NOT puffy square pillows!)
        add_box(col, "SlabL", (-0.66, 0.10, 0.08), (0.64, 0.06, 1.56), bevel=0.008, mat=m_conc),
        add_box(col, "SlabC", (0.00, 0.10, 0.08), (0.64, 0.06, 1.56), bevel=0.008, mat=m_conc),
        add_box(col, "SlabR", (0.66, 0.10, 0.08), (0.64, 0.06, 1.56), bevel=0.008, mat=m_conc),
        # Upper frieze beam & lower concrete dado rail / wainscoting
        add_box(col, "TopBeam", (0, 0.06, 0.90), (2.2, 0.10, 0.22), bevel=0.012, mat=m_dark),
        add_box(col, "DadoRail", (0, 0.04, -0.34), (2.2, 0.10, 0.07), bevel=0.008, mat=m_steel),
        add_box(col, "LowerDado", (0, 0.09, -0.70), (2.2, 0.08, 0.66), bevel=0.006, mat=m_dark),
        # Subtle recessed cable conduit + mounting clamps
        add_cyl(col, "Cond1", (-0.88, 0.05, 0.0), 0.018, 2.2, mat=m_steel),
        add_cyl(col, "Cond2", (-0.82, 0.05, 0.0), 0.013, 2.2, mat=m_steel),
        add_box(col, "CondH", (0.0, 0.05, 0.62), (2.2, 0.04, 0.032), bevel=0.005, mat=m_steel),
    ]
    # Small authentic concrete formwork tie-rod holes (tiny, recessed)
    for sx in (-0.66, 0.0, 0.66):
        for rx in (-0.22, 0.22):
            for rz in (-0.16, 0.22, 0.56):
                ms.append(add_cyl(col, "Tie", (sx + rx, 0.065, rz), 0.010, 0.018, rot=(math.radians(90), 0, 0), verts=10, mat=m_dark))
    return ms


def build_wall_lab_window(col):
    """Multi-pane reinforced observation bay with lit server racks, desks & jagged cracked glass."""
    m_c = make_pbr_material("LWConc", (0.18, 0.20, 0.22), (0.34, 0.37, 0.40), rough=0.78, noise_scale=8.0, bump_strength=0.30, streak_z=2.0)
    m_s = make_pbr_material("LWSteel", (0.16, 0.18, 0.20), (0.38, 0.41, 0.44), rough=0.38, metal=0.80, noise_scale=16.0, bump_strength=0.14)
    m_d = make_pbr_material("LWRoom", (0.04, 0.06, 0.08), (0.09, 0.12, 0.15), rough=0.88)
    m_glow_t = make_emissive_material("LWTeal", (0.16, 0.66, 0.72), strength=0.95)
    m_glow_a = make_emissive_material("LWAmber", (0.95, 0.52, 0.16), strength=1.15)
    m_glass = make_pbr_material("LWGlass", (0.36, 0.48, 0.54), (0.64, 0.76, 0.82), rough=0.10, metal=0.12, coat=1.0, bump_strength=0.04)

    ms = [
        add_box(col, "BackWall", (0, 0.52, 0), (2.2, 0.1, 2.2), bevel=0.0, mat=m_d),
        # Subtle backlit server racks inside the control room
        add_box(col, "Rack1", (-0.56, 0.40, 0.02), (0.34, 0.18, 0.90), bevel=0.012, mat=m_s),
        add_box(col, "Rack2", (0.56, 0.40, 0.02), (0.34, 0.18, 0.90), bevel=0.012, mat=m_s),
        add_box(col, "MonScr1", (-0.18, 0.36, -0.08), (0.28, 0.04, 0.18), bevel=0.006, mat=m_glow_t),
        add_box(col, "MonScr2", (0.20, 0.36, -0.10), (0.24, 0.04, 0.16), bevel=0.006, mat=m_glow_t),
        add_box(col, "RackLED1", (-0.56, 0.30, 0.24), (0.16, 0.02, 0.03), mat=m_glow_a),
        add_box(col, "RackLED2", (-0.56, 0.30, 0.12), (0.16, 0.02, 0.03), mat=m_glow_t),
        add_box(col, "RackLED3", (0.56, 0.30, 0.20), (0.16, 0.02, 0.03), mat=m_glow_t),
        # Thick outer concrete wall aperture
        add_box(col, "TopW", (0, 0.06, 0.72), (2.2, 0.24, 0.64), bevel=0.015, mat=m_c),
        add_box(col, "BotW", (0, 0.06, -0.72), (2.2, 0.24, 0.64), bevel=0.015, mat=m_c),
        add_box(col, "LeftW", (-0.88, 0.06, 0), (0.44, 0.24, 0.92), bevel=0.015, mat=m_c),
        add_box(col, "RightW", (0.88, 0.06, 0), (0.44, 0.24, 0.92), bevel=0.015, mat=m_c),
        # Steel window frame + heavy bolted mullions
        add_box(col, "Sill", (0, -0.04, -0.40), (1.38, 0.14, 0.06), bevel=0.008, mat=m_s),
        add_box(col, "Header", (0, -0.04, 0.40), (1.38, 0.14, 0.06), bevel=0.008, mat=m_s),
        add_box(col, "Mull1", (-0.28, -0.02, 0), (0.05, 0.10, 0.80), bevel=0.006, mat=m_s),
        add_box(col, "Mull2", (0.28, -0.02, 0), (0.05, 0.10, 0.80), bevel=0.006, mat=m_s),
        # Jagged shattered security glass shards clinging to frame edges
        add_shard(col, "Sh1", [(-0.66, -0.03, 0.37), (-0.34, -0.03, 0.37), (-0.42, -0.03, 0.14), (-0.56, -0.03, 0.04), (-0.66, -0.03, -0.06)], 0.02, m_glass),
        add_shard(col, "Sh2", [(0.66, -0.03, 0.37), (0.40, -0.03, 0.37), (0.50, -0.03, 0.12), (0.66, -0.03, 0.02)], 0.02, m_glass),
        add_shard(col, "Sh3", [(0.26, -0.03, -0.37), (0.66, -0.03, -0.37), (0.66, -0.03, -0.10), (0.44, -0.03, -0.22)], 0.02, m_glass),
        add_shard(col, "Sh4", [(-0.66, -0.03, -0.37), (-0.32, -0.03, -0.37), (-0.46, -0.03, -0.16)], 0.02, m_glass),
    ]
    return ms


def build_wall_pipes(col):
    m_bg = make_pbr_material("WPBg", (0.14, 0.16, 0.18), (0.26, 0.29, 0.32), rough=0.76, metal=0.25, noise_scale=10.0, bump_strength=0.30, streak_z=2.5)
    m_p = make_pbr_material("WPPipe", (0.24, 0.27, 0.30), (0.48, 0.52, 0.56), rough=0.34, metal=0.85, noise_scale=16.0, bump_strength=0.14)
    m_rust = make_pbr_material("WPRust", (0.28, 0.17, 0.11), (0.46, 0.28, 0.18), rough=0.68, metal=0.45, noise_scale=14.0, bump_strength=0.28)
    m_val = make_pbr_material("WPValve", (0.56, 0.14, 0.10), (0.78, 0.22, 0.14), rough=0.42, metal=0.35)
    m_dial = make_emissive_material("WPDial", (0.78, 0.88, 0.82), strength=0.65)
    ms = [add_box(col, "Bg", (0, 0.26, 0), (2.2, 0.12, 2.2), bevel=0.0, mat=m_bg)]
    for pz, r, mat_u in ((-0.70, 0.09, m_p), (-0.44, 0.06, m_rust), (0.34, 0.105, m_p), (0.64, 0.065, m_rust), (0.82, 0.04, m_p)):
        ms.append(add_cyl(col, "PipeH", (0, 0.06, pz), r, 2.2, rot=(0, math.radians(90), 0), mat=mat_u))
        for fx in (-0.65, 0.0, 0.65):
            ms.append(add_cyl(col, "Flange", (fx, 0.06, pz), r * 1.36, 0.055, rot=(0, math.radians(90), 0), mat=m_p))
            ms.append(add_box(col, "Bracket", (fx, 0.15, pz), (0.04, 0.14, r * 2.7), bevel=0.004, mat=m_bg))
    # Vertical risers + spoked valve wheel + pressure gauge
    ms.append(add_cyl(col, "VertP1", (-0.36, 0.02, 0.0), 0.052, 2.2, mat=m_p))
    ms.append(add_cyl(col, "VertP2", (-0.22, 0.04, 0.0), 0.032, 2.2, mat=m_rust))
    bpy.ops.mesh.primitive_torus_add(major_radius=0.14, minor_radius=0.020, location=(0.38, -0.05, 0.02), rotation=(math.radians(90), 0, 0))
    vw = bpy.context.active_object; link_obj(vw, col); set_smooth(vw); vw.data.materials.append(m_val); ms.append(vw)
    for si in range(3):
        ms.append(add_cyl(col, "Spoke", (0.38, -0.05, 0.02), 0.012, 0.28, rot=(0, si * math.pi / 3.0, 0), mat=m_val))
    ms.append(add_cyl(col, "GaugeCase", (0.38, -0.04, 0.34), 0.085, 0.06, rot=(math.radians(90), 0, 0), mat=m_p))
    ms.append(add_cyl(col, "GaugeFace", (0.38, -0.075, 0.34), 0.066, 0.01, rot=(math.radians(90), 0, 0), mat=m_dial))
    ms.append(add_cable(col, "Cab1", [(-1.05, -0.02, 0.18), (-0.42, -0.08, -0.18), (0.32, -0.06, -0.12), (1.05, -0.02, 0.22)], 0.020, mat=m_bg))
    ms.append(add_cable(col, "Cab2", [(-1.05, 0.0, 0.08), (-0.30, -0.05, -0.26), (0.46, -0.04, -0.20), (1.05, 0.0, 0.10)], 0.014, mat=m_rust))
    return ms


def build_floor_grating(col):
    m = make_pbr_material("FGSteel", (0.20, 0.22, 0.24), (0.42, 0.45, 0.48), rough=0.40, metal=0.84, noise_scale=16.0, bump_strength=0.18)
    m_haz = make_pbr_material("FGHaz", (0.58, 0.40, 0.10), (0.76, 0.54, 0.16), rough=0.55, metal=0.25)
    ms = [
        add_box(col, "TopRail", (0, 0, 0.14), (2.2, 0.42, 0.09), bevel=0.010, mat=m),
        add_box(col, "BotRail", (0, 0, -0.14), (2.2, 0.38, 0.08), bevel=0.010, mat=m),
    ]
    for x in (-0.88, -0.44, 0.0, 0.44, 0.88):
        ms.append(add_box(col, "TrussA", (x - 0.11, 0.02, 0.0), (0.055, 0.28, 0.28), rot=(0, 0.62, 0), bevel=0.005, mat=m))
        ms.append(add_box(col, "TrussB", (x + 0.11, 0.02, 0.0), (0.055, 0.28, 0.28), rot=(0, -0.62, 0), bevel=0.005, mat=m))
        ms.append(add_cyl(col, "Bolt", (x, -0.20, 0.14), 0.020, 0.03, rot=(math.radians(90), 0, 0), mat=m_haz))
    return ms


def build_containment_pod(col, broken=True):
    """High-detail Area 1051 bio-containment stasis cylinder with jagged broken glass & specimen fluid."""
    m_steel = make_pbr_material("PodSt", (0.20, 0.23, 0.25), (0.44, 0.48, 0.52), rough=0.36, metal=0.84, noise_scale=12.0, bump_strength=0.16)
    m_dark = make_pbr_material("PodDk", (0.07, 0.08, 0.09), (0.16, 0.18, 0.20), rough=0.62, metal=0.55)
    m_haz = make_pbr_material("PodHz", (0.56, 0.38, 0.10), (0.76, 0.54, 0.15), rough=0.48, metal=0.30)
    m_glass = make_pbr_material("PodGl", (0.34, 0.60, 0.62), (0.64, 0.88, 0.90), rough=0.08, metal=0.08, coat=1.0, bump_strength=0.05)
    m_fluid = make_emissive_material("PodFluid", (0.14, 0.64, 0.62), strength=0.85)
    m_spec = make_pbr_material("PodSpec", (0.05, 0.09, 0.10), (0.12, 0.18, 0.19), rough=0.35, coat=0.6)
    m_red = make_emissive_material("PodAlert", (1.0, 0.20, 0.12), strength=2.6)

    ms = [
        # Stepped heavy octagonal steel base & crown cap
        add_cyl(col, "Base1", (0, 0, -0.84), 0.52, 0.14, verts=28, bevel=0.015, mat=m_dark),
        add_cyl(col, "Base2", (0, 0, -0.71), 0.46, 0.14, verts=28, bevel=0.012, mat=m_steel),
        add_cyl(col, "BaseRing", (0, 0, -0.61), 0.44, 0.06, verts=28, mat=m_haz),
        add_cyl(col, "Top1", (0, 0, 0.84), 0.50, 0.14, verts=28, bevel=0.015, mat=m_dark),
        add_cyl(col, "Top2", (0, 0, 0.71), 0.45, 0.14, verts=28, bevel=0.012, mat=m_steel),
        add_cyl(col, "TopRing", (0, 0, 0.61), 0.43, 0.06, verts=28, mat=m_haz),
        # Hydraulic corner pillars & clamp collars
        add_cyl(col, "StrutL", (-0.43, 0, 0), 0.042, 1.38, mat=m_steel),
        add_cyl(col, "StrutR", (0.43, 0, 0), 0.042, 1.38, mat=m_steel),
        add_box(col, "ClampL", (-0.43, -0.02, 0.0), (0.12, 0.12, 0.12), bevel=0.012, mat=m_dark),
        add_box(col, "ClampR", (0.43, -0.02, 0.0), (0.12, 0.12, 0.12), bevel=0.012, mat=m_dark),
        # Status beacon at top
        add_sphere(col, "Beacon", (0.0, -0.36, 0.86), 0.036, mat=m_red if broken else m_fluid),
        # Dark recessed interior cylinder
        add_cyl(col, "InnerCore", (0, 0.16, 0), 0.34, 1.22, mat=m_dark),
    ]
    # Small rivets along rim
    for ang in range(-3, 4):
        rx = math.sin(ang * 0.42) * 0.45
        ry = -math.cos(ang * 0.42) * 0.45
        ms.append(add_sphere(col, "RivB", (rx, ry, -0.71), 0.018, mat=m_dark))
        ms.append(add_sphere(col, "RivT", (rx, ry, 0.71), 0.018, mat=m_dark))

    if broken:
        # Jagged curved glass teeth clinging to TOP & BOTTOM rings (NOT 4 white squares!!)
        ms.append(add_shard(col, "ST1", [(-0.34, -0.24, 0.59), (-0.16, -0.28, 0.59), (-0.22, -0.26, 0.24), (-0.30, -0.25, 0.38)], 0.025, m_glass))
        ms.append(add_shard(col, "ST2", [(-0.08, -0.30, 0.59), (0.18, -0.28, 0.59), (0.10, -0.29, 0.34), (-0.02, -0.30, 0.44)], 0.025, m_glass))
        ms.append(add_shard(col, "ST3", [(0.22, -0.26, 0.59), (0.36, -0.22, 0.59), (0.34, -0.22, 0.18), (0.25, -0.26, 0.36)], 0.025, m_glass))
        ms.append(add_shard(col, "SB1", [(-0.35, -0.23, -0.59), (-0.10, -0.29, -0.59), (-0.18, -0.28, -0.32), (-0.32, -0.25, -0.14)], 0.025, m_glass))
        ms.append(add_shard(col, "SB2", [(0.08, -0.29, -0.59), (0.36, -0.23, -0.59), (0.34, -0.24, -0.22), (0.18, -0.28, -0.40)], 0.025, m_glass))
        # Shattered cables hanging loosely from ruptured ceiling socket
        ms.append(add_cable(col, "Umb1", [(-0.14, -0.06, 0.60), (-0.22, -0.18, 0.18), (-0.06, -0.14, -0.22)], 0.022, 0.7, mat=m_dark))
        ms.append(add_cable(col, "Umb2", [(0.16, -0.05, 0.60), (0.26, -0.18, 0.24), (0.10, -0.12, -0.08)], 0.017, 0.8, mat=m_haz))
        ms.append(add_cable(col, "Umb3", [(0.02, -0.04, 0.60), (0.04, -0.12, 0.32), (-0.04, -0.16, 0.10)], 0.014, 0.6, mat=m_steel))
    else:
        # Glowing cyan-teal bio-fluid column with suspended ominous dark specimen silhouette!
        ms.append(add_cyl(col, "FluidCol", (0, -0.02, 0), 0.33, 1.18, verts=28, mat=m_fluid))
        # Suspended alien specimen silhouette floating inside tank
        ms.append(add_sphere(col, "SpecHead", (0.02, -0.12, 0.28), 0.11, scale=(1.2, 0.85, 1.35), mat=m_spec))
        ms.append(add_sphere(col, "SpecTorso", (0.0, -0.10, 0.02), 0.13, scale=(1.0, 0.75, 1.65), mat=m_spec))
        ms.append(add_cable(col, "SpecTube", [(0.0, -0.10, 0.60), (0.02, -0.12, 0.38)], 0.018, mat=m_dark))
        ms.append(add_cable(col, "SpecLimbL", [(-0.08, -0.12, 0.08), (-0.16, -0.14, -0.18), (-0.10, -0.14, -0.44)], 0.022, 0.7, mat=m_spec))
        ms.append(add_cable(col, "SpecLimbR", [(0.08, -0.12, 0.08), (0.16, -0.14, -0.20), (0.08, -0.14, -0.42)], 0.022, 0.7, mat=m_spec))
    return ms


def build_machinery_turbine(col):
    """Massive industrial generator/turbine with recessed spinning fan blades, manifold & clear crawlspace."""
    m_s = make_pbr_material("MTSt", (0.19, 0.22, 0.24), (0.38, 0.42, 0.46), rough=0.42, metal=0.78, noise_scale=12.0, bump_strength=0.18)
    m_d = make_pbr_material("MTDk", (0.08, 0.09, 0.10), (0.18, 0.20, 0.22), rough=0.62, metal=0.60)
    m_haz = make_pbr_material("MTHaz", (0.58, 0.40, 0.10), (0.78, 0.56, 0.16), rough=0.48, metal=0.25)
    m_amber = make_emissive_material("MTAmber", (1.0, 0.58, 0.14), strength=1.8)
    ms = [
        # Main beveled turbine body elevated cleanly on legs (Z = -0.10..+0.56)
        add_box(col, "MainBody", (0, 0.04, 0.24), (1.76, 0.64, 0.62), bevel=0.032, mat=m_s),
        add_box(col, "KickStrip", (0, -0.285, -0.04), (1.74, 0.03, 0.075), bevel=0.006, mat=m_haz),
        # Four heavy braced steel legs (clear dark crawlspace underneath!)
        add_box(col, "LegL", (-0.76, 0.04, -0.34), (0.16, 0.52, 0.56), bevel=0.012, mat=m_d),
        add_box(col, "LegR", (0.76, 0.04, -0.34), (0.16, 0.52, 0.56), bevel=0.012, mat=m_d),
        add_box(col, "FootL", (-0.76, 0.04, -0.60), (0.24, 0.58, 0.05), bevel=0.008, mat=m_s),
        add_box(col, "FootR", (0.76, 0.04, -0.60), (0.24, 0.58, 0.05), bevel=0.008, mat=m_s),
        # Hollow intake duct housing (torus ring!) with REAL 7-blade turbine fan clearly visible!
        add_cyl(col, "FanWell", (0.48, -0.22, 0.26), 0.22, 0.08, rot=(math.radians(90), 0, 0), verts=24, mat=m_d),
        add_cyl(col, "FanHub", (0.48, -0.31, 0.26), 0.056, 0.09, rot=(math.radians(90), 0, 0), verts=16, mat=m_s),
        # Top exhaust manifold + flanged riser pipes
        add_cyl(col, "TopPipe1", (-0.48, 0.04, 0.62), 0.075, 0.28, mat=m_s),
        add_cyl(col, "TopPipe2", (-0.24, 0.04, 0.62), 0.075, 0.28, mat=m_s),
        add_cyl(col, "TopPipe3", (0.04, 0.04, 0.62), 0.052, 0.24, mat=m_d),
        add_box(col, "WarnBox", (-0.64, -0.285, 0.36), (0.14, 0.05, 0.16), bevel=0.008, mat=m_d),
        add_sphere(col, "WarnLight", (-0.64, -0.315, 0.40), 0.024, mat=m_amber),
    ]
    bpy.ops.mesh.primitive_torus_add(major_segments=32, minor_segments=14, major_radius=0.225, minor_radius=0.038, location=(0.48, -0.295, 0.26), rotation=(math.radians(90), 0, 0))
    fr = bpy.context.active_object; fr.name = "FanRing"; link_obj(fr, col); set_smooth(fr); fr.data.materials.append(m_s); ms.append(fr)
    # 7 angled fan blades pulled cleanly in front of dark well!
    for bi in range(7):
        ang = bi * (2.0 * math.pi / 7.0)
        bx = 0.48 + math.cos(ang) * 0.118
        bz = 0.26 + math.sin(ang) * 0.118
        ms.append(add_box(col, f"Blade{bi}", (bx, -0.310, bz), (0.15, 0.022, 0.046), rot=(0.25, -ang, 0), bevel=0.004, mat=m_s))
    # Cooling fins & louvers
    for iz in range(6):
        ms.append(add_box(col, f"Louver{iz}", (-0.18, -0.285, 0.04 + iz * 0.08), (0.68, 0.04, 0.036), rot=(0.22, 0, 0), bevel=0.004, mat=m_d))
    return ms


def build_lab_console(col):
    """Multi-screen tactical science console with glowing phosphor CRT screens, keyboard deck & chair."""
    m_s = make_pbr_material("LCSt", (0.20, 0.22, 0.24), (0.38, 0.41, 0.44), rough=0.45, metal=0.68, noise_scale=12.0, bump_strength=0.14)
    m_d = make_pbr_material("LCDk", (0.08, 0.09, 0.10), (0.18, 0.20, 0.22), rough=0.68, metal=0.35)
    m_scr = make_emissive_material("LCScr", (0.24, 0.86, 0.72), strength=1.5)
    m_scr2 = make_emissive_material("LCScr2", (0.98, 0.52, 0.16), strength=1.35)
    ms = [
        add_box(col, "DeskTop", (0, 0, 0.06), (1.58, 0.62, 0.085), bevel=0.015, mat=m_s),
        add_box(col, "LegL", (-0.68, 0, -0.28), (0.12, 0.52, 0.62), bevel=0.01, mat=m_d),
        add_box(col, "LegR", (0.68, 0, -0.28), (0.12, 0.52, 0.62), bevel=0.01, mat=m_d),
        add_box(col, "Keybd", (-0.18, -0.22, 0.115), (0.48, 0.16, 0.028), rot=(0.14, 0, 0), bevel=0.005, mat=m_d),
        # Monitor 1 with bezel + glowing phosphor glass
        add_box(col, "Mon1", (-0.36, 0.06, 0.30), (0.42, 0.26, 0.32), rot=(0, 0.04, 0.12), bevel=0.018, mat=m_s),
        add_box(col, "Scr1", (-0.36, -0.072, 0.30), (0.33, 0.02, 0.22), rot=(0, 0.04, 0.12), bevel=0.004, mat=m_scr),
        # Monitor 2 (tilted amber warning telemetry)
        add_box(col, "Mon2", (0.28, 0.06, 0.27), (0.48, 0.24, 0.28), rot=(0, -0.08, -0.10), bevel=0.018, mat=m_d),
        add_box(col, "Scr2", (0.28, -0.062, 0.27), (0.39, 0.02, 0.19), rot=(0, -0.08, -0.10), bevel=0.004, mat=m_scr2),
        # Swag cables tucked cleanly under desk
        add_cable(col, "Cab", [(-0.36, 0.02, 0.08), (-0.28, -0.10, -0.22), (-0.08, -0.06, -0.34), (0.24, -0.08, -0.18), (0.30, 0.02, 0.06)], 0.016, mat=m_d),
    ]
    return ms


def build_hazmat_rack(col):
    """Louvered steel containment locker with sculpted hanging hazmat suits (NOT marshmallows!)."""
    m_s = make_pbr_material("HRSt", (0.19, 0.22, 0.24), (0.36, 0.40, 0.42), rough=0.45, metal=0.72)
    m_suit = make_pbr_material("HRSuit", (0.48, 0.36, 0.12), (0.70, 0.54, 0.18), rough=0.72, metal=0.05, noise_scale=14.0, bump_strength=0.22)
    m_d = make_pbr_material("HRDk", (0.07, 0.08, 0.09), (0.16, 0.17, 0.18), rough=0.65)
    ms = [
        add_box(col, "LockerBack", (0, 0.16, 0), (1.02, 0.30, 1.54), bevel=0.02, mat=m_s),
        add_box(col, "ShelfTop", (0, 0.02, 0.64), (0.98, 0.42, 0.05), bevel=0.008, mat=m_d),
        add_cyl(col, "HangerBar", (0, -0.04, 0.54), 0.022, 0.96, rot=(0, math.radians(90), 0), mat=m_s),
    ]
    for sx in (-0.24, 0.24):
        # Sculpted hanging hazmat suit silhouette (hood, shoulders, torso, arms, twin legs)
        ms.append(add_sphere(col, "Hood", (sx, -0.06, 0.44), 0.088, scale=(1.0, 0.78, 1.25), mat=m_suit))
        ms.append(add_sphere(col, "Vis", (sx, -0.12, 0.44), 0.060, scale=(1.0, 0.35, 0.72), mat=m_d))
        ms.append(add_box(col, "Chest", (sx, -0.06, 0.16), (0.28, 0.16, 0.40), bevel=0.045, mat=m_suit))
        ms.append(add_cyl(col, "ArmL", (sx - 0.15, -0.06, 0.14), 0.048, 0.36, rot=(0, 0.14, 0), mat=m_suit))
        ms.append(add_cyl(col, "ArmR", (sx + 0.15, -0.06, 0.14), 0.048, 0.36, rot=(0, -0.14, 0), mat=m_suit))
        ms.append(add_cyl(col, "LegL", (sx - 0.07, -0.06, -0.26), 0.058, 0.46, mat=m_suit))
        ms.append(add_cyl(col, "LegR", (sx + 0.07, -0.06, -0.26), 0.058, 0.46, mat=m_suit))
    return ms


def build_crate_steel(col):
    m_s = make_pbr_material("CrSt", (0.24, 0.27, 0.29), (0.46, 0.50, 0.54), rough=0.42, metal=0.76, noise_scale=12.0, bump_strength=0.18)
    m_d = make_pbr_material("CrDk", (0.10, 0.12, 0.13), (0.22, 0.25, 0.27), rough=0.58, metal=0.58)
    m_haz = make_pbr_material("CrHz", (0.58, 0.40, 0.10), (0.78, 0.56, 0.16), rough=0.50, metal=0.22)
    ms = [add_box(col, "Core", (0, 0, 0), (0.98, 0.98, 0.98), bevel=0.025, mat=m_d)]
    for sx in (-0.46, 0.46):
        ms.append(add_box(col, "FrameV", (sx, -0.46, 0), (0.10, 0.09, 1.02), bevel=0.012, mat=m_s))
    for sz in (-0.46, 0.46):
        ms.append(add_box(col, "FrameH", (0, -0.46, sz), (1.02, 0.09, 0.10), bevel=0.012, mat=m_s))
    ms.append(add_box(col, "Diag1", (0, -0.47, 0), (1.12, 0.055, 0.085), rot=(0, math.radians(45), 0), bevel=0.008, mat=m_s))
    ms.append(add_box(col, "Diag2", (0, -0.47, 0), (1.12, 0.055, 0.085), rot=(0, math.radians(-45), 0), bevel=0.008, mat=m_s))
    ms.append(add_box(col, "LabelBand", (0, -0.49, 0.20), (0.48, 0.02, 0.14), bevel=0.004, mat=m_haz))
    return ms


def build_bulkhead_door(col):
    m_s = make_pbr_material("BDSt", (0.22, 0.25, 0.28), (0.44, 0.48, 0.52), rough=0.38, metal=0.82)
    m_d = make_pbr_material("BDDk", (0.09, 0.10, 0.12), (0.20, 0.22, 0.24), rough=0.58, metal=0.62)
    m_haz = make_pbr_material("BDHz", (0.62, 0.42, 0.10), (0.82, 0.58, 0.16), rough=0.46, metal=0.25)
    ms = [add_box(col, "Slab", (0, 0, 0), (0.42, 0.32, 1.88), bevel=0.02, mat=m_d)]
    for i, sz in enumerate((-0.72, -0.34, 0.04, 0.42, 0.78)):
        ms.append(add_box(col, f"Rib{i}", (0, -0.15, sz), (0.46, 0.085, 0.13), bevel=0.01, mat=m_haz if i in (0, 4) else m_s))
    return ms


def build_electrical_breaker(col):
    m_s = make_pbr_material("EBSt", (0.22, 0.25, 0.27), (0.42, 0.46, 0.48), rough=0.42, metal=0.72)
    m_d = make_pbr_material("EBDk", (0.08, 0.09, 0.10), (0.18, 0.20, 0.22), rough=0.58)
    m_haz = make_pbr_material("EBHz", (0.62, 0.44, 0.10), (0.82, 0.58, 0.14), rough=0.45)
    return [
        add_box(col, "Box", (0, 0, 0), (0.58, 0.28, 0.80), bevel=0.022, mat=m_s),
        add_box(col, "Door", (0, -0.14, 0.04), (0.44, 0.05, 0.54), bevel=0.01, mat=m_d),
        add_box(col, "Warn", (0, -0.17, 0.12), (0.22, 0.015, 0.16), bevel=0.004, mat=m_haz),
        add_cyl(col, "Lever", (0.34, -0.02, 0.06), 0.028, 0.28, rot=(0.45, 0, 0), mat=m_haz),
        add_cyl(col, "Cond", (0, 0, 0.58), 0.042, 0.42, mat=m_s),
    ]


def build_ceiling_fixture(col):
    m_s = make_pbr_material("CFSt", (0.18, 0.20, 0.22), (0.36, 0.39, 0.42), rough=0.40, metal=0.80)
    m_l = make_emissive_material("CFTube", (0.82, 0.94, 0.98), strength=2.6)
    return [
        add_box(col, "Hood", (0, 0, 0.08), (1.36, 0.28, 0.14), bevel=0.02, mat=m_s),
        add_cyl(col, "Tube", (0, 0, -0.02), 0.046, 1.24, rot=(0, math.radians(90), 0), mat=m_l),
        add_cyl(col, "RodL", (-0.52, 0, 0.28), 0.016, 0.34, mat=m_s),
        add_cyl(col, "RodR", (0.52, 0, 0.28), 0.016, 0.34, mat=m_s),
    ]


def build_security_camera(col):
    m_s = make_pbr_material("SCSt", (0.24, 0.27, 0.30), (0.48, 0.52, 0.56), rough=0.34, metal=0.82)
    m_d = make_pbr_material("SCLens", (0.04, 0.05, 0.06), (0.12, 0.13, 0.15), rough=0.10, metal=0.6)
    m_red = make_emissive_material("SCRED", (1.0, 0.16, 0.12), strength=3.0)
    return [
        add_box(col, "Mount", (0, 0, 0.32), (0.24, 0.24, 0.08), bevel=0.01, mat=m_s),
        add_cyl(col, "Arm", (0, 0, 0.18), 0.045, 0.28, mat=m_s),
        add_box(col, "Body", (0.12, 0, 0.02), (0.46, 0.20, 0.18), rot=(0, 0.28, 0), bevel=0.02, mat=m_s),
        add_cyl(col, "Lens", (0.35, 0, -0.05), 0.072, 0.09, rot=(0, math.radians(106), 0), mat=m_d),
        add_sphere(col, "Rec", (0.38, -0.06, -0.01), 0.018, mat=m_red),
    ]


def build_vent_duct(col):
    m = make_pbr_material("VDSt", (0.17, 0.19, 0.21), (0.36, 0.39, 0.42), rough=0.48, metal=0.72, noise_scale=12.0, bump_strength=0.18)
    m_d = make_pbr_material("VDDk", (0.06, 0.07, 0.08), (0.14, 0.16, 0.18), rough=0.75)
    ms = [
        add_box(col, "Back", (0, 0.22, 0), (2.2, 0.08, 0.56), bevel=0.0, mat=m_d),
        add_box(col, "Top", (0, 0, 0.24), (2.2, 0.42, 0.065), bevel=0.01, mat=m),
        add_box(col, "Bot", (0, 0, -0.24), (2.2, 0.42, 0.065), bevel=0.01, mat=m),
    ]
    for x in (-0.82, -0.41, 0.0, 0.41, 0.82):
        ms.append(add_box(col, "Rib", (x, 0.16, 0), (0.045, 0.09, 0.50), bevel=0.006, mat=m))
    return ms


def build_bio_growth(col):
    """Creeping gnarled dark-teal alien roots/mycelium climbing upward (NOT a sea urchin!)."""
    m_root = make_pbr_material("BGRoot", (0.06, 0.11, 0.12), (0.17, 0.27, 0.26), rough=0.28, coat=0.60, noise_scale=14.0, bump_strength=0.38)
    m_spore = make_emissive_material("BGSpore", (0.20, 0.94, 0.78), strength=2.2)
    ms = []
    rng = random.Random(404)
    for i in range(9):
        bx = -0.65 + (i / 8.0) * 1.30
        pts = [
            (bx, 0.08, -0.92),
            (bx * 0.75 + rng.uniform(-0.18, 0.18), -0.04, -0.35 + rng.uniform(-0.12, 0.12)),
            (bx * 0.50 + rng.uniform(-0.24, 0.24), 0.02, 0.18 + rng.uniform(-0.15, 0.20)),
            (bx * 0.42 + rng.uniform(-0.28, 0.28), -0.02, 0.65 + rng.uniform(-0.12, 0.22)),
        ]
        ms.append(add_cable(col, f"Vine{i}", pts, rng.uniform(0.036, 0.062), taper_end=0.14, mat=m_root))
        # Subtle glowing spore pods nestled along the climbing tendrils
        if i in (1, 3, 4, 6, 7):
            p = pts[2]
            ms.append(add_sphere(col, f"Pod{i}", (p[0], -0.05, p[2]), rng.uniform(0.028, 0.042), mat=m_spore))
    # Cross-wrapping tendril base
    ms.append(add_cable(col, "BaseRoot", [(-0.88, -0.04, -0.82), (-0.32, -0.08, -0.62), (0.34, -0.06, -0.68), (0.85, -0.02, -0.80)], 0.058, taper_end=0.35, mat=m_root))
    return ms


def build_kennel_cage(col):
    """Open-backed Area 1051 K9 steel holding kennel cage so snarling dog gleams cleanly behind bars!"""
    m_s = make_pbr_material("KCSt", (0.22, 0.25, 0.27), (0.44, 0.48, 0.52), rough=0.40, metal=0.84)
    m_haz = make_pbr_material("KCHz", (0.64, 0.36, 0.10), (0.84, 0.52, 0.14), rough=0.46)
    ms = [
        add_box(col, "TopFrame", (0, 0, 0.66), (2.24, 0.32, 0.10), bevel=0.012, mat=m_s),
        add_box(col, "BotFrame", (0, 0, -0.66), (2.24, 0.32, 0.10), bevel=0.012, mat=m_s),
        add_box(col, "MidRail", (0, -0.08, 0.04), (2.20, 0.08, 0.06), bevel=0.006, mat=m_haz),
        add_box(col, "SideL", (-1.08, 0, 0), (0.10, 0.32, 1.36), bevel=0.01, mat=m_s),
        add_box(col, "SideR", (1.08, 0, 0), (0.10, 0.32, 1.36), bevel=0.01, mat=m_s),
        add_box(col, "Placard", (-0.52, -0.14, 0.46), (0.38, 0.03, 0.20), bevel=0.005, mat=m_haz),
    ]
    for xi in range(-8, 9):
        ms.append(add_cyl(col, f"Bar{xi}", (xi * 0.120, -0.08, 0.0), 0.014, 1.28, mat=m_s))
    return ms


def build_fg_girder(col):
    m = make_pbr_material("FG", (0.04, 0.048, 0.055), (0.09, 0.105, 0.12), rough=0.68, metal=0.68)
    ms = [
        add_box(col, "Web", (0, 0, 0), (0.32, 0.24, 3.8), bevel=0.015, mat=m),
        add_box(col, "FlL", (-0.14, -0.10, 0), (0.08, 0.18, 3.8), bevel=0.01, mat=m),
        add_box(col, "FlR", (0.14, -0.10, 0), (0.08, 0.18, 3.8), bevel=0.01, mat=m),
        add_cable(col, "Cab", [(0.16, -0.12, 1.8), (0.28, -0.15, 0.5), (0.18, -0.12, -0.9), (0.25, -0.15, -1.8)], 0.024, mat=m),
    ]
    for zi in range(-5, 6):
        ms.append(add_box(col, "Brace", (0, -0.08, zi * 0.34), (0.28, 0.05, 0.04), rot=(0, 0.55 if zi % 2 == 0 else -0.55, 0), bevel=0.004, mat=m))
    return ms


def build_bg_facility_far(col):
    m = make_pbr_material("FarBG", (0.09, 0.11, 0.13), (0.20, 0.24, 0.28), rough=0.82, metal=0.35)
    m_lt = make_emissive_material("FarLamp", (0.68, 0.86, 0.92), strength=0.9)
    ms = []
    for x in (-1.6, -0.75, 0.25, 1.25):
        ms.append(add_box(col, "Col", (x, 0.4, 0), (0.19, 0.2, 2.2), bevel=0.01, mat=m))
        ms.append(add_box(col, "Lamp", (x, 0.28, 0.56), (0.10, 0.04, 0.04), mat=m_lt))
    ms.append(add_box(col, "TrussT", (0, 0.3, 0.56), (4.2, 0.2, 0.14), bevel=0.01, mat=m))
    ms.append(add_box(col, "TrussB", (0, 0.3, -0.45), (4.2, 0.2, 0.14), bevel=0.01, mat=m))
    bpy.ops.mesh.primitive_torus_add(major_radius=0.62, minor_radius=0.06, location=(-0.15, 0.35, 0.08), rotation=(math.radians(90), 0, 0))
    t = bpy.context.active_object; link_obj(t, col); set_smooth(t); t.data.materials.append(m); ms.append(t)
    for bi in range(8):
        ms.append(add_box(col, "Blade", (-0.15, 0.35, 0.08), (1.16, 0.04, 0.11), rot=(0, bi * math.pi / 4.0, 0), bevel=0.005, mat=m))
    return ms


def main():
    render_pair("wall_concrete", 512, 512, 2.0, 0.0, build_wall_concrete, transparent=False)
    render_pair("wall_lab_window", 512, 512, 2.0, 0.0, build_wall_lab_window, transparent=False)
    render_pair("wall_pipes", 512, 512, 2.0, 0.0, build_wall_pipes, transparent=False)
    render_pair("floor_grating", 512, 128, 2.0, 0.0, build_floor_grating, transparent=True)
    render_pair("containment_pod_broken", 384, 512, 1.5, 0.0, lambda c: build_containment_pod(c, True))
    render_pair("containment_pod_intact", 384, 512, 1.5, 0.0, lambda c: build_containment_pod(c, False))
    render_pair("machinery_turbine", 512, 320, 2.0, 0.0, build_machinery_turbine)
    render_pair("lab_console", 384, 224, 1.85, 0.0, build_lab_console)
    render_pair("hazmat_rack", 256, 320, 1.4, 0.0, build_hazmat_rack)
    render_pair("crate_steel", 256, 256, 1.25, 0.0, build_crate_steel)
    render_pair("bulkhead_door", 128, 384, 0.72, 0.0, build_bulkhead_door)
    render_pair("electrical_breaker", 128, 192, 0.85, 0.0, build_electrical_breaker)
    render_pair("ceiling_fixture", 256, 96, 1.55, 0.08, build_ceiling_fixture)
    render_pair("security_camera", 128, 128, 0.9, 0.12, build_security_camera)
    render_pair("vent_duct", 512, 128, 2.0, 0.0, build_vent_duct)
    render_pair("bio_growth", 384, 384, 2.1, -0.1, build_bio_growth)
    render_pair("kennel_cage", 512, 320, 2.4, 0.0, build_kennel_cage)
    render_pair("fg_girder", 256, 1024, 1.0, 0.0, build_fg_girder, bake_normal=False)
    render_pair("bg_facility_far", 1024, 512, 4.0, 0.0, build_bg_facility_far, bake_normal=False)
    print("ALL 19 AAA ENVIRONMENT ASSETS BAKED!")


if __name__ == "__main__":
    main()
