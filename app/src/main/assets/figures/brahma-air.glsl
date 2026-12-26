#use dots
// The verse on the air: his breath carries it towards you. While he thinks, sparks of light spiral in to the mark on his forehead instead.
attribute vec3 position; uniform float strength, chant; uniform vec3 veda; varying vec3 c; varying float a;
void main() {
  float thinks = step(.5, w.y), q = fract(position.x + t * (thinks > .5 ? .10 + .07 * position.z : .20 + .10 * position.z)), ang = position.y * 6.283 - q * (thinks > .5 ? 5.5 : 4.5), r = thinks > .5 ? 25. * pow(1. - q, 1.35) : 1.2 + q * (8. + 9. * position.z);
  vec3 p = thinks > .5 ? vec3(cos(ang) * r, 2.2 + abs(sin(ang)) * r * .9, 11.5 + 7. * sin(3.14159 * q)) : vec3(cos(ang) * r, -7.4 + sin(ang) * r * .75 + q * q * 12., 11. + q * 30.); vec4 m = modelViewMatrix * vec4(p, 1.);
  c = thinks > .5 ? mix(vec3(1., .70, .30), vec3(1., .96, .82), q) : mix(veda, vec3(1., .82, .36), chant);
  a = thinks > .5 ? (2. * w.y - 1.) * smoothstep(0., .25, q) * smoothstep(1., .93, q) * .9 : strength * (1. - 2. * w.y) * smoothstep(.10, .30, q) * (1. - q) * .85; a *= smoothstep(.9, 1., gather);
  gl_PointSize = dotSize(.20 + .18 * position.z, m); gl_Position = projectionMatrix * m;
}
// ---- fragment ----
#use dots-fragment
