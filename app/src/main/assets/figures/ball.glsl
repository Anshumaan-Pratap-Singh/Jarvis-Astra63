#use dots
#use dyed
#use heard
// The ball of dots that each of them is. It waves, turns and beats with what it does.
// act: how far it bursts, twists, bristles and sags. moves: how high and how quick its waves are, and how finely it ripples. up and low: its colours in the light and in the shade, from the top down.
uniform vec4 act; uniform vec3 moves, up0, up1, up2, low0, low1, low2, hot; uniform float spin, fill, solid, dimmed, see, load, chant; attribute vec3 at, id; varying vec3 c; varying float a;
vec3 swung(vec3 p, float a) { float c_ = cos(a), s = sin(a); return vec3(p.x * c_ + p.z * s, p.y, p.z * c_ - p.x * s); }
void main() {
  vec3 u = at, p = at; float glow = 0.;
  // While it thinks it comes apart into slabs that turn against each other.
  if (w.y > .002) {
    float y = (at.y * .5 + .5) * 7., b = min(floor(y), 6.), q = (b + .5 + (y - b - .5) * (1. - .46 * w.y)) / 7. * 2. - 1., r = mix(1., sqrt(max(0., 1. - q * q)) / max(sqrt(max(0., 1. - at.y * at.y)), .02), w.y) * (1. + w.y * .13 * sin(b * 2.3 + t * 1.7));
    p = swung(vec3(at.x * r, mix(at.y, q, w.y), at.z * r), spin * (mod(b, 2.) * 2. - 1.) * (1. + step(1.5, mod(b, 3.)))); u = normalize(p); glow = w.y * .22 * (.5 + .5 * sin(b * 2.3 + t * 1.7));
  }
  // While it searches it leafs through itself: it comes apart into pages from pole to pole, and they swing out one after the other.
  if (w.z > .002) {
    float turn_ = atan(p.x, p.z), page = (floor(turn_ * 1.90986) + .5) / 1.90986, d_ = mod(page * 2. - t * 3. + 3.14159, 6.28318) - 3.14159, open_ = exp(-d_ * d_ * 1.6) * w.z;
    p = swung(p, (page - turn_) * .30 * w.z); u = normalize(p); p.xz *= 1. + open_ * .34; glow += open_ * .55;
  }
  vec3 n = u; float front = acos(clamp(u.z, -1., 1.)) / 3.14159, quick = t * moves.y, fine = moves.z;
  // At rest it breathes in long waves, and it holds still to listen.
  float sea = sin(u.x * 2.4 * fine + quick * 1.1) * cos(u.y * 3.1 * fine - quick * .8) + .6 * sin((u.z + u.y) * 2.7 * fine + quick * .65) + .35 * sin((u.x - u.z) * 5.3 * fine - quick * 1.4);
  // The owner's voice runs in from the rim, and its own runs out over it from the front.
  float in_ = said(1. - front * 2.) * step(front, .5) * w.x, away = said(front * 1.15) * w.w, o = moves.x * sea * (1. - .8 * w.x) * (1. - .6 * w.y);
  o += in_ * .17 + away * (.30 - .16 * front) + w.w * level * .085 * sin(u.x * 6. * fine + t * 5.) * sin(u.y * 7. * fine - t * 6.); glow += in_ * .75 + away * .55;
  // Meanwhile a line of light combs through it.
  float comb = (dot(p, vec3(.33, .92, .2)) - beam) / .075, hit = exp(-comb * comb) * w.z; o += hit * .06; glow += hit * 1.1;
  // While it chants it is a lotus with two rows of petals, which open with every sound.
  if (chant > .002) { float round_ = atan(u.y, u.x) + t * .12, inner = 1. - smoothstep(.24, .30, front), leaf = abs(cos(round_ * 4. + inner * 1.5708)), side = smoothstep(.02, .16, front) * (1. - smoothstep(.52, .62, front)); o += chant * side * (leaf * .36 - .15 + inner * .10) * (.75 + level * .6); glow += chant * side * (.10 + level * .35) * leaf * leaf; }
  o += act.z * .42 * pow(.5 + .5 * sin(u.x * 8. + t * 9.) * sin(u.y * 9. - t * 7.) * sin(u.z * 8. + t * 6.), 2.6); glow += act.z * .25;
  p += n * o + u * act.x * (.12 + id.z * id.z * 1.25);
  p.xz *= 1. - act.w * (.62 * smoothstep(-.5, 1.05, p.y) - .10); p.y += act.w * (.22 * smoothstep(.1, 1., p.y) - .12); p = swung(p, p.y * act.y);
  // Some of the dots lift off and circle it.
  float go = smoothstep(0., 1., w.y * 1.6 - id.y * .6) * step(.87, fract(id.z * 7.31)), turn = quick * 1.4 * (.55 + .5 * fract(id.y * 5.7)) + id.y * 43.98, r = 1.24 + .26 * fract(id.x * 17.3);
  p = mix(p, vec3(cos(turn) * r, sin(turn * 2. + id.x * 6.) * .03 + .16 * cos(turn) + (fract(id.x * 91.7) - .5) * .05, sin(turn) * r), go); glow += go * .7;
  // While it loads, a bright ring climbs it over and over. Before the ring its dots come loose, and at the ring they fall into place. What is solid under them stays.
  float q = fract((u.y * .5 + .5) * .62 - t * .36 + id.y * .05), off_ = (1. - smoothstep(.22, .50, q)) * smoothstep(0., .15, q) * load * step(solid, .5), whirl = off_ * (.9 + 1.3 * id.x), edge = min(q, 1. - q) / .05;
  p = swung(p * (1. + off_ * (.10 + .62 * id.z * id.z)), whirl); p.y += off_ * .16 * id.x; glow += exp(-edge * edge) * .8 * load + off_ * .25;
  // Under a finger it gives way, and a ring runs round it.
  vec2 d = p.xy - poke.xy; float near = length(d), press = exp(-near * near / .045) * poke.z * step(-.1, p.z), ring = (near - .40) / .11; ring = exp(-ring * ring) * poke.z * step(0., p.z);
  p.z -= press * .62; p.xy += d / max(near, .01) * press * .10; p += n * ring * .09; glow += ring * .25;
  p = gathered(p, id, 1.5);
  vec4 m = modelViewMatrix * vec4(p, 1.); vec3 N = normalize(normalMatrix * n); float faces = dot(N, normalize(-m.xyz)), lit = dot(N, normalize(vec3(-.50, .62, .60))), loose = max(max(go, min(1., off_ * 3.)), max(min(1., act.x * 2.5), 1. - smoothstep(.6, 1., gather)));
  float h = clamp(u.y * .5 + .5, 0., 1.) * 2., x = smoothstep(-.35, .92, lit); vec3 up = h > 1. ? mix(up1, up0, h - 1.) : mix(up2, up1, h), low = h > 1. ? mix(low1, low0, h - 1.) : mix(low2, low1, h);
  // Its nucleus shines through the dots.
  vec2 off = p.xy - vec2(.13, .10); float core = exp(-dot(off, off) * 9.) * step(0., p.z) * (.55 + level * .9 + w.y * .25 * (1. + sin(t * 5.)));
  // First where it is solid, so that nothing behind it shows through the gaps.
  if (solid > .5) {
    c = dyed(low * .42, dye, .30) + up1 * core * .55; a = see * there(dye) * (1. - loose) * smoothstep(.12, .55, faces); m.z -= .05 * length(modelViewMatrix[0].xyz);
    gl_PointSize = dotSize(fill * (4.2 + chant * 3.), m); gl_Position = a < .015 ? NOWHERE : projectionMatrix * m; return;
  }
  float rim = 1. - clamp(faces, 0., 1.); vec3 v = dyed(mix(low, up, x), dye, .42 + .72 * x) + mix(up, vec3(1.), .3) * rim * rim * rim * .35; v = mix(v, hot, clamp(glow + core * .62, 0., .88)); c = v * (1. - dimmed * .5);
  a = see * there(dye) * mix(smoothstep(-.02, .22, faces), 1., loose);
  gl_PointSize = dotSize(fill * (.80 + .26 * x + .45 * min(glow, 1.)) * (1. - .25 * loose), m); gl_Position = a < .015 ? NOWHERE : projectionMatrix * m;
}
// ---- fragment ----
#use dots-fragment
