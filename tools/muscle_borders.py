#!/usr/bin/env python3
"""Clean, smooth borders between the painted muscles of app/src/main/assets/body.glb.

  python3 tools/muscle_borders.py [path/to/body.glb]      # rewrites it in place; needs numpy, scipy

Every vertex of the body carries the muscle it belongs to, so the paint changes from one muscle to the next
across whole triangles: the borders come out as saw teeth, with lone specks where the labels were noisy.
This step
  1. smooths each muscle's region over the surface (a few rounds of neighbour averaging of the one-hot
     labels), which removes the specks and rounds the teeth off, then weighs each muscle so it keeps about
     the area it had (thin strips would otherwise be smoothed away);
  2. cuts every triangle the smoothed border crosses along it (where two muscles' smoothed values are equal),
     for the superficial and the deep layer together, and gives each piece its own vertices, so the paint
     stops exactly at a smooth line instead of bleeding across a triangle;
  3. stores, per vertex and layer, the distance to the nearest border (in 0.2 mm, capped at 255) in _MUSC.z,
     which the shader turns into a thin dark line between muscles, like the paint of an anatomy plate.
_MUSC / _MUSC_DEEP become VEC4: x muscle index (255 = none), y how much muscle (0..255), z border distance, w 0.
gen_body_glb.py runs this after writing body.glb. Running it twice smooths the regions a little more.
"""
import json, os, struct, sys
import numpy as np
from scipy.sparse import coo_matrix
from scipy.spatial import cKDTree

ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), ".."))
SMOOTH_ROUNDS = 5
EDGE_UNIT = 0.0002  # metres per step of _MUSC.z
CTYPE = {5126: np.float32, 5122: np.int16, 5121: np.uint8, 5123: np.uint16, 5125: np.uint32}
NCOMP = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}


def read_glb(path):
    b = open(path, "rb").read()
    assert struct.unpack_from("<I", b, 0)[0] == 0x46546C67
    off, js, binv = 12, None, None
    while off < len(b):
        n, t = struct.unpack_from("<II", b, off)
        if t == 0x4E4F534A: js = json.loads(b[off + 8: off + 8 + n])
        elif t == 0x004E4942: binv = b[off + 8: off + 8 + n]
        off += 8 + n

    def acc(i):
        a = js["accessors"][i]; v = js["bufferViews"][a["bufferView"]]
        dt = CTYPE[a["componentType"]]; k = NCOMP[a["type"]]
        start = v.get("byteOffset", 0) + a.get("byteOffset", 0)
        return np.frombuffer(binv, dt, a["count"] * k, start).reshape(a["count"], k).copy()

    parts = []
    for m in js["meshes"]:
        p = m["primitives"][0]
        parts.append(({k: acc(i) for k, i in p["attributes"].items()}, acc(p["indices"]).reshape(-1, 3).astype(np.int64)))
    return parts


def merge(parts):
    """one mesh: chunks' copies of shared vertices become one vertex again"""
    names = list(parts[0][0].keys())
    A = {k: np.concatenate([p[0][k] for p in parts]) for k in names}
    I, base = [], 0
    for attrs, idx in parts:
        I.append(idx + base); base += len(attrs[names[0]])
    I = np.concatenate(I)
    rows = np.concatenate([A[k].view(np.uint8).reshape(len(A[k]), -1) for k in names], 1)
    _, first, inv = np.unique(rows, axis=0, return_index=True, return_inverse=True)
    inv = inv.reshape(-1)
    return {k: v[first] for k, v in A.items()}, inv[I]


def fields(labels, I, n_cls):
    """per vertex, how much of each label is around it (one-hot averaged with the neighbours a few times)"""
    n = len(labels)
    e = np.concatenate([I[:, [0, 1]], I[:, [1, 2]], I[:, [2, 0]]])
    e = np.concatenate([e, e[:, ::-1], np.stack([np.arange(n)] * 2, 1)])
    W = coo_matrix((np.ones(len(e), np.float32), (e[:, 0], e[:, 1])), shape=(n, n)).tocsr()
    W.data[:] = 1.0
    W = coo_matrix(W.multiply(1.0 / np.asarray(W.sum(1)))).tocsr()
    F = np.zeros((n, n_cls), np.float32); F[np.arange(n), labels] = 1
    for _ in range(SMOOTH_ROUNDS):
        F = W @ F
    # smoothing alone eats thin strips (a narrow muscle between two wide ones): weigh each label so it keeps
    # about as many vertices as it had, which moves the smooth border back out to where the paint was
    want = np.bincount(labels, minlength=n_cls).astype(np.float64)
    k = np.ones(n_cls, np.float32)
    for _ in range(12):
        got = np.bincount((F * k).argmax(1), minlength=n_cls).astype(np.float64)
        k *= np.where(want > 0, np.clip((want + 1) / (got + 1), .5, 2.0) ** .5, 1).astype(np.float32)
    return F * k


def clip(poly, g):
    """Sutherland-Hodgman: the part of the polygon (barycentric weights) where w·g >= 0"""
    out = []
    for i in range(len(poly)):
        p, q = poly[i], poly[(i + 1) % len(poly)]
        gp, gq = p @ g, q @ g
        if gp >= 0: out.append(p)
        if (gp >= 0) != (gq >= 0):
            out.append(p + (q - p) * (gp / (gp - gq)))
    return out


def regions(poly, F3, present):
    """split the polygon between the present labels: label L keeps where its field beats every other one"""
    if len(present) == 1:
        return [(present[0], poly)]
    out = []
    for L in present:
        pp = poly
        for M in present:
            if M != L and len(pp) >= 3:
                pp = clip(pp, F3[:, L] - F3[:, M])
        if len(pp) >= 3:
            out.append((L, pp))
    return out


def refine(A, I):
    n_s = int(A["_MUSC"][:, 0][A["_MUSC"][:, 0] != 255].max()) + 2
    ls = A["_MUSC"][:, 0].astype(np.int64); ls[ls == 255] = n_s - 1
    ld = A["_MUSC_DEEP"][:, 0].astype(np.int64); ld[ld == 255] = n_s - 1
    Fs, Fd = fields(ls, I, n_s), fields(ld, I, n_s)
    ws, wd = Fs.argmax(1), Fd.argmax(1)

    keys, rec, tris = {}, [], []  # rec: (a, b, c, w0, w1, w2, sL, dL)

    def vid(tri, w, sL, dL):
        nz = w > 1e-7
        k = int(nz.sum())
        if k == 1:
            g = ("v", int(tri[np.argmax(w)]))
        elif k == 2:
            i, j = [int(x) for x in np.nonzero(nz)[0]]
            a, b = int(tri[i]), int(tri[j]); t = w[j]
            if a > b: a, b, t = b, a, w[i]
            g = ("e", a, b, round(float(t), 5))
        else:
            g = ("i", tuple(int(x) for x in tri), tuple(round(float(x), 5) for x in w))
        key = (g, sL, dL)
        if key not in keys:
            keys[key] = len(rec)
            rec.append((tri[0], tri[1], tri[2], w[0], w[1], w[2], sL, dL))
        return keys[key]

    eye = np.eye(3)
    for tri in I:
        ps, pd = sorted(set(ws[tri].tolist())), sorted(set(wd[tri].tolist()))
        for sL, poly in regions(list(eye), Fs[tri], ps):
            for dL, pp in regions(poly, Fd[tri], pd):
                ids = [vid(tri, w, sL, dL) for w in pp]
                for i in range(1, len(ids) - 1):
                    t = (ids[0], ids[i], ids[i + 1])
                    if len(set(t)) == 3: tris.append(t)

    R = np.array(rec)
    C = R[:, :3].astype(np.int64); Wt = R[:, 3:6]; sL = R[:, 6].astype(np.int64); dL = R[:, 7].astype(np.int64)
    out = {}
    for k, v in A.items():
        if k in ("JOINTS_0", "WEIGHTS_0", "_MUSC", "_MUSC_DEEP"):
            continue
        x = (v[C].astype(np.float64) * Wt[:, :, None]).sum(1)
        if k.startswith("_NORMAL") or k == "NORMAL":
            x /= np.linalg.norm(x, axis=1, keepdims=True) + 1e-12
        out[k] = x.astype(v.dtype) if v.dtype == np.float32 else np.clip(np.round(x), np.iinfo(v.dtype).min, np.iinfo(v.dtype).max).astype(v.dtype)
    # skinning: the four biggest bones of the three corners together
    bones = A["JOINTS_0"][C].reshape(len(C), 12).astype(np.int64)
    bw = (A["WEIGHTS_0"][C].astype(np.float64) * Wt[:, :, None]).reshape(len(C), 12)
    same = bones[:, :, None] == bones[:, None, :]
    tot = (same * bw[:, None, :]).sum(2)
    first = ~np.tril(same, -1).any(2)
    tot = np.where(first, tot, -1)
    top = np.argsort(-tot, 1)[:, :4]
    J = np.take_along_axis(bones, top, 1); Wb = np.clip(np.take_along_axis(tot, top, 1), 0, None)
    Wb /= Wb.sum(1, keepdims=True)
    wq = np.floor(Wb * 255).astype(np.int64)
    wq[np.arange(len(wq)), np.argmax(Wb, 1)] += 255 - wq.sum(1)
    out["JOINTS_0"] = J.astype(np.uint8); out["WEIGHTS_0"] = wq.astype(np.uint8)

    def musc(src, lab, pos_key):
        own = (src[C, 0].astype(np.int64) == np.where(lab == n_s - 1, 255, lab)[:, None])
        w = Wt * own
        amt = np.where(w.sum(1) > 1e-9, (src[C, 1] * w).sum(1) / np.maximum(w.sum(1), 1e-9), (src[C, 1] * Wt).sum(1))
        idx = np.where(lab == n_s - 1, 255, lab)
        amt = np.where(idx == 255, 0, amt)
        # border: vertices that sit where the label changes (the same point is there with two labels)
        geo = {}
        for (g, s, d), i in keys.items():
            geo.setdefault(g, set()).add(s if pos_key == "POSITION" else d)
        border = np.zeros(len(R), bool)
        for (g, s, d), i in keys.items():
            if len(geo[g]) > 1: border[i] = True
        P = out[pos_key]
        dist = cKDTree(P[border]).query(P)[0] if border.any() else np.full(len(P), 1.0)
        z = np.clip(np.round(dist / EDGE_UNIT), 0, 255)
        return np.stack([idx, np.round(amt), z, np.zeros(len(idx))], 1).astype(np.uint8)

    out["_MUSC"] = musc(A["_MUSC"], sL, "POSITION")
    out["_MUSC_DEEP"] = musc(A["_MUSC_DEEP"], dL, "_POSITION_DEEP")
    return {k: out[k] for k in A}, np.array(tris, np.int64)


def main(path):
    sys.path.insert(0, os.path.dirname(__file__))
    from gen_body_glb import chunks, write_glb
    parts = read_glb(path)
    A, I = merge(parts)
    print(f"in: {len(A['POSITION'])} vertices, {len(I)} triangles")
    B, T = refine(A, I)
    out = []
    for faces, remap in chunks(T, len(B["POSITION"])):
        order = np.array(sorted(remap, key=remap.get))
        local = np.array([[remap[v] for v in t] for t in faces], np.uint32)
        out.append(({k: v[order] for k, v in B.items()}, local))
    size = write_glb(path, out)
    print(f"out: {len(B['POSITION'])} vertices, {len(T)} triangles, {len(out)} chunks, {size / 1e6:.1f} MB")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "app/src/main/assets/body.glb"))
