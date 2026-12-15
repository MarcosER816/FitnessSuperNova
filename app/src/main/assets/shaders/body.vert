// Body surface. The loader #defines NK (catalogue muscles), NB (bones), NMS, BULGE_SCALE,
// BULGE_N_SCALE and, when the GPU has enough uniforms, SKIN (play movements).
uniform mat4 uVP;
uniform vec4 uMus[NK];   // per-muscle colour (rgb); a unused
uniform vec3 uTissue;    // multiplier for non-muscle tissue (head, bone, tendon)
uniform float uDesat;    // 0..1: grey out non-muscle tissue (deep layer)
attribute vec3 aPos;
attribute vec3 aNor;
attribute vec4 aCol;     // base tissue colour (sRGB), a = ambient occlusion
attribute vec4 aMus;     // x = muscle index (255 = none), y = how much muscle 0..255, z = distance to the nearest muscle border (0.2 mm)
#ifdef SKIN
uniform vec4 uB[NB * 3]; // per bone: the 3 rows of its 3x4 matrix (rest pose -> posed)
uniform vec4 uMs[NMS];   // bulge per muscle: [0, NK) left side (x >= 0), [NK, 2 NK) right side
attribute vec4 aJ;       // four bone indices
attribute vec4 aW;       // their weights (sum 1)
attribute vec4 aBl;      // xyz: push direction x amount / BULGE_SCALE
attribute vec4 aBn;      // xyz: normal tilt / BULGE_N_SCALE
uniform vec2 uGrip;      // how far each hand closes around what it holds: x left, y right (0 open .. 1 closed)
// the hand in the rest pose (left side; the right one mirrors x): wrist pivot, axis to the fingertips,
// knuckle line along it, mid-thickness of the hand, and the radius the fingers close at (around a ~3 cm handle)
const vec3 HAND_W = vec3(0.315, 0.88, 0.0);
const float HAND_DK = 0.10;
const float HAND_T0 = 0.005;
const float HAND_RHO = 0.036;
const float HAND_MAX = 2.6;
float onBone(float b) {
    return (abs(aJ.x - b) < 0.5 ? aW.x : 0.0) + (abs(aJ.y - b) < 0.5 ? aW.y : 0.0)
         + (abs(aJ.z - b) < 0.5 ? aW.z : 0.0) + (abs(aJ.w - b) < 0.5 ? aW.w : 0.0);
}
float bulgeOf(int k) {
    int q = k / 4;
    int r = k - q * 4;
    vec4 v = uMs[q];
    if (r == 0) return v.x;
    if (r == 1) return v.y;
    if (r == 2) return v.z;
    return v.w;
}
#endif
varying vec3 vN;
varying vec3 vW;
varying vec3 vC;
varying float vAo;
varying float vEdge;    // mm to the nearest border between muscles (tools/muscle_borders.py)
void main() {
    vec3 tissue = aCol.rgb * uTissue;
    tissue = mix(tissue, vec3(dot(tissue, vec3(0.3, 0.55, 0.15))), uDesat);
    vec3 c = tissue;
    bool muscle = aMus.x < float(NK) - 0.5;
    if (muscle) {
        vec4 m = uMus[int(aMus.x + 0.5)];
        c = mix(tissue, m.rgb, aMus.y / 255.0);
    }
    vec3 p = aPos;
    vec3 n = aNor;
#ifdef SKIN
    if (muscle) {
        // contracting muscles bulge, stretched ones flatten
        int k = int(aMus.x + 0.5) + (aPos.x < 0.0 ? NK : 0);
        float f = bulgeOf(k);
        p += aBl.xyz * (BULGE_SCALE * f);
        // a working muscle at full contraction lights up
        c = mix(c, c * 1.5 + vec3(0.05), smoothstep(0.45, 1.0, f) * aMus.y / 255.0);
        n = normalize(n - aBn.xyz * (BULGE_N_SCALE * f));
    }
    // fingers close around a handle: past the knuckles the hand bends toward the palm (rest-pose space)
    float wl = onBone(7.0);
    float wr = onBone(14.0);
    float wh = max(wl, wr);
    float sx = wl >= wr ? 1.0 : -1.0;
    float g = wl >= wr ? uGrip.x : uGrip.y;
    if (wh > 0.01 && g > 0.001) {
        vec3 pw = vec3(HAND_W.x * sx, HAND_W.y, HAND_W.z);
        vec3 ax = normalize(vec3(0.025 * sx, -0.14, 0.0));
        vec3 q = p - pw;
        float s = dot(q, ax);
        float u = s - HAND_DK;
        if (u > 0.0) {
            // the thumb side bends less (it closes over the handle from the other side)
            float lx = dot(q, vec3(0.984 * sx, 0.176, 0.0));
            float gg = g * (1.0 - 0.4 * smoothstep(0.02, 0.04, lx));
            float rho = HAND_RHO / gg;
            float th = min(u / rho, HAND_MAX);
            float rest = u - th * rho;
            float t = q.z - HAND_T0;
            float r = rho - t;
            float ds = r * sin(th) + rest * cos(th);
            float dt = rho - r * cos(th) + rest * sin(th);
            vec3 lat = q - ax * s - vec3(0.0, 0.0, q.z);
            vec3 np = pw + lat + ax * (HAND_DK + ds) + vec3(0.0, 0.0, HAND_T0 + dt);
            float na = dot(n, ax);
            vec3 nl = n - ax * na - vec3(0.0, 0.0, n.z);
            vec3 nn = nl + ax * (na * cos(th) - n.z * sin(th)) + vec3(0.0, 0.0, na * sin(th) + n.z * cos(th));
            p = mix(p, np, wh);
            n = normalize(mix(n, nn, wh));
        }
    }
    int j0 = int(aJ.x + 0.5) * 3;
    int j1 = int(aJ.y + 0.5) * 3;
    int j2 = int(aJ.z + 0.5) * 3;
    int j3 = int(aJ.w + 0.5) * 3;
    vec4 r0 = uB[j0] * aW.x + uB[j1] * aW.y + uB[j2] * aW.z + uB[j3] * aW.w;
    vec4 r1 = uB[j0 + 1] * aW.x + uB[j1 + 1] * aW.y + uB[j2 + 1] * aW.z + uB[j3 + 1] * aW.w;
    vec4 r2 = uB[j0 + 2] * aW.x + uB[j1 + 2] * aW.y + uB[j2 + 2] * aW.z + uB[j3 + 2] * aW.w;
    vec4 hp = vec4(p, 1.0);
    p = vec3(dot(r0, hp), dot(r1, hp), dot(r2, hp));
    n = vec3(dot(r0.xyz, n), dot(r1.xyz, n), dot(r2.xyz, n));
#endif
    vC = c;
    vAo = aCol.a;
    // the outline belongs to the muscle: drawn on its own side of the border only (tendon, bone and skin get none)
    vEdge = muscle && aMus.y > 60.0 ? aMus.z * 0.2 : 100.0;
    vN = n;
    vW = p;
    gl_Position = uVP * vec4(p, 1.0);
}
