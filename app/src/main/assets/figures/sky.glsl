// The background that he stands before: light from the upper left, and a glow from below.
attribute vec2 position; varying vec2 at;
void main() { at = vec2(position.x * .5 + .5, .5 - position.y * .5); gl_Position = vec4(position, 0., 1.); }
// ---- fragment ----
// On the way from near to far it comes past mid and late.
uniform vec3 near, mid, late, far, glow; uniform vec2 room; varying vec2 at;
void main() {
  vec2 way = vec2(room.x * .5, room.y); float along = clamp(dot((at - vec2(.25, 0.)) * room, way) / dot(way, way), 0., 1.); along *= 3.; vec3 c = along < 1. ? mix(near, mid, along) : along < 2. ? mix(mid, late, along - 1.) : mix(late, far, along - 2.);
  float upper = length((at - vec2(.34, .22)) / vec2(.9, .6)), lower = length((at - vec2(.5, .97)) / vec2(.4, .19));
  c = mix(c, near, 1. - min(upper / .75, 1.)); c = mix(c, glow, .34 * (1. - min(lower, 1.)));
  // A little noise, because the eye sees steps in soft light.
  gl_FragColor = vec4(c + (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - .5) / 255., 1.);
}
