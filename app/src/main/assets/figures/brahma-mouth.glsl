#use dots
// What an open mouth shows, in dots: the dark behind, both rows of teeth and the tongue. The dots always fill the opening.
uniform float jaw, smile, pout, bite, tongue, floor_, fine; attribute vec3 position; varying vec3 c; varying float a;
void main() {
  float half_ = 2.12 * (1. + .24 * smile - .34 * pout), top = -7.02 + smile * .30, low = -7.34 - jaw * 3.9 - smile * .16 + bite * .30, mid = (top + low) * .5, arch = sqrt(max(0., 1. - position.x * position.x));
  vec2 q = vec2(position.x * half_, mid + (position.y - .5) * (top - low) * arch);
  float soft = .05, x = abs(q.x);
  a = smoothstep(.34, .50, top - low); c = mix(vec3(.20, .045, .045), vec3(.07, .012, .015), smoothstep(-.9, .2, q.y - low));
  // The tongue lies behind the lower teeth. Its tip rises for L, T, D and N.
  float back = low + .42 + jaw * .75 + tongue * (.35 + jaw * 1.7) * smoothstep(1.3, 0., x), lies = smoothstep(soft, -soft, q.y - back + x * x * .32) * smoothstep(1.62, 1.45, x);
  c = mix(c, mix(vec3(.50, .15, .15), vec3(.80, .37, .35), smoothstep(-.9, 0., q.y - back + x * x * .32)) * (1. - .30 * exp(-x * x / .02)), lies);
  // Teeth, each a little apart from the next, and narrower towards the corners.
  float at = x / (.52 - .05 * x), gap = smoothstep(.0, .13, abs(fract(at) - .5) * -1. + .5), upper = top - .10 - .52 * (1. - .10 * x) + .10 * pow(abs(fract(at) - .5) * 2., 3.), lower = low + .06 + .36 * (1. - .12 * x);
  float shade = mix(1., .45, smoothstep(.5, 1.9, x)), first = smoothstep(upper - soft, upper + soft, q.y), second = smoothstep(lower + soft, lower - soft, q.y) * smoothstep(.10, .22, jaw);
  c = mix(c, vec3(.93, .88, .79) * shade * mix(.72, 1., gap) * mix(.70, 1., smoothstep(0., .22, top - q.y)), first); c = mix(c, vec3(.82, .76, .67) * shade * mix(.70, 1., gap), second * (1. - first));
  vec4 m = modelViewMatrix * vec4(gathered(vec3(q, 9.15 - q.x * q.x * .16 - jaw * .5), fract(vec3(q.x * 31.7, position.y * 17.3, q.x * 7.1)), 46.), 1.);
  a *= smoothstep(.15, .50, normalize(normalMatrix * vec3(0., 0., 1.)).z); gl_Position = projectionMatrix * m;
  a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w); gl_PointSize = dotSize((.044 + .012 * (top - low)) * fine, m); if (a < .15) gl_Position = NOWHERE;
}
// ---- fragment ----
#use dots-fragment
