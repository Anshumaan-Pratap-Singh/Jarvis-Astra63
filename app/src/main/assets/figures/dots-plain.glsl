varying vec3 c; varying float a; void main() { float r = length(gl_PointCoord - .5); if (r > .5) discard; gl_FragColor = vec4(c, a * (1. - smoothstep(.36, .5, r))); }
