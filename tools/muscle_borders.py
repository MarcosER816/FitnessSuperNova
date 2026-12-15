#!/usr/bin/env python3
"""Muscle borders of app/src/main/assets/body.glb, cut where the muscles' mass meets.

  python3 tools/gen_body_glb.py <export-dir>     # the normal way: calls height_fields() and refine()
  python3 tools/muscle_borders.py [body.glb]     # fallback on a plain body.glb: smooths the painted labels

The reference (tools/muscle_reference.html) builds every muscle as a thickness stacked over the bare body on the
muscles under it. The reference paints each spot with the top layer. Here each spot belongs to the muscle with the
most mass there (its own thickness), whatever its layer. Where the body counts as muscle at all (the stacked surface
over the paint threshold) stays as in the reference. A muscle too thin to win anywhere (the palmaris longus over
the finger flexors) keeps the spots where it is the top layer. Painting whole vertices gives saw-tooth borders on
the coarser app mesh, so this step
  1. carries the muscles' thicknesses (not their labels) to the app's vertices: per vertex one value per muscle,
     plus "no muscle"; tendons count as no muscle. Hands and feet, sculpted with fixed labels in the reference,
     keep those labels;
  2. cuts every triangle where two of those values are equal, for the superficial and the deep layer together,
     gives each piece its own vertices so the paint stops at that line, and slides the cut points along their
     edges so the line does not zigzag between them;
  3. stores, per vertex and layer, the distance to the nearest border (in 0.2 mm, capped at 255) in _MUSC.z;
     the shader draws a thin dark line from it, on each muscle's own side of the border only.
_MUSC / _MUSC_DEEP become VEC4: x muscle index (255 = none), y how much muscle (0..255), z border distance, w 0.
"""
import json, os, struct, sys
import numpy as np
from scipy.sparse import coo_matrix
from scipy.spatial import cKDTree

ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), ".."))
SMOOTH_SIGMA = 0.006   # metres: how far the fallback's label smoothing reaches
SMOOTH_RADIUS = 0.017
RELAX_ROUNDS = 30      # straightening passes over the border lines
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


def fields(labels, P, N, n_cls):
    """
    Per vertex, how much of each label is around it: a Gaussian average (by distance on the body, not by mesh
    hops, so uneven triangles don't make spikes) of the one-hot labels of the vertices nearby that face the
    same way (the other thigh or a finger next to this one doesn't count).
    """
    n = len(labels)
    tree = cKDTree(P)
    pairs = tree.query_pairs(SMOOTH_RADIUS, output_type="ndarray")
    i, j = pairs[:, 0], pairs[:, 1]
    d2 = ((P[i] - P[j]) ** 2).sum(1)
    w = np.exp(-d2 / (2 * SMOOTH_SIGMA ** 2)) * np.clip((N[i] * N[j]).sum(1), 0, 1)
    W = coo_matrix((np.concatenate([w, w, np.ones(n)]), (np.concatenate([i, j, np.arange(n)]), np.concatenate([j, i, np.arange(n)]))),
                   shape=(n, n)).tocsr()
    F = np.zeros((n, n_cls), np.float32); F[np.arange(n), labels] = 1
    F = W @ F
    F /= F.sum(1, keepdims=True)
    # smoothing alone eats thin strips (a narrow muscle between two wide ones): weigh each label so it keeps
    # about as many vertices as it had, which moves the smooth border back out to where the paint was
    want = np.bincount(labels, minlength=n_cls).astype(np.float64)
    k = np.ones(n_cls, np.float32)
    for _ in range(12):
        got = np.bincount((F * k).argmax(1), minlength=n_cls).astype(np.float64)
        k *= np.where(want > 0, np.clip((want + 1) / (got + 1), .5, 2.0) ** .5, 1).astype(np.float32)
    return F * k


# the reference paints a vertex as muscle where sst(.0006, .0035, height) > .3: that height
MUSCLE_FROM = 0.0006 + 0.0029 * 0.3735
FLOOR = 0.001  # a muscle that is not among a vertex's three highest sits at least this much under them


def height_fields(keys, cat, hidden, cK, cH, P, P0, Gn, Id, fs, at, k=6, cO=None, keep=()):
    """the fields the reference builds its muscles from, at the points `at` (indices of the nearest `k` reference
    vertices, and their weights). Every muscle is a height over the bare body, stacked on the ones under it, and
    the highest one is the surface: muscle shows where that surface is more than MUSCLE_FROM over the body.
    Which muscle a spot belongs to: with `cO` (each muscle's own thickness there), the one with the most mass at
    that spot, whatever its layer, so a border is where two muscles are equally thick; without it, the highest
    (the top layer). Tendons and fascia count as "no muscle". Hands and feet are sculpted with fixed labels:
    there the label is the field. `keep`: muscles too thin to win anywhere by mass, which keep the spots where
    they are the top layer."""
    n = len(cat) + 1; none = n - 1
    col = np.array([cat.index(x) if x in cat else none for x in keys] + [none])  # [-1] -> none
    nv = len(P)
    Hf = ((P - P0) * Gn).sum(1) / np.maximum((Gn * Gn).sum(1), 1e-12)
    ok = (cK >= 0) & ~np.isin(cK, [keys.index(h) for h in hidden])
    h = np.where(ok, cH, -np.inf)
    top = h.max(1)
    h = h + np.where(np.isfinite(top), Hf - top, 0)[:, None]  # the surface sits at the top muscle's height
    c = col[np.where(ok, cK, -1)]
    tendon = ok & (c == none)
    none_v = np.maximum(MUSCLE_FROM, np.where(tendon, h, -np.inf).max(1))
    mus = ok & ~tendon
    if cO is not None:
        # by mass: muscles compare their own thickness; "no muscle" wins where the surface is too low (margin m
        # under 0) or a tendon is thicker
        o = np.where(ok, cO.astype(np.float64), -np.inf)
        if keep:
            on_top = ok & (cH == np.where(ok, cH, -np.inf).max(1, keepdims=True)) & np.isin(cK, [keys.index(x) for x in keep])
            o = np.where(on_top, o.max(1, keepdims=True) + FLOOR / 2, o)
        m = np.where(np.isfinite(top), Hf - MUSCLE_FROM, -FLOOR)
        best = np.where(mus, o, -np.inf).max(1)
        best = np.where(np.isfinite(best), best, 0)
        none_v = np.maximum(best - m, np.where(tendon, o, -np.inf).max(1))
        h = o
    hand = np.arange(nv) >= fs  # fixed labels
    lab = col[np.where(Id >= 0, Id, -1)]
    h = np.where(hand[:, None], -np.inf, np.where(mus, h, -np.inf))
    none_v = np.where(hand, np.where(lab == none, MUSCLE_FROM + FLOOR, MUSCLE_FROM - FLOOR), none_v)
    floor = np.minimum(np.where(np.isfinite(h), h, np.inf).min(1), none_v) - FLOOR
    floor = np.where(hand, MUSCLE_FROM - FLOOR, floor)
    idx, w = at
    F = (w * floor[idx]).sum(1)[:, None].repeat(n, 1)
    rows = np.arange(len(idx))
    for j in range(k):
        v = idx[:, j]; wj = w[:, j]
        np.add.at(F, (rows, np.full(len(rows), none)), wj * (none_v[v] - floor[v]))
        for r in range(3):
            m = np.isfinite(h[v, r])
            np.add.at(F, (rows[m], c[v[m], r]), wj[m] * (h[v[m], r] - floor[v[m]]))
        hm = hand[v] & (lab[v] != none)
        np.add.at(F, (rows[hm], lab[v[hm]]), wj[hm] * 2 * FLOOR)
    return F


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


def relax(A, keys, per_tri, C, Wt):
    """iso-lines through a coarse mesh zigzag: slide every border point along its edge (and every point where three
    muscles meet inside its triangle) toward the middle of its neighbours on the border line, so the line runs
    straight while it still crosses the same edges"""
    labs = {}
    for (g, s, d) in keys:
        if g[0] != "v":
            labs.setdefault(g, [set(), set()]); labs[g][0].add(s); labs[g][1].add(d)
    new = {}
    for layer, pos in ((0, "POSITION"), (1, "_POSITION_DEEP")):
        pts = [g for g, l in labs.items() if len(l[layer]) > 1 and len(l[1 - layer]) == 1]
        ix = {g: i for i, g in enumerate(pts)}
        nb = [set() for _ in pts]
        for seen in per_tri:
            on = [g for g in seen if g in ix]
            for x in on:
                for y in on:
                    lx, ly = labs[x][layer], labs[y][layer]
                    if x != y and (lx == ly and len(lx) == 2 or len(lx) == 2 and lx < ly):
                        nb[ix[x]].add(ix[y]); nb[ix[y]].add(ix[x])
        P = A[pos].astype(np.float64)
        T = np.array([[g[1], g[2], g[2]] if g[0] == "e" else list(g[1]) for g in pts])
        W = np.array([[1 - g[3], g[3], 0] if g[0] == "e" else list(g[2]) for g in pts], np.float64)
        edge = np.array([g[0] == "e" for g in pts])
        ok = np.array([len(n) == (2 if g[0] == "e" else 3) for g, n in zip(pts, nb)])
        n3 = np.array([sorted(n) + [i] * (3 - len(n)) if ok[i] else [i] * 3 for i, n in enumerate(nb)])
        cnt = np.where(edge, 2, 3)[:, None]
        V = P[T]  # corners
        for _ in range(RELAX_ROUNDS):
            X = (V * W[:, :, None]).sum(1)
            mid = (X[n3[:, 0]] + X[n3[:, 1]] + np.where(edge[:, None], 0, X[n3[:, 2]])) / cnt
            # edge points: project on the edge; inner points: barycentric of the projection on the triangle
            e1, e2, r = V[:, 1] - V[:, 0], V[:, 2] - V[:, 0], mid - V[:, 0]
            d11, d12, d22 = (e1 * e1).sum(1), (e1 * e2).sum(1), (e2 * e2).sum(1)
            r1, r2 = (r * e1).sum(1), (r * e2).sum(1)
            den = np.maximum(d11 * d22 - d12 * d12, 1e-24)
            u = np.where(edge, r1 / np.maximum(d11, 1e-18), (d22 * r1 - d12 * r2) / den)
            v = np.where(edge, 0, (d11 * r2 - d12 * r1) / den)
            want = np.stack([1 - u - v, u, v], 1)
            want = np.clip(want, np.where(edge, 0, .04)[:, None], None)
            want[edge, :2] = np.clip(want[edge, :2], .04, .96); want[edge, 2] = 0
            want /= want.sum(1, keepdims=True)
            W = np.where(ok[:, None], W + (want - W) * .5, W)
        new.update({g: (T[i], W[i]) for i, g in enumerate(pts) if ok[i]})
    for (g, s, d), i in keys.items():
        if g in new:
            t, w = new[g]
            Wt[i] = [w[list(t).index(c)] if c in t and g[0] != "e" else (w[0] if c == t[0] else w[1] if c == t[1] else 0)
                     for c in C[i]]


def refine(A, I, F=None):
    """F: (surface, deep) per-vertex fields, one column per catalogue muscle plus a last one for "no muscle";
    each vertex belongs to its biggest. Without them the painted labels are smoothed into fields."""
    if F is not None:
        Fs, Fd = F; n_s = Fs.shape[1]
    else:
        n_s = int(A["_MUSC"][:, 0][A["_MUSC"][:, 0] != 255].max()) + 2
        ls = A["_MUSC"][:, 0].astype(np.int64); ls[ls == 255] = n_s - 1
        ld = A["_MUSC_DEEP"][:, 0].astype(np.int64); ld[ld == 255] = n_s - 1
        Fs = fields(ls, A["POSITION"].astype(np.float64), A["NORMAL"].astype(np.float64), n_s)
        Fd = fields(ld, A["_POSITION_DEEP"].astype(np.float64), A["_NORMAL_DEEP"].astype(np.float64), n_s)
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
        seen.add(g)
        if key not in keys:
            keys[key] = len(rec)
            rec.append((tri[0], tri[1], tri[2], w[0], w[1], w[2], sL, dL))
        return keys[key]

    eye = np.eye(3)
    # a strip narrower than a triangle can win inside it without winning at any corner: try each corner's two
    # strongest labels (clipping drops those that win nowhere)
    top_s, top_d = np.argsort(-Fs, 1)[:, :2], np.argsort(-Fd, 1)[:, :2]
    per_tri = []  # the points every original triangle was cut at
    for tri in I:
        seen = set(); per_tri.append(seen)
        ps, pd = sorted(set(top_s[tri].ravel().tolist())), sorted(set(top_d[tri].ravel().tolist()))
        for sL, poly in regions(list(eye), Fs[tri], ps):
            for dL, pp in regions(poly, Fd[tri], pd):
                ids = [vid(tri, w, sL, dL) for w in pp]
                for i in range(1, len(ids) - 1):
                    t = (ids[0], ids[i], ids[i + 1])
                    if len(set(t)) == 3: tris.append(t)

    R = np.array(rec)
    C = R[:, :3].astype(np.int64); Wt = R[:, 3:6]; sL = R[:, 6].astype(np.int64); dL = R[:, 7].astype(np.int64)
    relax(A, keys, per_tri, C, Wt)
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
