// Body surface. NK (number of catalogue muscles) is #defined by the loader.
uniform mat4 uVP;
uniform vec4 uMus[NK];   // per-muscle colour (rgb); a unused
uniform vec3 uTissue;    // multiplier for non-muscle tissue (head, bone, tendon)
uniform float uDesat;    // 0..1: grey out non-muscle tissue (deep layer)
attribute vec3 aPos;
attribute vec3 aNor;
attribute vec4 aCol;     // base tissue colour (sRGB), a = ambient occlusion
attribute vec2 aMus;     // x = muscle index (255 = none), y = how much muscle 0..255
varying vec3 vN;
varying vec3 vW;
varying vec3 vC;
varying float vAo;
void main() {
    vec3 tissue = aCol.rgb * uTissue;
    tissue = mix(tissue, vec3(dot(tissue, vec3(0.3, 0.55, 0.15))), uDesat);
    vec3 c = tissue;
    if (aMus.x < float(NK) - 0.5) {
        vec4 m = uMus[int(aMus.x + 0.5)];
        c = mix(tissue, m.rgb, aMus.y / 255.0);
    }
    vC = c;
    vAo = aCol.a;
    vN = aNor;
    vW = aPos;
    gl_Position = uVP * vec4(aPos, 1.0);
}
