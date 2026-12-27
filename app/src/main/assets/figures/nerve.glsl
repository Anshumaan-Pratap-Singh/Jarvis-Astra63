#use heard
#use flesh
// The arms of a cell, or a fine web of threads. They fade where they reach the cell, because one can see through the ball. at: the middle of the arm here in its own units, side: from there to its edge, e: how far this dot is on that way, way: how far from the cell, thick: how wide the dot is.
uniform vec3 me; uniform vec4 pose; uniform float be, sways; attribute vec3 at, side; attribute float e, way, luck, thick;
vec3 posed(vec3 p) { p = vec3(pose.x * p.x - pose.y * p.y, pose.y * p.x + pose.x * p.y, p.z); return vec3(pose.z * p.x + pose.w * p.z, p.y, pose.z * p.z - pose.w * p.x); }
void main() {
  float far = max(0., length(at) - .8); vec3 m = at + vec3(sin(t * .9 + at.y * 3. + luck * 9.), sin(t * .8 + at.x * 3. + luck * 5.), 0.) * sways * far;
  m = posed(m * mix(.36, 1., be)); vec3 out_ = posed(side) * be; float long_ = max(length(out_.xy), 1e-5); vec3 n = vec3(out_.xy / long_ * e, sqrt(max(0., 1. - e * e)));
  float run = min(signal(way * .5, luck), 1.15) * amount; put(me.xy + (m.xy + out_.xy * e) * vec2(1., -1.) * me.z, thick * me.z * be, flesh(n, tint) + (tint * .8 + .22) * run, see * smoothstep(.84, 1.02, length(m.xy)));
}
// ---- fragment ----
#use dots-plain
