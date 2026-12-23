attribute vec2 position;
varying vec3 q; void main() { gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 0., 1.); q = vec3(position / 34., gl_Position.y / gl_Position.w); }
// ---- fragment ----
uniform float gather, level, chant, floor_; uniform vec4 w; varying vec3 q; void main() { float r = length(q.xy);
  float a = smoothstep(.80, .60, r) * .62 + smoothstep(1., .55, r) * .16; gl_FragColor = vec4(mix(vec3(1., .80, .12), vec3(1., .55, .06), smoothstep(.35, .85, r)), a * smoothstep(floor_ + .005, floor_ + .16, q.z) * smoothstep(.55, 1., gather) * (.92 + .2 * level * chant) * (1. - .62 * w.y));
}
