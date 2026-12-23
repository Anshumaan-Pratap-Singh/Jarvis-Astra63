#use iris-shape
attribute vec2 position; attribute float a; attribute vec4 h, dye, dye2; uniform float pixel, fill; varying float s, shine, body, glow; varying vec4 g, other;
void main() {
  other = mix(dye, dye2, position.y); s = position.y; float lit, skip; vec3 p = shape(s, a, h, lit), q = shape(min(s + .05, 1.05), a, h, skip);
  vec4 m = modelViewMatrix * vec4(p, 1.), n = modelViewMatrix * vec4(q, 1.); vec3 T = normalize(n.xyz - m.xyz + vec3(0., 0., .00001));
  vec2 side = normalize(vec2(-T.y, T.x) + .00001); float thick = max((.0105 + .007 * h.z) * (1.05 - s * .85) * fill, pixel * -m.z);
  m.xy += side * position.x * thick * .5; gl_Position = projectionMatrix * m;
  vec3 L = normalize(vec3(-.55, .75, .62)), V = normalize(-m.xyz), H = normalize(L + V); float tl = dot(T, L), th = dot(T, H);
  body = sqrt(max(0., 1. - tl * tl)); shine = pow(sqrt(max(0., 1. - th * th)), 46.); glow = lit; g = h;
}
// ---- fragment ----
varying float s, shine, body, glow; varying vec4 g, other; uniform vec3 tint, behind; uniform float amount, brighter, clearer;
void main() {
  vec3 c = mix(vec3(.17, .055, .02), vec3(.80, .40, .045), smoothstep(.0, .42, s)); c = mix(c, vec3(1., .80, .40), smoothstep(.45, 1., s));
  c = mix(c, vec3(.10, .47, .47), step(.93, g.w) * .8); c = mix(c, vec3(.88, .28, .17), step(.93, g.y) * .65);
  // The colour that the owner asked for, darker where the fibre grows.
  c = mix(c, other.rgb * mix(.45, 1.05, smoothstep(.0, .7, s)), max(other.a * 255. - 1., 0.) / 254.); c *= .74 + .5 * g.z; c = mix(c, tint * (.45 + .75 * s), smoothstep(.22, .85, s) * amount * .66);
  c *= .36 + .78 * body; c *= mix(.34, 1., smoothstep(0., .34, s)); c += vec3(1., .93, .78) * shine * .50 * smoothstep(.12, .5, s);
  c += mix(vec3(1., .75, .35), tint, amount) * glow * .55;
  gl_FragColor = vec4(mix(c * (1. + brighter), behind, clearer), 1.);
}
