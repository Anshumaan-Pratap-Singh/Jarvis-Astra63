#use dots
#use dyed
attribute vec3 position;
uniform float chant, near, floor_; varying vec3 c; varying float a;
// While he thinks, the rays of his halo fold into a lotus of three rings, which turn past each other and breathe.
vec3 lotus(out float edge, out float tip) {
  float ring = floor(position.z * 2.999), many = 8. + 4. * ring, own = fract(position.z * 2.999), petal = floor(fract(position.y / 6.28318 * 7.) * many), u = position.x, rim = step(.30, own), v = rim > .5 ? (own > .65 ? 1. : -1.) : own / .15 - 1.;
  float breath = 1. + .045 * sin(t * 1.5 - ring * .9), long_ = 9.5 - ring, r = (8.5 + ring * 5.6 + long_ * u) * breath, half_ = 3.14159 / many * 1.12 * pow(sin(3.14159 * pow(u, .72)), .8);
  float ang = (petal + .5 * mod(ring, 2.)) / many * 6.28318 + v * half_ + t * (ring == 1. ? -.10 : .10); edge = rim; tip = u;
  return vec3(sin(ang) * r, 6. + cos(ang) * r, -15. - ring * .6 + 2.5 * u * u);
}
void main() { float rays = 110., near_ = floor(position.y * rays / 6.28318 + .5) * 6.28318 / rays, q = position.x, len = 26.5 + 2.2 * sin(near_ * 7.) + 1.6 * sin(near_ * 23. + t * .8) + (level * chant * 2.2 + chant * 1.2), r = 8. + sqrt(q) * (len - 8.), ang = mix(position.y, near_, .85 * smoothstep(19., 25., r)) + t * .02;
  float edge, tip, k = smoothstep(0., 1., clamp(w.y * 1.5 - q * .5, 0., 1.)); vec3 p = mix(vec3(sin(ang) * r, 6. + cos(ang) * r, -15. + position.z), lotus(edge, tip), k); p = gathered(p, position.xzy, 56.);
  vec4 m = modelViewMatrix * vec4(p, 1.); a = mix(smoothstep(len + .3, len - 5., r) * .95, edge > .5 ? .98 : .60, k);
  vec3 petals = mix(vec3(1., .80, .30), mix(vec3(1., .62, .48), vec3(1., .93, .84), edge), smoothstep(.15, .95, tip)) * (edge > .5 ? 1. : .72);
  a *= smoothstep(.92, 1.12, length((p.xy - vec2(0., 2.5)) / vec2(12.5, 27.)));
  c = mix(mix(vec3(1., .60, .07), vec3(1., .80, .13), smoothstep(len, 12., r)) * (.90 + .14 * chant + level * chant * .2), petals, k); c = dyed(c, dye, c.r); a *= there(dye);
  gl_PointSize = dotSize(mix(mix(.36, .20, smoothstep(14., len, r)), edge > .5 ? .33 : .22, k) * near, m); gl_Position = projectionMatrix * m;
  a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w); }
// ---- fragment ----
#use dots-fragment
