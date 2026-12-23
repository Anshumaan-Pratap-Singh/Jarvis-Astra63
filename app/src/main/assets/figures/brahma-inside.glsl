// Nothing of this is ever seen. It only keeps the dots at the back of his head, and his halo, from showing between those of his face.
uniform float jaw, smile, pout; attribute vec3 at, drop, draw, purse; varying float up;
void main() { gl_Position = projectionMatrix * modelViewMatrix * vec4(at / 100. - vec3(0., 0., .45) + (drop * jaw + draw * smile + purse * pout) * 4., 1.); up = gl_Position.y / gl_Position.w; }
// ---- fragment ----
uniform float floor_, gather; varying float up; void main() { if (gather < .95 || up < floor_ + .05) discard; gl_FragColor = vec4(0.); }
