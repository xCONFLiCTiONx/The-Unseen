import bpy
import bmesh
import math
import os
from mathutils import Vector, Euler

# ==============================================================================
# BURROWBOUND — STANDALONE RIGGED ALIEN CHARACTER (Game-Ready, Z=0 Grounded)
# ==============================================================================

OUT_DIR = r"E:\Burrowbound\assets\characters\alien"
os.makedirs(OUT_DIR, exist_ok=True)
BLEND_PATH = os.path.join(OUT_DIR, "alien.blend")
GLB_PATH = os.path.join(OUT_DIR, "alien.glb")
HERO_PATH = os.path.join(OUT_DIR, "alien_hero.png")
CLOSEUP_PATH = os.path.join(OUT_DIR, "alien_closeup.png")
SIDE_PATH = os.path.join(OUT_DIR, "alien_side.png")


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
    if obj.type != 'MESH':
        return
    obj.data.polygons.foreach_set("use_smooth", [True] * len(obj.data.polygons))
    obj.data.update()


def configure_cycles(scene, samples=96, res_x=1024, res_y=1024):
    scene.render.engine = 'CYCLES'
    prefs = bpy.context.preferences.addons['cycles'].preferences
    prefs.compute_device_type = 'OPTIX'
    try:
        prefs.get_devices()
        for d in prefs.devices:
            d.use = (d.type in ('OPTIX', 'CUDA'))
        scene.cycles.device = 'GPU'
    except Exception:
        scene.cycles.device = 'CPU'
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 8
    scene.cycles.diffuse_bounces = 4
    scene.cycles.glossy_bounces = 4
    scene.render.resolution_x = res_x
    scene.render.resolution_y = res_y
    scene.render.resolution_percentage = 100
    scene.view_settings.view_transform = 'AgX'
    try:
        scene.view_settings.look = 'AgX - Medium High Contrast'
    except Exception:
        pass
    scene.view_settings.exposure = 0.0


# ==============================================================================
# MATERIALS
# ==============================================================================

def make_alien_skin_material():
    mat = bpy.data.materials.new("Alien_Skin")
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])

    tc = nt.nodes.new("ShaderNodeTexCoord")

    noise_macro = nt.nodes.new("ShaderNodeTexNoise")
    noise_macro.inputs["Scale"].default_value = 7.0
    noise_macro.inputs["Detail"].default_value = 8.0
    noise_macro.inputs["Roughness"].default_value = 0.6
    nt.links.new(tc.outputs["Object"], noise_macro.inputs["Vector"])

    vor_pores = nt.nodes.new("ShaderNodeTexVoronoi")
    vor_pores.feature = 'F1'
    vor_pores.inputs["Scale"].default_value = 160.0
    nt.links.new(tc.outputs["Object"], vor_pores.inputs["Vector"])

    noise_micro = nt.nodes.new("ShaderNodeTexNoise")
    noise_micro.inputs["Scale"].default_value = 55.0
    noise_micro.inputs["Detail"].default_value = 10.0
    nt.links.new(tc.outputs["Object"], noise_micro.inputs["Vector"])

    ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
    ao.samples = 16
    ao.inputs["Distance"].default_value = 0.08

    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.25
    ramp.color_ramp.elements[0].color = (0.032, 0.072, 0.095, 1.0)
    e1 = ramp.color_ramp.elements.new(0.55)
    e1.color = (0.085, 0.165, 0.195, 1.0)
    ramp.color_ramp.elements[1].position = 0.85
    ramp.color_ramp.elements[1].color = (0.195, 0.305, 0.325, 1.0)
    nt.links.new(noise_macro.outputs["Fac"], ramp.inputs["Fac"])

    mix_ao = nt.nodes.new("ShaderNodeMix")
    mix_ao.data_type = 'RGBA'
    mix_ao.blend_type = 'MULTIPLY'
    mix_ao.inputs["Factor"].default_value = 0.72
    nt.links.new(ramp.outputs["Color"], mix_ao.inputs[6])
    nt.links.new(ao.outputs["Color"], mix_ao.inputs[7])

    lw = nt.nodes.new("ShaderNodeLayerWeight")
    lw.inputs["Blend"].default_value = 0.28
    mix_irid = nt.nodes.new("ShaderNodeMix")
    mix_irid.data_type = 'RGBA'
    mix_irid.inputs[7].default_value = (0.14, 0.32, 0.38, 1.0)
    nt.links.new(lw.outputs["Facing"], mix_irid.inputs["Factor"])
    nt.links.new(mix_ao.outputs[2], mix_irid.inputs[6])
    nt.links.new(mix_irid.outputs[2], bsdf.inputs["Base Color"])

    map_r = nt.nodes.new("ShaderNodeMapRange")
    map_r.inputs["From Min"].default_value = 0.2
    map_r.inputs["From Max"].default_value = 0.8
    map_r.inputs["To Min"].default_value = 0.28
    map_r.inputs["To Max"].default_value = 0.48
    nt.links.new(noise_micro.outputs["Fac"], map_r.inputs["Value"])
    nt.links.new(map_r.outputs["Result"], bsdf.inputs["Roughness"])

    bsdf.inputs["Subsurface Weight"].default_value = 0.42
    bsdf.inputs["Subsurface Scale"].default_value = 0.018
    bsdf.inputs["Subsurface Radius"].default_value = (0.30, 0.82, 0.92)
    bsdf.inputs["Coat Weight"].default_value = 0.25
    bsdf.inputs["Coat Roughness"].default_value = 0.22
    bsdf.inputs["Specular IOR Level"].default_value = 0.5

    math_b = nt.nodes.new("ShaderNodeMath")
    math_b.operation = 'MULTIPLY_ADD'
    math_b.inputs[1].default_value = 0.3
    nt.links.new(vor_pores.outputs["Distance"], math_b.inputs[0])
    nt.links.new(noise_micro.outputs["Fac"], math_b.inputs[2])

    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.12
    bump.inputs["Distance"].default_value = 0.002
    nt.links.new(math_b.outputs["Value"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])

    return mat


def make_eye_material():
    mat = bpy.data.materials.new("Alien_Eye")
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])

    lw = nt.nodes.new("ShaderNodeLayerWeight")
    lw.inputs["Blend"].default_value = 0.20

    mix_col = nt.nodes.new("ShaderNodeMix")
    mix_col.data_type = 'RGBA'
    mix_col.inputs[6].default_value = (0.002, 0.004, 0.008, 1.0)
    mix_col.inputs[7].default_value = (0.012, 0.055, 0.075, 1.0)
    nt.links.new(lw.outputs["Facing"], mix_col.inputs["Factor"])
    nt.links.new(mix_col.outputs[2], bsdf.inputs["Base Color"])

    bsdf.inputs["Roughness"].default_value = 0.015
    bsdf.inputs["Specular IOR Level"].default_value = 0.95
    bsdf.inputs["Coat Weight"].default_value = 1.0
    bsdf.inputs["Coat Roughness"].default_value = 0.008
    bsdf.inputs["Coat IOR"].default_value = 1.54
    return mat


def make_biolum_material(color=(0.12, 0.95, 0.88, 1.0), strength=5.0, name="Alien_Biolum"):
    mat = bpy.data.materials.new(name)
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Roughness"].default_value = 0.15
    bsdf.inputs["Emission Color"].default_value = color
    bsdf.inputs["Emission Strength"].default_value = strength
    return mat


# ==============================================================================
# 1. SCULPTED ALIEN HEAD
# ==============================================================================

def build_alien_head(col, skin_mat):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=5, radius=1.0, location=(0, 0, 0))
    head = bpy.context.active_object
    head.name = "Alien_Head"
    link_obj(head, col)

    bm = bmesh.new()
    bm.from_mesh(head.data)

    for v in bm.verts:
        x, y, z = v.co.x, v.co.y, v.co.z

        px = x * 0.084
        py = y * 0.092
        pz = z * 0.105

        # Elongated swept-back cranium
        if z > 0.0:
            py += (z ** 1.35) * 0.058
            px *= 1.0 + 0.14 * math.sin(z * math.pi)
            pz += (z ** 1.6) * 0.020

        # Teardrop taper toward chin
        if z < 0.0:
            t = -z
            taper = 1.0 - 0.52 * (t ** 1.15)
            px *= taper
            py *= (1.0 - 0.25 * (t ** 1.2))
            if y < 0.0:
                py -= 0.016 * (t ** 1.3) * (-y)

        # Brow ridge, eye sockets, cheekbones, nostrils, mouth
        if y < -0.15:
            brow_z = (z - 0.22) / 0.18
            brow_x = (abs(x) - 0.42) / 0.42
            brow = math.exp(-(brow_z * brow_z + 0.6 * brow_x * brow_x))
            py -= 0.011 * brow * (-y)

            ax = abs(x) - 0.44
            az = (z - (-0.02 + 0.16 * ax))
            d_eye = (ax / 0.30) ** 2 + (az / 0.23) ** 2
            if d_eye < 1.35:
                socket = math.exp(-d_eye * 2.1)
                py += 0.028 * socket * (-y)

            ck_x = (abs(x) - 0.54) / 0.25
            ck_z = (z + 0.28) / 0.18
            cheek = math.exp(-(ck_x * ck_x + ck_z * ck_z))
            px += math.copysign(0.008 * cheek, x)
            py -= 0.006 * cheek * (-y)

            for sx in (-1, 1):
                nx = (x - sx * 0.095) / 0.032
                nz = (z + 0.35) / 0.075
                nd = nx * nx + nz * nz
                if nd < 1.2:
                    py += 0.0055 * math.exp(-nd * 2.5)

            mx = x / 0.20
            mz = (z + 0.56 + 0.025 * (mx * mx)) / 0.028
            md = mx * mx + mz * mz
            if md < 1.5:
                py += 0.0045 * math.exp(-md * 2.4)

        # Smooth, subtle sagittal contour (no sharp point)
        if z > 0.30 and y > -0.05:
            crest = math.exp(-((x / 0.24) ** 2)) * ((z - 0.30) / 0.70)
            pz += 0.0025 * crest
            py += 0.002 * crest

        v.co = Vector((px, py, pz + 0.915))

    bm.to_mesh(head.data)
    bm.free()

    sm = head.modifiers.new("Smooth", 'SMOOTH')
    sm.factor = 0.45
    sm.iterations = 3
    bpy.ops.object.modifier_apply(modifier=sm.name)

    set_smooth(head)
    head.data.materials.append(skin_mat)
    return head


# ==============================================================================
# 2. FULL ARTICULATED ALIEN BODY (A-POSE, ALL LIMBS FREE, Z=0 GROUNDED)
# ==============================================================================

# Shared joint coordinates for both body mesh and Armature so rig matches 1:1!
JOINTS = {
    "pelvis": (0.0, 0.004, 0.465),
    "waist": (0.0, 0.004, 0.550),
    "chest_mid": (0.0, -0.004, 0.635),
    "chest_top": (0.0, 0.000, 0.705),
    "neck_mid": (0.0, 0.008, 0.775),
    "neck_top": (0.0, 0.014, 0.845),
    "head_top": (0.0, 0.055, 1.035),
}


def build_alien_body(col, skin_mat):
    """
    Clean, unobstructed, symmetrical A-pose alien body with human-like
    articulation points and alien proportions. Feet grounded flat at Z = 0.0.
    """
    bm = bmesh.new()

    def add_v(co):
        return bm.verts.new(Vector(co))

    v_neck_top = add_v(JOINTS["neck_top"])
    v_neck_mid = add_v(JOINTS["neck_mid"])
    v_chest_top = add_v(JOINTS["chest_top"])
    v_chest_mid = add_v(JOINTS["chest_mid"])
    v_waist = add_v(JOINTS["waist"])
    v_pelvis = add_v(JOINTS["pelvis"])

    spine = [v_neck_top, v_neck_mid, v_chest_top, v_chest_mid, v_waist, v_pelvis]
    for a, b in zip(spine, spine[1:]):
        bm.edges.new((a, b))

    radii = {
        v_neck_top: (0.027, 0.027),
        v_neck_mid: (0.022, 0.023),
        v_chest_top: (0.046, 0.036),
        v_chest_mid: (0.054, 0.044),
        v_waist: (0.034, 0.030),
        v_pelvis: (0.050, 0.040),
    }

    # Symmetrical A-Pose Arms (completely free & clear of torso for rigging/animation)
    for sx in (-1, 1):
        v_sh = add_v((sx * 0.092, 0.002, 0.692))
        v_el = add_v((sx * 0.175, 0.014, 0.560))
        v_wr = add_v((sx * 0.235, -0.018, 0.435))
        v_pm = add_v((sx * 0.252, -0.028, 0.405))

        for a, b in ((v_chest_top, v_sh), (v_sh, v_el), (v_el, v_wr), (v_wr, v_pm)):
            bm.edges.new((a, b))

        radii[v_sh] = (0.025, 0.025)
        radii[v_el] = (0.016, 0.016)
        radii[v_wr] = (0.011, 0.011)
        radii[v_pm] = (0.017, 0.013)

        # 3 long slender alien fingers + opposable thumb
        p_pm = v_pm.co
        f_dir = Vector((sx * 0.32, -0.18, -0.93)).normalized()
        fwd_v = Vector((0, -1, 0))
        for fi, spread in enumerate((-0.016, 0.0, 0.016)):
            flen = 0.062 if fi == 1 else 0.054
            v_f1 = add_v(p_pm + f_dir * (flen * 0.48) + fwd_v * spread)
            v_f2 = add_v(v_f1.co + f_dir * (flen * 0.52))
            bm.edges.new((v_pm, v_f1))
            bm.edges.new((v_f1, v_f2))
            radii[v_f1] = (0.0058, 0.0058)
            radii[v_f2] = (0.0065, 0.0065)

        v_th = add_v(p_pm + Vector((-sx * 0.016, -0.024, -0.018)))
        bm.edges.new((v_pm, v_th))
        radii[v_th] = (0.0068, 0.0068)

    # Symmetrical Alien Legs (human-like hip/knee/ankle articulation, slender alien structure)
    for sx in (-1, 1):
        v_hip = add_v((sx * 0.054, 0.004, 0.452))
        v_knee = add_v((sx * 0.068, -0.022, 0.265))
        v_ank = add_v((sx * 0.064, 0.014, 0.095))
        v_ft = add_v((sx * 0.066, -0.018, 0.018))

        for a, b in ((v_pelvis, v_hip), (v_hip, v_knee), (v_knee, v_ank), (v_ank, v_ft)):
            bm.edges.new((a, b))

        radii[v_hip] = (0.032, 0.032)
        radii[v_knee] = (0.020, 0.021)
        radii[v_ank] = (0.014, 0.015)
        radii[v_ft] = (0.018, 0.014)

        p_ft = v_ft.co
        for ti, tx in enumerate((-0.020, 0.0, 0.020)):
            tlen = 0.056 if ti == 1 else 0.046
            v_t = add_v(p_ft + Vector((tx * 1.15, -tlen, -0.006)))
            bm.edges.new((v_ft, v_t))
            radii[v_t] = (0.0078, 0.0068)

    mesh = bpy.data.meshes.new("Alien_Body_Mesh")
    bm.verts.ensure_lookup_table()
    ordered_radii = [radii[v] for v in bm.verts]
    bm.to_mesh(mesh)
    bm.free()

    body = bpy.data.objects.new("Alien_Body", mesh)
    link_obj(body, col)

    skin_mod = body.modifiers.new("Skin", 'SKIN')
    skin_mod.use_smooth_shade = True
    skin_mod.branch_smoothing = 0.45

    for i, (rx, ry) in enumerate(ordered_radii):
        body.data.skin_vertices[0].data[i].radius = (rx, ry)
    body.data.skin_vertices[0].data[0].use_root = True

    sub = body.modifiers.new("Subsurf", 'SUBSURF')
    sub.levels = 3
    sub.render_levels = 3

    bpy.ops.object.select_all(action='DESELECT')
    body.select_set(True)
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.modifier_apply(modifier=skin_mod.name)
    bpy.ops.object.modifier_apply(modifier=sub.name)

    set_smooth(body)
    body.data.materials.append(skin_mat)
    return body


def build_alien_eyes(col, eye_mat):
    eyes = []
    for sx, side in ((-1, "L"), (1, "R")):
        bpy.ops.mesh.primitive_uv_sphere_add(segments=48, ring_count=32, radius=0.032, location=(0, 0, 0))
        eye = bpy.context.active_object
        eye.name = f"Alien_Eye_{side}"
        link_obj(eye, col)

        eye.scale = (1.12, 0.68, 0.82)
        eye.rotation_euler = Euler((0.06, sx * -0.20, sx * 0.34), 'XYZ')
        eye.location = Vector((sx * 0.038, -0.072, 0.914))
        bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)

        set_smooth(eye)
        eye.data.materials.append(eye_mat)
        eyes.append(eye)
    return eyes


def build_sensory_frills(col, skin_mat):
    frills = []
    for sx, side in ((-1, "L"), (1, "R")):
        curve_data = bpy.data.curves.new(f"Frill_Curve_{side}", type='CURVE')
        curve_data.dimensions = '3D'
        curve_data.resolution_u = 16
        curve_data.bevel_depth = 0.0085
        curve_data.bevel_resolution = 6
        curve_data.use_fill_caps = True

        spline = curve_data.splines.new('NURBS')
        pts = [
            (sx * 0.068, 0.008, 0.912, 1.0),
            (sx * 0.088, 0.055, 0.922, 1.0),
            (sx * 0.098, 0.112, 0.942, 1.0),
            (sx * 0.095, 0.158, 0.956, 1.0),
        ]
        radii = [1.0, 0.85, 0.52, 0.12]
        spline.points.add(len(pts) - 1)
        for i, (pt, rad) in enumerate(zip(pts, radii)):
            spline.points[i].co = pt
            spline.points[i].radius = rad
        spline.use_endpoint_u = True

        obj = bpy.data.objects.new(f"Alien_Frill_{side}", curve_data)
        link_obj(obj, col)

        bpy.ops.object.select_all(action='DESELECT')
        obj.select_set(True)
        bpy.context.view_layer.objects.active = obj
        bpy.ops.object.convert(target='MESH')
        mesh_obj = bpy.context.active_object
        set_smooth(mesh_obj)
        mesh_obj.data.materials.append(skin_mat)
        frills.append(mesh_obj)
    return frills


def build_biolum_organs(col, head_obj, body_obj, biolum_mat):
    depsgraph = bpy.context.evaluated_depsgraph_get()
    head_eval = head_obj.evaluated_get(depsgraph)
    body_eval = body_obj.evaluated_get(depsgraph)
    objs = []

    def place_on_mesh(target_eval, name, approx_pt, radius):
        hit, loc, norm, _ = target_eval.closest_point_on_mesh(Vector(approx_pt))
        if not hit:
            return
        pos = loc + norm * (radius * 0.25)
        bpy.ops.mesh.primitive_uv_sphere_add(segments=16, ring_count=12, radius=radius, location=pos)
        o = bpy.context.active_object
        o.name = name
        o.rotation_euler = norm.to_track_quat('Z', 'Y').to_euler()
        o.scale = (1.0, 1.35, 0.45)
        link_obj(o, col)
        set_smooth(o)
        o.data.materials.append(biolum_mat)
        objs.append(o)

    place_on_mesh(head_eval, "Biolum_FH_0", (0.0, -0.095, 0.978), 0.0042)
    place_on_mesh(head_eval, "Biolum_FH_1", (0.0, -0.095, 0.962), 0.0034)
    place_on_mesh(head_eval, "Biolum_FH_2", (0.0, -0.095, 0.949), 0.0024)

    temple_pts = [
        (0.068, -0.025, 0.955, 0.0032),
        (0.075, 0.005, 0.966, 0.0028),
        (0.074, 0.036, 0.978, 0.0024),
        (0.068, 0.068, 0.990, 0.0020),
    ]
    for sx, side in ((-1, "L"), (1, "R")):
        for i, (x, y, z, r) in enumerate(temple_pts):
            place_on_mesh(head_eval, f"Biolum_Temple_{side}_{i}", (sx * x, y, z), r)

    head_biolum = list(objs)
    neck_biolum = []
    for sx, side in ((-1, "L"), (1, "R")):
        for i, z in enumerate((0.805, 0.788, 0.771)):
            place_on_mesh(body_eval, f"Biolum_Neck_{side}_{i}", (sx * 0.030, -0.005, z), 0.0022)
            neck_biolum.append(objs[-1])

    return head_biolum, neck_biolum


# ==============================================================================
# 3. GROUND TO Z=0.0 EXACTLY + FULL HUMAN-LIKE ALIEN ARMATURE RIG
# ==============================================================================

def ground_character_to_zero(objs):
    """Shift all character meshes so the lowest foot vertex sits at Z = 0.000."""
    min_z = min(
        (obj.matrix_world @ v.co).z
        for obj in objs if obj.type == 'MESH'
        for v in obj.data.vertices
    )
    dz = -min_z
    for obj in objs:
        obj.location.z += dz
    bpy.context.view_layer.update()
    return dz


def build_armature(col, dz):
    """Full human-like articulating rig with alien bone structure."""
    arm_data = bpy.data.armatures.new("Alien_Rig_Data")
    arm_obj = bpy.data.objects.new("Alien_Rig", arm_data)
    link_obj(arm_obj, col)

    bpy.ops.object.select_all(action='DESELECT')
    arm_obj.select_set(True)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.mode_set(mode='EDIT')

    eb = arm_data.edit_bones

    def add_bone(name, head, tail, parent=None, connected=False):
        b = eb.new(name)
        b.head = Vector(head) + Vector((0, 0, dz))
        b.tail = Vector(tail) + Vector((0, 0, dz))
        if parent is not None:
            b.parent = parent
            b.use_connect = connected
        return b

    root = add_bone("Root", (0, 0, -dz), (0, -0.10, -dz))
    pelvis = add_bone("Pelvis", JOINTS["pelvis"], JOINTS["waist"], root, False)
    spine = add_bone("Spine", JOINTS["waist"], JOINTS["chest_mid"], pelvis, True)
    chest = add_bone("Chest", JOINTS["chest_mid"], JOINTS["chest_top"], spine, True)
    neck = add_bone("Neck", JOINTS["chest_top"], JOINTS["neck_top"], chest, True)
    head = add_bone("Head", JOINTS["neck_top"], JOINTS["head_top"], neck, True)

    for sx, side in ((-1, "L"), (1, "R")):
        # Arm chain: Clavicle -> UpperArm -> Forearm -> Hand
        sh = (sx * 0.092, 0.002, 0.692)
        el = (sx * 0.175, 0.014, 0.560)
        wr = (sx * 0.235, -0.018, 0.435)
        pm = (sx * 0.252, -0.028, 0.405)

        clav = add_bone(f"Clavicle.{side}", JOINTS["chest_top"], sh, chest, False)
        uarm = add_bone(f"UpperArm.{side}", sh, el, clav, True)
        farm = add_bone(f"Forearm.{side}", el, wr, uarm, True)
        hand = add_bone(f"Hand.{side}", wr, pm, farm, True)

        # Individual articulated alien fingers + opposable thumb
        p_pm = Vector(pm)
        f_dir = Vector((sx * 0.32, -0.18, -0.93)).normalized()
        fwd_v = Vector((0, -1, 0))
        for fi, (fname, spread) in enumerate((("Index", -0.016), ("Middle", 0.0), ("Ring", 0.016))):
            flen = 0.062 if fi == 1 else 0.054
            f1 = p_pm + f_dir * (flen * 0.48) + fwd_v * spread
            f2 = f1 + f_dir * (flen * 0.52)
            fb1 = add_bone(f"{fname}1.{side}", p_pm + fwd_v * spread * 0.5, f1, hand, False)
            add_bone(f"{fname}2.{side}", f1, f2, fb1, True)

        th_tip = p_pm + Vector((-sx * 0.016, -0.024, -0.018))
        add_bone(f"Thumb.{side}", p_pm, th_tip, hand, False)

        # Leg chain: Thigh -> Shin -> Foot -> Toes
        hip = (sx * 0.054, 0.004, 0.452)
        knee = (sx * 0.068, -0.022, 0.265)
        ank = (sx * 0.064, 0.014, 0.095)
        ft = (sx * 0.066, -0.018, 0.018)
        toe = (sx * 0.066, -0.074, 0.012)

        thigh = add_bone(f"Thigh.{side}", hip, knee, pelvis, False)
        shin = add_bone(f"Shin.{side}", knee, ank, thigh, True)
        foot = add_bone(f"Foot.{side}", ank, ft, shin, True)
        add_bone(f"Toes.{side}", ft, toe, foot, True)

    bpy.ops.object.mode_set(mode='OBJECT')
    return arm_obj


def bind_to_armature(arm_obj, body_obj, head_objs, neck_objs):
    """Bind body with automatic weights and bind head/neck parts cleanly via vertex groups (zero offset)."""
    # Clean duplicate verts on body so Bone Heat Weighting succeeds cleanly
    bm = bmesh.new()
    bm.from_mesh(body_obj.data)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=0.0005)
    bm.to_mesh(body_obj.data)
    bm.free()

    bpy.ops.object.select_all(action='DESELECT')
    body_obj.select_set(True)
    arm_obj.select_set(True)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')

    def bind_rigid(objs, bone_name):
        for obj in objs:
            obj.parent = arm_obj
            vg = obj.vertex_groups.new(name=bone_name)
            vg.add(list(range(len(obj.data.vertices))), 1.0, 'REPLACE')
            mod = obj.modifiers.new("Armature", 'ARMATURE')
            mod.object = arm_obj

    bind_rigid(head_objs, "Head")
    bind_rigid(neck_objs, "Neck")


# ==============================================================================
# 4. CLEAN STUDIO LIGHTING (NO PROPS, NO STONE, NO FLOOR)
# ==============================================================================

def setup_studio_lighting(col):
    world = bpy.data.worlds.new("Studio_World")
    bpy.context.scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    bg.inputs["Color"].default_value = (0.012, 0.016, 0.020, 1.0)
    bg.inputs["Strength"].default_value = 0.7
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    def add_area(name, loc, target, energy, color, size=0.8, spread=1.2):
        ldata = bpy.data.lights.new(name, type='AREA')
        ldata.energy = energy
        ldata.color = color
        ldata.size = size
        ldata.spread = spread
        lobj = bpy.data.objects.new(name, ldata)
        lobj.location = Vector(loc)
        direction = Vector(target) - Vector(loc)
        lobj.rotation_euler = direction.to_track_quat('-Z', 'Y').to_euler()
        link_obj(lobj, col)
        return lobj

    add_area("Key_Teal", (-0.95, -1.35, 1.85), (0.0, 0.0, 0.55), 28.0, (0.68, 0.92, 1.0), 0.85, math.radians(65))
    add_area("Rim_Amber", (1.25, 1.15, 1.25), (0.0, 0.0, 0.58), 36.0, (1.0, 0.68, 0.32), 0.65, math.radians(70))
    add_area("Rim_Cyan", (-1.15, 1.05, 1.05), (0.0, 0.0, 0.55), 18.0, (0.35, 0.80, 1.0), 0.90, math.radians(85))
    add_area("Fill_Front", (0.35, -1.55, 0.95), (0.0, 0.0, 0.60), 6.0, (0.88, 0.95, 1.0), 0.35, math.radians(95))


def create_camera(col, name, loc, target, lens=62.0):
    cdata = bpy.data.cameras.new(name)
    cdata.lens = lens
    cobj = bpy.data.objects.new(name, cdata)
    cobj.location = Vector(loc)
    direction = Vector(target) - Vector(loc)
    cobj.rotation_euler = direction.to_track_quat('-Z', 'Y').to_euler()
    link_obj(cobj, col)
    return cobj


def main():
    clear_scene()
    scene = bpy.context.scene
    configure_cycles(scene, samples=96, res_x=1024, res_y=1024)

    col_char = get_col("Alien_Character")
    col_light = get_col("Studio_Cameras_Lights")

    skin_mat = make_alien_skin_material()
    eye_mat = make_eye_material()
    biolum_mat = make_biolum_material()

    head = build_alien_head(col_char, skin_mat)
    body = build_alien_body(col_char, skin_mat)
    eyes = build_alien_eyes(col_char, eye_mat)
    frills = build_sensory_frills(col_char, skin_mat)
    head_biolum, neck_biolum = build_biolum_organs(col_char, head, body, biolum_mat)

    all_char_objs = [head, body] + eyes + frills + head_biolum + neck_biolum
    dz = ground_character_to_zero(all_char_objs)

    # Full human-like articulating rig with alien bone structure
    arm = build_armature(col_char, dz)
    bind_to_armature(arm, body, [head] + eyes + frills + head_biolum, neck_biolum)

    setup_studio_lighting(col_light)

    cam_hero = create_camera(col_light, "Cam_Hero", (0.45, -2.25, 0.62), (0.0, 0.0, 0.52), lens=62.0)
    cam_close = create_camera(col_light, "Cam_Closeup", (0.18, -0.78, 0.94 + dz), (0.0, -0.02, 0.90 + dz), lens=85.0)
    cam_side = create_camera(col_light, "Cam_Side", (2.20, -0.15, 0.60), (0.0, 0.02, 0.52), lens=62.0)

    scene.camera = cam_hero
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)
    print(f"Saved {BLEND_PATH} (grounded dz={dz:.4f}m)")

    # Export game-ready GLB (character + armature only, no studio lights/cameras)
    bpy.ops.object.select_all(action='DESELECT')
    arm.select_set(True)
    for o in all_char_objs:
        o.select_set(True)
    bpy.ops.export_scene.gltf(
        filepath=GLB_PATH,
        export_format='GLB',
        use_selection=True,
        export_apply=False,
    )
    print(f"Exported {GLB_PATH}")

    scene.camera = cam_hero
    scene.render.filepath = HERO_PATH
    bpy.ops.render.render(write_still=True)

    scene.camera = cam_close
    scene.render.filepath = CLOSEUP_PATH
    bpy.ops.render.render(write_still=True)

    scene.camera = cam_side
    scene.cycles.samples = 64
    scene.render.resolution_x = 768
    scene.render.resolution_y = 768
    scene.render.filepath = SIDE_PATH
    bpy.ops.render.render(write_still=True)


if __name__ == "__main__":
    main()
