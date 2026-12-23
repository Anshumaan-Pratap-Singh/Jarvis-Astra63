#use dots
#use dyed
attribute vec3 position;
uniform float floor_, near; varying vec3 c; varying float a; void main() { float q = position.y * position.y, ang = position.x * 6.28318, y = -12. - q * 17., s = smoothstep(-13., -22., y), rx = mix(7.5, 21., s * s * .35 + s * .65), rz = mix(7.5, 10.5, s);
  vec3 n = normalize(vec3(sin(ang) * rz, .35 + s * .6, cos(ang) * rx)), p = vec3(sin(ang) * rx, y - .012 * pow(abs(sin(ang) * rx), 2.) * s, cos(ang) * rz);
  float go = fract(position.z + t * .05); p += n * (sin(t * .8 + position.z * 30.) * .15 + q * go * 2.6);
  p.y -= q * go * 5.; p = gathered(p, position, 50.); vec4 m = modelViewMatrix * vec4(p, 1.);
  vec3 N = normalize(normalMatrix * n); float see = N.z, d = max(dot(N, normalize(vec3(-.5, .56, .66))), 0.);
  // None of it lies on his beard.
  float bare = smoothstep(0., 1.5, abs(p.x) - 8.5 - (p.y + 12.) * .65);
  a = bare * smoothstep(.05, .35, see) * (1. - q) * (1. - .7 * go * q) * smoothstep(1., .80, fract(position.z * 7.3) * q + q * .3) * .9;
  c = mix(vec3(.40, .20, .10), vec3(1., .74, .40), .15 + .85 * d); c = dyed(c, dye, .30 + .75 * d); a *= there(dye); gl_PointSize = dotSize(.24 * near, m);
  gl_Position = projectionMatrix * m; a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w);
}
// ---- fragment ----
#use dots-fragment
