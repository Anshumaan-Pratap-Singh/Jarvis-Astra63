#use heard
#use flesh
// The body of a cell: discs that lie on each other. at: where a disc is and how large. kind: 0 its skin, 1 what is in it, 2 the light round its nucleus, 3 the nucleus.
uniform vec3 me; attribute vec3 at; attribute float kind;
void main() {
  vec3 own = kind < .5 ? tint * .92 + .10 : kind < 1.5 ? mix(tint * .46, behind, .18) : kind < 2.5 ? tint * .85 + .16 : vec3(1., .98, .94);
  put(me.xy + at.xy * vec2(1., -1.) * me.z, at.z * 2. * me.z, own + amount * (tint * .4 + .1), see);
}
// ---- fragment ----
varying vec3 c; varying float a;
void main() { float r = length(gl_PointCoord - .5); if (r > .5) discard; gl_FragColor = vec4(c, a * (1. - smoothstep(.465, .5, r))); }
