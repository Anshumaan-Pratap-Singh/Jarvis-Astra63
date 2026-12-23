#use dots
#use dyed
uniform float jaw, pout, smile, brow, frown, lid, wink, wide, press, bite, fill; uniform vec3 mold; const vec2 LEFT = vec2(-72., 86.), RIGHT = vec2(76., 90.);
// Moves a dot of the stone with the face. seen: 0 where a lid covers the eye. mold: how much closer together his eyes are than Plato's, how far his lips curve down, and how much narrower his mouth is.
vec3 face(vec3 p, out float seen) {
  p.x *= mold.x; float front = smoothstep(70., 150., p.z), x = (p.x + 2.) * mold.z, ax = abs(x), line = -61. - mold.y * (x / 45.) * (x / 45.), over = p.y - line; seen = 1.;
  float lips = smoothstep(58., 42., ax), under = step(over, 0.), drop = mix(smoothstep(15., -85., over), max(under, 0.), lips) * smoothstep(210., 60., abs(p.x + 2.)) * smoothstep(40., 150., p.z);
  float rounded = exp(-over * over / 900.) * smoothstep(75., 30., ax) * front, corner = exp(-(ax - 47.) * (ax - 47.) / 520. - over * over / 620.) * front;
  p.y -= jaw * drop * (40. + 10. * under * lips); p.z -= jaw * drop * 12.; p.y += jaw * 5. * lips * (1. - under) * smoothstep(26., 0., over) * front;
  p.x -= x * pout * .36 * rounded / mold.z; p.z += pout * 13. * rounded; p.x += sign(x) * smile * 9. * corner / mold.z; p.y += smile * 11. * corner;
  // EE draws the corners out and thins the lips; M shuts and flattens them; F tucks the lower lip under the teeth.
  p.x += x * wide * .42 * exp(-over * over / 1500.) * smoothstep(105., 40., ax) * front / mold.z; p.y -= over * wide * .22 * rounded;
  p.y += wide * (over > 0. ? 4.5 : -4.5) * lips * exp(-over * over / 260.) * front; p.z -= wide * 6. * corner;
  p.y -= over * press * .42 * rounded; p.z -= press * 4. * rounded; p.y += bite * 9. * under * rounded * lips;
  p.z -= bite * 9. * under * rounded;
  float b = exp(-pow((p.y - 119.) / 21., 2.)) * smoothstep(6., 26., abs(p.x)) * smoothstep(158., 112., abs(p.x)) * front, above = smoothstep(112., 135., p.y) * smoothstep(225., 150., p.y) * smoothstep(170., 100., abs(p.x)) * front, in_ = exp(-pow((abs(p.x) - 24.) / 24., 2.));
  p.y += brow * (15. * b + 8. * above * (1. - b)); p.x -= sign(p.x) * frown * 8. * in_ * b; p.y -= frown * 8. * in_ * b; p.z += frown * 5. * in_ * b;
  vec2 q = p.xy - (p.x < 0. ? LEFT : RIGHT); float arch = sqrt(max(0., 1. - q.x * q.x / 1764.)), shut = max(lid, p.x < 0. ? -wink : wink), edge = (12.5 - 25. * shut) * arch;
  if (front > .3 && abs(q.x) < 41.) { if (q.y > 12. * arch && q.y < 38.) p.y -= shut * 24. * arch * (38. - q.y) / (38. - 12. * arch);
    else if (q.y <= 12. * arch && q.y > edge && q.y > -13. * arch) seen = 0.; }
  p.x /= mold.x; return p;
}
// How far a larger or smaller nose and ears move what is there, and last how much wider its dots are.
vec4 grown(vec3 p) { vec3 n = p - vec3(0., 24., 206.), e = p - vec3(sign(p.x) * 176., 44., -8.); float a = nosed * exp(-n.x * n.x / 1500. - n.y * n.y / 2300.) * smoothstep(-4., 20., n.z), b = eared * exp(-dot(e, e) / 5200.); return vec4(n * a + e * b, 1. + .8 * (a + b)); }
attribute vec3 position, nor, id; attribute float tone; varying vec3 c; varying float a;
void main() {
  float seen; vec4 more = grown(position / 50.); vec3 p = face(position / 50., seen) + more.xyz; float mouth = length(p - vec3(-2., -70., 240.)), out_ = 0., glow = 0.;
  // Listening: rings of sound close in on him. Speaking: they leave his mouth.
  float in_ = pow(.5 + .5 * sin(length(p.xy) * .040 + t * 6.5), 5.) * w.x * level, away = pow(.5 + .5 * sin(mouth * .050 - t * 10.), 4.) * exp(-mouth * .0062) * w.w * level;
  out_ += in_ * 13. + away * 7. * smoothstep(40., 110., mouth); glow += in_ * .8 + away * .5;
  // Searching: a line of light combs through him.
  float hit = exp(-pow((p.y - beam) / 17., 2.)); out_ += hit * (8. + 46. * id.y * id.y); glow += hit * 1.2;
  p += nor * out_ + nor * sin(t * 1.4 + id.x * 40.) * .7;
  // Thinking: some of his dots lift off and circle him.
  float go = smoothstep(.0, 1., w.y * 1.5 - id.y * .5) * step(id.x, .26), turn = t * (.6 + .5 * id.z) + fract(id.y * 13.7 + id.z * 3.1) * 6.283;
  vec3 ring = vec3(cos(turn) * (330. + 110. * fract(id.y * 17.3)), 40. + (fract(id.x * 91.7) - .5) * 600. + 60. * sin(turn * 2. + id.y * 6.), sin(turn) * (330. + 110. * fract(id.y * 17.3)));
  p = mix(p, ring, go); glow += go * .9;
  vec2 d = p.xy - poke.xy; float f = exp(-dot(d, d) / 5200.) * poke.z; p.xy += normalize(d + .01) * f * 46.; p.z += f * 60. * (id.z - .3); glow += f * .5;
  p = gathered(p, id, 620.);
  vec4 m = modelViewMatrix * vec4(p, 1.); vec3 N = normalize(normalMatrix * nor), V = normalize(-m.xyz);
  float see = dot(N, V), light = .62 + .56 * max(dot(N, normalize(vec3(-.5, .55, .67))), 0.), lit = tone * light, rim = pow(1. - max(see, 0.), 3.);
  a = mix(smoothstep(.0, .24, see), .9, max(go, 1. - smoothstep(.6, 1., gather))) * mix(1., seen, 1. - go) * mix(1., .62, w.z * (1. - hit));
  c = mix(vec3(.30, .46, .98), vec3(1.), smoothstep(.34, .86, lit)) * (.26 + .84 * lit);
  c = dyed(c, dye, .30 + .80 * lit); c = mix(c, tint, clamp(glow * .75 + rim * .45 * amount, 0., .92));
  // Before something light he is drawn as in ink: the darker a place, the more of it there is. There are a few dots fewer there, so they are larger.
  a *= min(1., mix(mix(.45 + .7 * lit, 1., .6 * other(dye)), clamp(1.55 - 1.05 * lit, .42, 1.), dense) + glow) * there(dye);
  gl_PointSize = dotSize(mix(2.85 + .70 * tone, 3.1 / max(tone, .5), dense) * more.w * fill * (1. + .5 * min(glow, 1.)), m); gl_Position = a < .015 ? NOWHERE : projectionMatrix * m;
}
// ---- fragment ----
#use dots-fragment
