// His dots on their way to the picture, or back.
uniform vec3 me; uniform vec2 there, room; uniform float at, see, ratio; attribute vec3 from, to, one, two; varying vec3 c; varying float a;
void main() {
  float k = clamp(at * 1.55 - from.z * .55, 0., 1.); k = k * k * (3. - 2. * k);
  float out_ = sin(k * 3.14159), turn = to.z * 6.283 + k * 2.6; vec2 start = me.xy + from.xy * me.z, p = mix(start, there + to.xy, k);
  // They swirl round the way there instead of going straight.
  p += vec2(cos(turn), sin(turn)) * out_ * (18. + 46. * from.z); vec2 way = there + to.xy - start; p += vec2(-way.y, way.x) * out_ * .16 * (to.z - .3);
  c = mix(one, two, smoothstep(.25, .8, k)); a = see * (.75 + .25 * to.z);
  gl_PointSize = (1.7 + 1.5 * to.z + .8 * out_) * ratio; gl_Position = vec4(p.x / room.x * 2. - 1., 1. - p.y / room.y * 2., 0., 1.);
}
// ---- fragment ----
varying vec3 c; varying float a;
void main() { float r = length(gl_PointCoord - .5); if (r > .5) discard; gl_FragColor = vec4(c, a * (1. - smoothstep(.3, .5, r))); }
