import bpy
import bmesh
import math
import os
import random
from mathutils import Vector, Euler, Matrix

# ==============================================================================
# BURROWBOUND — MOTE (Hero Character + Cave Diorama + Rig + Wave Animation)
# ==============================================================================

OUT_DIR = r"E:\Burrowbound\assets\characters\mote"
os.makedirs(OUT_DIR, exist_ok=True)
BLEND_PATH = os.path.join(OUT_DIR, "mote.blend")
HERO_RENDER_PATH = os.path.join(OUT_DIR, "mote_hero.png")
WAVE_RENDER_PATH = os.path.join(OUT_DIR, "mote_wave_pose.png")
FRAMES_DIR = os.path.join(OUT_DIR, "demo_frames")
os.makedirs(FRAMES_DIR, exist_ok=True)

random.seed(42)


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def get_or_create_collection(name, parent=None):
    if name in bpy.data.collections:
        return bpy.data.collections[name]
    col = bpy.data.collections.new(name)
    if parent is None:
        bpy.context.scene.collection.children.link(col)
    else:
        parent.children.link(col)
    return col


def link_to_collection(obj, col):
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    col.objects.link(obj)


def set_smooth(obj):
    if obj.type != 'MESH':
        return
    for p in obj.data.polygons:
        p.use_smooth = True


def add_subsurf(obj, levels=2, render_levels=2):
    mod = obj.modifiers.new("Subsurf", 'SUBSURF')
    mod.levels = levels
    mod.render_levels = render_levels
    return mod


# ==============================================================================
# MATERIALS
# ==============================================================================

def make_fur_skin_material():
    mat = bpy.data.materials.new("Mote_FurSkin")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")

    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 9.0
    noise.inputs["Detail"].default_value = 8.0
    noise.inputs["Roughness"].default_value = 0.65

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.25
    ramp.color_ramp.elements[0].color = (0.14, 0.24, 0.28, 1.0)  # deep slate-teal
    ramp.color_ramp.elements[1].position = 0.78
    ramp.color_ramp.elements[1].color = (0.36, 0.56, 0.62, 1.0)  # misty blue-teal

    # Subtle velvet sheen for soft fuzzy look
    bsdf.inputs["Roughness"].default_value = 0.78
    if "Sheen Weight" in bsdf.inputs:
        bsdf.inputs["Sheen Weight"].default_value = 0.85
    if "Sheen Roughness" in bsdf.inputs:
        bsdf.inputs["Sheen Roughness"].default_value = 0.45
    if "Sheen Tint" in bsdf.inputs:
        bsdf.inputs["Sheen Tint"].default_value = (0.95, 0.85, 0.68, 1.0)
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.15

    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.22
    bump.inputs["Distance"].default_value = 0.015

    nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
    nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_hair_material():
    mat = bpy.data.materials.new("Mote_FurHair")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    hair_info = nt.nodes.new("ShaderNodeHairInfo")

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.05
    ramp.color_ramp.elements[0].color = (0.11, 0.19, 0.23, 1.0)  # dark root
    e1 = ramp.color_ramp.elements.new(0.55)
    e1.color = (0.30, 0.50, 0.56, 1.0)  # mid teal
    ramp.color_ramp.elements[2].position = 0.92
    ramp.color_ramp.elements[2].color = (0.68, 0.78, 0.76, 1.0)  # soft sunlit tip

    bsdf.inputs["Roughness"].default_value = 0.55
    if "Sheen Weight" in bsdf.inputs:
        bsdf.inputs["Sheen Weight"].default_value = 0.9
    if "Sheen Tint" in bsdf.inputs:
        bsdf.inputs["Sheen Tint"].default_value = (1.0, 0.88, 0.65, 1.0)
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.35

    nt.links.new(hair_info.outputs["Intercept"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_eye_material():
    mat = bpy.data.materials.new("Mote_Eye")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.15
    ramp.color_ramp.elements[0].color = (0.04, 0.10, 0.16, 1.0)  # deep ocean navy lower iris
    ramp.color_ramp.elements[1].position = 0.65
    ramp.color_ramp.elements[1].color = (0.006, 0.010, 0.018, 1.0)  # glossy jet black pupil

    bsdf.inputs["Roughness"].default_value = 0.015
    bsdf.inputs["IOR"].default_value = 1.50
    if "Coat Weight" in bsdf.inputs:
        bsdf.inputs["Coat Weight"].default_value = 1.0
        bsdf.inputs["Coat Roughness"].default_value = 0.01

    nt.links.new(tex_coord.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_eyelid_material():
    mat = bpy.data.materials.new("Mote_Eyelid")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (0.24, 0.16, 0.12, 1.0)  # warm brown-taupe
    bsdf.inputs["Roughness"].default_value = 0.42
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.25
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_nose_material():
    mat = bpy.data.materials.new("Mote_Nose")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (0.34, 0.22, 0.19, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.35
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.3
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_ear_fin_material():
    mat = bpy.data.materials.new("Mote_EarFin")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    mix = nt.nodes.new("ShaderNodeMixShader")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    translucent = nt.nodes.new("ShaderNodeBsdfTranslucent")

    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    vor = nt.nodes.new("ShaderNodeTexVoronoi")
    vor.inputs["Scale"].default_value = 26.0
    speck_ramp = nt.nodes.new("ShaderNodeValToRGB")
    speck_ramp.color_ramp.elements[0].position = 0.0
    speck_ramp.color_ramp.elements[0].color = (1.0, 0.94, 0.78, 1.0)
    speck_ramp.color_ramp.elements[1].position = 0.18
    speck_ramp.color_ramp.elements[1].color = (0.72, 0.48, 0.30, 1.0)

    bsdf.inputs["Roughness"].default_value = 0.38
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.85
    if "Subsurface Scale" in bsdf.inputs:
        bsdf.inputs["Subsurface Scale"].default_value = 0.08

    translucent.inputs["Color"].default_value = (1.0, 0.74, 0.42, 1.0)
    mix.inputs["Fac"].default_value = 0.42

    nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
    nt.links.new(vor.outputs["Distance"], speck_ramp.inputs["Fac"])
    nt.links.new(speck_ramp.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(bsdf.outputs["BSDF"], mix.inputs[1])
    nt.links.new(translucent.outputs["BSDF"], mix.inputs[2])
    nt.links.new(mix.outputs["Shader"], out.inputs["Surface"])
    return mat


def make_scale_glow_material():
    mat = bpy.data.materials.new("Mote_GlowScales")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (0.55, 0.95, 0.78, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.22
    if "Emission Color" in bsdf.inputs:
        bsdf.inputs["Emission Color"].default_value = (0.48, 1.0, 0.75, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 1.6
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_tuft_material():
    mat = bpy.data.materials.new("Mote_CrownTuft")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (0.96, 0.80, 0.48, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.35
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.5
    if "Emission Color" in bsdf.inputs:
        bsdf.inputs["Emission Color"].default_value = (1.0, 0.82, 0.45, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 0.25
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_claw_material():
    mat = bpy.data.materials.new("Mote_Claw")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (0.28, 0.19, 0.15, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.25
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_log_material():
    mat = bpy.data.materials.new("Cave_Log")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    mapping = nt.nodes.new("ShaderNodeMapping")
    mapping.inputs["Scale"].default_value = (2.5, 14.0, 14.0)

    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 4.0
    noise.inputs["Detail"].default_value = 10.0
    noise.inputs["Roughness"].default_value = 0.72

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.2
    ramp.color_ramp.elements[0].color = (0.04, 0.045, 0.048, 1.0)
    ramp.color_ramp.elements[1].position = 0.8
    ramp.color_ramp.elements[1].color = (0.14, 0.13, 0.11, 1.0)

    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.65
    bump.inputs["Distance"].default_value = 0.03

    bsdf.inputs["Roughness"].default_value = 0.82

    nt.links.new(tex_coord.outputs["Object"], mapping.inputs["Vector"])
    nt.links.new(mapping.outputs["Vector"], noise.inputs["Vector"])
    nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_leaf_material():
    mat = bpy.data.materials.new("Cave_Leaf")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (0.34, 0.42, 0.22, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.36
    if "Subsurface Weight" in bsdf.inputs:
        bsdf.inputs["Subsurface Weight"].default_value = 0.55
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def make_rock_material():
    mat = bpy.data.materials.new("Cave_Rock")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 3.5
    noise.inputs["Detail"].default_value = 8.0

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.25
    ramp.color_ramp.elements[0].color = (0.025, 0.032, 0.038, 1.0)
    ramp.color_ramp.elements[1].position = 0.8
    ramp.color_ramp.elements[1].color = (0.08, 0.095, 0.10, 1.0)

    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.5

    bsdf.inputs["Roughness"].default_value = 0.65

    nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
    nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


# ==============================================================================
# GEOMETRY BUILDERS
# ==============================================================================

def create_sphere(name, radius, loc, scale=(1, 1, 1), rot=(0, 0, 0), segs=32, rings=24, mat=None, col=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segs, ring_count=rings, radius=radius, location=loc)
    obj = bpy.context.active_object
    obj.name = name
    obj.scale = scale
    obj.rotation_euler = rot
    set_smooth(obj)
    if mat:
        obj.data.materials.append(mat)
    if col:
        link_to_collection(obj, col)
    return obj


def parent_keep_world(child, parent):
    child.parent = parent
    child.matrix_parent_inverse = parent.matrix_world.inverted()


def build_head_mesh(mat_skin, col):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=48, ring_count=32, radius=0.45, location=(0, 0, 0.23))
    head = bpy.context.active_object
    head.name = "Mote_Head"
    head.scale = (1.06, 0.90, 0.88)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)

    # Sculpt subtle facial planes (cheeks, brow, muzzle, chin)
    bm = bmesh.new()
    bm.from_mesh(head.data)
    for v in bm.verts:
        x, y, z = v.co.x, v.co.y, v.co.z
        # Slightly widen lower cheeks for adorable gremlin/furry silhouette
        if z < 0.05:
            v.co.x *= 1.0 + 0.12 * max(0.0, (0.05 - z) * 2.0)
        # Gentle muzzle protrusion in front (-Y)
        if y < -0.22 and abs(x) < 0.22 and -0.22 < z < 0.05:
            muzzle = math.exp(-((x / 0.16) ** 2 + ((z + 0.09) / 0.12) ** 2))
            v.co.y -= 0.055 * muzzle
        # Subtle eye socket recess
        for sx in (-0.21, 0.21):
            dist_eye = math.sqrt((x - sx) ** 2 + (z + 0.01) ** 2)
            if y < -0.15 and dist_eye < 0.16:
                recess = math.cos((dist_eye / 0.16) * math.pi * 0.5)
                v.co.y += 0.045 * recess
        # Subtle shy downturned mouth crease
        if y < -0.32 and abs(x) < 0.14:
            mouth_z = -0.16 - 0.18 * (x ** 2) * 8.0
            dz = abs(z - mouth_z)
            if dz < 0.025:
                crease = (1.0 - dz / 0.025) * math.cos((x / 0.14) * math.pi * 0.5)
                v.co.y += 0.024 * crease

    bm.to_mesh(head.data)
    bm.free()
    set_smooth(head)
    head.data.materials.append(mat_skin)
    link_to_collection(head, col)
    return head


def add_fur_particles(obj, mat_hair, count=2400, hair_len=0.075, children=14, clump=0.45, roughness=0.018):
    # Ensure hair material is slot 2
    if mat_hair.name not in [m.name for m in obj.data.materials]:
        obj.data.materials.append(mat_hair)
    mat_idx = [m.name for m in obj.data.materials].index(mat_hair.name) + 1

    ps = obj.modifiers.new("Fur", 'PARTICLE_SYSTEM')
    pset = ps.particle_system.settings
    pset.type = 'HAIR'
    pset.count = count
    pset.hair_length = hair_len
    pset.hair_step = 4
    pset.use_advanced_hair = True
    pset.material = mat_idx

    # Children for lush, soft, tufted fur
    pset.child_type = 'INTERPOLATED'
    if hasattr(pset, "child_nbr"):
        pset.child_nbr = max(4, children // 2)
    elif hasattr(pset, "child_percent"):
        pset.child_percent = max(4, children // 2)
    pset.rendered_child_count = children
    pset.clump_factor = clump
    pset.clump_shape = 0.25
    pset.roughness_1 = roughness
    pset.roughness_endpoint = roughness * 1.4
    pset.roughness_2 = roughness * 0.6
    pset.root_radius = 0.012
    pset.tip_radius = 0.0015
    pset.radius_scale = 0.35
    return ps


def build_ear(side, mat_ear, col):
    """Build a translucent webbed bat/axolotl-like ear with 3 scalloped lobes."""
    sign = 1.0 if side == "L" else -1.0
    mesh = bpy.data.meshes.new(f"Mote_Ear_{side}_Mesh")
    obj = bpy.data.objects.new(f"Mote_Ear_{side}", mesh)
    link_to_collection(obj, col)

    bm = bmesh.new()
    # Create a fan-like webbed ear grid (u = radial 0..1, v = angular 0..1)
    u_steps = 10
    v_steps = 14
    verts_grid = []

    for iv in range(v_steps + 1):
        v = iv / v_steps  # 0 = bottom edge, 1 = top edge
        # Scalloped outer contour: 3 pointed lobes
        scallop = 1.0 + 0.14 * math.sin(v * math.pi * 3.0) ** 2
        if v > 0.72:
            scallop += 0.24 * ((v - 0.72) / 0.28)  # long dramatic upper ear tip!
        row = []
        for iu in range(u_steps + 1):
            u = iu / u_steps  # 0 = head attachment, 1 = outer tip
            length = 0.66 * u * scallop
            # Spread angle from -38 deg (bottom) to +38 deg (top)
            angle = math.radians(-34.0 + 72.0 * v)
            x = sign * (0.02 + length * math.cos(angle))
            z = length * math.sin(angle) + 0.06 * (u ** 1.5)
            # Gentle cup curve backward (+Y) and subtle rib ridges
            rib = 0.014 * math.sin(v * math.pi * 3.0) * u
            y = 0.08 * (u ** 1.4) + 0.03 * math.sin(v * math.pi) * u + rib
            vert = bm.verts.new((x, y, z))
            row.append(vert)
        verts_grid.append(row)

    for iv in range(v_steps):
        for iu in range(u_steps):
            v1 = verts_grid[iv][iu]
            v2 = verts_grid[iv][iu + 1]
            v3 = verts_grid[iv + 1][iu + 1]
            v4 = verts_grid[iv + 1][iu]
            if sign > 0:
                bm.faces.new((v1, v2, v3, v4))
            else:
                bm.faces.new((v4, v3, v2, v1))

    bm.to_mesh(mesh)
    bm.free()

    obj.location = (sign * 0.36, 0.02, 0.25)
    set_smooth(obj)

    solid = obj.modifiers.new("Solidify", 'SOLIDIFY')
    solid.thickness = 0.016
    solid.offset = 0.0
    add_subsurf(obj, 1, 2)
    obj.data.materials.append(mat_ear)
    return obj


def build_winglet(side, mat_ear, col):
    """Build small translucent fin-like shoulder winglet behind Mote's back."""
    sign = 1.0 if side == "L" else -1.0
    mesh = bpy.data.meshes.new(f"Mote_Wing_{side}_Mesh")
    obj = bpy.data.objects.new(f"Mote_Wing_{side}", mesh)
    link_to_collection(obj, col)

    bm = bmesh.new()
    u_steps = 6
    v_steps = 8
    grid = []
    for iv in range(v_steps + 1):
        v = iv / v_steps
        row = []
        for iu in range(u_steps + 1):
            u = iu / u_steps
            length = 0.30 * u * (0.65 + 0.35 * math.sin(v * math.pi))
            angle = math.radians(-42.0 + 55.0 * v)
            x = sign * (length * math.cos(angle))
            z = length * math.sin(angle)
            y = 0.05 * u
            row.append(bm.verts.new((x, y, z)))
        grid.append(row)

    for iv in range(v_steps):
        for iu in range(u_steps):
            if sign > 0:
                bm.faces.new((grid[iv][iu], grid[iv][iu + 1], grid[iv + 1][iu + 1], grid[iv + 1][iu]))
            else:
                bm.faces.new((grid[iv + 1][iu], grid[iv + 1][iu + 1], grid[iv][iu + 1], grid[iv][iu]))

    bm.to_mesh(mesh)
    bm.free()

    obj.location = (sign * 0.24, 0.14, -0.10)
    set_smooth(obj)
    solid = obj.modifiers.new("Solidify", 'SOLIDIFY')
    solid.thickness = 0.012
    add_subsurf(obj, 1, 2)
    obj.data.materials.append(mat_ear)
    return obj


def build_crown_tuft(mat_tuft, col):
    """Build the iconic curling golden wispy tuft on top of Mote's head."""
    curve_data = bpy.data.curves.new("Mote_CrownTuft_Curve", type='CURVE')
    curve_data.dimensions = '3D'
    curve_data.bevel_depth = 0.014
    curve_data.bevel_resolution = 4

    # 4 delicate curling strands matching the reference silhouette
    strands = [
        # Main central sweeping curl right-up
        [(0.0, -0.02, 0.59), (0.01, -0.02, 0.67), (0.05, -0.01, 0.76), (0.11, 0.0, 0.79), (0.13, 0.01, 0.74), (0.08, 0.01, 0.72)],
        # Left spiral curl
        [(-0.01, -0.02, 0.59), (-0.04, -0.02, 0.66), (-0.10, -0.01, 0.71), (-0.13, 0.0, 0.67), (-0.10, 0.0, 0.63), (-0.06, 0.0, 0.65)],
        # Right lower loop curl
        [(0.01, -0.01, 0.59), (0.05, -0.01, 0.65), (0.12, 0.0, 0.69), (0.16, 0.01, 0.65), (0.12, 0.01, 0.62)],
        # Fine central wisp
        [(0.0, -0.03, 0.59), (0.02, -0.03, 0.68), (0.06, -0.02, 0.73), (0.03, -0.02, 0.75)],
    ]

    for pts in strands:
        sp = curve_data.splines.new('NURBS')
        sp.points.add(len(pts) - 1)
        for i, p in enumerate(pts):
            sp.points[i].co = (p[0], p[1], p[2], 1.0)
            # Taper radius toward tip
            t = i / max(1, len(pts) - 1)
            sp.points[i].radius = 1.0 - 0.82 * (t ** 1.2)
        sp.use_endpoint_u = True

    obj = bpy.data.objects.new("Mote_CrownTuft", curve_data)
    obj.data.materials.append(mat_tuft)
    link_to_collection(obj, col)
    return obj


def build_forehead_scales(mat_scale, col):
    """Build glowing mint-green speckled scales on the forehead bridge."""
    scales = []
    # Vertical diamond cluster between eyes (Z from 0.21 to 0.44)
    coords = [
        (0.0, -0.402, 0.23, 0.016),
        (-0.032, -0.398, 0.25, 0.013), (0.032, -0.398, 0.25, 0.013),
        (0.0, -0.405, 0.27, 0.018),
        (-0.045, -0.392, 0.29, 0.014), (0.045, -0.392, 0.29, 0.014),
        (-0.018, -0.402, 0.31, 0.015), (0.018, -0.402, 0.31, 0.015),
        (-0.052, -0.382, 0.33, 0.012), (0.052, -0.382, 0.33, 0.012),
        (0.0, -0.396, 0.35, 0.017),
        (-0.030, -0.384, 0.37, 0.013), (0.030, -0.384, 0.37, 0.013),
        (0.0, -0.378, 0.40, 0.014),
        (-0.022, -0.365, 0.42, 0.010), (0.022, -0.365, 0.42, 0.010),
    ]
    for i, (x, y, z, r) in enumerate(coords):
        s = create_sphere(
            f"Mote_Scale_{i}",
            radius=r,
            loc=(x, y, z),
            scale=(0.85, 0.45, 1.35),
            segs=12,
            rings=8,
            mat=mat_scale,
            col=col,
        )
        scales.append(s)
    return scales


def build_hand_or_foot(name, loc, rot, is_foot, mat_skin, mat_claw, col):
    """Build a cute 4-fingered hand or 4-toed foot with curved claws."""
    palm = create_sphere(
        name,
        radius=0.075 if is_foot else 0.058,
        loc=loc,
        scale=(1.25, 1.15, 0.65) if is_foot else (1.05, 0.95, 0.72),
        rot=rot,
        segs=16,
        rings=12,
        mat=mat_skin,
        col=col,
    )
    angles = [-0.48, -0.16, 0.16, 0.48]
    for i, ang in enumerate(angles):
        fx = math.sin(ang) * (0.085 if is_foot else 0.062)
        fy = -math.cos(ang) * (0.095 if is_foot else 0.072)
        fz = -0.018
        digit = create_sphere(
            f"{name}_Digit_{i}",
            radius=0.022 if is_foot else 0.017,
            loc=(fx, fy, fz),
            scale=(0.8, 1.6, 0.8),
            rot=(math.radians(-18), 0, -ang),
            segs=10,
            rings=8,
            mat=mat_skin,
            col=col,
        )
        digit.parent = palm

        bpy.ops.mesh.primitive_cone_add(
            vertices=10,
            radius1=0.012 if is_foot else 0.009,
            radius2=0.001,
            depth=0.045 if is_foot else 0.036,
            location=(fx * 1.32, fy * 1.32, fz - 0.016),
            rotation=(math.radians(112), 0, -ang),
        )
        claw = bpy.context.active_object
        claw.name = f"{name}_Claw_{i}"
        set_smooth(claw)
        claw.data.materials.append(mat_claw)
        link_to_collection(claw, col)
        claw.parent = palm
    return palm


# ==============================================================================
# CAVE DIORAMA, COMPANION MOTH, LIGHTING & FX
# ==============================================================================

def build_cave_diorama(mat_log, mat_leaf, mat_rock, mat_eye, mat_ear, col):
    # 1. Weathered Mossy Log
    bpy.ops.mesh.primitive_cylinder_add(vertices=48, radius=0.23, depth=3.4, location=(0, -0.05, -0.68), rotation=(0, math.radians(90), math.radians(2)))
    log = bpy.context.active_object
    log.name = "Cave_Log"
    bm = bmesh.new()
    bm.from_mesh(log.data)
    for v in bm.verts:
        # Organic bark grooves and slight natural bend
        ang = math.atan2(v.co.y, v.co.x)
        groove = 0.018 * math.sin(ang * 14.0 + v.co.z * 3.0) + 0.010 * math.cos(ang * 23.0)
        v.co.x += math.cos(ang) * groove
        v.co.y += math.sin(ang) * groove
    bm.to_mesh(log.data)
    bm.free()
    set_smooth(log)
    log.data.materials.append(mat_log)
    link_to_collection(log, col)

    # 2. Ground Plane + Wet Pebbles
    bpy.ops.mesh.primitive_plane_add(size=14.0, location=(0, 0.5, -0.90))
    ground = bpy.context.active_object
    ground.name = "Cave_Floor"
    ground.data.materials.append(mat_rock)
    link_to_collection(ground, col)

    for i in range(18):
        px = random.uniform(-1.3, 1.3)
        py = random.uniform(-0.85, -0.25)
        pr = random.uniform(0.025, 0.065)
        create_sphere(
            f"Cave_Pebble_{i}",
            radius=pr,
            loc=(px, py, -0.89 + pr * 0.4),
            scale=(1.2, 0.9, 0.55),
            rot=(0, 0, random.uniform(0, 3.14)),
            segs=12,
            rings=8,
            mat=mat_rock,
            col=col,
        )

    # 3. Curled Leaves (Left & Right)
    def make_leaf(name, loc, rot, scale):
        bpy.ops.mesh.primitive_grid_add(x_subdivisions=8, y_subdivisions=12, size=0.45, location=loc, rotation=rot)
        lf = bpy.context.active_object
        lf.name = name
        bm = bmesh.new()
        bm.from_mesh(lf.data)
        for v in bm.verts:
            u = v.co.x / 0.225  # -1..1
            w = (v.co.y + 0.225) / 0.45  # 0..1
            width_profile = math.sin(w * math.pi) ** 0.75
            v.co.x *= width_profile * 0.72
            v.co.z += 0.05 * math.sin(w * math.pi) - 0.035 * (abs(u) ** 1.3)
        bm.to_mesh(lf.data)
        bm.free()
        lf.scale = scale
        set_smooth(lf)
        lf.data.materials.append(mat_leaf)
        link_to_collection(lf, col)
        return lf

    make_leaf("Cave_Leaf_L", (-0.68, -0.32, -0.60), (math.radians(38), math.radians(22), math.radians(-28)), (1.0, 1.1, 1.0))
    make_leaf("Cave_Leaf_R", (0.72, -0.34, -0.65), (math.radians(42), math.radians(-25), math.radians(24)), (1.15, 1.25, 1.0))

    # 4. Tiny Cave Moth Companion (on left side)
    moth_body = create_sphere("Companion_Moth", 0.052, (-0.86, -0.22, -0.14), scale=(1.15, 0.9, 0.85), mat=mat_ear, col=col)
    for sx in (-0.022, 0.022):
        e = create_sphere(f"Moth_Eye_{sx:.2f}", 0.014, (sx, -0.044, 0.008), mat=mat_eye, col=col)
        e.parent = moth_body
    for sx in (-1, 1):
        bpy.ops.mesh.primitive_circle_add(vertices=16, radius=0.065, fill_type='NGON', location=(sx * 0.03, 0.02, 0.05))
        w = bpy.context.active_object
        w.name = f"Moth_Wing_{sx}"
        w.scale = (0.45, 1.4, 1.0)
        w.rotation_euler = (math.radians(65), math.radians(sx * 28), math.radians(sx * 18))
        w.data.materials.append(mat_ear)
        link_to_collection(w, col)
        w.parent = moth_body

    # 5. Background Cave Stalactites & Silhouette Walls
    for i in range(16):
        sx = random.uniform(-3.2, 3.2)
        sy = random.uniform(1.8, 4.2)
        sh = random.uniform(0.8, 2.2)
        sr = random.uniform(0.10, 0.28)
        bpy.ops.mesh.primitive_cone_add(vertices=12, radius1=sr, radius2=0.015, depth=sh, location=(sx, sy, 2.0 - sh * 0.4), rotation=(math.radians(180), 0, 0))
        st = bpy.context.active_object
        st.name = f"Cave_Stalactite_{i}"
        set_smooth(st)
        st.data.materials.append(mat_rock)
        link_to_collection(st, col)

    # Dark back cave wall so light shafts pop
    bpy.ops.mesh.primitive_plane_add(size=14.0, location=(0, 5.0, 1.5), rotation=(math.radians(90), 0, 0))
    wall = bpy.context.active_object
    wall.name = "Cave_BackWall"
    wall.data.materials.append(mat_rock)
    link_to_collection(wall, col)

    # 6. Tall Subterranean Grass Blades on the Right
    for i in range(22):
        gx = random.uniform(0.65, 1.75)
        gy = random.uniform(0.15, 1.1)
        gh = random.uniform(0.45, 1.15)
        bpy.ops.mesh.primitive_cone_add(vertices=5, radius1=0.018, radius2=0.001, depth=gh, location=(gx, gy, -0.88 + gh * 0.48), rotation=(math.radians(random.uniform(-12, 12)), math.radians(random.uniform(-22, 8)), 0))
        bl = bpy.context.active_object
        bl.name = f"Cave_Grass_{i}"
        bl.data.materials.append(mat_leaf)
        link_to_collection(bl, col)

    return moth_body


def setup_lighting_world_and_compositor(col_lights):
    scene = bpy.context.scene

    # World with moody dark teal-charcoal + Volumetric Scatter for atmospheric depth
    world = bpy.data.worlds.new("Burrowbound_World")
    scene.world = world
    world.use_nodes = True
    nt = world.node_tree
    nt.nodes.clear()

    w_out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    bg.inputs["Color"].default_value = (0.015, 0.025, 0.032, 1.0)
    bg.inputs["Strength"].default_value = 0.6

    vol = nt.nodes.new("ShaderNodeVolumeScatter")
    vol.inputs["Color"].default_value = (0.55, 0.72, 0.74, 1.0)
    vol.inputs["Density"].default_value = 0.022
    vol.inputs["Anisotropy"].default_value = 0.62

    nt.links.new(bg.outputs["Background"], w_out.inputs["Surface"])
    nt.links.new(vol.outputs["Volume"], w_out.inputs["Volume"])

    def add_light(name, ltype, energy, color, loc, rot, size=0.8, spot_size=55.0, shape='DISK'):
        ldata = bpy.data.lights.new(name, type=ltype)
        ldata.energy = energy
        ldata.color = color
        if ltype == 'AREA':
            ldata.shape = shape
            ldata.size = size
        elif ltype == 'SPOT':
            ldata.spot_size = math.radians(spot_size)
            ldata.spot_blend = 0.55
            ldata.shadow_soft_size = size
        lobj = bpy.data.objects.new(name, ldata)
        lobj.location = loc
        lobj.rotation_euler = rot
        link_to_collection(lobj, col_lights)
        return lobj

    # 1. Cool Teal Overhead Cave Shaft (upper-left-back, iconic reference beam)
    add_light("Key_TealShaft", 'SPOT', 420.0, (0.55, 0.94, 0.96), (-1.2, 0.6, 3.4), (math.radians(16), math.radians(-20), 0), size=0.45, spot_size=52.0)

    # 2. Warm Golden-Amber Back/Rim Light (lights up translucent ears, crown tuft & fur halo!)
    add_light("Rim_GoldenBack", 'SPOT', 520.0, (1.0, 0.70, 0.34), (1.15, 1.85, 1.15), (math.radians(-62), math.radians(28), math.radians(155)), size=0.55, spot_size=72.0)

    # 3. Warm Ground Bounce from Right-Back
    add_light("Fill_WarmBounce", 'AREA', 65.0, (1.0, 0.76, 0.45), (1.6, 0.2, -0.2), (math.radians(82), 0, math.radians(78)), size=1.4)

    # 4. Soft Cool-White Front Fill + Round Eye Catchlights
    add_light("Fill_FrontSoft", 'AREA', 26.0, (0.78, 0.92, 0.98), (-0.45, -2.5, 0.85), (math.radians(72), 0, math.radians(-12)), size=0.55, shape='DISK')
    add_light("Eye_Catchlight_R", 'AREA', 18.0, (1.0, 0.97, 0.90), (0.55, -2.0, 0.68), (math.radians(76), 0, math.radians(18)), size=0.18, shape='DISK')

    # Camera framing Mote + full ears + crown tuft + moth + log cleanly
    cam_data = bpy.data.cameras.new("Hero_Camera")
    cam_data.lens = 50.0
    cam_data.dof.use_dof = True
    cam_data.dof.focus_distance = 3.25
    cam_data.dof.aperture_fstop = 2.8
    cam = bpy.data.objects.new("Hero_Camera", cam_data)
    cam.location = (0.0, -3.25, 0.04)
    cam.rotation_euler = (math.radians(88.5), 0.0, 0.0)
    link_to_collection(cam, col_lights)
    scene.camera = cam

    # Render Engine: Cycles (with OPTIX/CUDA GPU auto + Denoising)
    scene.render.engine = 'CYCLES'
    scene.cycles.device = 'CPU'
    try:
        prefs = bpy.context.preferences.addons['cycles'].preferences
        for dev_type in ('OPTIX', 'CUDA'):
            prefs.compute_device_type = dev_type
            prefs.get_devices()
            if any(d.type == dev_type for d in prefs.devices):
                for d in prefs.devices:
                    d.use = (d.type == dev_type)
                scene.cycles.device = 'GPU'
                print(f"Using Cycles GPU: {dev_type}")
                break
    except Exception as e:
        print(f"Cycles GPU init note: {e}")

    scene.cycles.samples = 48
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 6
    scene.cycles.volume_bounces = 0
    scene.render.resolution_x = 768
    scene.render.resolution_y = 768
    scene.render.resolution_percentage = 100
    scene.view_settings.view_transform = 'AgX'
    try:
        scene.view_settings.look = 'AgX - Medium High Contrast'
    except Exception:
        pass


# ==============================================================================
# MAIN BUILD + RIG + GREETING WAVE ANIMATION
# ==============================================================================

def build_all():
    clear_scene()
    col_mote = get_or_create_collection("Mote")
    col_env = get_or_create_collection("Cave_Diorama")
    col_lights = get_or_create_collection("Lighting_Camera")

    # Materials
    mat_skin = make_fur_skin_material()
    mat_hair = make_hair_material()
    mat_eye = make_eye_material()
    mat_eyelid = make_eyelid_material()
    mat_nose = make_nose_material()
    mat_ear = make_ear_fin_material()
    mat_scale = make_scale_glow_material()
    mat_tuft = make_tuft_material()
    mat_claw = make_claw_material()
    mat_log = make_log_material()
    mat_leaf = make_leaf_material()
    mat_rock = make_rock_material()

    # 1. Head + Fur
    head = build_head_mesh(mat_skin, col_mote)
    add_fur_particles(head, mat_hair, count=2200, hair_len=0.078, children=12, clump=0.48, roughness=0.016)

    # 2. Huge Glossy Eyes + Warm Eyelids
    eyelids = []
    for side, sx in (("L", 0.21), ("R", -0.21)):
        eye = create_sphere(f"Mote_Eye_{side}", 0.145, (sx, -0.325, 0.22), segs=32, rings=24, mat=mat_eye, col=col_mote)
        parent_keep_world(eye, head)

        # Upper eyelid shell (rotates around X to blink!)
        lid = create_sphere(f"Mote_Eyelid_{side}", 0.156, (sx, -0.320, 0.22), scale=(1.02, 1.0, 1.02), segs=28, rings=18, mat=mat_eyelid, col=col_mote)
        bm = bmesh.new()
        bm.from_mesh(lid.data)
        to_del = [v for v in bm.verts if v.co.z < 0.02]
        bmesh.ops.delete(bm, geom=to_del, context='VERTS')
        bm.to_mesh(lid.data)
        bm.free()
        lid.rotation_euler = (math.radians(-48), 0, 0)  # wide open resting
        parent_keep_world(lid, head)
        eyelids.append(lid)

        # Thin lower eyelid rim
        rim = create_sphere(f"Mote_LowerRim_{side}", 0.154, (sx, -0.318, 0.218), scale=(1.02, 0.96, 1.0), segs=24, rings=16, mat=mat_eyelid, col=col_mote)
        bm = bmesh.new()
        bm.from_mesh(rim.data)
        to_del = [v for v in bm.verts if v.co.z > -0.07]
        bmesh.ops.delete(bm, geom=to_del, context='VERTS')
        bm.to_mesh(rim.data)
        bm.free()
        parent_keep_world(rim, head)

    # 3. Button Nose + Nostrils + Subtle Shy Mouth
    nose = create_sphere("Mote_Nose", 0.044, (0, -0.435, 0.135), scale=(1.25, 0.72, 0.75), mat=mat_nose, col=col_mote)
    parent_keep_world(nose, head)
    for sx in (-0.020, 0.020):
        nostril = create_sphere(f"Mote_Nostril_{sx:.2f}", 0.012, (sx, -0.464, 0.132), scale=(1.1, 0.8, 0.7), mat=mat_eye, col=col_mote)
        parent_keep_world(nostril, nose)

    # Subtle shy curved mouth
    mouth_curve = bpy.data.curves.new("Mote_Mouth_Curve", type='CURVE')
    mouth_curve.dimensions = '3D'
    mouth_curve.bevel_depth = 0.008
    sp = mouth_curve.splines.new('NURBS')
    m_pts = [(-0.11, -0.395, 0.032), (-0.05, -0.418, 0.058), (0.0, -0.422, 0.065), (0.05, -0.418, 0.058), (0.11, -0.395, 0.032)]
    sp.points.add(len(m_pts) - 1)
    for i, p in enumerate(m_pts):
        sp.points[i].co = (p[0], p[1], p[2], 1.0)
    sp.use_endpoint_u = True
    mouth_obj = bpy.data.objects.new("Mote_Mouth", mouth_curve)
    mouth_obj.data.materials.append(mat_eyelid)
    link_to_collection(mouth_obj, col_mote)
    parent_keep_world(mouth_obj, head)

    # 4. Glowing Forehead Scales + Golden Crown Tuft
    scales = build_forehead_scales(mat_scale, col_mote)
    for s in scales:
        parent_keep_world(s, head)
    tuft = build_crown_tuft(mat_tuft, col_mote)
    parent_keep_world(tuft, head)

    # 5. Translucent Finned Ears
    ear_l = build_ear("L", mat_ear, col_mote)
    ear_r = build_ear("R", mat_ear, col_mote)
    parent_keep_world(ear_l, head)
    parent_keep_world(ear_r, head)

    # 6. Compact Furry Torso
    body = create_sphere("Mote_Body", 0.30, (0, 0.03, -0.22), scale=(0.98, 0.86, 0.96), segs=32, rings=24, mat=mat_skin, col=col_mote)
    add_fur_particles(body, mat_hair, count=1500, hair_len=0.072, children=10, clump=0.50, roughness=0.015)

    # 7. Back Winglets
    wing_l = build_winglet("L", mat_ear, col_mote)
    wing_r = build_winglet("R", mat_ear, col_mote)
    parent_keep_world(wing_l, body)
    parent_keep_world(wing_r, body)

    # 8. Crouched Legs + 4-Toed Clawed Feet
    for side, sx in (("L", 0.25), ("R", -0.25)):
        thigh = create_sphere(f"Mote_Thigh_{side}", 0.145, (sx, -0.06, -0.34), scale=(0.78, 1.05, 1.15), rot=(math.radians(15), 0, math.radians(sx * -25)), mat=mat_skin, col=col_mote)
        parent_keep_world(thigh, body)
        foot = build_hand_or_foot(f"Mote_Foot_{side}", (sx * 0.82, -0.22, -0.45), (math.radians(10), 0, math.radians(sx * -18)), True, mat_skin, mat_claw, col_mote)
        parent_keep_world(foot, body)

    # 9. Arms + Hands (Left arm [+X, viewer's right] waves warmly!)
    arm_r_pivot = bpy.data.objects.new("Arm_R_Pivot", None)
    arm_r_pivot.location = (-0.22, -0.08, -0.14)
    link_to_collection(arm_r_pivot, col_mote)
    parent_keep_world(arm_r_pivot, body)
    arm_r = create_sphere("Mote_Arm_R", 0.082, (-0.02, -0.08, -0.10), scale=(0.72, 0.78, 1.55), rot=(math.radians(-22), math.radians(-18), 0), mat=mat_skin, col=col_mote)
    arm_r.parent = arm_r_pivot
    hand_r = build_hand_or_foot("Mote_Hand_R", (-0.01, -0.15, -0.22), (math.radians(42), 0, math.radians(-24)), False, mat_skin, mat_claw, col_mote)
    hand_r.parent = arm_r_pivot

    arm_l_shoulder = bpy.data.objects.new("Arm_L_Shoulder", None)
    arm_l_shoulder.location = (0.22, -0.08, -0.14)
    link_to_collection(arm_l_shoulder, col_mote)
    parent_keep_world(arm_l_shoulder, body)

    upper_arm_l = create_sphere("Mote_UpperArm_L", 0.078, (0.04, -0.06, -0.07), scale=(0.72, 0.76, 1.35), rot=(math.radians(-22), math.radians(22), 0), mat=mat_skin, col=col_mote)
    upper_arm_l.parent = arm_l_shoulder

    arm_l_elbow = bpy.data.objects.new("Arm_L_Elbow", None)
    arm_l_elbow.location = (0.06, -0.12, -0.14)
    link_to_collection(arm_l_elbow, col_mote)
    arm_l_elbow.parent = arm_l_shoulder

    forearm_l = create_sphere("Mote_Forearm_L", 0.062, (-0.02, -0.04, -0.05), scale=(0.72, 0.75, 1.15), rot=(math.radians(-15), math.radians(-15), 0), mat=mat_skin, col=col_mote)
    forearm_l.parent = arm_l_elbow

    hand_l = build_hand_or_foot("Mote_Hand_L", (-0.04, -0.08, -0.10), (math.radians(42), 0, math.radians(24)), False, mat_skin, mat_claw, col_mote)
    hand_l.parent = arm_l_elbow

    # Parent head to body so breathing moves everything naturally
    parent_keep_world(head, body)

    # 10. Cave Diorama & Lighting
    moth = build_cave_diorama(mat_log, mat_leaf, mat_rock, mat_eye, mat_ear, col_env)
    setup_lighting_world_and_compositor(col_lights)

    # ==========================================================================
    # ANIMATION: 72 Frames (3 seconds @ 24 fps) — Breathe, Blink, Tilt & Wave!
    # ==========================================================================
    scene = bpy.context.scene
    scene.frame_start = 1
    scene.frame_end = 72
    scene.render.fps = 24

    def key(obj, prop, frame, val):
        setattr(obj, prop, val)
        obj.keyframe_insert(data_path=prop, frame=frame)

    # Gentle breathing on body
    for f, z_off in [(1, -0.22), (24, -0.205), (48, -0.22), (72, -0.22)]:
        key(body, "location", f, (0.0, 0.03, z_off))

    # Head tilt & warm curiosity
    for f, rot in [
        (1, (0, 0, 0)),
        (18, (math.radians(-4), math.radians(6), math.radians(-5))),
        (36, (math.radians(-6), math.radians(-8), math.radians(4))),
        (56, (math.radians(-4), math.radians(-5), math.radians(2))),
        (72, (0, 0, 0)),
    ]:
        key(head, "rotation_euler", f, rot)

    # Ear twitches
    for f, rz in [(1, 0), (14, 0.08), (22, -0.04), (38, 0.12), (52, 0.04), (72, 0)]:
        key(ear_l, "rotation_euler", f, (0, -rz, rz))
        key(ear_r, "rotation_euler", f, (0, rz, -rz))

    # Eyelid blinks (frames 10-16 and 46-52)
    for lid in eyelids:
        for f, ang in [(1, -42), (10, -42), (13, 18), (16, -42), (46, -42), (49, 18), (52, -42), (72, -42)]:
            key(lid, "rotation_euler", f, (math.radians(ang), 0, 0))

    # Back winglets happy flutter during wave
    for f, flutter in [(1, 0), (20, 0), (28, 16), (34, -6), (40, 18), (46, -4), (52, 14), (62, 0), (72, 0)]:
        key(wing_l, "rotation_euler", f, (0, math.radians(-flutter), math.radians(flutter * 0.5)))
        key(wing_r, "rotation_euler", f, (0, math.radians(flutter), math.radians(-flutter * 0.5)))

    # Friendly Greeting Wave on Left Arm (+X, viewer's right)!
    # Shoulder lifts up and out
    for f, rot in [
        (1, (0, 0, 0)),
        (14, (0, 0, 0)),
        (26, (math.radians(-35), math.radians(-115), math.radians(15))),
        (56, (math.radians(-35), math.radians(-115), math.radians(15))),
        (70, (0, 0, 0)),
        (72, (0, 0, 0)),
    ]:
        key(arm_l_shoulder, "rotation_euler", f, rot)

    # Elbow & Hand wave back and forth!
    for f, rot in [
        (1, (0, 0, 0)),
        (22, (0, 0, 0)),
        (28, (math.radians(-25), math.radians(-22), math.radians(-18))),
        (34, (math.radians(-25), math.radians(24), math.radians(16))),
        (40, (math.radians(-25), math.radians(-24), math.radians(-18))),
        (46, (math.radians(-25), math.radians(22), math.radians(16))),
        (52, (math.radians(-25), math.radians(-18), math.radians(-14))),
        (60, (0, 0, 0)),
        (72, (0, 0, 0)),
    ]:
        key(arm_l_elbow, "rotation_euler", f, rot)

    # Companion Moth subtle hover
    for f, dz in [(1, -0.14), (18, -0.11), (36, -0.15), (54, -0.10), (72, -0.14)]:
        key(moth, "location", f, (-0.86, -0.22, dz))

    # Save .blend file
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)
    print(f"Saved Mote scene to {BLEND_PATH}")

    # Render Frame 1 (Hero Resting Portrait matching reference)
    scene.frame_set(1)
    scene.render.filepath = HERO_RENDER_PATH
    bpy.ops.render.render(write_still=True)
    print(f"Rendered hero portrait to {HERO_RENDER_PATH}")

    # Render Frame 34 (Mid-Wave Greeting Pose)
    scene.frame_set(34)
    scene.render.filepath = WAVE_RENDER_PATH
    bpy.ops.render.render(write_still=True)
    print(f"Rendered wave pose to {WAVE_RENDER_PATH}")


if __name__ == "__main__":
    build_all()
