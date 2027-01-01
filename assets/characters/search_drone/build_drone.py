"""
THE UNSEEN (AREA 1051) — AUTONOMOUS SEARCH & STUN DRONE ("WATCHER MK-II")
Sinister matte-charcoal military tilt-duct hunter drone with armored chassis,
twin shrouded ducted rotors, articulated underslung gimbal camera with glowing
crimson scanner eye & bright spotlight lens, rear thruster status strobe, and
swept stabilizer fins + telemetry antennas.
"""
import bpy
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

CHAR_DIR = r"E:\Burrowbound\assets\characters\search_drone"
SPRITE_DIR = r"E:\Burrowbound\app\src\main\assets\sprites"
TMP_FRAMES = os.path.join(CHAR_DIR, "_tmp_frames")
os.makedirs(CHAR_DIR, exist_ok=True)
os.makedirs(SPRITE_DIR, exist_ok=True)

BLEND_PATH = os.path.join(CHAR_DIR, "drone.blend")
PREVIEW_SIDE = os.path.join(CHAR_DIR, "preview_drone_side.png")
PREVIEW_34 = os.path.join(CHAR_DIR, "preview_drone_34.png")
ALBEDO_ATLAS = os.path.join(SPRITE_DIR, "drone_albedo.png")
NORMAL_ATLAS = os.path.join(SPRITE_DIR, "drone_normal.png")
EMISSIVE_ATLAS = os.path.join(SPRITE_DIR, "drone_emissive.png")
SHEET_JSON = os.path.join(SPRITE_DIR, "drone_sheet.json")

FRAME_W = 256
FRAME_H = 192
COLS = 8
ROWS = 2  # 16 frames -> 2048x384
PREVIEWS_ONLY = ("--previews-only" in sys.argv)


def build_drone(col):
    mat_hull = make_pbr_material("Drone_Hull", (0.12, 0.14, 0.16), (0.32, 0.36, 0.40), rough=0.34, metal=0.68, noise_scale=16.0, bump_strength=0.14)
    mat_trim = make_pbr_material("Drone_Trim", (0.06, 0.07, 0.08), (0.16, 0.18, 0.20), rough=0.45, metal=0.82, noise_scale=20.0, bump_strength=0.10)
    mat_hazard = make_pbr_material("Drone_Stripe", (0.58, 0.38, 0.10), (0.76, 0.52, 0.16), rough=0.52, metal=0.25, noise_scale=18.0, bump_strength=0.10)
    mat_eye_red = make_emissive_material("Drone_ScannerEye", (1.0, 0.16, 0.12), strength=4.2)
    mat_lens = make_emissive_material("Drone_SpotLens", (0.86, 0.94, 1.0), strength=3.6)
    mat_strobe = make_emissive_material("Drone_TailStrobe", (1.0, 0.52, 0.12), strength=3.2)

    body_parts = [
        # Main faceted stealth fuselage
        add_box(col, "HullCore", (0.0, 0.0, 0.04), (0.94, 0.46, 0.22), bevel=0.045, mat=mat_hull),
        add_box(col, "HullCrown", (-0.04, 0.0, 0.16), (0.58, 0.34, 0.10), bevel=0.03, mat=mat_trim),
        add_box(col, "NoseBrow", (0.42, 0.0, 0.06), (0.28, 0.34, 0.14), rot=(0, 0.22, 0), bevel=0.025, mat=mat_hull),
        add_box(col, "HazardBand", (0.08, 0.0, 0.08), (0.14, 0.475, 0.07), bevel=0.008, mat=mat_hazard),
        # Swept stabilizer tail boom + vertical fin
        add_box(col, "TailBoom", (-0.56, 0.0, 0.08), (0.48, 0.14, 0.09), rot=(0, -0.10, 0), bevel=0.018, mat=mat_trim),
        add_box(col, "TailFin", (-0.76, 0.0, 0.20), (0.20, 0.04, 0.26), rot=(0, -0.35, 0), bevel=0.01, mat=mat_hull),
        add_box(col, "TailStripe", (-0.74, 0.0, 0.24), (0.15, 0.048, 0.05), rot=(0, -0.35, 0), bevel=0.005, mat=mat_hazard),
        # Telemetry antennas
        add_cable(col, "Ant1", [(-0.22, 0.12, 0.20), (-0.34, 0.14, 0.36), (-0.48, 0.14, 0.44)], 0.009, 0.4, mat=mat_trim),
        add_cable(col, "Ant2", [(-0.26, -0.12, 0.20), (-0.36, -0.14, 0.32)], 0.008, 0.5, mat=mat_trim),
        # Hollow shrouded rotor duct rings (torus nacelles!)
    ]
    bpy.ops.mesh.primitive_torus_add(major_segments=32, minor_segments=16, major_radius=0.25, minor_radius=0.055, location=(0.20, 0.0, 0.19), rotation=(0, 0.08, 0))
    df = bpy.context.active_object; df.name = "DuctF"; link_obj(df, col); set_smooth(df); df.data.materials.append(mat_trim)
    bpy.ops.mesh.primitive_torus_add(major_segments=32, minor_segments=16, major_radius=0.21, minor_radius=0.048, location=(-0.28, 0.0, 0.18), rotation=(0, 0.06, 0))
    dr = bpy.context.active_object; dr.name = "DuctR"; link_obj(dr, col); set_smooth(dr); dr.data.materials.append(mat_trim)
    body_parts.extend([df, dr])
    body_parts.extend([
        add_box(col, "SponsonL", (0.04, 0.27, 0.02), (0.48, 0.10, 0.12), bevel=0.02, mat=mat_trim),
        add_box(col, "SponsonR", (0.04, -0.27, 0.02), (0.48, 0.10, 0.12), bevel=0.02, mat=mat_trim),
    ])
    tail_strobe = add_sphere(col, "TailStrobe", (-0.84, 0.0, 0.31), 0.032, mat=mat_strobe)
    body_parts.append(tail_strobe)

    # Separate front & rear spinning rotor hubs (centered inside their respective ducts!)
    rotor_f_parts = [
        add_cyl(col, "HubF", (0.20, 0.0, 0.19), 0.052, 0.06, mat=mat_trim),
        add_box(col, "BladeF1", (0.20, 0.0, 0.20), (0.44, 0.052, 0.015), bevel=0.004, mat=mat_hull),
        add_box(col, "BladeF2", (0.20, 0.0, 0.20), (0.052, 0.44, 0.015), bevel=0.004, mat=mat_hull),
    ]
    rotor_r_parts = [
        add_cyl(col, "HubR", (-0.28, 0.0, 0.18), 0.046, 0.055, mat=mat_trim),
        add_box(col, "BladeR1", (-0.28, 0.0, 0.19), (0.37, 0.048, 0.014), bevel=0.004, mat=mat_hull),
        add_box(col, "BladeR2", (-0.28, 0.0, 0.19), (0.048, 0.37, 0.014), bevel=0.004, mat=mat_hull),
    ]

    # Underslung articulated gimbal camera + crimson laser eye + spotlight lens
    gimbal_parts = [
        add_cyl(col, "GimbalArm", (0.28, 0.0, -0.10), 0.055, 0.16, mat=mat_trim),
        add_sphere(col, "GimbalOrb", (0.30, 0.0, -0.22), 0.135, scale=(1.12, 0.95, 0.95), mat=mat_hull),
        add_cyl(col, "LensHood", (0.42, 0.0, -0.26), 0.088, 0.12, rot=(0, math.radians(118), 0), bevel=0.008, mat=mat_trim),
    ]
    scanner_eye = add_sphere(col, "ScannerEye", (0.46, 0.0, -0.28), 0.056, mat=mat_eye_red)
    spot_lens = add_cyl(col, "SpotLens", (0.35, -0.075, -0.29), 0.042, 0.03, rot=(0, math.radians(122), 0), mat=mat_lens)
    gimbal_parts.extend([scanner_eye, spot_lens])

    # Armature
    arm_data = bpy.data.armatures.new("Drone_Rig_Data")
    arm = bpy.data.objects.new("Drone_Rig", arm_data)
    link_obj(arm, col)
    bpy.ops.object.select_all(action='DESELECT')
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.mode_set(mode='EDIT')
    eb = arm_data.edit_bones

    def add_b(name, h, t, parent=None):
        b = eb.new(name)
        b.head = Vector(h)
        b.tail = Vector(t)
        b.align_roll(Vector((0, -1, 0)))
        if parent:
            b.parent = parent
        return b

    root = add_b("Root", (0, 0, 0), (0.3, 0, 0))
    body_b = add_b("Body", (0, 0, 0.04), (0.3, 0, 0.04), root)
    add_b("Gimbal", (0.30, 0, -0.18), (0.46, 0, -0.28), body_b)
    add_b("RotorF", (0.20, 0, 0.20), (0.20, 0, 0.36), body_b)
    add_b("RotorR", (-0.28, 0, 0.19), (-0.28, 0, 0.35), body_b)
    bpy.ops.object.mode_set(mode='OBJECT')

    bind_rigid(arm, body_parts, "Body")
    bind_rigid(arm, gimbal_parts, "Gimbal")
    bind_rigid(arm, rotor_f_parts, "RotorF")
    bind_rigid(arm, rotor_r_parts, "RotorR")

    emissive_parts = [tail_strobe, scanner_eye, spot_lens]
    all_meshes = body_parts + gimbal_parts + rotor_f_parts + rotor_r_parts
    return arm, all_meshes, emissive_parts


CLIPS = [
    ("hover_patrol", 0, 8, 12, True, []),
    ("alert_lock",   8, 8, 16, True, []),
]


def apply_pose(arm, clip, t):
    for pb in arm.pose.bones:
        pb.rotation_mode = 'XYZ'
        pb.rotation_euler = (0, 0, 0)
        pb.location = (0, 0, 0)
    p = t * 2.0 * math.pi
    s = math.sin(p)

    body = arm.pose.bones["Body"]
    gim = arm.pose.bones["Gimbal"]
    rot_f = arm.pose.bones["RotorF"]
    rot_r = arm.pose.bones["RotorR"]

    if clip == "hover_patrol":
        body.location = (0.0, s * 0.025, 0.0)
        body.rotation_euler = (0.0, 0.0, math.radians(-3.0 + s * 4.0))
        gim.rotation_euler = (0.0, 0.0, math.radians(s * 14.0))
    elif clip == "alert_lock":
        body.location = (0.0, s * 0.015, 0.0)
        body.rotation_euler = (0.0, 0.0, math.radians(-11.0 + s * 3.0))
        gim.rotation_euler = (0.0, 0.0, math.radians(-10.0 + s * 5.0))
    rot_f.rotation_euler = (0.0, p * 2.0, 0.0)
    rot_r.rotation_euler = (0.0, -p * 2.0, 0.0)
    bpy.context.view_layer.update()


def main():
    clear_scene()
    scene = bpy.context.scene
    col_char = get_col("Drone")
    col_cam = get_col("CamLights")

    arm, meshes, emissive_parts = build_drone(col_char)
    setup_studio_lighting(col_cam, target=(0.0, 0.0, 0.0), dist=2.6, energy_scale=1.15)

    cam_d = bpy.data.cameras.new("Ortho_Side")
    cam_d.type = 'ORTHO'
    cam_d.ortho_scale = 2.05
    cam_d.sensor_fit = 'HORIZONTAL'
    cam = bpy.data.objects.new("Ortho_Side", cam_d)
    cam.location = Vector((-0.10, -3.2, 0.04))
    cam.rotation_euler = (math.radians(90), 0, 0)
    link_obj(cam, col_cam)

    cam34_d = bpy.data.cameras.new("Persp_34")
    cam34_d.lens = 50.0
    cam34 = bpy.data.objects.new("Persp_34", cam34_d)
    cam34.location = Vector((1.65, -1.75, 0.55))
    cam34.rotation_euler = (Vector((0.0, 0.0, 0.0)) - cam34.location).to_track_quat('-Z', 'Y').to_euler()
    link_obj(cam34, col_cam)

    scene.camera = cam
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)

    configure_cycles(scene, samples=28, res_x=512, res_y=384, transparent=False, denoise=True)
    scene.view_settings.view_transform = 'AgX'
    apply_pose(arm, "hover_patrol", 0.25)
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
        "emissive": "sprites/drone_emissive.png",
        "clips": {
            name: {"start": s, "count": c, "fps": fps, "loop": lp, "footFrames": ff}
            for (name, s, c, fps, lp, ff) in CLIPS
        }
    }
    with open(SHEET_JSON, "w") as f:
        json.dump(meta, f, indent=2)
    print("Search Drone complete!")


if __name__ == "__main__":
    main()
