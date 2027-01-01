"""
THE UNSEEN (AREA 1051) — NEW INDUSTRIAL PROPS BAKER
Bakes normal-mapped PBR wall props matching the existing environment atlas:
- electrical_outlet (dual heavy-duty industrial wall socket + conduits)
- relay_terminal (controllable alarm/door-lock relay box + lure speaker grille)
"""
import bpy
import math
import os
import sys
import numpy as np
from mathutils import Vector

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
sys.path.insert(0, os.path.join(REPO_ROOT, "tools"))
from blender_common import (
    clear_scene, get_col, link_obj, configure_cycles,
    make_normal_bake_material, make_pbr_material,
    add_box, add_cyl, add_sphere, save_atlas_png
)

ENV_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "env")
os.makedirs(ENV_DIR, exist_ok=True)


def setup_ortho_bake(res_x, res_y, ortho_scale, center_z=0.0):
    scene = bpy.context.scene
    configure_cycles(scene, samples=16, res_x=res_x, res_y=res_y, transparent=True, denoise=True)
    world = bpy.data.worlds.new("EnvWorld")
    scene.world = world
    bg_node = world.node_tree.nodes.get("Background")
    bg_node.inputs["Color"].default_value = (0.34, 0.38, 0.42, 1.0)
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
    cd.sensor_fit = 'HORIZONTAL'
    cam = bpy.data.objects.new("Cam", cd)
    cam.location = Vector((0.0, -4.0, center_z))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col)
    scene.camera = cam


def render_pair(name, res_x, res_y, ortho_scale, center_z, build_fn):
    clear_scene()
    setup_ortho_bake(res_x, res_y, ortho_scale, center_z)
    col = get_col("Prop")
    meshes = build_fn(col)
    scene = bpy.context.scene

    configure_cycles(scene, samples=16, res_x=res_x, res_y=res_y, transparent=True, denoise=True)
    scene.view_settings.view_transform = 'AgX'
    scene.render.filepath = os.path.join(ENV_DIR, f"{name}_albedo.png")
    bpy.ops.render.render(write_still=True)

    norm_mat = make_normal_bake_material()
    for m in meshes:
        if m and m.type == 'MESH':
            m.data.materials.clear()
            m.data.materials.append(norm_mat)
    bg_node = scene.world.node_tree.nodes.get("Background")
    if bg_node:
        bg_node.inputs["Strength"].default_value = 0.0
    configure_cycles(scene, samples=4, res_x=res_x, res_y=res_y, transparent=True, denoise=False)
    scene.view_settings.view_transform = 'Raw'
    nrm_tmp = os.path.join(ENV_DIR, f"__tmp_{name}_n.png")
    scene.render.filepath = nrm_tmp
    bpy.ops.render.render(write_still=True)
    im = bpy.data.images.load(nrm_tmp, check_existing=False)
    px = np.array(im.pixels[:], dtype=np.float32).reshape((res_y, res_x, 4))
    bpy.data.images.remove(im)
    os.remove(nrm_tmp)
    a = px[:, :, 3:4]
    px[:, :, :3] = px[:, :, :3] * a + np.array([0.5, 0.5, 1.0], dtype=np.float32) * (1.0 - a)
    save_atlas_png(px, os.path.join(ENV_DIR, f"{name}_normal.png"), raw=True)
    print(f"BAKED PROP: {name}")


def build_electrical_outlet(col):
    mat_steel = make_pbr_material("Out_Steel", (0.20, 0.24, 0.28), (0.38, 0.43, 0.48), rough=0.38, metal=0.78, noise_scale=16.0, bump_strength=0.14)
    mat_dark = make_pbr_material("Out_Dark", (0.04, 0.05, 0.06), (0.10, 0.12, 0.14), rough=0.50, metal=0.40, noise_scale=18.0, bump_strength=0.10)
    mat_brass = make_pbr_material("Out_Brass", (0.58, 0.44, 0.18), (0.78, 0.62, 0.26), rough=0.28, metal=0.88, noise_scale=20.0, bump_strength=0.08)
    mat_haz = make_pbr_material("Out_Haz", (0.64, 0.40, 0.08), (0.86, 0.58, 0.12), rough=0.45, metal=0.20, noise_scale=14.0, bump_strength=0.12)

    parts = [
        # Vertical wall conduit pipes
        add_cyl(col, "ConduitTop", (0.0, 0.06, 0.62), 0.065, 0.52, mat=mat_steel),
        add_cyl(col, "ConduitBot", (0.0, 0.06, -0.62), 0.065, 0.52, mat=mat_steel),
        add_cyl(col, "CollarTop", (0.0, 0.02, 0.42), 0.095, 0.08, mat=mat_dark),
        add_cyl(col, "CollarBot", (0.0, 0.02, -0.42), 0.095, 0.08, mat=mat_dark),
        # Outer armored junction box & faceplate
        add_box(col, "OutletBody", (0.0, 0.08, 0.0), (0.72, 0.22, 0.80), bevel=0.045, mat=mat_steel),
        add_box(col, "OutletTrim", (0.0, -0.02, 0.0), (0.62, 0.07, 0.70), bevel=0.03, mat=mat_dark),
        add_box(col, "OutletHazTop", (0.0, -0.055, 0.28), (0.56, 0.03, 0.065), bevel=0.01, mat=mat_haz),
        # Twin industrial recessed 3-prong sockets (upper & lower)
        add_cyl(col, "SockRing1", (-0.14, -0.05, 0.02), 0.125, 0.045, rot=(math.radians(90), 0, 0), mat=mat_brass),
        add_cyl(col, "SockFace1", (-0.14, -0.07, 0.02), 0.098, 0.03, rot=(math.radians(90), 0, 0), mat=mat_dark),
        add_cyl(col, "SockRing2", (0.14, -0.05, 0.02), 0.125, 0.045, rot=(math.radians(90), 0, 0), mat=mat_brass),
        add_cyl(col, "SockFace2", (0.14, -0.07, 0.02), 0.098, 0.03, rot=(math.radians(90), 0, 0), mat=mat_dark),
        # Crisp prong slots (left/right/ground)
        add_box(col, "Slot1L", (-0.18, -0.09, 0.045), (0.022, 0.02, 0.065), bevel=0.0, mat=mat_dark),
        add_box(col, "Slot1R", (-0.10, -0.09, 0.045), (0.022, 0.02, 0.065), bevel=0.0, mat=mat_dark),
        add_cyl(col, "Slot1G", (-0.14, -0.09, -0.035), 0.024, 0.02, rot=(math.radians(90), 0, 0), mat=mat_dark),
        add_box(col, "Slot2L", (0.10, -0.09, 0.045), (0.022, 0.02, 0.065), bevel=0.0, mat=mat_dark),
        add_box(col, "Slot2R", (0.18, -0.09, 0.045), (0.022, 0.02, 0.065), bevel=0.0, mat=mat_dark),
        add_cyl(col, "Slot2G", (0.14, -0.09, -0.035), 0.024, 0.02, rot=(math.radians(90), 0, 0), mat=mat_dark),
        # Corner mounting bolts
        add_sphere(col, "BoltTL", (-0.26, -0.065, 0.29), 0.024, mat=mat_steel),
        add_sphere(col, "BoltTR", (0.26, -0.065, 0.29), 0.024, mat=mat_steel),
        add_sphere(col, "BoltBL", (-0.26, -0.065, -0.27), 0.024, mat=mat_steel),
        add_sphere(col, "BoltBR", (0.26, -0.065, -0.27), 0.024, mat=mat_steel),
        # Lower indicator bar housing
        add_box(col, "PilotPlate", (0.0, -0.055, -0.22), (0.34, 0.04, 0.08), bevel=0.012, mat=mat_steel),
    ]
    return parts


def build_relay_terminal(col):
    mat_steel = make_pbr_material("Rel_Steel", (0.18, 0.21, 0.25), (0.34, 0.39, 0.44), rough=0.40, metal=0.72, noise_scale=16.0, bump_strength=0.16)
    mat_dark = make_pbr_material("Rel_Dark", (0.06, 0.07, 0.09), (0.14, 0.16, 0.18), rough=0.35, metal=0.60, noise_scale=18.0, bump_strength=0.12)
    mat_copper = make_pbr_material("Rel_Copper", (0.56, 0.28, 0.12), (0.76, 0.42, 0.18), rough=0.30, metal=0.90, noise_scale=20.0, bump_strength=0.10)
    mat_haz = make_pbr_material("Rel_Haz", (0.62, 0.34, 0.08), (0.86, 0.48, 0.12), rough=0.46, metal=0.22, noise_scale=14.0, bump_strength=0.14)

    parts = [
        add_box(col, "RelayBody", (0.0, 0.10, 0.0), (0.78, 0.28, 0.86), bevel=0.045, mat=mat_steel),
        add_box(col, "RelayDoor", (0.0, -0.03, 0.0), (0.66, 0.07, 0.72), bevel=0.03, mat=mat_dark),
        # Upper capacitor horns / antenna
        add_cyl(col, "HornL", (-0.22, 0.02, 0.56), 0.075, 0.30, mat=mat_copper),
        add_cyl(col, "HornR", (0.22, 0.02, 0.56), 0.075, 0.30, mat=mat_copper),
        add_cyl(col, "Antenna", (0.0, 0.05, 0.62), 0.022, 0.44, mat=mat_steel),
        # Speaker / Lure grille slats
        add_box(col, "GrilleBack", (0.0, -0.06, -0.14), (0.48, 0.04, 0.26), bevel=0.01, mat=mat_dark),
        add_box(col, "Slat1", (0.0, -0.08, -0.06), (0.44, 0.03, 0.032), bevel=0.006, mat=mat_steel),
        add_box(col, "Slat2", (0.0, -0.08, -0.14), (0.44, 0.03, 0.032), bevel=0.006, mat=mat_steel),
        add_box(col, "Slat3", (0.0, -0.08, -0.22), (0.44, 0.03, 0.032), bevel=0.006, mat=mat_steel),
        # Top control screen frame + hazard collar
        add_box(col, "ScreenFrame", (0.0, -0.065, 0.16), (0.50, 0.05, 0.22), bevel=0.018, mat=mat_steel),
        add_box(col, "HazStrip", (0.0, -0.072, 0.31), (0.56, 0.03, 0.06), bevel=0.01, mat=mat_haz),
        # Side mounting conduit
        add_cyl(col, "SidePipe", (-0.42, 0.04, -0.10), 0.05, 0.65, mat=mat_steel),
        add_cyl(col, "BotPipe", (0.20, 0.04, -0.58), 0.055, 0.38, mat=mat_steel),
    ]
    return parts


def main():
    render_pair("electrical_outlet", 256, 256, 1.55, 0.0, build_electrical_outlet)
    render_pair("relay_terminal", 256, 256, 1.65, 0.02, build_relay_terminal)


if __name__ == "__main__":
    main()
