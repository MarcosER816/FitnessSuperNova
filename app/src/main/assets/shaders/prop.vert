// Equipment: a unit cylinder or box placed by three rows of a 3x4 matrix (with scale). Uses body.frag.
uniform mat4 uVP;
uniform vec4 uR[3];
uniform vec3 uColor;
attribute vec3 aPos;
attribute vec3 aNor;
varying vec3 vN;
varying vec3 vW;
varying vec3 vC;
varying float vAo;
varying float vEdge;
void main() {
    vec4 hp = vec4(aPos, 1.0);
    vec3 p = vec3(dot(uR[0], hp), dot(uR[1], hp), dot(uR[2], hp));
    // normals: rotate, undo the scale (inverse transpose of rotation x scale)
    vec3 c0 = vec3(uR[0].x, uR[1].x, uR[2].x);
    vec3 c1 = vec3(uR[0].y, uR[1].y, uR[2].y);
    vec3 c2 = vec3(uR[0].z, uR[1].z, uR[2].z);
    vN = c0 * (aNor.x / dot(c0, c0)) + c1 * (aNor.y / dot(c1, c1)) + c2 * (aNor.z / dot(c2, c2));
    vW = p;
    vC = uColor;
    vAo = 1.0;
    vEdge = 100.0;
    gl_Position = uVP * vec4(p, 1.0);
}
