#use dots
#use dyed
// What an open mouth shows, in dots: the dark behind, both rows of teeth and the tongue. The dots always fill the opening.
uniform float jaw, smile, pout, press, bite, tongue, floor_, fine; attribute vec3 position; varying vec3 c; varying float a;
const vec3 DARK = vec3(.19, .05, .045);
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
  // Teeth, which only the jaw moves. The middle two are the widest, the next ones a little shorter, then the pointed ones, and the rest go back into the dark of the cheeks. Of the lower ones only a rim shows above the lip.
  float at = x / (.66 - .06 * x), side = floor(at), off = abs(fract(at) - .5) * 2., gap = smoothstep(1., .80, off), round_ = off * off * off, next = step(.5, side) * step(side, 1.5), eye = step(1.5, side) * step(side, 2.5);
  float upper = -7.74 + .035 * x * x + .06 * next + (.10 + .05 * eye) * round_, bite_ = abs(fract(x / (.47 - .03 * x)) - .5) * 2., lower = bone - smile * .75 - pout * .82 + press * .15 + bite * .22 + .30 - .06 * bite_ * bite_ * bite_;
  float deep = mix(1., .16, smoothstep(.55, 2.05, x)), first = smoothstep(upper - soft, upper + soft, q.y), second = smoothstep(lower + soft, lower - soft, q.y) * smoothstep(.10, .24, jaw);
  c = mix(c, mix(DARK, dyed(vec3(.86, .79, .70), dye, .86), deep * mix(.40, 1., smoothstep(1., .72, bite_))), second);
  c = mix(c, mix(DARK, dyed(vec3(1., .96, .88), dye, 1.), deep * mix(.30, 1., gap) * (1. - .14 * off * off) * mix(.34, 1., smoothstep(.02, .34, top - q.y))), first);
  // It is as far away as the lips at its edges, and deeper in the middle, so it doesn't leave them when he turns.
  float z = 10. - .16 * q.x * q.x + pout * .95 - jaw * 1.95 * (1. - position.y) * (1. - .5 * u4) - 3. * position.y * (1. - position.y) * (1. - u2);
  vec4 m = modelViewMatrix * vec4(gathered(vec3(q, z), fract(vec3(q.x * 31.7, position.y * 17.3, q.x * 7.1)), 46.), 1.);
  a *= smoothstep(.15, .50, normalize(normalMatrix * vec3(0., 0., 1.)).z); gl_Position = projectionMatrix * m;
  a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w); gl_PointSize = dotSize((.070 + .012 * open + .030 * max(max(first, second), lies)) * fine, m); if (a < .15) gl_Position = NOWHERE;
}
// ---- fragment ----
#use dots-fragment
