#use dots
#use dyed
attribute vec3 position;
uniform float jaw, wide, pout, press, bite, tongue; uniform vec3 mold; attribute vec2 q; varying vec3 c; varying float a;
void main() { vec3 p = position; float x = p.x + 2., line = -61. - mold.y * (x / 45.) * (x / 45.), top = line + jaw * 5. + wide * 4., low = line - jaw * 45. - wide * 4. + bite * 7., side = 44. * (1. + wide * .36 - pout * .34), arch = sqrt(max(0., 1. - x * x / (side * side)));
  if (q.x < .5) p.y += line; else { float tip = q.y * q.y; p.y = mix(low + min(15., (top - low) * .36) * q.y, top - 9., tongue * tip) - x * x * .005;
    p.z += tongue * (1. - tongue) * tip * 60.; }
  float mid = (top + low) * .5, half_ = (top - low) * .5 * arch; a = smoothstep(half_ + .5, half_ - 2.5, abs(p.y - mid)) * step(2.5, top - low) * smoothstep(.9, 1., gather);
  // Teeth are of the same stone as his face, in the shade of the lip and going back into the dark at the corners.
  float light = q.x < .5 ? q.y * mix(.55, 1., smoothstep(0., 5., top - p.y)) * (1. - .45 * pout) : .12 + q.y * (.36 + .30 * tongue);
  p.x = (x / mold.z - 2.) / mold.x; vec4 m = modelViewMatrix * vec4(p, 1.); a *= (.10 + .90 * light) * smoothstep(.2, .6, normalize(normalMatrix * vec3(0., 0., 1.)).z);
  c = dyed(mix(vec3(.46, .60, 1.), vec3(1.), light), dye, .45 + .65 * light); a *= there(dye);
  gl_PointSize = dotSize(q.x < .5 ? 1.6 + .6 * light : 2., m); gl_Position = projectionMatrix * m; }
// ---- fragment ----
#use dots-fragment
