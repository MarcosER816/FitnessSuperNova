precision mediump float;
uniform vec3 uEye;
varying vec3 vN;
varying vec3 vW;
varying vec3 vC;
varying float vAo;
varying float vEdge;
void main() {
    vec3 n = normalize(vN);
    vec3 v = normalize(uEye - vW);
    vec3 l1 = normalize(vec3(0.45, 0.8, 0.9));
    vec3 l2 = normalize(vec3(-0.6, 0.35, -0.8));
    float d = max(dot(n, l1), 0.0) * 0.78 + max(dot(n, l2), 0.0) * 0.32;
    float hemi = 0.22 + 0.12 * n.y;
    float rim = pow(1.0 - max(dot(n, v), 0.0), 3.0) * 0.28;
    vec3 h = normalize(l1 + v);
    float spec = pow(max(dot(n, h), 0.0), 36.0) * 0.2;
    float ao = mix(0.35, 1.0, vAo);
    // a thin dark line where one muscle meets the next, like the paint of an anatomy plate
    float line = 1.0 - smoothstep(0.5, 2.2, vEdge);
    gl_FragColor = vec4((vC * (d + hemi) * ao + vec3(spec + rim * 0.5) * ao) * (1.0 - 0.6 * line), 1.0);
}
