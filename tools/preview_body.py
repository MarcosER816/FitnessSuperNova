#!/usr/bin/env python3
"""Renders the 3D body (assets/body.glb + muscle ellipsoids) to a PNG for checking
the anatomy layout without a device. Needs numpy and Pillow.

  CATALOG_DUMP=/abs/catalog.json ./gradlew testDebugUnitTest --tests '*CatalogDump*' --rerun-tasks
  python3 tools/preview_body.py /abs/catalog.json out.png
"""
import json, math, struct, sys
import numpy as np
from PIL import Image

GROUP_COLORS = {
    "SHOULDERS": (239, 68, 68), "CHEST": (250, 204, 21), "BACK": (34, 197, 94), "LEGS": (59, 130, 246),
    "ARMS": (168, 85, 247), "CORE": (20, 184, 166), "NECK": (249, 115, 22),
}

def load_glb(path):
    b = open(path, "rb").read()
    off = 12; js = None; binoff = None
    while off < len(b):
        ln, typ = struct.unpack_from("<II", b, off); off += 8
        if typ == 0x4E4F534A: js = json.loads(b[off:off + ln])
        else: binoff = off
        off += ln
    out = {}
    for m in js["meshes"]:
        pr = m["primitives"][0]
        def acc(i, dt, n):
            a = js["accessors"][i]; v = js["bufferViews"][a["bufferView"]]
            return np.frombuffer(b, dt, a["count"] * n, binoff + v["byteOffset"]).reshape(-1, n) if n > 1 else np.frombuffer(b, dt, a["count"], binoff + v["byteOffset"])
        out[m["name"]] = (acc(pr["attributes"]["POSITION"], "<f4", 3), acc(pr["attributes"]["NORMAL"], "<f4", 3), acc(pr["indices"], "<u2", 1))
    return out

def rot(ax, ay, az):
    ax, ay, az = (math.radians(a) for a in (ax, ay, az))
    X = np.array([[1, 0, 0], [0, math.cos(ax), -math.sin(ax)], [0, math.sin(ax), math.cos(ax)]])
    Y = np.array([[math.cos(ay), 0, math.sin(ay)], [0, 1, 0], [-math.sin(ay), 0, math.cos(ay)]])
    Z = np.array([[math.cos(az), -math.sin(az), 0], [math.sin(az), math.cos(az), 0], [0, 0, 1]])
    return Z @ Y @ X

def render(meshes, catalog, yaw, W=420, H=760, include_deep=False):
    img = np.zeros((H, W, 3)); img[:] = (13, 15, 20)
    zb = np.full((H, W), -1e9)
    c, s = math.cos(yaw), math.sin(yaw)
    view = np.array([[c, 0, -s], [0, 1, 0], [s, 0, c]])  # rotate world around y
    scale = H / 1.9
    def splat(P, N, color):
        P = P @ view.T; N = N @ view.T
        x = (P[:, 0] * scale + W / 2).astype(int); y = (H - 20 - P[:, 1] * scale).astype(int); z = P[:, 2]
        light = np.clip(N @ np.array([0.4, 0.8, 0.9]) / 1.3, 0, 1) * 0.7 + 0.3
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                xx, yy = x + dx, y + dy
                ok = (xx >= 0) & (xx < W) & (yy >= 0) & (yy < H) & (N[:, 2] > -0.2)
                for i in np.nonzero(ok)[0]:
                    if z[i] > zb[yy[i], xx[i]]:
                        zb[yy[i], xx[i]] = z[i]; img[yy[i], xx[i]] = np.array(color) * light[i]
    bp, bn, _ = meshes["body"]
    splat(bp.astype(float), bn.astype(float), (60, 64, 78))
    sp, sn, _ = meshes["sphere"]
    for m in catalog:
        if m["deep"] and not include_deep: continue
        for p in m["parts"]:
            variants = [(p[0], p[7], p[8])] + ([(-p[0], -p[7], -p[8])] if m["mirror"] else [])
            for x, ay, az in variants:
                R = rot(p[6], ay, az); S = np.array(p[3:6])
                P = (sp * S) @ R.T + np.array([x, p[1], p[2]])
                N = (sp / S) @ R.T; N /= np.linalg.norm(N, axis=1, keepdims=True)
                splat(P, N, GROUP_COLORS[m["group"]])
    return Image.fromarray(img.astype(np.uint8))

if __name__ == "__main__":
    cat = json.load(open(sys.argv[1]))
    meshes = load_glb(__file__.rsplit("/", 2)[0] + "/app/src/main/assets/body.glb")
    views = [render(meshes, cat, 0), render(meshes, cat, math.pi), render(meshes, cat, math.pi / 2)]
    out = Image.new("RGB", (sum(v.width for v in views), views[0].height))
    x = 0
    for v in views: out.paste(v, (x, 0)); x += v.width
    out.save(sys.argv[2])
    print("wrote", sys.argv[2])
