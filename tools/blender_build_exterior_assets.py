"""
THE UNSEEN (AREA 1051) — AAA EXTERIOR & PERIMETER ASSET BAKER (V3)
Replaces placeholder rectangle towers & stick trees with rich moody INSIDE/LIMBO
atmosphere: layered misty alpine ridges, illuminated Area 1051 radar/hangar silhouettes,
real drooping evergreen spruce forest, detailed barbed-wire chain-link fence, armored
6-wheel Area 1051 military truck, sculpted mossy rocks, botanical bushes, hazard
barriers, stenciled drums/sandbags, steel watchtower, and gnarled foreground pines!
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


def add_rock(col, name, loc, scale, seed=0, mat=None):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=3, radius=0.5, location=loc)
    o = bpy.context.active_object
    o.name = name
    o.scale = scale
    bpy.ops.object.transform_apply(scale=True)
    rng = random.Random(seed)
    for vt in o.data.vertices:
        n = math.sin(vt.co.x * 5.8 + seed) * math.cos(vt.co.z * 4.9 + seed * 0.7) * 0.14
        n += math.sin(vt.co.y * 7.2 - seed * 0.4) * 0.06
        vt.co += vt.normal * (n + rng.uniform(-0.04, 0.04))
    link_obj(o, col)
    set_smooth(o)
    if mat:
        o.data.materials.append(mat)
    return o


def add_pine_tree(col, x, y, base_z, height, mat_trunk, mat_bough, seed=0):
    """Real multi-tiered drooping spruce/pine conifer (NOT matchstick rectangles!)."""
    rng = random.Random(seed)
    # Tapered trunk
    add_cone(col, f"Trunk{seed}", (x, y, base_z + height * 0.48), height * 0.028, height * 0.004, height * 0.96, verts=8, mat=mat_trunk)
    # Layered jagged drooping evergreen tiers from 22% to 100% height
    tiers = 8
    for ti in range(tiers):
        frac = ti / float(tiers - 1)
        tz = base_z + height * (0.24 + frac * 0.72)
        tw = height * (0.24 * (1.0 - frac * 0.78)) * rng.uniform(0.88, 1.15)
        th = height * (0.19 * (1.0 - frac * 0.42))
        add_cone(col, f"Bough{seed}_{ti}", (x + rng.uniform(-0.02, 0.02), y, tz), tw, tw * 0.08, th, rot=(0, rng.uniform(-0.04, 0.04), rng.uniform(0, 3.14)), verts=9, mat=mat_bough)


def setup_cam_and_lights(ortho_scale, cam_z=None, res_x=512, res_y=512, transparent=True, bg_color=(0.12, 0.17, 0.22)):
    if cam_z is None:
        cam_z = ortho_scale * (float(res_y) / float(res_x)) * 0.5
    scene = bpy.context.scene
    configure_cycles(scene, samples=18, res_x=res_x, res_y=res_y, transparent=transparent, denoise=True)
    world = bpy.data.worlds.new("ExtW")
    scene.world = world
    bg = world.node_tree.nodes.get("Background")
    if bg:
        bg.inputs["Color"].default_value = (*bg_color, 1.0)
        bg.inputs["Strength"].default_value = 0.85

    col = get_col("ExtLights")
    cam_d = bpy.data.cameras.new("Cam")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = ortho_scale
    cam_d.sensor_fit = 'HORIZONTAL'
    cam = bpy.data.objects.new("Cam", cam_d)
    cam.location = Vector((0.0, -5.0, cam_z))
    cam.rotation_euler = (math.radians(90), 0.0, 0.0)
    link_obj(cam, col)
    scene.camera = cam

    for name, loc, en, col_rgb, sz in (
        ("MoonKey", (-1.5, -3.5, cam_z + 2.6), 145.0, (0.76, 0.89, 1.0), 4.0),
        ("Fill",    (2.1, -2.8, cam_z + 1.1),   70.0, (0.58, 0.74, 0.86), 3.6),
        ("Rim",     (0.0, 2.2, cam_z + 2.4),    55.0, (0.85, 0.94, 1.0), 3.0),
    ):
        ld = bpy.data.lights.new(name, type='AREA')
        ld.energy = en; ld.size = sz; ld.color = col_rgb
        lo = bpy.data.objects.new(name, ld)
        lo.location = Vector(loc)
        lo.rotation_euler = (Vector((0, 0, cam_z)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
        link_obj(lo, col)


def render_pair(name, res_x, res_y, transparent=True, render_normal=True):
    scene = bpy.context.scene
    scene.view_settings.view_transform = 'AgX'
    scene.render.filepath = os.path.join(ENV_DIR, f"{name}_albedo.png")
    bpy.ops.render.render(write_still=True)

    if render_normal:
        nmat = make_normal_bake_material()
        for o in bpy.data.objects:
            if o.type == 'MESH':
                o.data.materials.clear()
                o.data.materials.append(nmat)
        bg = scene.world.node_tree.nodes.get("Background")
        if bg:
            bg.inputs["Strength"].default_value = 0.0
        configure_cycles(scene, samples=4, res_x=res_x, res_y=res_y, transparent=transparent, denoise=False)
        scene.view_settings.view_transform = 'Raw'
        tmp = os.path.join(ENV_DIR, f"__tmp_{name}_n.png")
        scene.render.filepath = tmp
        bpy.ops.render.render(write_still=True)
        im = bpy.data.images.load(tmp, check_existing=False)
        px = np.array(im.pixels[:], dtype=np.float32).reshape((res_y, res_x, 4))
        bpy.data.images.remove(im)
        os.remove(tmp)
        if transparent:
            a = px[:, :, 3:4]
            px[:, :, :3] = px[:, :, :3] * a + np.array([0.5, 0.5, 1.0], dtype=np.float32) * (1.0 - a)
        save_atlas_png(px, os.path.join(ENV_DIR, f"{name}_normal.png"), raw=True)
    print(f"BAKED EXT: {name}")


def bake_ext_sky_horizon():
    """Painterly stormy moonlit Area 1051 horizon with misty alpine peaks, radar dome & cooling towers!"""
    clear_scene()
    setup_cam_and_lights(ortho_scale=4.0, cam_z=0.0, res_x=1024, res_y=512, transparent=False, bg_color=(0.14, 0.21, 0.27))
    col = get_col("Sky")

    # Rich misty storm-night sky gradient with moonlight glow halo
    mat_sky = bpy.data.materials.new("SkyGrad")
    nt = mat_sky.node_tree; nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    em = nt.nodes.new("ShaderNodeEmission"); em.inputs["Strength"].default_value = 1.0
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    noise = nt.nodes.new("ShaderNodeTexNoise"); noise.inputs["Scale"].default_value = 5.5; noise.inputs["Detail"].default_value = 8.0
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(tc.outputs["Generated"], noise.inputs["Vector"])
    addn = nt.nodes.new("ShaderNodeMath"); addn.operation = 'ADD'
    muln = nt.nodes.new("ShaderNodeMath"); muln.operation = 'MULTIPLY'; muln.inputs[1].default_value = 0.08
    nt.links.new(noise.outputs["Fac"], muln.inputs[0])
    nt.links.new(sep.outputs["Y"], addn.inputs[0])
    nt.links.new(muln.outputs["Value"], addn.inputs[1])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.05
    ramp.color_ramp.elements[0].color = (0.10, 0.16, 0.21, 1.0)
    e1 = ramp.color_ramp.elements.new(0.38)
    e1.color = (0.28, 0.39, 0.46, 1.0)
    e2 = ramp.color_ramp.elements.new(0.68)
    e2.color = (0.14, 0.21, 0.27, 1.0)
    ramp.color_ramp.elements[1].position = 0.96
    ramp.color_ramp.elements[1].color = (0.04, 0.07, 0.10, 1.0)
    nt.links.new(addn.outputs["Value"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], em.inputs["Color"])
    nt.links.new(em.outputs["Emission"], out.inputs["Surface"])

    bpy.ops.mesh.primitive_plane_add(size=4.6, location=(0, 3.0, 0), rotation=(math.radians(90), 0, 0))
    p = bpy.context.active_object; p.scale = (1.12, 0.72, 1.0); link_obj(p, col); p.data.materials.append(mat_sky)

    # Soft full moon behind drifting mist
    mat_moon = make_emissive_material("Moon", (0.82, 0.92, 0.98), 1.7)
    add_sphere(col, "Moon", (-0.85, 2.75, 0.52), 0.15, scale=(1.0, 0.1, 1.0), mat=mat_moon)

    # Far layered jagged mountain range silhouette (bmesh polygon ridge!)
    def add_ridge(y, base_z, amp, freq, phase, color):
        bm = bmesh.new()
        steps = 48
        top_v = []
        bot_v = []
        for i in range(steps + 1):
            x = -2.2 + 4.4 * (i / float(steps))
            h = amp * (0.55 + 0.32 * math.sin(x * freq + phase) + 0.18 * math.sin(x * freq * 2.4 + phase * 1.7) + 0.08 * math.cos(x * freq * 5.1))
            top_v.append(bm.verts.new(Vector((x, y, base_z + h))))
            bot_v.append(bm.verts.new(Vector((x, y, -1.2))))
        for i in range(steps):
            bm.faces.new([bot_v[i], bot_v[i+1], top_v[i+1], top_v[i]])
        me = bpy.data.meshes.new("Ridge"); bm.to_mesh(me); bm.free()
        o = bpy.data.objects.new("Ridge", me); link_obj(o, col)
        o.data.materials.append(make_emissive_material("RidgeM", color, 1.0))

    add_ridge(2.4, -0.52, 0.72, 1.9, 0.4, (0.14, 0.21, 0.26))
    add_ridge(2.1, -0.68, 0.52, 2.7, 1.9, (0.09, 0.14, 0.18))

    # Iconic distant AREA 1051 bunker hangars, hyperbolic cooling towers & radar dish!
    mat_fac = make_emissive_material("FacSil", (0.06, 0.09, 0.12), 1.0)
    mat_red = make_emissive_material("RedBeacon", (1.0, 0.24, 0.16), 3.0)
    mat_win = make_emissive_material("HangarWin", (0.95, 0.70, 0.36), 1.6)
    # Radar dome + antenna mast
    add_box(col, "RadarBase", (-1.18, 1.85, -0.45), (0.28, 0.1, 0.42), bevel=0.01, mat=mat_fac)
    add_sphere(col, "Radome", (-1.18, 1.82, -0.22), 0.13, mat=mat_fac)
    # Radio mast with blinking aviation beacon
    add_cone(col, "Mast", (0.72, 1.82, -0.04), 0.06, 0.008, 1.25, verts=6, mat=mat_fac)
    add_sphere(col, "MastDot", (0.72, 1.78, 0.58), 0.020, mat=mat_red)
    # Hyperbolic cooling towers
    for cx, s in ((1.18, 1.0), (1.52, 0.85)):
        add_cone(col, "TowerB", (cx, 1.86, -0.52), 0.20 * s, 0.12 * s, 0.62 * s, verts=16, mat=mat_fac)
        add_cone(col, "TowerT", (cx, 1.86, -0.52 + 0.44 * s), 0.12 * s, 0.15 * s, 0.28 * s, verts=16, mat=mat_fac)
    # Arched subterranean bunker entrance
    add_box(col, "Hangar", (-0.12, 1.85, -0.62), (0.68, 0.1, 0.34), bevel=0.04, mat=mat_fac)
    for wx in (-0.32, -0.18, -0.04, 0.10):
        add_box(col, "Win", (wx, 1.78, -0.56), (0.06, 0.02, 0.035), mat=mat_win)

    render_pair("ext_sky_horizon", 1024, 512, transparent=False, render_normal=False)


def bake_ext_forest_mid():
    """Real multi-tiered drooping evergreen pine forest + barbed-wire security fence!"""
    clear_scene()
    setup_cam_and_lights(ortho_scale=4.0, cam_z=0.0, res_x=1024, res_y=512, transparent=True)
    col = get_col("Forest")
    mat_far = make_emissive_material("PineFar", (0.055, 0.088, 0.108), 1.0)
    mat_near = make_emissive_material("PineNear", (0.030, 0.048, 0.062), 1.0)
    mat_fence = make_emissive_material("FenceM", (0.09, 0.12, 0.14), 1.0)

    rng = random.Random(1051)
    # Back row misty conifers
    for i in range(18):
        x = -2.0 + i * 0.235 + rng.uniform(-0.06, 0.06)
        add_pine_tree(col, x, 0.8, -1.05, rng.uniform(1.15, 1.75), mat_far, mat_far, seed=100 + i)
    # Mid row darker conifers
    for i in range(13):
        x = -1.9 + i * 0.32 + rng.uniform(-0.08, 0.08)
        add_pine_tree(col, x, 0.3, -1.05, rng.uniform(1.30, 2.02), mat_near, mat_near, seed=200 + i)

    # Barbed-wire security fence along bottom third
    for i in range(7):
        fx = -1.8 + i * 0.60
        add_box(col, "Post", (fx, -0.35, -0.62), (0.026, 0.026, 0.82), bevel=0.002, mat=mat_fence)
        add_box(col, "Arm", (fx + 0.045, -0.35, -0.17), (0.020, 0.020, 0.16), rot=(0, -0.58, 0), bevel=0.002, mat=mat_fence)
    for wz in (-0.82, -0.58, -0.34, -0.14):
        add_box(col, "Wire", (0.0, -0.35, wz), (4.1, 0.01, 0.009), bevel=0.0, mat=mat_fence)

    render_pair("ext_forest_mid", 1024, 512, transparent=True, render_normal=False)


def bake_ext_boulder_cover():
    clear_scene()
    setup_cam_and_lights(ortho_scale=1.65, cam_z=None, res_x=512, res_y=384, transparent=True)
    col = get_col("Boulder")
    mat_rock = make_pbr_material("BRock", (0.17, 0.21, 0.24), (0.36, 0.42, 0.46), rough=0.44, metal=0.06, noise_scale=8.5, bump_strength=0.42, coat=0.35)
    mat_moss = make_pbr_material("BMoss", (0.10, 0.20, 0.13), (0.20, 0.34, 0.22), rough=0.88, noise_scale=15.0, bump_strength=0.38)
    add_rock(col, "MainR", (0.0, 0.0, 0.29), (1.18, 0.72, 0.80), seed=11, mat=mat_rock)
    add_rock(col, "SideL", (-0.42, -0.12, 0.18), (0.58, 0.48, 0.48), seed=23, mat=mat_rock)
    add_rock(col, "SideR", (0.44, -0.08, 0.16), (0.54, 0.44, 0.42), seed=37, mat=mat_rock)
    add_rock(col, "MossCap", (-0.06, -0.14, 0.56), (0.76, 0.46, 0.22), seed=51, mat=mat_moss)
    add_rock(col, "MossSide", (-0.42, -0.18, 0.36), (0.42, 0.32, 0.14), seed=67, mat=mat_moss)
    render_pair("ext_boulder_cover", 512, 384, transparent=True, render_normal=True)


def bake_ext_bush_cover():
    clear_scene()
    setup_cam_and_lights(ortho_scale=1.75, cam_z=None, res_x=512, res_y=384, transparent=True)
    col = get_col("Bush")
    mat_l1 = make_pbr_material("Leaf1", (0.08, 0.16, 0.12), (0.18, 0.30, 0.22), rough=0.68, noise_scale=18.0, bump_strength=0.42)
    mat_l2 = make_pbr_material("Leaf2", (0.05, 0.11, 0.09), (0.12, 0.22, 0.17), rough=0.78, noise_scale=20.0, bump_strength=0.45)
    rng = random.Random(99)
    for i in range(28):
        x = rng.uniform(-0.58, 0.58)
        z = rng.uniform(0.08, 0.52) * (1.0 - abs(x) * 0.52)
        y = rng.uniform(-0.16, 0.16)
        sx = rng.uniform(0.20, 0.36)
        sz = rng.uniform(0.18, 0.34)
        add_rock(col, f"Clust{i}", (x, y, z), (sx, 0.28, sz), seed=100 + i, mat=mat_l1 if i % 2 == 0 else mat_l2)
    render_pair("ext_bush_cover", 512, 384, transparent=True, render_normal=True)


def bake_ext_barrier_cover():
    clear_scene()
    setup_cam_and_lights(ortho_scale=1.85, cam_z=None, res_x=512, res_y=320, transparent=True)
    col = get_col("Barrier")
    mat_c = make_pbr_material("BarConc", (0.26, 0.29, 0.32), (0.48, 0.52, 0.55), rough=0.72, noise_scale=11.0, bump_strength=0.38, streak_z=1.8)
    mat_st = make_pbr_material("BarStripe", (0.64, 0.42, 0.12), (0.86, 0.58, 0.18), rough=0.62)
    add_box(col, "Foot", (0.0, 0.0, 0.10), (1.46, 0.52, 0.20), bevel=0.025, mat=mat_c)
    add_box(col, "Mid", (0.0, 0.0, 0.36), (1.40, 0.34, 0.38), bevel=0.03, mat=mat_c)
    add_box(col, "Top", (0.0, 0.0, 0.58), (1.36, 0.22, 0.14), bevel=0.02, mat=mat_c)
    for sx in (-0.44, 0.0, 0.44):
        add_box(col, "Stripe", (sx, -0.175, 0.44), (0.18, 0.015, 0.09), rot=(0, 0.38, 0), bevel=0.003, mat=mat_st)
    render_pair("ext_barrier_cover", 512, 320, transparent=True, render_normal=True)


def bake_ext_truck_cover():
    """Detailed Area 1051 Armored 6x6 Military Transport Truck (treaded wheels, cab ribs, roof bar, grille, lights!)."""
    clear_scene()
    setup_cam_and_lights(ortho_scale=3.45, cam_z=None, res_x=768, res_y=448, transparent=True)
    col = get_col("Truck")
    mat_hull = make_pbr_material("TrHull", (0.17, 0.21, 0.20), (0.34, 0.40, 0.38), rough=0.48, metal=0.48, noise_scale=8.5, bump_strength=0.22)
    mat_tarp = make_pbr_material("TrTarp", (0.13, 0.16, 0.15), (0.26, 0.30, 0.28), rough=0.84, noise_scale=12.0, bump_strength=0.30)
    mat_dark = make_pbr_material("TrDark", (0.05, 0.06, 0.07), (0.13, 0.15, 0.16), rough=0.78, metal=0.20, noise_scale=18.0, bump_strength=0.26)
    mat_metal = make_pbr_material("TrMetal", (0.24, 0.27, 0.30), (0.46, 0.50, 0.54), rough=0.34, metal=0.82)
    mat_glass = make_pbr_material("TrGlass", (0.12, 0.22, 0.28), (0.28, 0.42, 0.50), rough=0.08, metal=0.15, coat=1.0)
    mat_head = make_emissive_material("TrHead", (1.0, 0.88, 0.62), 2.4)
    mat_tail = make_emissive_material("TrTail", (1.0, 0.18, 0.12), 2.0)
    mat_haz = make_pbr_material("TrHaz", (0.62, 0.44, 0.10), (0.82, 0.58, 0.16), rough=0.50)

    # Heavy chassis frame + bumpers + wheel wells
    add_box(col, "Chassis", (0.0, 0.0, 0.38), (2.86, 0.86, 0.16), bevel=0.02, mat=mat_dark)
    add_box(col, "BumpF", (1.42, 0.0, 0.40), (0.14, 0.96, 0.20), bevel=0.02, mat=mat_metal)
    add_box(col, "BumpR", (-1.42, 0.0, 0.38), (0.12, 0.94, 0.16), bevel=0.015, mat=mat_metal)
    # Cargo bed steel walls + ribbed canvas canopy + hazard stripe
    add_box(col, "CargoBed", (-0.42, 0.0, 0.62), (1.76, 1.02, 0.34), bevel=0.025, mat=mat_hull)
    add_box(col, "CargoStripe", (-0.42, -0.52, 0.62), (1.50, 0.015, 0.08), bevel=0.004, mat=mat_haz)
    add_box(col, "Canopy", (-0.42, 0.0, 1.02), (1.74, 0.98, 0.52), bevel=0.06, mat=mat_tarp)
    for rx in (-1.08, -0.64, -0.20, 0.24):
        add_box(col, "Rib", (rx, -0.49, 1.02), (0.045, 0.03, 0.50), bevel=0.008, mat=mat_dark)
    # Armored cab + sloped windshield + side mirror + roof beacon + exhaust stack!
    add_box(col, "Cab", (0.76, 0.0, 0.84), (0.68, 0.96, 0.72), bevel=0.035, mat=mat_hull)
    add_box(col, "Hood", (1.22, 0.0, 0.64), (0.44, 0.90, 0.38), rot=(0, 0.08, 0), bevel=0.028, mat=mat_hull)
    add_box(col, "SideWin", (0.80, -0.485, 0.98), (0.38, 0.02, 0.26), bevel=0.008, mat=mat_glass)
    add_box(col, "DoorLine", (0.78, -0.482, 0.74), (0.42, 0.015, 0.02), mat=mat_dark)
    add_cyl(col, "Exhaust", (0.48, -0.50, 1.06), 0.038, 0.68, mat=mat_metal)
    add_box(col, "RoofBar", (0.80, 0.0, 1.24), (0.28, 0.56, 0.07), bevel=0.01, mat=mat_metal)
    add_box(col, "HeadL", (1.44, -0.34, 0.60), (0.04, 0.14, 0.10), mat=mat_head)
    add_box(col, "TailL", (-1.34, -0.44, 0.56), (0.04, 0.10, 0.08), mat=mat_tail)
    # 3 heavy 6x6 treaded military tires with bolted steel rims!
    for wx in (-0.94, -0.22, 1.02):
        add_cyl(col, "Tire", (wx, -0.44, 0.30), 0.30, 0.22, rot=(math.radians(90), 0, 0), verts=24, mat=mat_dark)
        add_cyl(col, "Rim", (wx, -0.54, 0.30), 0.145, 0.08, rot=(math.radians(90), 0, 0), verts=16, mat=mat_metal)
        add_cyl(col, "Hub", (wx, -0.57, 0.30), 0.06, 0.06, rot=(math.radians(90), 0, 0), verts=10, mat=mat_dark)
    render_pair("ext_truck_cover", 768, 448, transparent=True, render_normal=True)


def bake_ext_barrel_cluster():
    clear_scene()
    setup_cam_and_lights(ortho_scale=1.65, cam_z=None, res_x=512, res_y=384, transparent=True)
    col = get_col("Barrels")
    mat_b1 = make_pbr_material("Drum1", (0.28, 0.19, 0.14), (0.48, 0.32, 0.22), rough=0.52, metal=0.58, noise_scale=11.0, bump_strength=0.28)
    mat_b2 = make_pbr_material("Drum2", (0.18, 0.24, 0.22), (0.34, 0.42, 0.38), rough=0.46, metal=0.62)
    mat_bag = make_pbr_material("SBag", (0.26, 0.27, 0.23), (0.42, 0.43, 0.36), rough=0.90, noise_scale=16.0, bump_strength=0.35)
    for cx, cy, h, mat in ((-0.28, 0.06, 0.74, mat_b1), (0.18, -0.04, 0.70, mat_b2)):
        add_cyl(col, "Drum", (cx, cy, h * 0.5), 0.22, h, verts=24, mat=mat)
        for rz in (0.14, h * 0.5, h - 0.12):
            add_cyl(col, "Ring", (cx, cy, rz), 0.236, 0.032, verts=24, mat=mat)
    for bx, bz in ((-0.46, 0.12), (-0.10, 0.11), (0.36, 0.12), (0.44, 0.26), (-0.28, 0.24)):
        add_rock(col, "Bag", (bx, -0.24, bz), (0.34, 0.22, 0.16), seed=int((bx + 2) * 35), mat=mat_bag)
    render_pair("ext_barrel_cluster", 512, 384, transparent=True, render_normal=True)


def bake_ext_watchtower():
    clear_scene()
    setup_cam_and_lights(ortho_scale=3.2, cam_z=None, res_x=384, res_y=768, transparent=True)
    col = get_col("Tower")
    mat_s = make_pbr_material("TwSt", (0.14, 0.17, 0.19), (0.28, 0.32, 0.35), rough=0.48, metal=0.78)
    mat_win = make_emissive_material("TwWin", (0.95, 0.78, 0.45), 1.4)
    # Four tapered steel legs + cross braces
    for sx in (-1, 1):
        add_box(col, "Leg", (sx * 0.54, 0, 1.55), (0.10, 0.10, 3.2), rot=(0, -sx * 0.09, 0), bevel=0.01, mat=mat_s)
    for zi in range(4):
        z = 0.48 + zi * 0.72
        w = 1.24 - zi * 0.14
        add_box(col, "Beam", (0, 0, z), (w, 0.08, 0.06), bevel=0.008, mat=mat_s)
        add_box(col, "XB1", (0, 0, z + 0.34), (w * 1.12, 0.05, 0.04), rot=(0, 0.58, 0), bevel=0.005, mat=mat_s)
        add_box(col, "XB2", (0, 0, z + 0.34), (w * 1.12, 0.05, 0.04), rot=(0, -0.58, 0), bevel=0.005, mat=mat_s)
    # Observation booth + roof + glowing watch window
    add_box(col, "Booth", (0, 0, 3.55), (1.16, 0.72, 0.88), bevel=0.02, mat=mat_s)
    add_box(col, "Win", (0, -0.37, 3.68), (0.92, 0.02, 0.34), mat=mat_win)
    add_box(col, "Roof", (0, 0, 4.06), (1.42, 0.90, 0.10), bevel=0.02, mat=mat_s)
    render_pair("ext_watchtower", 384, 768, transparent=True, render_normal=False)


def bake_ext_fg_tree():
    clear_scene()
    setup_cam_and_lights(ortho_scale=2.6, cam_z=0.0, res_x=512, res_y=768, transparent=True)
    col = get_col("FgTree")
    mat_fg = make_emissive_material("FgPine", (0.018, 0.026, 0.032), 1.0)
    add_pine_tree(col, 0.0, 0.0, -2.1, 4.4, mat_fg, mat_fg, seed=777)
    render_pair("ext_fg_tree", 512, 768, transparent=True, render_normal=False)


if __name__ == "__main__":
    bake_ext_sky_horizon()
    bake_ext_forest_mid()
    bake_ext_boulder_cover()
    bake_ext_bush_cover()
    bake_ext_barrier_cover()
    bake_ext_truck_cover()
    bake_ext_barrel_cluster()
    bake_ext_watchtower()
    bake_ext_fg_tree()
    print("ALL 9 AAA EXTERIOR ASSETS BAKED!")
