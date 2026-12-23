#use dots
attribute vec3 position;
uniform float chant, near, floor_; varying vec3 c; varying float a; void main() { float burst = max(chant, w.y), rays = 110., near_ = floor(position.y * rays / 6.28318 + .5) * 6.28318 / rays, q = position.x, len = 26.5 + 2.2 * sin(near_ * 7.) + 1.6 * sin(near_ * 23. + t * .8) + (level * chant * 2.2 + burst * 1.2), r = 8. + sqrt(q) * (len - 8.), ang = mix(position.y, near_, .85 * smoothstep(19., 25., r)) + t * (.02 + .06 * w.y);
  vec3 p = vec3(sin(ang) * r, 6. + cos(ang) * r, -15. + position.z); p = gathered(p, position.xzy, 56.);
  vec4 m = modelViewMatrix * vec4(p, 1.); a = smoothstep(len + .3, len - 5., r) * .95; c = mix(vec3(1., .60, .07), vec3(1., .80, .13), smoothstep(len, 12., r)) * (.90 + .14 * burst + level * chant * .2);
  gl_PointSize = dotSize(mix(.36, .20, smoothstep(14., len, r)) * near, m); gl_Position = projectionMatrix * m;
  a *= smoothstep(floor_ + .005, floor_ + .11, gl_Position.y / gl_Position.w); }
// ---- fragment ----
#use dots-fragment
