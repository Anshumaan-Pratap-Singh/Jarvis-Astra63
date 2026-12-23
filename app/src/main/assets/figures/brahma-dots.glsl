#use dots
const vec3 KEY = vec3(-.50, .56, .66);
vec3 paint(vec3 col, float part, vec3 N, vec3 V, float ao, float id) {
  vec3 base = pow(col, vec3(2.2)), L = normalize(KEY), H = normalize(L + V); float nl = dot(N, L), d = max(nl, 0.), open = smoothstep(.02, .42, ao), up = N.y * .5 + .5, edge = pow(1. - max(dot(N, V), 0.), 3.) * max(0., .35 + .65 * up);
  vec3 sky = mix(vec3(.16, .075, .070), vec3(.46, .41, .42), up) * ao, fill = vec3(.34, .24, .22) * max(dot(N, normalize(vec3(.75, .05, .60))), 0.) * ao, c;
  if (part > 3.5 && part < 4.5) { vec3 R = reflect(-V, N); float box = smoothstep(.62, .93, dot(R, L)), strip = smoothstep(.90, .985, dot(R, normalize(vec3(.80, .22, .42)))), room = smoothstep(-.25, .95, R.y);
    c = base * 1.25 * (mix(vec3(.05, .025, .015), vec3(.95, .80, .62), room * room) * mix(.35, 1., ao) + vec3(3.1, 2.8, 2.3) * box * open + vec3(1.5, 1.1, .8) * strip * ao + .22 * d) + base * edge * vec3(1.4, 1., .5) * ao;
    c += vec3(1.4, 1.2, .8) * pow(.5 + .5 * sin(t * 1.7 + id * 191.), 60.) * box; }
  else if (part > 4.5 && part < 5.5) { c = base * (.5 * d + .8 * ao) + vec3(1.) * pow(max(dot(N, H), 0.), 40.) * 1.1 * open + base * 2.2 * pow(max(dot(-N, L), 0.) + .35 * (1. - max(dot(N, V), 0.)), 2.);
  }
  else if (part > 1.5 && part < 3.5 || part > 6.5 && part < 7.5) { float soft = clamp((nl + .45) / 1.45, 0., 1.);
    c = base * (sky * 1.15 + vec3(1.42, 1.34, 1.22) * soft * soft * mix(.25, 1., open) + fill * .8) + vec3(1., .72, .36) * edge * .50 * ao;
  }
  else { vec3 wrap = clamp((vec3(nl) + vec3(.34, .16, .10)) / vec3(1.34, 1.16, 1.10), 0., 1.);
    c = base * (sky * 1.05 + vec3(1.62, 1.50, 1.38) * wrap * mix(vec3(.42, .22, .18), vec3(1.), open) + fill) + vec3(1., .93, .85) * (pow(max(dot(N, H), 0.), 24.) * .085 + pow(max(dot(N, H), 0.), 90.) * .06) * open * (step(part, 1.5) + 2.2 * step(13.5, part)) + vec3(1., .58, .26) * edge * .32 * ao;
  }
  return c;
}
vec3 film(vec3 c) { c *= 1.05; c = c * (2.51 * c + .03) / (c * (2.43 * c + .59) + .14); return pow(clamp(c, 0., 1.), vec3(1. / 2.2)); }
uniform float jaw, pout, smile, press, bite, tongue, fill, brow, lid, own, chant, near, floor_;
uniform vec2 gaze; uniform vec3 veda; attribute vec3 at, nor, col; attribute float kind, depth, shade, id;
attribute vec4 g0, g1, g2, g3; attribute vec2 g4; varying vec3 c; varying float a;
void main() {
  vec3 position = at / 100.; vec4 k = vec4(kind, id, depth, shade);
  float part = k.x, ao = k.w, seen = 1., glow = 0., beard = step(1.5, part) * step(part, 2.5), hair = step(6.5, part) * step(part, 7.5); vec3 N0 = nor, colour = col;
  // The moves of a living face: jaw, lids, brows, smile, lips.
  vec3 p = position + vec3(g0.xyz) * 4.00 * jaw + vec3(g0.w, g1.xy) * 1.60 * lid + vec3(g1.zw, g2.x) * 0.80 * brow * 1.5 + g2.yzw * 1.60 * smile + g3.xyz * 2.00 * pout + vec3(g3.w, g4.xy) * 1.00 * press;
  float lower = exp(-pow((position.y + 8.0) / .75, 2.)) * smoothstep(2.6, 1.2, abs(position.x)) * step(part, 1.5); p.y += bite * .42 * lower; p.z -= bite * .55 * lower;
  float tip = smoothstep(-9., -21., position.y); p.x += (beard + hair) * tip * sin(t * .9 + position.y * .35 + position.x * .2) * .22;
  p.z += beard * tip * sin(t * .7 + position.x * .5) * .18;
  if (part > 10.5 && part < 11.5) { // an eye: white, a brown iris that looks where he looks, a pupil, and the lid that covers it
    vec3 look = normalize(vec3(gaze.x * .36, -.20 + gaze.y * .22, 1.)); float r = acos(clamp(dot(nor, look), -1., 1.)) * 1.47;
    vec2 q = nor.xy - look.xy; float ray = .5 + .5 * sin(atan(q.y, q.x) * 23. + sin(atan(q.y, q.x) * 7.) * 3.);
    vec3 white = mix(vec3(.97, .95, .92), vec3(.90, .70, .64), smoothstep(.95, 1.5, r)); colour = mix(white, mix(vec3(.13, .060, .030), vec3(.36, .19, .09), smoothstep(.30, .62, r) * (.55 + .45 * ray)), smoothstep(.70, .65, r));
    colour = mix(colour, vec3(.045, .02, .015), smoothstep(.54, .66, r) * smoothstep(.77, .69, r));
    colour = mix(colour, vec3(.012), smoothstep(.30, .26, r)); seen = smoothstep(k.z + .04, k.z - .02, lid);
    ao = mix(.30, .82, smoothstep(.62, -.25, position.y)); }
  if (part > 14.5 && part < 15.5) { float tip = k.z * k.z * k.z; p += vec3(0., -2.7, -.6) * jaw + vec3(0., -.28, 0.);
    p.y += tongue * tip * (.45 + jaw * 2.3); p.z += tip * tongue * (1. - tongue) * 3.6; } // the tongue rides on the jaw: its tip lifts for L, T, D and N, and comes forward for TH
  else if (part > 12.5 && part < 13.5) seen = smoothstep(k.z - .03, k.z + .04, lid); else if (part > 11.5 && part < 12.5) {
    seen = smoothstep(k.z - .02, k.z + .03, jaw); ao *= .55; }
  if (part > 11.5 && part < 12.5 || part > 13.5) { float half_ = 2.12 * (1. + .24 * smile - .34 * pout), top = -7.02 + smile * .30, low = -7.34 - jaw * 2.7 - smile * .16 + bite * .30, arch = sqrt(max(0., 1. - p.x * p.x / (half_ * half_)));
    seen *= smoothstep(.06, -.10, abs(p.y - (top + low) * .5) - (top - low) * .5 * arch) * step(.42, top - low);
    ao *= part > 14.5 && part < 15.5 ? 1. : 1.5 * smoothstep(.05, -.42, p.y - top) * smoothstep(3.2, 1.0, abs(p.x)) + .12;
  }
  float d = length(p - vec3(0., -7.3, 9.)), wave = pow(.5 + .5 * sin(d * .62 - t * 10.), 6.) * exp(-d * .055) * own * level * smoothstep(3., 7., d), in_ = pow(.5 + .5 * sin(length(p.xy) * .55 + t * 6.), 7.) * w.x * level;
  float calm = (1. - smoothstep(7., 3., length(position.xy + vec2(0., 3.))) * step(part, 1.5)) * (1. - step(5.5, part) * step(part, 6.5)) * (1. - step(7.5, part));
  p += nor * (wave * .45 + in_ * .5 * calm); glow += wave * .42 * (.35 + .65 * calm) + in_ * .30 * calm;
  float hit = exp(-pow((p.y - beam) / 1.1, 2.)); p += nor * hit * k.y * k.y * 2.4; glow += hit * .55;
  vec2 e = p.xy - poke.xy; float f = exp(-dot(e, e) / 26.) * poke.z; p.xy += normalize(e + .001) * f * 1.6 * k.y; p.z += f * 3.4 * k.y * k.y; glow += f * .12;
  p = gathered(p, vec3(k.y, fract(k.y * 17.3), fract(k.y * 5.7)), 46.); vec4 m = modelViewMatrix * vec4(p, 1.);
  vec3 N = normalize(normalMatrix * nor), V = normalize(-m.xyz); float see = dot(N, V);
  vec3 lit = paint(colour, part, N, V, ao, k.y); if (part > 10.5 && part < 11.5) lit += vec3(1.5) * smoothstep(.965, .985, dot(N, normalize(vec3(-.26, .30, .92)))) * seen;
  c = film(lit + mix(vec3(1., .66, .24), veda, .7) * glow); a = smoothstep(.0, .16, see) * seen;
  float wide = part < 1.5 ? .176 : part < 2.5 ? .172 : part < 3.5 ? .104 : part < 5.5 ? .156 : part < 6.5 ? .080 : part < 7.5 ? .165 : part < 11.5 ? .070 : part < 12.5 ? .16 : part < 13.5 ? .155 : part > 14.5 && part < 15.5 ? .125 : .092;
  if (part < 1.5) wide *= mix(1., .80, exp(-pow((abs(position.x) - 3.6) / 2.3, 2.) - pow((position.y + .2) / 1.6, 2.)));
  gl_PointSize = dotSize(wide * (part < 10.5 ? fill : 1.), m); gl_Position = projectionMatrix * m;
  { float ndc = gl_Position.y / gl_Position.w; a *= smoothstep(floor_ + .005, floor_ + .11, ndc - .05 * fract(k.y * 7.7));
    if (a < .04) gl_Position = NOWHERE; }
}
// ---- fragment ----
uniform float gather; varying vec3 c; varying float a; void main() { float r = length(gl_PointCoord - .5);
  if (r > .5 || a < .04) discard; gl_FragColor = vec4(c, min(1., a) * (1. - smoothstep(.40, .5, r)) * smoothstep(0., .3, gather));
}
