#use heard
#use flesh
// The light round a cell.
uniform vec3 me; attribute vec3 at;
void main() { put(me.xy, me.z * 2., tint, 1.); a = (.30 + .40 * amount) * see * see * calm(me.y); }
// ---- fragment ----
varying vec3 c; varying float a;
void main() { float r = length(gl_PointCoord - .5) * 2.; if (r > 1.) discard; gl_FragColor = vec4(c, a * (1. - smoothstep(0., 1., r))); }
