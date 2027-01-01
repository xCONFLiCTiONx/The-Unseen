import bpy
import os
import subprocess

OUT_DIR = r"E:\Burrowbound\assets\characters\mote"
BLEND_PATH = os.path.join(OUT_DIR, "mote.blend")
FRAMES_DIR = os.path.join(OUT_DIR, "demo_frames")
VIDEO_PATH = os.path.join(OUT_DIR, "mote_wave_demo.mp4")
os.makedirs(FRAMES_DIR, exist_ok=True)

bpy.ops.wm.open_mainfile(filepath=BLEND_PATH)
scene = bpy.context.scene

# Fast, crisp OPTIX GPU settings for 72-frame animation demo
scene.render.engine = 'CYCLES'
scene.cycles.device = 'GPU'
scene.cycles.samples = 20
scene.cycles.use_denoising = True
scene.cycles.max_bounces = 4
scene.render.resolution_x = 512
scene.render.resolution_y = 512
scene.render.resolution_percentage = 100

if hasattr(scene.render.image_settings, "media_type"):
    scene.render.image_settings.media_type = 'VIDEO'
    scene.render.ffmpeg.format = 'MPEG4'
    scene.render.ffmpeg.codec = 'H264'
    scene.render.ffmpeg.constant_rate_factor = 'HIGH'
    scene.render.filepath = VIDEO_PATH
    bpy.ops.render.render(animation=True)
else:
    scene.render.image_settings.file_format = 'PNG'
    scene.render.filepath = os.path.join(FRAMES_DIR, "frame_")
    bpy.ops.render.render(animation=True)
    subprocess.run([
        "ffmpeg", "-y", "-framerate", "24",
        "-i", os.path.join(FRAMES_DIR, "frame_%04d.png"),
        "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "18",
        VIDEO_PATH
    ], check=True)

print(f"Rendered animation demo to {VIDEO_PATH}")
