#use dots
// What an open mouth shows, in dots: the dark behind, both rows of teeth and the tongue. The dots always fill the opening.
uniform float jaw, smile, pout, press, bite, tongue, floor_, fine; attribute vec3 position; varying vec3 c; varying float a;
void main() {
  // Both lips move as the dots of his face do beside the opening, so its edges stay on them.
  float u = position.x, u2 = u * u, u4 = u2 * u2, bone = -7.40 - jaw * 3.95;
  float top = -7.28 - jaw * 1.40 * u4 + smile * (.45 + .27 * u2) + pout * (.37 - .50 * u2) + press * (.02 + .45 * u2);
  float low = -7.40 - jaw * (3.95 - 2.55 * u4) + smile * (1.47 * u2 - .75) + pout * (.72 * u2 - .82) + press * (.15 + .32 * u2) + bite * .22 * (1. - u4);
  float shut = -7.34 - jaw * 1.40 + smile * .72 - pout * .12 + press * .47, ends = smoothstep(.80, 1., abs(u)); top = mix(top, shut, ends); low = mix(low, shut, ends);
  float open = .12 + jaw * 3.95 + smile * 1.20 + pout * 1.19 - press * .13 - bite * .22;
  vec2 q = vec2(u * (2.30 - jaw * .33 * u2 + smile * .58 * u2 - pout * (.40 + .40 * abs(u))), mix(low, top, position.y));
  float soft = .05, x = abs(q.x);
  a = smoothstep(.22, .40, open) * smoothstep(.0, .06, top - low); c = mix(vec3(.20, .045, .045), vec3(.07, .012, .015), smoothstep(-.9, .2, q.y - low));
  // The tongue lies behind the lower teeth. Its tip rises for L, T, D and N.
  float back = bone + .42 + jaw * .75 + tongue * (.35 + jaw * 1.7) * smoothstep(1.3, 0., x), lies = smoothstep(soft, -soft, q.y - back + x * x * .32) * smoothstep(1.62, 1.45, x);
  c = mix(c, mix(vec3(.50, .15, .15), vec3(.80, .37, .35), smoothstep(-.9, 0., q.y - back + x * x * .32)) * (1. - .30 * exp(-x * x / .02)), lies);
  // Teeth, which only the jaw moves, each a little apart from the next, and narrower towards the corners.
  float at = x / (.52 - .05 * x), gap = smoothstep(.0, .13, abs(fract(at) - .5) * -1. + .5), upper = -7.64 + .05 * x + .10 * pow(abs(fract(at) - .5) * 2., 3.), lower = bone + .48 - .05 * x;
  float shade = mix(1., .45, smoothstep(.5, 1.9, x)), first = smoothstep(upper - soft, upper + soft, q.y), second = smoothstep(lower + soft, lower - soft, q.y) * smoothstep(bone - .40, bone - .28, q.y) * smoothstep(.10, .22, jaw);
  c = mix(c, vec3(.93, .88, .79) * shade * mix(.72, 1., gap) * mix(.70, 1., smoothstep(0., .22, top - q.y)), first); c = mix(c, vec3(.82, .76, .67) * shade * mix(.70, 1., gap), second * (1. - first));
  // It is as far away as the lips at its edges, and deeper in the middle, so it doesn't leave them when he turns.
  float z = 10. - .16 * q.x * q.x + pout * .95 - jaw * 1.95 * (1. - position.y) * (1. - .5 * u4) - 3. * position.y * (1. - position.y) * (1. - u2);
  vec4 m = modelViewMatrix * vec4(gathered(vec3(q, z), fract(vec3(q.x * 31.7, position.y * 17.3, q.x * 7.1)), 46.), 1.);
  a *= smoothstep(.15, .50, normalize(normalMatrix * vec3(0., 0., 1.)).z); gl_Position = projectionMatrix * m;
  a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w); gl_PointSize = dotSize((.044 + .012 * open) * fine, m); if (a < .15) gl_Position = NOWHERE;
}
// ---- fragment ----
#use dots-fragment
