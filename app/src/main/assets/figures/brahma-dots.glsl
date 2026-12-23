#use dots
#use dyed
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
// How far a larger or smaller nose and ears move what is there, and last how much wider its dots are. His earrings hang from his ears.
vec4 grown(vec3 p, float part) { vec3 n = p - vec3(0., -3.8, 9.7), e = p - vec3(sign(p.x) * 8.9, -1., 0.); float a = nosed * step(part, 1.5) * exp(-n.x * n.x / 2.9 - n.y * n.y / 4.6) * smoothstep(-.3, .9, n.z), b = eared * (step(part, 1.5) + step(3.5, part) * step(part, 5.5)) * exp(-dot(e, e) / 16.); return vec4(n * a + e * b, 1. + .8 * (a + b)); }
uniform float jaw, pout, smile, press, bite, fill, brow, own, chant, near, floor_;
uniform vec3 veda; attribute vec3 at, nor, col; attribute float kind, depth, shade, id;
attribute vec4 g0, g1, g2, g3; attribute vec2 g4; varying vec3 c; varying float a;
void main() {
  vec3 position = at / 100.; vec4 k = vec4(kind, id, depth, shade);
  float part = k.x, ao = k.w, seen = 1., glow = 0., beard = step(1.5, part) * step(part, 2.5), hair = step(6.5, part) * step(part, 7.5); vec3 colour = mix(col, dye.rgb, other(dye));
  vec4 more = grown(position, part);
  // The moves of a living face: jaw, lids, brows, smile, lips.
  vec3 p = position + vec3(g0.xyz) * 4.00 * jaw + vec3(g1.zw, g2.x) * 0.80 * brow * 1.5 + g2.yzw * 1.60 * smile + g3.xyz * 2.00 * pout + vec3(g3.w, g4.xy) * 1.00 * press + more.xyz;
  float lower = exp(-pow((position.y + 8.0) / .75, 2.)) * smoothstep(2.6, 1.2, abs(position.x)) * step(part, 1.5); p.y += bite * .42 * lower; p.z -= bite * .55 * lower;
  float tip = smoothstep(-9., -21., position.y); p.x += (beard + hair) * tip * sin(t * .9 + position.y * .35 + position.x * .2) * .22;
  p.z += beard * tip * sin(t * .7 + position.x * .5) * .18;
  // The shaders "eyes" and "mouth" place the dots of his eyes, lids, lashes, teeth and tongue, so those of the file stay out of the way.
  if (part > 10.5 || part > 5.5 && part < 6.5 && abs(position.x) < 5.5 && position.y < .72) seen = 0.;
  float d = length(p - vec3(0., -7.3, 9.)), wave = pow(.5 + .5 * sin(d * .62 - t * 10.), 6.) * exp(-d * .055) * own * level * smoothstep(3., 7., d), in_ = pow(.5 + .5 * sin(length(p.xy) * .55 + t * 6.), 7.) * w.x * level;
  float calm = (1. - smoothstep(7., 3., length(position.xy + vec2(0., 3.))) * step(part, 1.5)) * (1. - step(5.5, part) * step(part, 6.5)) * (1. - step(7.5, part));
  p += nor * (wave * .45 + in_ * .5 * calm); glow += wave * .42 * (.35 + .65 * calm) + in_ * .30 * calm;
  // While he thinks, the mark on his forehead glows with his breath.
  vec2 mark = position.xy - vec2(0., 2.2); glow += w.y * step(0., position.z) * step(part, 1.5) * (.55 + .45 * sin(t * 1.5)) * (1.3 * exp(-dot(mark, mark) / .30) + .30 * exp(-dot(mark, mark) / 5.));
  float hit = exp(-pow((p.y - beam) / 1.1, 2.)); p += nor * hit * k.y * k.y * 2.4; glow += hit * .55;
  vec2 e = p.xy - poke.xy; float f = exp(-dot(e, e) / 26.) * poke.z; p.xy += normalize(e + .001) * f * 1.6 * k.y; p.z += f * 3.4 * k.y * k.y; glow += f * .12;
  p = gathered(p, vec3(k.y, fract(k.y * 17.3), fract(k.y * 5.7)), 46.); vec4 m = modelViewMatrix * vec4(p, 1.);
  vec3 N = normalize(normalMatrix * nor), V = normalize(-m.xyz); float see = dot(N, V);
  vec3 lit = paint(colour, part, N, V, ao, k.y);
  c = film(lit + mix(vec3(1., .66, .24), veda, .7) * glow); a = smoothstep(.0, .16, see) * seen * there(dye);
  float wide = part < 1.5 ? .176 : part < 2.5 ? .172 : part < 3.5 ? .104 : part < 5.5 ? .156 : part < 6.5 ? .080 : part < 7.5 ? .165 : part < 11.5 ? .070 : part < 12.5 ? .16 : part < 13.5 ? .155 : part > 14.5 && part < 15.5 ? .125 : .092;
  if (part < 1.5) wide *= mix(1., .80, exp(-pow((abs(position.x) - 3.6) / 2.3, 2.) - pow((position.y + .2) / 1.6, 2.)));
  gl_PointSize = dotSize(wide * more.w * (part < 10.5 ? fill : 1.), m); gl_Position = projectionMatrix * m;
  { float ndc = gl_Position.y / gl_Position.w; a *= smoothstep(floor_ + .005, floor_ + .11, ndc - .05 * fract(k.y * 7.7));
    if (a < .04) gl_Position = NOWHERE; }
}
// ---- fragment ----
uniform float gather, brighter, clearer; varying vec3 c; varying float a; void main() { float r = length(gl_PointCoord - .5);
  if (r > .5 || a < .04) discard; gl_FragColor = vec4(c * (1. + brighter), min(1., a) * (1. - smoothstep(.40, .5, r)) * smoothstep(0., .3, gather) * (1. - clearer));
}
