import bpy
import math
import os
import sys
import numpy as np
from mathutils import Vector

# Re-renders ONLY the 6 climb frames (44..49) using the updated realistic pose
# and repacks alien_albedo.png & alien_normal.png from _tmp_frames.

ROOT = r"E:\Burrowbound\assets\characters\unseen_alien"
BLEND_PATH = os.path.join(ROOT, "alien_creature.blend")
TMP_FRAMES = os.path.join(ROOT, "_tmp_frames")
OUT_SPRITES = r"E:\Burrowbound\app\src\main\assets\sprites"
FRAME_SIZE = 256
COLS = 8
ROWS = 8

bpy.ops.wm.open_mainfile(filepath=BLEND_PATH)
scene = bpy.context.scene
arm = next(o for o in bpy.data.objects if o.type == 'ARMATURE')
body = next(o for o in bpy.data.objects if o.type == 'MESH')
hide_mat = body.data.materials[0]
cam_ortho = bpy.data.objects["Ortho_Side"]

norm_mat = bpy.data.materials.new("Climb_Normal_Bake")
nt = norm_mat.node_tree
nt.nodes.clear()
out = nt.nodes.new("ShaderNodeOutputMaterial")
em = nt.nodes.new("ShaderNodeEmission")
em.inputs["Strength"].default_value = 1.0
nt.links.new(em.outputs["Emission"], out.inputs["Surface"])
geom = nt.nodes.new("ShaderNodeNewGeometry")
sep = nt.nodes.new("ShaderNodeSeparateXYZ")
nt.links.new(geom.outputs["Normal"], sep.inputs["Vector"])
mr_x = nt.nodes.new("ShaderNodeMapRange"); mr_x.inputs["From Min"].default_value = -1.0; mr_x.inputs["From Max"].default_value = 1.0
nt.links.new(sep.outputs["X"], mr_x.inputs["Value"])
mr_z = nt.nodes.new("ShaderNodeMapRange"); mr_z.inputs["From Min"].default_value = -1.0; mr_z.inputs["From Max"].default_value = 1.0
nt.links.new(sep.outputs["Z"], mr_z.inputs["Value"])
mr_y = nt.nodes.new("ShaderNodeMapRange"); mr_y.inputs["From Min"].default_value = 1.0; mr_y.inputs["From Max"].default_value = -1.0
nt.links.new(sep.outputs["Y"], mr_y.inputs["Value"])
comb = nt.nodes.new("ShaderNodeCombineColor")
nt.links.new(mr_x.outputs["Result"], comb.inputs["Red"])
nt.links.new(mr_z.outputs["Result"], comb.inputs["Green"])
nt.links.new(mr_y.outputs["Result"], comb.inputs["Blue"])
nt.links.new(comb.outputs["Color"], em.inputs["Color"])

scene.render.engine = 'CYCLES'
scene.cycles.device = 'CPU'
scene.cycles.samples = 16
scene.cycles.use_denoising = True
scene.render.resolution_x = FRAME_SIZE
scene.render.resolution_y = FRAME_SIZE
scene.render.film_transparent = True
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
scene.camera = cam_ortho


def reset_pose(a):
    for pb in a.pose.bones:
        pb.rotation_mode = 'XYZ'
        pb.rotation_euler = (0.0, 0.0, 0.0)
        pb.location = (0.0, 0.0, 0.0)


def set_pitch(a, name, deg_ccw):
    pb = a.pose.bones.get(name)
    if pb:
        pb.rotation_euler = (0.0, 0.0, math.radians(deg_ccw))


def translate_bone_world(a, name, world_delta):
    pb = a.pose.bones.get(name)
    if pb:
        local_delta = pb.bone.matrix_local.to_3x3().inverted() @ Vector(world_delta)
        pb.location = local_delta


for i in range(6):
    idx = 44 + i
    t = i / 6.0
    p = t * 2.0 * math.pi
    s = math.sin(p)
    c = math.cos(p)

    reset_pose(arm)
    translate_bone_world(arm, "Pelvis", (0.04, 0, abs(s) * 0.032 - 0.01))
    set_pitch(arm, "Pelvis", -6 + s * 4)
    set_pitch(arm, "Spine", -8 - s * 4)
    set_pitch(arm, "Head", 18 + c * 4)
    set_pitch(arm, "UpperArm.L", 112 + s * 42)
    set_pitch(arm, "Forearm.L", 52 - s * 30)
    set_pitch(arm, "UpperArm.R", 112 - s * 42)
    set_pitch(arm, "Forearm.R", 52 + s * 30)
    set_pitch(arm, "Thigh.L", 44 - s * 34)
    set_pitch(arm, "Shin.L", -56 + s * 34)
    set_pitch(arm, "Thigh.R", 44 + s * 34)
    set_pitch(arm, "Shin.R", -56 - s * 34)

    body.data.materials[0] = hide_mat
    scene.view_settings.view_transform = 'Standard'
    scene.render.filepath = os.path.join(TMP_FRAMES, f"a_{idx:02d}.png")
    bpy.ops.render.render(write_still=True)

    body.data.materials[0] = norm_mat
    scene.view_settings.view_transform = 'Raw'
    scene.render.filepath = os.path.join(TMP_FRAMES, f"n_{idx:02d}.png")
    bpy.ops.render.render(write_still=True)

# Repack all 64 frames into alien_albedo.png & alien_normal.png
albedo_buf = np.zeros((ROWS * FRAME_SIZE, COLS * FRAME_SIZE, 4), dtype=np.float32)
normal_buf = np.zeros((ROWS * FRAME_SIZE, COLS * FRAME_SIZE, 4), dtype=np.float32)
normal_buf[:, :, 0] = 0.5
normal_buf[:, :, 1] = 0.5
normal_buf[:, :, 2] = 1.0
normal_buf[:, :, 3] = 0.0

for idx in range(64):
    col_i = idx % COLS
    row_i = (ROWS - 1) - (idx // COLS)
    y0, y1 = row_i * FRAME_SIZE, (row_i + 1) * FRAME_SIZE
    x0, x1 = col_i * FRAME_SIZE, (col_i + 1) * FRAME_SIZE

    im_a = bpy.data.images.load(os.path.join(TMP_FRAMES, f"a_{idx:02d}.png"), check_existing=False)
    albedo_buf[y0:y1, x0:x1, :] = np.array(im_a.pixels[:], dtype=np.float32).reshape((FRAME_SIZE, FRAME_SIZE, 4))
    bpy.data.images.remove(im_a)

    im_n = bpy.data.images.load(os.path.join(TMP_FRAMES, f"n_{idx:02d}.png"), check_existing=False)
    normal_buf[y0:y1, x0:x1, :] = np.array(im_n.pixels[:], dtype=np.float32).reshape((FRAME_SIZE, FRAME_SIZE, 4))
    bpy.data.images.remove(im_n)

def save_sheet(buf, path, colorspace='sRGB'):
    img = bpy.data.images.new(os.path.basename(path), width=COLS * FRAME_SIZE, height=ROWS * FRAME_SIZE, alpha=True)
    img.colorspace_settings.name = colorspace
    img.pixels.foreach_set(buf.ravel())
    img.filepath_raw = path
    img.file_format = 'PNG'
    img.save()
    bpy.data.images.remove(img)

save_sheet(albedo_buf, os.path.join(OUT_SPRITES, "alien_albedo.png"), 'sRGB')
save_sheet(normal_buf, os.path.join(OUT_SPRITES, "alien_normal.png"), 'Non-Color')
print("Successfully rebaked climb frames 44..49 and repacked alien sprite sheets!")
