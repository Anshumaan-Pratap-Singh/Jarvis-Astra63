// What he stands before: soft light right behind him that fades out to all sides, and a little more from two corners.
attribute vec2 position; varying vec2 at;
void main() { at = vec2(position.x * .5 + .5, .5 - position.y * .5); gl_Position = vec4(position, 0., 1.); }
// ---- fragment ----
// On the way from near to far it comes past mid and late. amid: his middle and his reach in dp, and whether the light is round him or falls from above.
uniform vec3 near, mid, late, far, glow; uniform vec2 room; uniform vec4 amid; varying vec2 at;
float soft(vec2 p) { return exp(-dot(p, p) * .85); }
void main() {
  vec2 p = (at * room - amid.xy) / amid.z; p.y = -p.y; float r = dot(p * vec2(1., .86), p * vec2(1., .86)), along = mix(at.y, 1. - exp(-r * .62), amid.w) * 3.;
  vec3 c = along < 1. ? mix(near, mid, along) : along < 2. ? mix(mid, late, along - 1.) : mix(late, far, along - 2.);
  c = mix(c, glow, (.16 * soft(p - vec2(.75, .95)) + .07 * soft(p + vec2(.95, -.25))) * amid.w);
  // A little noise, because the eye sees steps in soft light.
  gl_FragColor = vec4(c + (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - .5) / 170., 1.);
}
