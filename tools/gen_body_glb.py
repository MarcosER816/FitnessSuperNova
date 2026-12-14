#!/usr/bin/env python3
"""Generates app/src/main/assets/body.glb: a mannequin body mesh ("body") and a
unit sphere ("sphere") used to draw every muscle ellipsoid.

Body space: metres, y up (0 = floor), +x = the body's left side, +z = front.
Run: python3 tools/gen_body_glb.py
"""
import json, math, os, struct

def rot(rx, ry, rz):
    rx, ry, rz = (math.radians(a) for a in (rx, ry, rz))
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    X = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]
    Y = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
    Z = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]
    def mul(a, b):
        return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    return mul(Z, mul(Y, X))

def apply(m, v):
    return [sum(m[i][k] * v[k] for k in range(3)) for i in range(3)]

def ellipsoid(c, r, angles=(0, 0, 0), rings=14, segs=22):
    R = rot(*angles)
    pos, nor, idx = [], [], []
    for i in range(rings + 1):
        th = math.pi * i / rings
        for j in range(segs + 1):
            ph = 2 * math.pi * j / segs
            u = [math.sin(th) * math.cos(ph), math.cos(th), math.sin(th) * math.sin(ph)]
            p = apply(R, [u[0] * r[0], u[1] * r[1], u[2] * r[2]])
            n = apply(R, [u[0] / r[0], u[1] / r[1], u[2] / r[2]])
            ln = math.sqrt(sum(a * a for a in n)) or 1
            pos.append([p[0] + c[0], p[1] + c[1], p[2] + c[2]])
            nor.append([a / ln for a in n])
    for i in range(rings):
        for j in range(segs):
            a = i * (segs + 1) + j
            b = a + segs + 1
            idx += [a, b, a + 1, b, b + 1, a + 1]
    return pos, nor, idx

BODY = [
    # (center, radii, rotation, mirrored)
    ((0, 1.665, 0.005), (0.083, 0.108, 0.098), (0, 0, 0), False),   # head
    ((0, 1.53, 0.0), (0.048, 0.075, 0.05), (0, 0, 0), False),        # neck
    ((0, 1.31, -0.005), (0.155, 0.15, 0.092), (0, 0, 0), False),     # chest
    ((0, 1.11, 0.0), (0.125, 0.14, 0.082), (0, 0, 0), False),        # abdomen
    ((0, 0.95, -0.005), (0.145, 0.09, 0.088), (0, 0, 0), False),     # pelvis
    ((0.19, 1.405, 0), (0.045, 0.045, 0.045), (0, 0, 0), True),      # shoulder
    ((0.225, 1.26, 0), (0.034, 0.12, 0.034), (0, 0, -5), True),      # upper arm
    ((0.258, 1.0, 0), (0.028, 0.125, 0.028), (0, 0, -7), True),      # forearm
    ((0.282, 0.82, 0.005), (0.02, 0.058, 0.034), (0, 0, -5), True),  # hand
    ((0.095, 0.72, 0), (0.068, 0.2, 0.066), (0, 0, 3), True),        # thigh
    ((0.1, 0.5, 0.01), (0.045, 0.045, 0.045), (0, 0, 0), True),      # knee
    ((0.1, 0.3, 0), (0.04, 0.2, 0.043), (0, 0, 0), True),            # shin
    ((0.1, 0.035, 0.04), (0.038, 0.032, 0.1), (0, 0, 0), True),      # foot
]

def build_body():
    P, N, I = [], [], []
    for c, r, a, mirror in BODY:
        variants = [(c, a)]
        if mirror:
            variants.append(((-c[0], c[1], c[2]), (a[0], -a[1], -a[2])))
        for cc, aa in variants:
            p, n, i = ellipsoid(cc, r, aa)
            base = len(P)
            P += p; N += n; I += [k + base for k in i]
    return P, N, I

def build_sphere():
    return ellipsoid((0, 0, 0), (1, 1, 1), rings=18, segs=28)

def main():
    meshes = [("body",) + build_body(), ("sphere",) + build_sphere()]
    bin_data = bytearray()
    views, accessors, gl_meshes, nodes = [], [], [], []

    def add_view(data, target):
        while len(bin_data) % 4:
            bin_data.append(0)
        off = len(bin_data)
        bin_data.extend(data)
        views.append({"buffer": 0, "byteOffset": off, "byteLength": len(data), "target": target})
        return len(views) - 1

    for name, P, N, I in meshes:
        assert len(P) < 65536, name
        pv = add_view(b"".join(struct.pack("<3f", *p) for p in P), 34962)
        nv = add_view(b"".join(struct.pack("<3f", *n) for n in N), 34962)
        iv = add_view(b"".join(struct.pack("<H", i) for i in I), 34963)
        mins = [min(p[k] for p in P) for k in range(3)]
        maxs = [max(p[k] for p in P) for k in range(3)]
        accessors.append({"bufferView": pv, "componentType": 5126, "count": len(P), "type": "VEC3", "min": mins, "max": maxs})
        accessors.append({"bufferView": nv, "componentType": 5126, "count": len(N), "type": "VEC3"})
        accessors.append({"bufferView": iv, "componentType": 5123, "count": len(I), "type": "SCALAR"})
        a = len(accessors)
        gl_meshes.append({"name": name, "primitives": [{"attributes": {"POSITION": a - 3, "NORMAL": a - 2}, "indices": a - 1}]})
        nodes.append({"name": name, "mesh": len(gl_meshes) - 1})

    while len(bin_data) % 4:
        bin_data.append(0)
    gltf = {
        "asset": {"version": "2.0", "generator": "FITNESSSUPERNOVA gen_body_glb.py"},
        "scene": 0, "scenes": [{"nodes": [0]}], "nodes": nodes, "meshes": gl_meshes,
        "accessors": accessors, "bufferViews": views, "buffers": [{"byteLength": len(bin_data)}],
    }
    js = json.dumps(gltf, separators=(",", ":")).encode()
    while len(js) % 4:
        js += b" "
    total = 12 + 8 + len(js) + 8 + len(bin_data)
    out = struct.pack("<III", 0x46546C67, 2, total)
    out += struct.pack("<II", len(js), 0x4E4F534A) + js
    out += struct.pack("<II", len(bin_data), 0x004E4942) + bytes(bin_data)
    path = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "body.glb")
    with open(path, "wb") as f:
        f.write(out)
    print("wrote", os.path.normpath(path), len(out), "bytes")

if __name__ == "__main__":
    main()
