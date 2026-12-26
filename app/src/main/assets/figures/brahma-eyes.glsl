#use dots
#use dyed
// His eyes, in dots of their own: what lies between his lids, the upper lid as it comes down, and his lashes. The dots always fill the opening of the eye, so none are missing.
uniform float lid, wink, floor_, brow, fine; uniform vec2 gaze; attribute vec3 position; attribute vec4 dye2; varying vec3 c; varying float a;
void main() {
  float side = position.z;
  float x = position.x, wide = pow(max(0., 1. - x * x / 2.95), .72), outer = x * side, soft = .018;
  float top = -.24 + .10 * outer * .5 + (.60 + .05 * brow) * wide, low = -.30 + .10 * outer * .5 - .56 * wide, edge = mix(top, low + .03, clamp(max(lid, wink * side) * 1.06, 0., 1.));
  vec2 q = vec2(x, mix(low - .05, top + .06, position.y));
  float open = smoothstep(edge + soft, edge - soft, q.y) * smoothstep(low - soft, low + soft, q.y) * step(.0001, wide);
  // The ball: white with a little warmth in its corners, and the shadow of the lid on it.
  vec2 d = q - vec2(gaze.x * .52, -.27 + gaze.y * .30); float r = length(d), turn = atan(d.y, d.x), ray = .5 + .5 * sin(turn * 21. + 2.6 * sin(turn * 5.));
  c = mix(vec3(.93, .90, .85), vec3(.80, .58, .50), smoothstep(.85, 1.68, abs(x)));
  vec3 iris = mix(vec3(.20, .095, .035), vec3(.56, .31, .12), smoothstep(.24, .56, r) * (.45 + .55 * ray)) * (.80 + .55 * smoothstep(.35, -.55, d.y));
  iris = dyed(iris, dye, (.42 + .62 * smoothstep(.24, .56, r) * (.45 + .55 * ray)) * (.80 + .55 * smoothstep(.35, -.55, d.y)));
  c = mix(c, iris, smoothstep(.66 + soft, .66 - soft, r)); c = mix(c, vec3(.075, .035, .02), smoothstep(.54, .64, r) * smoothstep(.71, .64, r) * .85);
  c = mix(c, vec3(.018, .012, .012), smoothstep(.29 + soft, .29 - soft, r));
  c *= mix(.42, 1., smoothstep(0., .42, edge - q.y)) * mix(.72, 1., smoothstep(0., .16, q.y - low));
  c += vec3(1., .97, .90) * (smoothstep(.135 + soft, .135 - soft, length(d - vec2(-.21, .23))) * .95 + smoothstep(.07 + soft, .07 - soft, length(d - vec2(.22, -.24))) * .35);
  // The lid is skin over a ball: brighter where it stands out, with the lashes along its edge.
  float over = (q.y - edge) / max(.05, top - edge), skin = smoothstep(edge - soft, edge + soft, q.y) * smoothstep(top + .10, top - .04, q.y) * step(.0001, wide) * smoothstep(.01, .12, top - edge);
  vec3 lidded = mix(vec3(.86, .60, .42), vec3(.62, .36, .23), smoothstep(.45, 1., over) * .8 + .25 * abs(x) / 1.7) * (1. - .10 * side * step(0., side));
  lidded = dyed(lidded, dye2, lidded.r * 1.1);
  float line = .055 + .05 * smoothstep(-1.2, 1.5, outer), lash = smoothstep(line + soft, line - soft, abs(q.y - edge - line * .5)) * smoothstep(1.86, 1.62, abs(x));
  float under = smoothstep(.035 + soft, .02, abs(q.y - low)) * smoothstep(1.7, 1.3, abs(x)) * .45;
  a = max(max(open, skin), max(lash, under)); c = mix(lidded, c, open); c = mix(c, vec3(.34, .17, .11), under * (1. - lash)); c = mix(c, vec3(.075, .045, .038), lash);
  float out_ = sqrt(3.46 - min(x * x, 3.2)); vec4 m = modelViewMatrix * vec4(gathered(vec3(side * 3.56 + x, q.y, 7.70 + out_), fract(vec3(x * 31.7, q.y * 17.3, x * 7.1 + position.y * 5.3)), 46.), 1.);
  a *= smoothstep(.10, .40, normalize(normalMatrix * vec3(x * .35, 0., 1.)).z); gl_Position = projectionMatrix * m;
  a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w); gl_PointSize = dotSize(.102 * fine, m); if (a < .15) gl_Position = NOWHERE;
}
// ---- fragment ----
#use dots-fragment
