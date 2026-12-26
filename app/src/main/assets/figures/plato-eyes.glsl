#use dots
#use dyed
attribute vec3 position;
uniform float lid, wink; uniform vec2 gaze; uniform vec3 mold; attribute vec2 e; varying vec3 c; varying float a; void main() {
  vec3 p = position; p.xy += gaze * vec2(13., 5.5); p.z -= dot(gaze, gaze) * 3.; float y = p.y - (e.x < .5 ? 86. : 90.), x = p.x - (e.x < .5 ? -72. : 76.), arch = sqrt(max(0., 1. - x * x / 1764.));
  a = e.y * smoothstep(.85, 1., gather) * smoothstep(-1.5, 1.5, (12.5 - 25. * max(lid, e.x < .5 ? -wink : wink)) * arch - y) * smoothstep(-1.5, 1.5, y + 13. * arch);
  p.x /= mold.x; vec4 m = modelViewMatrix * vec4(p, 1.); a *= smoothstep(.15, .5, normalize(normalMatrix * vec3(0., 0., 1.)).z);
  c = mix(vec3(1., .70, .46), mix(tint, vec3(1.), .25), amount) * (1. + .3 * level); c = dyed(c, dye, 1.1 + .3 * level); a *= there(dye); gl_PointSize = dotSize(3.1, m);
  gl_Position = projectionMatrix * m; }
// ---- fragment ----
#use dots-fragment
