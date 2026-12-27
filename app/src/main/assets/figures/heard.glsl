// The voice of the last second, the newest first: [q] goes from 0, which is now, to 1.
uniform vec4 heard[12];
float said(float q) { q = clamp(q, 0., 1.) * 32.; int i = int(q), j = i + 1; return mix(heard[i >> 2][i & 3], heard[j >> 2][j & 3], fract(q)); }
