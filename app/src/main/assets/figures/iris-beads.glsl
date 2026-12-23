#use iris-shape
attribute float end, a; vec3 place() { float k = swept(a), sound = .5 + .5 * sin(a * 5. + t * 3.1) * sin(a * 3. - t * 2.3);
  float r = open + 1.06 + end * (.10 + .05 * step(.9, mod(a * 96. / 6.28318 + .5, 8.) / 8. + .11) + w.x * level * sound * .30 + w.z * k * .30 + w.w * level * .16 * (.5 + .5 * sin(a * 9. + t * 7.)) + w.y * .10 * (.5 + .5 * sin(a * 4. - t * 4.)));
  return vec3(cos(a) * r, sin(a) * r, .02 + .12 * end); }
uniform float pixel; void main() {
  vec4 m = modelViewMatrix * vec4(place(), 1.); gl_PointSize = .034 / (pixel * -m.z); gl_Position = projectionMatrix * m;
}
// ---- fragment ----
uniform vec3 tint; uniform float amount; void main() { if (length(gl_PointCoord - .5) > .5) discard;
  gl_FragColor = vec4(mix(vec3(.30, .27, .33), tint * .72, amount * .75), .85); }
