// Fine lines that stream past behind him and part round him, as air parts round a wing. The voice runs along them.
// Everything is in dp from the middle of the screen, and up is positive. Copy k is line k.
attribute vec2 place; varying vec4 c; varying float side;
// body: the middle of what they part round, and half its width and height. stream: how far they have come, how many there are, how far they reach up and down, and half the width of the screen.
uniform vec4 body, stream, quiet, heard[12], drops[6]; uniform vec3 ink, tone, pale, hot, touch; uniform vec2 room, gust, voice; uniform float ratio;
float luck(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
// How far above or below the middle the line is at x that started at y0. It is where the flow round a cylinder has the same value.
float past(float y0, float x) {
  vec2 q = vec2(x / body.z, y0 / body.w); float s = q.y < 0. ? -1. : 1., y = abs(q.y), x2 = q.x * q.x, least = sqrt(max(0., 1. - x2)), v = max(y, least) + .02;
  for (int i = 0; i < 5; i++) { float r = x2 + v * v, f = v * (1. - 1. / r) - y, g = 1. - 1. / r + 2. * v * v / (r * r); v = max(v - f / max(g, .05), least + .001); }
  return s * v * body.w;
}
float said(int i) { return heard[i >> 2][i & 3]; }
vec2 line(float y0, float u, out float loud) {
  float x = (u * 2. - 1.) * stream.w * 1.08, flow = stream.x, wave = 1.56 * sin(x * .013 - flow * 1.3 + y0 * .021) + 1.02 * sin(x * .021 - flow * 2.1 - y0 * .013), y = past(y0 + wave, x);
  float r = length(vec2(x, y) / body.zw), away = sqrt(x * x + 900.), q = clamp(away / (stream.w * 1.3) + max(0., r - 1.) * .35, 0., 1.) * 45.; int j = int(q); float f = fract(q), e = 1. - f;
  loud = (said(j) * e * e + said(j + 1) * (1. + 2. * f * e) + said(j + 2) * f * f) * .5 * voice.y;
  float free = smoothstep(1., 1.5, r); y += loud * sin(away * .055 - flow * 5. + y0 * .05) * 15. * free; vec2 s = body.xy + vec2(x, y), d = s - touch.xy;
  float near = dot(d, d); s.y += (exp(-near / 5200.) * touch.z * (d.y < 0. ? -34. : 34.) * (1. - abs(d.y) / 200.) + gust.y * exp(-near / 16000.) * .35) * free;
  for (int i = 0; i < 6; i++) if (drops[i].w > 0.) { vec2 a = s - drops[i].xy; float m = length(a), b = (m - drops[i].z * 430.) / 40.; s.y += a.y / max(m, 1.) * exp(-b * b - drops[i].z * 2.2) * drops[i].w * 20. * free; }
  return s;
}
void main() {
  float k = float(gl_InstanceID), part = k / (stream.y - 1.) - .5, y0 = sign(part) * pow(abs(part * 2.), 1.12) * stream.z, l, o; vec2 s = line(y0, place.x, l), next = line(y0, place.x + .006, o), n = normalize(vec2(s.y - next.y, next.x - s.x) + vec2(0., 1e-4));
  float z = luck(k), big = step(.90, luck(k + 71.)), wide = (mix(.55, 1.5, big) + l * .55) * voice.x;
  // Light sweeps along the lines, and gathers where they are pressed together over his head and under his chin.
  float r = length((s - body.xy) / body.zw), near = exp(-(r - 1.) * 2.6), x = (s.x - body.x) / stream.w, flow = stream.x, a = (x - 1.5 * sin(flow * .35 + k * .012)) / .34, b = (x + 1.5 * sin(flow * .27 + k * .017 + 2.)) / .22;
  float sweep = exp(-a * a) + .7 * exp(-b * b), run = pow(.5 + .5 * sin(x * 3. - flow * 3.2 + z * 40.), 14.) * step(.62, z), light = .16 + .75 * sweep * (.35 + .65 * z) + .55 * near + run * .9 + l * .62;
  vec3 h = mix(tone, pale, clamp(sweep * .6 + near * .5 + l * .6, 0., 1.)); h = mix(h, ink, clamp(sweep * sweep * .55 * z + run * .5 + big * .15, 0., 1.)); h = mix(h, hot, step(.945, z) * .95);
  // quiet: below the first line there are words, and above the second one. The third says how much of a line there is at all.
  float shows = quiet.z * (1. - smoothstep(.74, 1.02, abs(place.x * 2. - 1.))) * (1. - smoothstep(.80, 1., abs(part) * 2.)) * smoothstep(1., 1.045, r) * mix(.10, 1., smoothstep(quiet.x - 30., quiet.x + 22., s.y)) * mix(.35, 1., 1. - smoothstep(quiet.y - 34., quiet.y, s.y));
  float glow = min(light * (.75 + .5 * big), 1.6); c = vec4(h * max(glow, 1.), shows * min(glow, 1.)); float edge = .7 / ratio; side = place.y * (1. + edge / wide); s += n * place.y * (wide + edge); gl_Position = vec4(s / room * 2., 0., 1.);
}
// ---- fragment ----
varying vec4 c; varying float side;
void main() { gl_FragColor = vec4(c.rgb, c.a * clamp((1. - abs(side)) / fwidth(side) + .5, 0., 1.)); }
