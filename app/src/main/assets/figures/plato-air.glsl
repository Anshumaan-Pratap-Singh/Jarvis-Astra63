#use dots
#use dyed
attribute vec3 id; varying vec3 c; varying float a; void main() { float talk = step(id.z, .62), k = fract(t * (talk > .5 ? .42 : .07) + id.x);
  float ang = id.y * 6.283; vec3 word = vec3(-2., -72., 240.) + vec3(cos(ang) * (20. + k * 330.), sin(ang) * (8. + k * 220.) - k * 40., k * 190. * (1. - k) + sin(ang * 3. + t) * 22. * k), fall = vec3((fract(id.x * 7.13 + id.y * 3.7) - .5) * 300. * (1. + k * .8) + sin(t + id.y * 30.) * 14., -300. - k * 230. + 40. * fract(id.y * 11.3), 120. + (fract(id.y * 5.9) - .5) * 220.);
  vec3 p = mix(fall, word, talk); vec4 m = modelViewMatrix * vec4(p, 1.); a = talk > .5 ? w.w * level * (1. - k) * smoothstep(0., .1, k) * .95 : (1. - k) * smoothstep(0., .1, k) * .5;
  a *= smoothstep(.9, 1., gather); c = mix(dyed(vec3(.72, .83, 1.), dye, 1.), tint, talk * .85); gl_PointSize = dotSize(talk > .5 ? 2.2 + 2.2 * id.y : 2.3, m);
  gl_Position = projectionMatrix * m; }
// ---- fragment ----
#use dots-fragment
