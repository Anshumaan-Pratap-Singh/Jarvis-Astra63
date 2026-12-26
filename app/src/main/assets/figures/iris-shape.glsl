uniform float t, level, open, spin, scan, happy, low; uniform vec4 w; uniform vec3 poke;
float swept(float a) { float d = mod(a - scan + 3.14159, 6.28318) - 3.14159; return exp(-d * d * 5.); }
vec3 shape(float s, float a, vec4 h, out float lit) {
  float side = h.x > .5 ? 1. : -1., k = swept(a);
  a += spin * side * (.4 + .6 * h.x);
  float tufts = 74., tuft = (floor(a * tufts / 6.28318) + .5) * 6.28318 / tufts;
  a += (tuft - a) * s * .42;
  float rise = mix(.04, 1.22, h.x * h.x * .55 + h.x * .45) * (1. + .07 * sin(t * .9 + h.y * 6.28));
  float len = (.56 + .5 * h.y) * mix(1.06, .74, h.x);
  // Listening: the fibres stand up towards the voice, and the sound runs round the ring.
  float sound = .5 + .5 * sin(a * 5. + t * 3.1) * sin(a * 3. - t * 2.3);
  rise += w.x * (.18 + .34 * level * sound); len *= 1. + w.x * (level * (.06 + .36 * sound) - .08);
  // Thinking: two layers wind up against each other.
  a += w.y * side * s * (1.15 + .35 * sin(t * 1.4)); len *= 1. - .10 * w.y;
  // Searching: a beam goes round, and the rest lies low.
  rise *= 1. - .45 * w.z * (1. - k); len *= 1. - .30 * w.z + w.z * k * 1.0;
  // Speaking: rings run out from the pupil.
  float ring = sin(s * 5.5 - t * 9. + h.y * .8) * level * w.w; len *= 1. + .16 * level * w.w;
  lit = k * w.z + max(ring, 0.) * .55 + w.x * level * sound * .22;
  a += s * s * (.085 * sin(t * .8 + a * 3. + h.z * 6.28) + .05 * sin(t * 1.7 + h.w * 6.28)) * (1. - .5 * w.y);
  float e = rise * (1. - .42 * s) + ring * .22;
  vec3 p = vec3(vec2(cos(a), sin(a)) * (open + len * s * cos(e)), len * s * sin(e) + ring * .06 * s);
  // An eye smiles by drawing up its lower edge, and is sad or cross with its upper one down.
  p.y += happy * smoothstep(.35, -.75, p.y) * (.62 - .34 * p.x * p.x) - low * smoothstep(-.25, .85, p.y) * (.50 - .22 * p.x * p.x);
  // A finger parts them.
  vec2 d = p.xy - poke.xy; float f = exp(-dot(d, d) * 11.) * poke.z * s;
  p.xy += normalize(d + .0001) * f * .30; p.z -= f * .34;
  return p;
}
