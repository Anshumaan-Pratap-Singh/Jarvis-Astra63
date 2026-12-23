uniform float jaw, smile, pout; attribute vec3 at, drop, draw, purse; varying vec3 q; varying float up;
void main() { vec3 position = at / 100.; q = position; gl_Position = projectionMatrix * modelViewMatrix * vec4(position + (drop * jaw + draw * smile + purse * pout) * 4., 1.);
  up = gl_Position.y / gl_Position.w; }
// ---- fragment ----
uniform float floor_, gather; varying vec3 q; varying float up; void main() { vec3 c = mix(vec3(.80, .78, .76), vec3(.84, .61, .45), smoothstep(-10.5, -8.5, q.y));
  c = mix(c, vec3(.42, .26, .07), smoothstep(5.5, 7., q.y)); float side = normalize(cross(dFdx(q), dFdy(q))).z;
  gl_FragColor = vec4(c * (.62 + .38 * abs(side)), smoothstep(floor_ + .005, floor_ + .11, up) * smoothstep(.85, 1., gather));
}
