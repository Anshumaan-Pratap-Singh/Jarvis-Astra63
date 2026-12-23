#use dots
// The verse on the air: his breath carries it towards you.
attribute vec3 position; uniform float strength, chant; uniform vec3 veda; varying vec3 c; varying float a;
void main() {
  float q = fract(position.x + t * (.20 + .10 * position.z)), ang = position.y * 6.283 - q * 4.5, r = 1.2 + q * (8. + 9. * position.z);
  vec3 p = vec3(cos(ang) * r, -7.4 + sin(ang) * r * .75 + q * q * 12., 11. + q * 30.); vec4 m = modelViewMatrix * vec4(p, 1.);
  c = mix(veda, vec3(1., .82, .36), chant); a = strength * smoothstep(.10, .30, q) * (1. - q) * smoothstep(.9, 1., gather) * .85;
  gl_PointSize = dotSize(.20 + .18 * position.z, m); gl_Position = projectionMatrix * m;
}
// ---- fragment ----
#use dots-fragment
