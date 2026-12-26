attribute vec3 position;
varying vec3 n, e; varying vec3 p; void main() { p = position; vec4 m = modelViewMatrix * vec4(position, 1.);
  n = normalize(normalMatrix * position); e = normalize(-m.xyz); gl_Position = projectionMatrix * m;
}
// ---- fragment ----
varying vec3 n, e; varying vec3 p; uniform vec3 tint, behind; uniform float amount, level, t, brighter, clearer; uniform vec4 w;
float pane(vec2 q, vec2 c, vec2 s) { vec2 d = abs(q - c) - s; return 1. - smoothstep(-.03, .035, max(d.x, d.y)); }
void main() {
  vec3 N = normalize(n), r = reflect(-e, N); float f = pow(1. - max(dot(N, e), 0.), 2.6);
  vec3 c = mix(vec3(.035, .02, .05), vec3(.22, .12, .16), f); vec2 q = N.xy;
  float window = pane(q, vec2(-.33, .38), vec2(.155, .17)); window *= 1. - .85 * (1. - smoothstep(.0, .02, abs(q.x + .33) - .006));
  window *= 1. - .85 * (1. - smoothstep(.0, .02, abs(q.y - .38) - .006));
  c += vec3(1., .98, .95) * window * .92; c += vec3(1., .62, .18) * smoothstep(.45, .95, -q.y * .75 + q.x * .35) * .75;
  c += vec3(1.) * pane(q, vec2(.34, -.36), vec2(.05, .035)) * .35;
  float d = length(p.xz); c += tint * amount * (.30 * exp(-d * d * 7.) * (.6 + .6 * level) + w.z * .7 * exp(-pow(d - fract(t * .7) * 1.05, 2.) * 90.));
  gl_FragColor = vec4(mix(c * (1. + brighter), behind, clearer), 1.);
}
