#use iris-shape
attribute vec4 dye; varying vec4 other; attribute float end, a; vec3 place() { float k = swept(a), sound = .5 + .5 * sin(a * 5. + t * 3.1) * sin(a * 3. - t * 2.3);
  float r = open + 1.06 + end * (.10 + .05 * step(.9, mod(a * 96. / 6.28318 + .5, 8.) / 8. + .11) + w.x * level * sound * .30 + w.z * k * .30 + w.w * level * .16 * (.5 + .5 * sin(a * 9. + t * 7.)) + w.y * .10 * (.5 + .5 * sin(a * 4. - t * 4.)));
  return vec3(cos(a) * r, sin(a) * r, .02 + .12 * end); }
uniform float pixel; void main() {
  other = dye; vec4 m = modelViewMatrix * vec4(place(), 1.); gl_PointSize = .034 / (pixel * -m.z); gl_Position = projectionMatrix * m;
}
// ---- fragment ----
varying vec4 other; uniform vec3 tint; uniform float amount, brighter, clearer; void main() { if (length(gl_PointCoord - .5) > .5) discard;
  gl_FragColor = vec4(mix(mix(vec3(.30, .27, .33), other.rgb * .85, max(other.a * 255. - 1., 0.) / 254.), tint * .72, amount * .75) * (1. + brighter), .85 * (1. - clearer)); }
