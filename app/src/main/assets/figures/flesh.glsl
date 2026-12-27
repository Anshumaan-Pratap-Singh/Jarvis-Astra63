// What nerve cells are made of. Everything is in dp from the upper left corner of the screen, and behind is what the far ones sink into.
uniform vec3 tint, behind; uniform vec2 room; uniform vec4 w, quiet; uniform float t, ratio, amount, see; varying vec3 c; varying float a;
vec3 flesh(vec3 n, vec3 own) {
  float rim = 1. - max(n.z, 0.), shine = max(dot(n, vec3(-.3029, .5554, .8078)), 0.); shine *= shine; shine *= shine; shine *= shine; shine *= shine;
  return own * (.20 + .34 * max(dot(n, vec3(-.3980, .6965, .5970)), 0.)) + (own * .75 + .22) * rim * rim * .95 + vec3(.9, .97, 1.) * shine * shine * .3;
}
// It ends where there are words: quickly below quiet.y, and it stays faint above quiet.x.
float calm(float y) { return (1. - smoothstep(quiet.y - 46., quiet.y - 4., y)) * mix(quiet.z, 1., smoothstep(quiet.x - 22., quiet.x + 6., y)); }
void put(vec2 p, float wide, vec3 colour, float power) {
  c = mix(colour, behind, clamp((1. - power) * .86, 0., .96)); a = smoothstep(0., .10, power) * calm(p.y); gl_PointSize = max(1.2, wide * ratio);
  gl_Position = a < .015 ? vec4(2., 2., 2., 1.) : vec4(p.x / room.x * 2. - 1., 1. - p.y / room.y * 2., 0., 1.);
}
// What runs along a nerve at [d] on its way from the ball: a slow pulse at rest, a storm of them in thought, a sweep in a search, and otherwise the voice itself.
float bump(float x, float sharp) { x = fract(x) - .5; return exp(-x * x * sharp); }
float signal(float d, float luck) {
  float seek = d - (sin(t * 2.1) * .5 + .5) * 1.1;
  return bump(d * .6 - t * .16 + luck, 300.) * .7 * (1. - w.x - w.w) + w.y * bump(d * 1.1 - t * (.55 + .5 * luck) + luck * 7., 90.) * 1.5 + w.z * exp(-seek * seek * 50.) * 1.8 + said(d) * w.w * 1.9 + said(1. - d) * w.x * 1.7;
}
