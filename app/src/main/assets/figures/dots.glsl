uniform float t, level, gather, pixel, ratio, amount, beam; uniform vec4 w; uniform vec3 poke, tint;
float dotSize(float wide, vec4 m) { return max(1.1, wide * length(modelViewMatrix[0].xyz) / (pixel * -m.z) * ratio); }
vec3 gathered(vec3 p, vec3 id, float spread) { float k = clamp(gather * 1.5 - id.x * .5, 0., 1.); k = k * k * (3. - 2. * k); float a = id.y * 6.283 + (1. - k) * 2.2, r = spread * (.55 + id.z); vec3 far = vec3(cos(a) * r, (id.x - .5) * spread * 2.4, sin(a) * r); return mix(far, p, k); }
// What nobody can see costs nothing when it is put outside the picture.
const vec4 NOWHERE = vec4(2., 2., 2., 1.);
