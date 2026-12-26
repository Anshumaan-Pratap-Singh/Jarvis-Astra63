attribute vec2 position;
varying vec2 q; void main() { q = position; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 0., 1.); }
// ---- fragment ----
varying vec2 q; uniform float open, clearer; void main() { float r = length(q); gl_FragColor = vec4(.12, .07, .10, .46 * (1. - clearer) * (1. - smoothstep(.55, open + 1.5, r)) * smoothstep(0., open * .8, r + .15));
}
