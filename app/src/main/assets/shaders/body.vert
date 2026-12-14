// Body surface. The loader #defines NK (catalogue muscles), NB (bones), NMS, BULGE_SCALE,
// BULGE_N_SCALE and, when the GPU has enough uniforms, SKIN (play movements).
uniform mat4 uVP;
uniform vec4 uMus[NK];   // per-muscle colour (rgb); a unused
uniform vec3 uTissue;    // multiplier for non-muscle tissue (head, bone, tendon)
uniform float uDesat;    // 0..1: grey out non-muscle tissue (deep layer)
attribute vec3 aPos;
attribute vec3 aNor;
attribute vec4 aCol;     // base tissue colour (sRGB), a = ambient occlusion
attribute vec2 aMus;     // x = muscle index (255 = none), y = how much muscle 0..255
#ifdef SKIN
uniform vec4 uB[NB * 3]; // per bone: the 3 rows of its 3x4 matrix (rest pose -> posed)
uniform vec4 uMs[NMS];   // bulge per muscle: [0, NK) left side (x >= 0), [NK, 2 NK) right side
attribute vec4 aJ;       // four bone indices
attribute vec4 aW;       // their weights (sum 1)
attribute vec4 aBl;      // xyz: push direction x amount / BULGE_SCALE
attribute vec4 aBn;      // xyz: normal tilt / BULGE_N_SCALE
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
    vN = n;
    vW = p;
    gl_Position = uVP * vec4(p, 1.0);
}
