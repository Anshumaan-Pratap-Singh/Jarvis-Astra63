#use dots
attribute vec3 position;
uniform float jaw, wide, pout, press, bite, tongue; attribute vec2 q; varying vec3 c; varying float a;
void main() { vec3 p = position; float x = p.x + 2., line = -61. - 9. * (x / 45.) * (x / 45.), top = line + jaw * 5. + wide * 4., low = line - jaw * 45. - wide * 4. + bite * 7., side = 44. * (1. + wide * .36 - pout * .34), arch = sqrt(max(0., 1. - x * x / (side * side)));
  if (q.x < .5) p.y += line; else { float tip = q.y * q.y; p.y = mix(low + min(12., (top - low) * .30) * (.5 + .5 * q.y), top - 9., tongue * tip) - abs(x) * .10;
    p.z += tongue * (1. - tongue) * tip * 60.; }
  float mid = (top + low) * .5, half_ = (top - low) * .5 * arch; a = smoothstep(half_ + .5, half_ - 2.5, abs(p.y - mid)) * step(2.5, top - low) * smoothstep(.9, 1., gather);
  vec4 m = modelViewMatrix * vec4(p, 1.); a *= smoothstep(.2, .6, normalize(normalMatrix * vec3(0., 0., 1.)).z);
  c = q.x < .5 ? mix(vec3(.20, .30, .72), vec3(.80, .87, 1.), q.y) : mix(vec3(.24, .33, .74), vec3(.52, .61, .94), q.y * (.5 + .5 * tongue));
  gl_PointSize = dotSize(q.x < .5 ? 1.75 : 2.3, m); gl_Position = projectionMatrix * m; }
// ---- fragment ----
#use dots-fragment
