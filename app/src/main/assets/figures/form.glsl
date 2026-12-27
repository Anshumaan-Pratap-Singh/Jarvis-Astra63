#use dots
// His dots as something else that stands in the room, or as something that he wears. Each of them knows where it was on him, and swirls from there to its new place and back.
// Below a certain height, which is the second number of [sinks], it goes down with his jaw by the first.
uniform float be, fill; uniform vec2 sinks; uniform vec4 pose; attribute vec3 at, from, way, col, was; attribute float id; varying vec3 c; varying float a;
vec3 posed(vec3 p) { p = vec3(pose.x * p.x + pose.y * p.z, p.y, pose.x * p.z - pose.y * p.x); return vec3(p.x, pose.z * p.y - pose.w * p.z, pose.w * p.y + pose.z * p.z); }
void main() {
  float k = clamp(be * 1.6 - id * .6, 0., 1.), other = fract(id * 57.31); k = k * k * (3. - 2. * k);
  vec3 N = posed(way), p = at * 2.; p.y -= sinks.x * smoothstep(sinks.y + .02, sinks.y - .02, p.y); p = posed(p);
  // His voice runs over it in waves, and so does the owner's.
  float away = pow(.5 + .5 * sin(length(p - vec3(0., 0., .8)) * 11. - t * 10.), 4.) * w.w * level, in_ = pow(.5 + .5 * sin(length(p.xy) * 9. + t * 6.5), 5.) * w.x * level, hit = exp(-pow((p.y - beam) / .05, 2.));
  p += N * (away * .040 + in_ * .055 + hit * .05 + sin(t * 1.4 + id * 40.) * .002); float glow = away * .35 + in_ * .45 + hit * .5;
  // While he thinks, some of the dots lift off and circle it.
  float go = smoothstep(0., 1., w.y * 1.5 - other * .5) * step(fract(id * 13.7), .10), turn = t * (.6 + .5 * other) + id * 43.98;
  p = mix(p, vec3(cos(turn) * (1.02 + .22 * other), (fract(id * 91.7) - .5) * 1.5, sin(turn) * (1.02 + .22 * other)), go); glow += go * .5;
  float out_ = sin(k * 3.14159) * (.12 + .34 * other), round_ = id * 43.98 + k * 4.5; p = mix(from * 2., p, k) + vec3(cos(round_), .7 * sin(round_ * 1.3), sin(round_)) * out_;
  vec4 m = modelViewMatrix * vec4(p, 1.); vec3 n = normalize(normalMatrix * N), V = normalize(-m.xyz), L = normalize(vec3(-.5, .56, .66)); float see = dot(n, V);
  a = mix(1., smoothstep(-.02, .14, see), smoothstep(.75, 1., k) * (1. - go));
  vec3 lit = col * (.34 + .78 * max(dot(n, L), 0.)) + .15 * pow(max(dot(n, normalize(L + V)), 0.), 28.) + (.045 + .24 * pow(1. - max(see, 0.), 3.)) * vec3(.72, .84, 1.);
  c = mix(was, lit, smoothstep(.2, .85, k)); c = mix(c, tint, clamp(glow, 0., .7));
  gl_PointSize = dotSize(mix(.0075, fill, k), m); gl_Position = a < .015 ? NOWHERE : projectionMatrix * m;
}
// ---- fragment ----
#use dots-fragment
