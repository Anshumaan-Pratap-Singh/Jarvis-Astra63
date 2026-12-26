// The colour that the owner asked for. In [dye] each dot has it, and last how much of it: 0 means that the dot is gone, 1 / 255 that it keeps its [own] colour, and 1 that it has only the other one. [light] is how much light falls on it.
attribute vec4 dye; uniform float dense, nosed, eared;
// How much of a dot is not its own colour.
float other(vec4 dye) { return max(dye.a * 255. - 1., 0.) / 254.; }
vec3 dyed(vec3 own, vec4 dye, float light) { return mix(own, min(dye.rgb * light, 1.), other(dye)); }
float there(vec4 dye) { return step(.002, dye.a); }
