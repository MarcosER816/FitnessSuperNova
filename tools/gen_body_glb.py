#!/usr/bin/env python3
"""Bakes the anatomy from tools/muscle_reference.html into the app.

  node tools/export_reference.js /abs/export-dir      # runs the page headless, dumps its sculpted surface
  python3 tools/gen_body_glb.py /abs/export-dir       # needs numpy, scipy, pyfqmr

Writes
  app/src/main/assets/body.glb   one continuous body surface, split into <65k-vertex chunks.
      Per vertex, for the superficial surface and for the "deep layer" (muscles above layer 1
      hidden, so deep muscles show): POSITION/NORMAL, COLOR_0 (rgb base, a = ambient occlusion)
      and _MUSC (x = catalogue index or 255, y = how much the vertex is muscle 0..255).
      Deep-layer attributes are _POSITION_DEEP, _NORMAL_DEEP, _COLOR_DEEP, _MUSC_DEEP.
  app/src/main/java/com/fitnesssupernova/data/MuscleCatalog.kt   the catalogue (names, groups,
      what each muscle does, attachments, how to train it, aliases, fitted ellipsoid parts,
      deep flags) in the same order as the _MUSC indices.
"""
import json, math, os, struct, sys
import numpy as np
from scipy.spatial import cKDTree
import pyfqmr

ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), ".."))
TARGET_TRIS = 170_000

# reference group -> app group (the app's seven groups)
GROUP = {"Neck": "NECK", "Chest": "CHEST", "Shoulders": "SHOULDERS", "Back": "BACK", "Upper arm": "ARMS",
         "Forearm": "ARMS", "Hand": "ARMS", "Core": "CORE", "Hips & glutes": "LEGS", "Thigh": "LEGS",
         "Lower leg": "LEGS", "Foot": "LEGS"}
GROUP_OVERRIDE = {"trapu": "NECK"}  # "Neck and upper trapezius"
# drawn (as tendon/fascia colour) but not trainable muscles
NOT_MUSCLE = {"hext", "paln", "lalba", "itb", "qten", "achi", "fext", "patt"}
ALIASES = {
    "dela": ["Front delt"], "dell": ["Side delt", "Middle deltoid"], "delp": ["Rear delt"],
    "infra": ["Rotator cuff"], "supra": ["Rotator cuff"], "termin": ["Rotator cuff"],
    "trapu": ["Upper traps", "Traps"], "trapm": ["Middle traps", "Traps"], "trapl": ["Lower traps", "Traps"],
    "lat": ["Lats"], "erec": ["Lower back", "Spinal erectors"], "rhomb": ["Rhomboid major", "Rhomboid minor"],
    "pecc": ["Upper chest"], "pecs": ["Chest", "Pecs"], "serr": ["Serratus"],
    "rect": ["Abs", "Six-pack"], "eobl": ["Obliques"], "iobl": ["Obliques"],
    "gmax": ["Glutes"], "gmed": ["Glutes", "Side glutes"],
    "rf": ["Quadriceps", "Quads"], "vl": ["Quadriceps", "Quads"], "vm": ["Quadriceps", "Quads", "Teardrop"], "vi": ["Quadriceps", "Quads"],
    "bf": ["Hamstrings"], "st": ["Hamstrings"], "sm": ["Hamstrings"],
    "addl": ["Adductors"], "addm": ["Adductors"], "grac": ["Adductors"], "pect": ["Adductors"],
    "gasm": ["Calves"], "gasl": ["Calves"], "sol": ["Calves"], "ta": ["Shin"],
    "bic": ["Biceps"], "trilong": ["Triceps"], "trilat": ["Triceps"], "trimed": ["Triceps"],
    "brad": ["Forearm"], "fds": ["Forearm flexors", "Grip"], "fcr": ["Forearm flexors"], "fcu": ["Forearm flexors"],
    "ecrl": ["Forearm extensors"], "ecrb": ["Forearm extensors"], "extd": ["Forearm extensors"], "ecu": ["Forearm extensors"],
    "then": ["Grip"], "hypo": ["Grip"], "fdi": ["Grip"], "scm": ["Neck flexors"], "splc": ["Neck extensors"],
}
TENDON_RGB = np.array([0.58, 0.53, 0.46])


def load(d):
    meta = json.load(open(os.path.join(d, "meta.json")))
    r = lambda n, c: np.fromfile(os.path.join(d, n + ".bin"), np.float32).reshape(-1, c)
    I = np.fromfile(os.path.join(d, "I.bin"), np.uint32).reshape(-1, 3)
    V = {v: {k: r(f"{v}_{k}", c) for k, c in (("P", 3), ("N", 3), ("C", 4), ("D", 4), ("Id", 1))} for v in ("S", "Dp")}
    return meta, I, V


def catalogue(meta, V):
    keys, info = meta["keys"], meta["info"]
    cat = [k for k in keys if k not in NOT_MUSCLE]
    s_cnt = {k: int((V["S"]["Id"][:, 0] == i).sum()) for i, k in enumerate(keys)}
    d_cnt = {k: int((V["Dp"]["Id"][:, 0] == i).sum()) for i, k in enumerate(keys)}
    out = []
    for k in cat:
        i = keys.index(k)
        pts = np.concatenate([V[v]["P"][V[v]["Id"][:, 0] == i] for v in ("S", "Dp")])
        pts = pts[pts[:, 0] >= 0] if (pts[:, 0] >= 0).sum() >= 4 else np.abs(pts)
        name, grp, action, attach, train = info[k]
        out.append(dict(id=k, name=name, group=GROUP_OVERRIDE.get(k, GROUP[grp]), action=action, attach=attach, train=train,
                        aliases=ALIASES.get(k, []), deep=s_cnt[k] < 250 and (d_cnt[k] > s_cnt[k] or s_cnt[k] < 50),
                        part=fit_ellipsoid(pts)))
    return cat, out


def fit_ellipsoid(pts):
    """PCA ellipsoid around a point cloud: centre, radii and Euler angles (R = Rz·Ry·Rx, degrees)."""
    if len(pts) < 4:
        c = pts.mean(0) if len(pts) else np.zeros(3)
        return [*c, .02, .02, .02, 0, 0, 0]
    c = pts.mean(0)
    w, v = np.linalg.eigh(np.cov((pts - c).T))
    order = np.argsort(w)[::-1]
    w, v = w[order], v[:, order]
    # keep each axis close to x/y/z so the angles stay small and readable
    best = None
    import itertools
    for perm in itertools.permutations(range(3)):
        R = v[:, perm]
        score = sum(abs(R[i, i]) for i in range(3))
        if best is None or score > best[0]:
            best = (score, perm)
    perm = best[1]
    R = v[:, perm].copy()
    for i in range(3):
        if R[i, i] < 0:
            R[:, i] *= -1
    if np.linalg.det(R) < 0:
        R[:, 2] *= -1
    radii = np.sqrt(np.maximum(w[list(perm)], 1e-8)) * 2.0
    radii = np.clip(radii, .006, .3)
    ay = math.degrees(math.asin(max(-1, min(1, -R[2, 0]))))
    ax = math.degrees(math.atan2(R[2, 1], R[2, 2]))
    az = math.degrees(math.atan2(R[1, 0], R[0, 0]))
    return [*c, *radii, ax, ay, az]


def decimate(P, I):
    s = pyfqmr.Simplify()
    s.setMesh(P.astype(np.float64), I.astype(np.int32))
    s.simplify_mesh(target_count=TARGET_TRIS, aggressiveness=5, preserve_border=True, verbose=False)
    v, f, _ = s.getMesh()
    return v.astype(np.float32), f.astype(np.uint32)


def bake_variant(V, keys, cat, near):
    idx = {k: i for i, k in enumerate(cat)}
    P = V["P"][near]; N = V["N"][near]; C = V["C"][near]; D = V["D"][near]; Id = V["Id"][near, 0].astype(int)
    mn = np.clip(C[:, 3], 0, 1)
    base = C[:, :3].copy()
    musc = np.full(len(P), 255, np.uint8)
    for j, kid in enumerate(Id):
        if kid < 0:
            continue
        k = keys[kid]
        if k in idx:
            musc[j] = idx[k]
        else:  # tendon / fascia: paint it, not a muscle
            base[j] = base[j] * (1 - mn[j]) + TENDON_RGB * mn[j]
            mn[j] = 0
    rgb = np.clip(base, 0, 1) ** (1 / 2.2)  # linear → sRGB for a simple shader
    ao = np.clip(D[:, 3], 0, 1)
    col = np.concatenate([rgb, ao[:, None]], 1)
    mus = np.stack([musc, np.where(musc == 255, 0, (mn * 255).round()).astype(np.uint8)], 1)
    return P, N, (col * 255).round().astype(np.uint8), mus


def chunks(I, n_vert, limit=65000):
    out, cur, remap = [], [], {}
    for tri in I:
        new = [v for v in tri if v not in remap]
        if len(remap) + len(new) > limit:
            out.append((cur, remap)); cur, remap = [], {}
        for v in tri:
            if v not in remap:
                remap[v] = len(remap)
        cur.append(tri)
    if cur:
        out.append((cur, remap))
    return out


def write_glb(path, parts):
    bin_data = bytearray(); views, accessors, meshes, nodes = [], [], [], []

    def view(data, target):
        while len(bin_data) % 4:
            bin_data.append(0)
        views.append({"buffer": 0, "byteOffset": len(bin_data), "byteLength": len(data), "target": target})
        bin_data.extend(data)
        return len(views) - 1

    def acc(arr, ctype, typ, normalized=False, minmax=False):
        a = {"bufferView": view(arr.tobytes(), 34963 if typ == "SCALAR" else 34962), "componentType": ctype,
             "count": len(arr), "type": typ}
        if normalized:
            a["normalized"] = True
        if minmax:
            a["min"] = arr.min(0).tolist(); a["max"] = arr.max(0).tolist()
        accessors.append(a)
        return len(accessors) - 1

    for n, (attrs, idx) in enumerate(parts):
        A = {}
        for name, arr in attrs.items():
            if arr.dtype == np.float32:
                A[name] = acc(arr, 5126, "VEC3", minmax=name.startswith("POSITION"))
            elif arr.shape[1] == 4:
                A[name] = acc(arr, 5121, "VEC4", normalized=True)
            else:
                A[name] = acc(arr, 5121, "VEC2")
        meshes.append({"name": f"body{n}", "primitives": [{"attributes": A, "indices": acc(idx.astype(np.uint16).reshape(-1), 5123, "SCALAR")}]})
        nodes.append({"name": f"body{n}", "mesh": n})
    while len(bin_data) % 4:
        bin_data.append(0)
    gltf = {"asset": {"version": "2.0", "generator": "FITNESSSUPERNOVA gen_body_glb.py (from muscle_reference.html)"},
            "scene": 0, "scenes": [{"nodes": list(range(len(nodes)))}], "nodes": nodes, "meshes": meshes,
            "accessors": accessors, "bufferViews": views, "buffers": [{"byteLength": len(bin_data)}]}
    js = json.dumps(gltf, separators=(",", ":")).encode()
    js += b" " * (-len(js) % 4)
    out = struct.pack("<III", 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(bin_data))
    out += struct.pack("<II", len(js), 0x4E4F534A) + js + struct.pack("<II", len(bin_data), 0x004E4942) + bytes(bin_data)
    open(path, "wb").write(out)
    return len(out)


def kstr(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'


def f(x):
    return f"{x:.4f}f"


def write_catalog(path, muscles):
    lines = []
    for m in muscles:
        p = m["part"]
        part = f"Part({f(p[0])}, {f(p[1])}, {f(p[2])}, {f(p[3])}, {f(p[4])}, {f(p[5])}, {f(p[6])}, {f(p[7])}, {f(p[8])})"
        al = ", ".join(kstr(a) for a in m["aliases"])
        lines.append(
            f'        Muscle({kstr(m["id"])}, {kstr(m["name"])}, MuscleGroup.{m["group"]}, listOf({part}),\n'
            f'            subNames = listOf({al}), deep = {str(m["deep"]).lower()},\n'
            f'            action = {kstr(m["action"])},\n'
            f'            attachments = {kstr(m["attach"])},\n'
            f'            training = {kstr(m["train"])}),')
    src = f'''package com.fitnesssupernova.data

// GENERATED by tools/gen_body_glb.py from tools/muscle_reference.html — do not edit by hand.
// The order of `muscles` is the muscle index stored per vertex in assets/body.glb.

/**
 * An ellipsoid roughly covering a muscle (fitted to its surface), in body space.
 * Body space: metres, y up (0 = floor), +x = the body's left side, +z = front.
 * Radii rx/ry/rz; rotation ax/ay/az in degrees, applied X then Y then Z.
 */
data class Part(
    val x: Float, val y: Float, val z: Float,
    val rx: Float, val ry: Float, val rz: Float,
    val ax: Float = 0f, val ay: Float = 0f, val az: Float = 0f,
)

data class Muscle(
    val id: String,
    val name: String,
    val group: MuscleGroup,
    val parts: List<Part>,
    /** other names and common gym names */
    val subNames: List<String> = emptyList(),
    /** drawn on both sides of the body */
    val mirror: Boolean = true,
    /** lies under other muscles: shown with the deep layer */
    val deep: Boolean = false,
    val action: String = "",
    /** origin → insertion */
    val attachments: String = "",
    val training: String = "",
)

enum class MuscleGroup(val label: String) {{
    SHOULDERS("Shoulders"),
    CHEST("Chest"),
    BACK("Back"),
    LEGS("Legs and glutes"),
    ARMS("Arms and forearms"),
    CORE("Core and abdominal wall"),
    NECK("Neck and upper trapezius"),
}}

object MuscleCatalog {{
    val muscles: List<Muscle> = listOf(
{chr(10).join(lines)}
    )

    private val byId = muscles.associateBy {{ it.id }}
    private val index = muscles.withIndex().associate {{ it.value.id to it.index }}
    fun get(id: String): Muscle? = byId[id]
    fun name(id: String): String = byId[id]?.name ?: id
    fun indexOf(id: String): Int = index[id] ?: -1
    fun inGroup(g: MuscleGroup) = muscles.filter {{ it.group == g }}
    val groups = MuscleGroup.entries
}}
'''
    open(path, "w").write(src)


def main():
    d = sys.argv[1]
    meta, I, V = load(d)
    keys = meta["keys"]
    cat, muscles = catalogue(meta, V)
    Pd, Id_ = decimate(V["S"]["P"], I)
    near = cKDTree(V["S"]["P"]).query(Pd)[1]
    sP, sN, sC, sM = bake_variant(V["S"], keys, cat, near)
    dP, dN, dC, dM = bake_variant(V["Dp"], keys, cat, near)
    sP = Pd  # keep the decimated superficial positions; deep ones follow the nearest original vertex
    # winding: make triangles face along the stored normals
    tri = Id_
    n = np.cross(sP[tri[:, 1]] - sP[tri[:, 0]], sP[tri[:, 2]] - sP[tri[:, 0]])
    flip = (n * (sN[tri[:, 0]] + sN[tri[:, 1]] + sN[tri[:, 2]])).sum(1) < 0
    tri[flip] = tri[flip][:, [0, 2, 1]]
    parts = []
    for faces, remap in chunks(tri, len(sP)):
        order = np.array(sorted(remap, key=remap.get))
        local = np.array([[remap[v] for v in t] for t in faces], np.uint32)
        parts.append(({"POSITION": sP[order], "NORMAL": sN[order], "COLOR_0": sC[order], "_MUSC": sM[order],
                       "_POSITION_DEEP": dP[order], "_NORMAL_DEEP": dN[order], "_COLOR_DEEP": dC[order], "_MUSC_DEEP": dM[order]}, local))
    size = write_glb(os.path.join(ROOT, "app/src/main/assets/body.glb"), parts)
    write_catalog(os.path.join(ROOT, "app/src/main/java/com/fitnesssupernova/data/MuscleCatalog.kt"), muscles)
    print(f"body.glb: {len(sP)} vertices, {len(tri)} triangles, {len(parts)} chunks, {size / 1e6:.1f} MB; {len(muscles)} muscles "
          f"({sum(m['deep'] for m in muscles)} deep)")


if __name__ == "__main__":
    main()
