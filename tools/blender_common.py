"""Shared Blender 5.3 Cycles utilities for THE UNSEEN (AREA 1051)."""
import bpy
import bmesh
import math
import os
import numpy as np
from mathutils import Vector


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def get_col(name):
    if name in bpy.data.collections:
        return bpy.data.collections[name]
    col = bpy.data.collections.new(name)
    bpy.context.scene.collection.children.link(col)
    return col


def link_obj(obj, col):
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    col.objects.link(obj)


def set_smooth(obj):
    if obj.type == 'MESH' and len(obj.data.polygons) > 0:
        obj.data.polygons.foreach_set("use_smooth", [True] * len(obj.data.polygons))
        obj.data.update()


def configure_cycles(scene, samples=20, res_x=256, res_y=256, transparent=True, denoise=True):
    scene.render.engine = 'CYCLES'
    scene.cycles.device = 'CPU'
    try:
        prefs = bpy.context.preferences.addons['cycles'].preferences
        for dev_type in ('OPTIX', 'CUDA'):
            try:
                prefs.compute_device_type = dev_type
                prefs.get_devices()
                found = False
                for d in prefs.devices:
                    use_it = (d.type == dev_type)
                    d.use = use_it
                    if use_it:
                        found = True
                if found:
                    scene.cycles.device = 'GPU'
                    break
            except Exception:
                continue
    except Exception:
        scene.cycles.device = 'CPU'

    scene.cycles.samples = samples
    scene.cycles.use_adaptive_sampling = False
    scene.cycles.use_denoising = bool(denoise)
    if denoise:
        try:
            scene.cycles.denoiser = 'OPENIMAGEDENOISE'
        except Exception:
            scene.cycles.use_denoising = False
    scene.cycles.max_bounces = 4
    scene.cycles.diffuse_bounces = 2
    scene.cycles.glossy_bounces = 2
    scene.cycles.transmission_bounces = 2
    scene.cycles.transparent_max_bounces = 4
    scene.render.resolution_x = res_x
    scene.render.resolution_y = res_y
    scene.render.resolution_percentage = 100
    scene.render.film_transparent = transparent
    scene.render.image_settings.file_format = 'PNG'
    scene.render.image_settings.color_mode = 'RGBA'
    scene.render.image_settings.color_depth = '8'


def make_normal_bake_material():
    """Encodes world-space normals mapped for 2D side-view camera (-Y looking toward +Y)."""
    mat = bpy.data.materials.new("Tangent_Normal_Bake")
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    em = nt.nodes.new("ShaderNodeEmission")
    em.inputs["Strength"].default_value = 1.0
    nt.links.new(em.outputs["Emission"], out.inputs["Surface"])

    geom = nt.nodes.new("ShaderNodeNewGeometry")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(geom.outputs["Normal"], sep.inputs["Vector"])

    mr_x = nt.nodes.new("ShaderNodeMapRange")
    mr_x.inputs["From Min"].default_value = -1.0
    mr_x.inputs["From Max"].default_value = 1.0
    nt.links.new(sep.outputs["X"], mr_x.inputs["Value"])

    mr_z = nt.nodes.new("ShaderNodeMapRange")
    mr_z.inputs["From Min"].default_value = -1.0
    mr_z.inputs["From Max"].default_value = 1.0
    nt.links.new(sep.outputs["Z"], mr_z.inputs["Value"])

    # Flip Y: world -Y (facing camera) -> +1.0 blue
    mr_y = nt.nodes.new("ShaderNodeMapRange")
    mr_y.inputs["From Min"].default_value = 1.0
    mr_y.inputs["From Max"].default_value = -1.0
    nt.links.new(sep.outputs["Y"], mr_y.inputs["Value"])

    comb = nt.nodes.new("ShaderNodeCombineColor")
    nt.links.new(mr_x.outputs["Result"], comb.inputs["Red"])
    nt.links.new(mr_z.outputs["Result"], comb.inputs["Green"])
    nt.links.new(mr_y.outputs["Result"], comb.inputs["Blue"])
    nt.links.new(comb.outputs["Color"], em.inputs["Color"])
    return mat


def make_black_occluder_material():
    """Matte pure-black material used during emissive atlas baking so hidden LEDs stay occluded."""
    mat = bpy.data.materials.new("Black_Occluder")
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    em = nt.nodes.new("ShaderNodeEmission")
    em.inputs["Color"].default_value = (0.0, 0.0, 0.0, 1.0)
    em.inputs["Strength"].default_value = 1.0
    nt.links.new(em.outputs["Emission"], out.inputs["Surface"])
    return mat


def make_emissive_material(name, color, strength=2.0):
    mat = bpy.data.materials.new(name)
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    em = nt.nodes.new("ShaderNodeEmission")
    em.inputs["Color"].default_value = (*color, 1.0)
    em.inputs["Strength"].default_value = strength
    nt.links.new(em.outputs["Emission"], out.inputs["Surface"])
    return mat


def make_pbr_material(
    name,
    color_low,
    color_high,
    rough=0.55,
    metal=0.1,
    noise_scale=12.0,
    detail=10.0,
    bump_strength=0.22,
    ao_dist=0.18,
    ao_factor=0.68,
    coat=0.0,
    coat_rough=0.25,
    voronoi_scale=0.0,
    streak_z=0.0,
    emissive_color=None,
    emissive_strength=0.0,
):
    mat = bpy.data.materials.new(name)
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])

    tc = nt.nodes.new("ShaderNodeTexCoord")
    vec_out = tc.outputs["Object"]
    if streak_z > 0.0:
        mp = nt.nodes.new("ShaderNodeMapping")
        mp.inputs["Scale"].default_value = (1.0, 1.0, 1.0 / (1.0 + streak_z))
        nt.links.new(tc.outputs["Object"], mp.inputs["Vector"])
        vec_out = mp.outputs["Vector"]

    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = noise_scale
    noise.inputs["Detail"].default_value = detail
    noise.inputs["Roughness"].default_value = 0.65
    nt.links.new(vec_out, noise.inputs["Vector"])

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.22
    ramp.color_ramp.elements[0].color = (*color_low, 1.0)
    ramp.color_ramp.elements[1].position = 0.80
    ramp.color_ramp.elements[1].color = (*color_high, 1.0)
    nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])

    ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
    ao.samples = 8
    ao.inputs["Distance"].default_value = ao_dist

    mix_ao = nt.nodes.new("ShaderNodeMix")
    mix_ao.data_type = 'RGBA'
    mix_ao.blend_type = 'MULTIPLY'
    mix_ao.inputs["Factor"].default_value = ao_factor
    nt.links.new(ramp.outputs["Color"], mix_ao.inputs[6])
    nt.links.new(ao.outputs["Color"], mix_ao.inputs[7])
    nt.links.new(mix_ao.outputs[2], bsdf.inputs["Base Color"])

    bsdf.inputs["Roughness"].default_value = rough
    bsdf.inputs["Metallic"].default_value = metal
    if coat > 0.0:
        bsdf.inputs["Coat Weight"].default_value = coat
        bsdf.inputs["Coat Roughness"].default_value = coat_rough

    if emissive_color is not None and emissive_strength > 0.0:
        bsdf.inputs["Emission Color"].default_value = (*emissive_color, 1.0)
        bsdf.inputs["Emission Strength"].default_value = emissive_strength

    # Roughness variation from noise
    mr_r = nt.nodes.new("ShaderNodeMapRange")
    mr_r.inputs["To Min"].default_value = max(0.08, rough - 0.14)
    mr_r.inputs["To Max"].default_value = min(0.98, rough + 0.14)
    nt.links.new(noise.outputs["Fac"], mr_r.inputs["Value"])
    nt.links.new(mr_r.outputs["Result"], bsdf.inputs["Roughness"])

    if voronoi_scale > 0.0:
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.feature = 'F1'
        vor.inputs["Scale"].default_value = voronoi_scale
        nt.links.new(tc.outputs["Object"], vor.inputs["Vector"])
        bump_src = vor.outputs["Distance"]
    else:
        bump_src = noise.outputs["Fac"]

    if bump_strength > 0.0:
        bump = nt.nodes.new("ShaderNodeBump")
        bump.inputs["Strength"].default_value = bump_strength
        bump.inputs["Distance"].default_value = 0.006
        nt.links.new(bump_src, bump.inputs["Height"])
        nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])

    return mat


def add_box(col, name, loc, dim, rot=(0, 0, 0), bevel=0.012, segs=2, mat=None):
    bpy.ops.mesh.primitive_cube_add(size=1.0, location=loc, rotation=rot)
    o = bpy.context.active_object
    o.name = name
    o.scale = dim
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if bevel > 0:
        bv = o.modifiers.new("Bevel", 'BEVEL')
        bv.width = bevel
        bv.segments = segs
        bv.limit_method = 'NONE'
        bpy.ops.object.modifier_apply(modifier=bv.name)
    link_obj(o, col)
    set_smooth(o)
    if mat:
        o.data.materials.append(mat)
    return o


def add_cyl(col, name, loc, r, depth, rot=(0, 0, 0), verts=24, bevel=0.0, mat=None):
    bpy.ops.mesh.primitive_cylinder_add(vertices=verts, radius=r, depth=depth, location=loc, rotation=rot)
    o = bpy.context.active_object
    o.name = name
    if bevel > 0:
        bv = o.modifiers.new("Bevel", 'BEVEL')
        bv.width = bevel
        bv.segments = 2
        bpy.ops.object.modifier_apply(modifier=bv.name)
    link_obj(o, col)
    set_smooth(o)
    if mat:
        o.data.materials.append(mat)
    return o


def add_cone(col, name, loc, r1, r2, depth, rot=(0, 0, 0), verts=20, mat=None):
    bpy.ops.mesh.primitive_cone_add(vertices=verts, radius1=r1, radius2=r2, depth=depth, location=loc, rotation=rot)
    o = bpy.context.active_object
    o.name = name
    link_obj(o, col)
    set_smooth(o)
    if mat:
        o.data.materials.append(mat)
    return o


def add_sphere(col, name, loc, radius, scale=(1, 1, 1), rot=(0, 0, 0), segs=24, rings=16, mat=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segs, ring_count=rings, radius=radius, location=loc, rotation=rot)
    o = bpy.context.active_object
    o.name = name
    o.scale = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    link_obj(o, col)
    set_smooth(o)
    if mat:
        o.data.materials.append(mat)
    return o


def add_cable(col, name, pts, radius=0.016, taper_end=1.0, mat=None):
    cd = bpy.data.curves.new(name, 'CURVE')
    cd.dimensions = '3D'
    cd.bevel_depth = radius
    cd.bevel_resolution = 4
    sp = cd.splines.new('NURBS')
    sp.points.add(len(pts) - 1)
    for i, p in enumerate(pts):
        sp.points[i].co = (p[0], p[1], p[2], 1.0)
        if taper_end != 1.0:
            t = i / max(1, len(pts) - 1)
            sp.points[i].radius = 1.0 + (taper_end - 1.0) * t
    sp.use_endpoint_u = True
    sp.resolution_u = 12
    o = bpy.data.objects.new(name, cd)
    col.objects.link(o)
    bpy.ops.object.select_all(action='DESELECT')
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.convert(target='MESH')
    mo = bpy.context.active_object
    mo.name = name
    link_obj(mo, col)
    set_smooth(mo)
    if mat:
        mo.data.materials.append(mat)
    return mo


def setup_studio_lighting(col, target=(0.0, 0.0, 0.5), dist=2.8, energy_scale=1.0):
    """Balanced three-point atmospheric studio light for baking clean mid-tone character albedo."""
    world = bpy.data.worlds.new("Bake_World")
    bpy.context.scene.world = world
    bg = world.node_tree.nodes.get("Background")
    bg.inputs["Color"].default_value = (0.48, 0.53, 0.58, 1.0)
    bg.inputs["Strength"].default_value = 0.95

    lights = [
        ("Key",  (target[0] + dist * 0.55, target[1] - dist * 0.95, target[2] + dist * 0.55), 85.0 * energy_scale, (0.94, 0.97, 1.0), 1.8),
        ("Fill", (target[0] - dist * 0.70, target[1] - dist * 0.85, target[2] + dist * 0.20), 48.0 * energy_scale, (0.76, 0.87, 0.96), 2.2),
        ("Rim",  (target[0] - dist * 0.35, target[1] + dist * 0.75, target[2] + dist * 0.65), 65.0 * energy_scale, (1.0, 0.94, 0.84), 1.6),
    ]
    for name, loc, en, color, size in lights:
        ld = bpy.data.lights.new(name, type='AREA')
        ld.energy = en
        ld.color = color
        ld.size = size
        lo = bpy.data.objects.new(name, ld)
        lo.location = Vector(loc)
        lo.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
        link_obj(lo, col)


def bind_rigid(arm, objs, bone_name):
    for o in objs:
        o.parent = arm
        vg = o.vertex_groups.get(bone_name) or o.vertex_groups.new(name=bone_name)
        vg.add(list(range(len(o.data.vertices))), 1.0, 'REPLACE')
        mod = o.modifiers.new("Armature", 'ARMATURE')
        mod.object = arm


def snapshot_materials(meshes):
    return {m.name: [slot.material for slot in m.material_slots] for m in meshes}


def restore_materials(meshes, snap):
    for m in meshes:
        mats = snap.get(m.name, [])
        m.data.materials.clear()
        for mat in mats:
            m.data.materials.append(mat)


def override_all_materials(meshes, mat):
    for m in meshes:
        if m.type == 'MESH':
            m.data.materials.clear()
            m.data.materials.append(mat)


def override_emissive_pass(meshes, emissive_set, black_mat):
    for m in meshes:
        if m.type != 'MESH':
            continue
        if m in emissive_set:
            continue
        m.data.materials.clear()
        m.data.materials.append(black_mat)


def save_atlas_png(buf, path, raw=False):
    h, w, _ = buf.shape
    img = bpy.data.images.new("AtlasOut", w, h, alpha=True)
    # CRITICAL Blender 5.3 fix: NEVER change img.colorspace_settings.name after foreach_set
    # (doing so clears the pixel buffer to [0,0,0,1]!).
    img.pixels.foreach_set(np.clip(buf, 0.0, 1.0).ravel())
    img.filepath_raw = path
    img.file_format = 'PNG'
    img.save()
    bpy.data.images.remove(img)


def load_frame_rgba(path, w, h):
    im = bpy.data.images.load(path, check_existing=False)
    px = np.array(im.pixels[:], dtype=np.float32).reshape((h, w, 4))
    bpy.data.images.remove(im)
    return px


def bake_sprite_atlas(
    scene,
    arm,
    meshes,
    emissive_meshes,
    clips,
    apply_pose_fn,
    cols,
    rows,
    frame_w,
    frame_h,
    tmp_dir,
    albedo_path,
    normal_path,
    emissive_path,
    albedo_samples=16,
):
    os.makedirs(tmp_dir, exist_ok=True)
    orig_mats = snapshot_materials(meshes)
    norm_mat = make_normal_bake_material()
    black_mat = make_black_occluder_material()
    emissive_set = set(emissive_meshes)

    albedo_buf = np.zeros((rows * frame_h, cols * frame_w, 4), dtype=np.float32)
    normal_buf = np.zeros((rows * frame_h, cols * frame_w, 4), dtype=np.float32)
    normal_buf[:, :, 0] = 0.5
    normal_buf[:, :, 1] = 0.5
    normal_buf[:, :, 2] = 1.0
    emissive_buf = np.zeros((rows * frame_h, cols * frame_w, 4), dtype=np.float32)

    orig_world_bg = scene.world.node_tree.nodes.get("Background")
    orig_bg_strength = orig_world_bg.inputs["Strength"].default_value if orig_world_bg else 1.0

    for clip_name, start_idx, count, fps, loop, ff in clips:
        for i in range(count):
            idx = start_idx + i
            col_i = idx % cols
            row_i = (rows - 1) - (idx // cols)
            y0, y1 = row_i * frame_h, (row_i + 1) * frame_h
            x0, x1 = col_i * frame_w, (col_i + 1) * frame_w

            apply_pose_fn(arm, clip_name, i / float(count))

            # 1. Albedo Pass
            restore_materials(meshes, orig_mats)
            if orig_world_bg:
                orig_world_bg.inputs["Strength"].default_value = orig_bg_strength
            configure_cycles(scene, samples=albedo_samples, res_x=frame_w, res_y=frame_h, transparent=True, denoise=True)
            scene.view_settings.view_transform = 'AgX'
            fa = os.path.join(tmp_dir, f"a_{idx:02d}.png")
            scene.render.filepath = fa
            bpy.ops.render.render(write_still=True)
            albedo_buf[y0:y1, x0:x1] = load_frame_rgba(fa, frame_w, frame_h)

            # 2. Normal Pass (NO denoising, Raw color transform!)
            override_all_materials(meshes, norm_mat)
            if orig_world_bg:
                orig_world_bg.inputs["Strength"].default_value = 0.0
            configure_cycles(scene, samples=4, res_x=frame_w, res_y=frame_h, transparent=True, denoise=False)
            scene.view_settings.view_transform = 'Raw'
            fn = os.path.join(tmp_dir, f"n_{idx:02d}.png")
            scene.render.filepath = fn
            bpy.ops.render.render(write_still=True)
            n_px = load_frame_rgba(fn, frame_w, frame_h)
            # Fill empty alpha background with neutral tangent normal (0.5, 0.5, 1.0)
            a_mask = n_px[:, :, 3:4]
            n_neutral = np.array([0.5, 0.5, 1.0], dtype=np.float32)
            n_px[:, :, :3] = n_px[:, :, :3] * a_mask + n_neutral * (1.0 - a_mask)
            normal_buf[y0:y1, x0:x1] = n_px

            # 3. Emissive Mask Pass (non-emissives = solid black occluder, ambient = 0!)
            if emissive_set:
                restore_materials(meshes, orig_mats)
                override_emissive_pass(meshes, emissive_set, black_mat)
                if orig_world_bg:
                    orig_world_bg.inputs["Strength"].default_value = 0.0
                configure_cycles(scene, samples=4, res_x=frame_w, res_y=frame_h, transparent=True, denoise=False)
                scene.view_settings.view_transform = 'Raw'
                fe = os.path.join(tmp_dir, f"e_{idx:02d}.png")
                scene.render.filepath = fe
                bpy.ops.render.render(write_still=True)
                e_px = load_frame_rgba(fe, frame_w, frame_h)
                # Store pure emissive glow RGB (zero alpha outside silhouette!)
                e_px[:, :, :3] *= e_px[:, :, 3:4]
                emissive_buf[y0:y1, x0:x1] = e_px

    restore_materials(meshes, orig_mats)
    if orig_world_bg:
        orig_world_bg.inputs["Strength"].default_value = orig_bg_strength

    assert normal_buf[:, :, 3].max() > 0.5, f"ERROR: Normal atlas {normal_path} is empty!"
    save_atlas_png(albedo_buf, albedo_path, raw=False)
    save_atlas_png(normal_buf, normal_path, raw=True)
    if emissive_path and emissive_set:
        save_atlas_png(emissive_buf, emissive_path, raw=False)
    print(f"BAKED ATLAS OK -> {os.path.basename(albedo_path)} | normal coverage={float((normal_buf[:,:,3]>0.5).mean()):.3f}")
