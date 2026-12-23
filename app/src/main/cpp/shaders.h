// Every shader of the characters, once more for the processor. The originals are in assets/figures, and both must show the same.
#pragma once
#include "glsl.h"

/** The numbers that a shader shares for all its dots. */
enum Dial {
  U_t, U_level, U_gather, U_pixel, U_ratio, U_amount, U_beam, U_w, U_poke, U_tint, U_jaw, U_pout, U_smile, U_press, U_bite, U_fill, U_brow, U_own, U_chant, U_near,
  U_floor_, U_veda, U_lid, U_wink, U_fine, U_gaze, U_tongue, U_wide, U_frown, U_open, U_spin, U_scan, U_happy, U_low, U_strength, U_far, U_glow, U_room, U_me, U_there,
  U_at, U_see, DIALS, M_view = DIALS, M_lens, M_normal
};
static const char* const NAMES[] = {
  "t", "level", "gather", "pixel", "ratio", "amount", "beam", "w", "poke", "tint", "jaw", "pout", "smile", "press", "bite", "fill", "brow", "own", "chant", "near",
  "floor_", "veda", "lid", "wink", "fine", "gaze", "tongue", "wide", "frown", "open", "spin", "scan", "happy", "low", "strength", "far", "glow", "room", "me", "there",
  "at", "see", "modelViewMatrix", "projectionMatrix", "normalMatrix"
};
struct Uniforms { float u[DIALS][4] = {}, view[16] = {}, lens[16] = {}, normal[9] = {}; };

#define u1(name) ((F)U.u[U_##name][0])
#define u2(name) vec2{(F)U.u[U_##name][0], (F)U.u[U_##name][1]}
#define u3(name) vec3{(F)U.u[U_##name][0], (F)U.u[U_##name][1], (F)U.u[U_##name][2]}
#define u4(name) vec4{(F)U.u[U_##name][0], (F)U.u[U_##name][1], (F)U.u[U_##name][2], (F)U.u[U_##name][3]}

/** What a shader makes of eight dots: where they are before the eye, how wide they are, their colour and how much covers. */
struct Dots { vec3 m; F wide, a; vec3 c; I flat = (I)0; };

/** Gives a shader the numbers of eight dots. */
struct Given { const float* const* from; int at; F operator()(int k) const { return load(from[k] + at); } vec3 three(int k) const { return {(*this)(k), (*this)(k + 1), (*this)(k + 2)}; } };

INL vec3 seen(const Uniforms& U, vec3 p) {
  const float* m = U.view; return {m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12], m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13], m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14]};
}
INL vec3 faced(const Uniforms& U, vec3 n) {
  const float* m = U.normal; return normalize(vec3{m[0] * n.x + m[3] * n.y + m[6] * n.z, m[1] * n.x + m[4] * n.y + m[7] * n.z, m[2] * n.x + m[5] * n.y + m[8] * n.z});
}
INL F high(const Uniforms& U, vec3 m) { return U.lens[5] * m.y / -m.z; }
INL float scale(const Uniforms& U) { return std::sqrt(U.view[0] * U.view[0] + U.view[1] * U.view[1] + U.view[2] * U.view[2]); }
INL F dotSize(const Uniforms& U, F wide, vec3 m) { return max((F)1.1f, wide * scale(U) / (U.u[U_pixel][0] * -m.z) * U.u[U_ratio][0]); }
INL vec3 gathered(const Uniforms& U, vec3 p, vec3 id, float spread) {
  float gather = U.u[U_gather][0]; if (gather >= 1.f) return p;
  F k = clamp(gather * 1.5f - id.x * .5f, 0.f, 1.f); k = k * k * (3.f - 2.f * k); F a = id.y * 6.283f + (1.f - k) * 2.2f, r = spread * (.55f + id.z);
  return mix(vec3{cos(a) * r, (id.x - .5f) * spread * 2.4f, sin(a) * r}, p, k);
}
INL F rises(const Uniforms& U, F y, float by) { float f = U.u[U_floor_][0]; return smoothstep(f + .005f, f + by, y); }

// ---- Brahma ----

INL vec3 paint(const Uniforms& U, vec3 col, F part, vec3 N, vec3 V, F ao, F id) {
  const float k = 1.f / std::sqrt(.5f * .5f + .56f * .56f + .66f * .66f); const vec3 L = rgb(-.50f * k, .56f * k, .66f * k);
  vec3 base = {pow(col.x, 2.2f), pow(col.y, 2.2f), pow(col.z, 2.2f)}, H = normalize(L + V);
  F nl = dot(N, L), nv = max(dot(N, V), 0.f), nh = max(dot(N, H), 0.f), d = max(nl, 0.f), open = smoothstep(.02f, .42f, ao), up = N.y * .5f + .5f, e1 = 1.f - nv, edge = e1 * e1 * e1 * max(0.f, .35f + .65f * up);
  vec3 sky = mix(rgb(.16f, .075f, .070f), rgb(.46f, .41f, .42f), up) * ao, fill = rgb(.34f, .24f, .22f) * (max(N.x * .7809f + N.y * .0521f + N.z * .6247f, 0.f) * ao), c = rgb(0.f, 0.f, 0.f);
  I gold = part > 3.5f & part < 4.5f, gem = part > 4.5f & part < 5.5f, hair = (part > 1.5f & part < 3.5f) | (part > 6.5f & part < 7.5f), skin = ~(gold | gem | hair);
  if (any(gold)) {
    vec3 R = N * (2.f * dot(N, V)) - V; F box = smoothstep(.62f, .93f, dot(R, L)), strip = smoothstep(.90f, .985f, R.x * .8660f + R.y * .2381f + R.z * .4546f), room = smoothstep(-.25f, .95f, R.y);
    vec3 g = base * 1.25f * (mix(rgb(.05f, .025f, .015f), rgb(.95f, .80f, .62f), room * room) * mix(.35f, 1.f, ao) + rgb(3.1f, 2.8f, 2.3f) * (box * open) + rgb(1.5f, 1.1f, .8f) * (strip * ao) + (F)(.22f * d)) + base * rgb(1.4f, 1.f, .5f) * (edge * ao);
    g += rgb(1.4f, 1.2f, .8f) * (pow(.5f + .5f * sin(u1(t) * 1.7f + id * 191.f), 60.f) * box); c = pick(gold, g, c);
  }
  if (any(gem)) c = pick(gem, base * (.5f * d + .8f * ao) + rgb(1.f, 1.f, 1.f) * (pow(nh, 40.f) * 1.1f * open) + base * 2.2f * ((max(-nl, 0.f) + .35f * e1) * (max(-nl, 0.f) + .35f * e1)), c);
  if (any(hair)) {
    F soft = clamp((nl + .45f) / 1.45f, 0.f, 1.f);
    c = pick(hair, base * (sky * 1.15f + rgb(1.42f, 1.34f, 1.22f) * (soft * soft * mix(.25f, 1.f, open)) + fill * .8f) + rgb(1.f, .72f, .36f) * (edge * .50f * ao), c);
  }
  if (any(skin)) {
    vec3 wrap = {clamp((nl + .34f) / 1.34f, 0.f, 1.f), clamp((nl + .16f) / 1.16f, 0.f, 1.f), clamp((nl + .10f) / 1.10f, 0.f, 1.f)};
    c = pick(skin, base * (sky * 1.05f + rgb(1.62f, 1.50f, 1.38f) * wrap * mix(rgb(.42f, .22f, .18f), rgb(1.f, 1.f, 1.f), open) + fill) +
      rgb(1.f, .93f, .85f) * ((pow(nh, 24.f) * .085f + pow(nh, 90.f) * .06f) * open * (step(part, 1.5f) + 2.2f * step(13.5f, part))) + rgb(1.f, .58f, .26f) * (edge * .32f * ao), c);
  }
  return c;
}
INL F film(F c) { c *= 1.05f; c = c * (2.51f * c + .03f) / (c * (2.43f * c + .59f) + .14f); return pow(clamp(c, 0.f, 1.f), .45454545f); }

// at 0, kind 3, depth 4, shade 5, id 6, nor 7, col 10, g0 13, g1 17, g2 21, g3 25, g4 29
static Dots brahma_dots(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0) / 100.f, nor = in.three(7); F part = in(3); o.m = rgb(0.f, 0.f, -1.f); o.a = 0.f; o.wide = 0.f; o.c = rgb(0.f, 0.f, 0.f);
  F seen_ = pick((part > 10.5f) | (part > 5.5f & part < 6.5f & abs(position.x) < 5.5f & position.y < .72f), (F)0.f, (F)1.f);
  vec3 N = faced(U, nor); if (all((N.z < -.22f) | (seen_ < .5f))) return o;
  F ao = in(5), id = in(6), glow = 0.f, beard = step(1.5f, part) * step(part, 2.5f), hair = step(6.5f, part) * step(part, 7.5f), t = u1(t), level = u1(level); vec4 w = u4(w);
  vec3 p = position + in.three(13) * (4.00f * u1(jaw)) + in.three(19) * (0.80f * 1.5f * u1(brow)) + in.three(22) * (1.60f * u1(smile)) + in.three(25) * (2.00f * u1(pout)) + in.three(28) * u1(press);
  F by = (position.y + 8.0f) / .75f, lower = exp(-by * by) * smoothstep(2.6f, 1.2f, abs(position.x)) * step(part, 1.5f); p.y += u1(bite) * .42f * lower; p.z -= u1(bite) * .55f * lower;
  F tip = smoothstep(-9.f, -21.f, position.y); p.x += (beard + hair) * tip * sin(t * .9f + position.y * .35f + position.x * .2f) * .22f;
  p.z += beard * tip * sin(t * .7f + position.x * .5f) * .18f;
  F wave = 0.f, in_ = 0.f;
  if (U.u[U_own][0] * U.u[U_level][0] > .002f) { F d = length(p - rgb(0.f, -7.3f, 9.f)), v = .5f + .5f * sin(d * .62f - t * 10.f); v = v * v * v; wave = v * v * exp(-d * .055f) * u1(own) * level * smoothstep(3.f, 7.f, d); }
  if (U.u[U_w][0] * U.u[U_level][0] > .002f) in_ = pow(.5f + .5f * sin(length(p.xy()) * .55f + t * 6.f), 7.f) * w.x * level;
  F calm = (1.f - smoothstep(7.f, 3.f, length(vec2{position.x, position.y + 3.f})) * step(part, 1.5f)) * (1.f - step(5.5f, part) * step(part, 6.5f)) * (1.f - step(7.5f, part));
  p += nor * (wave * .45f + in_ * .5f * calm); glow += wave * .42f * (.35f + .65f * calm) + in_ * .30f * calm;
  if (U.u[U_w][1] > .002f) { vec2 mark = {position.x, position.y - 2.2f}; F far = dot(mark, mark); glow += w.y * step(0.f, position.z) * step(part, 1.5f) * (.55f + .45f * sin(t * 1.5f)) * (1.3f * exp(-far / .30f) + .30f * exp(-far / 5.f)); }
  if (U.u[U_beam][0] < 900.f) { F h = (p.y - u1(beam)) / 1.1f, hit = exp(-h * h); p += nor * (hit * id * id * 2.4f); glow += hit * .55f; }
  if (U.u[U_poke][2] > .002f) { vec3 poke = u3(poke); vec2 e = {p.x - poke.x, p.y - poke.y}; F f = exp(-dot(e, e) / 26.f) * poke.z; vec2 n = normalize(vec2{e.x + .001f, e.y + .001f}) * (f * 1.6f * id); p.x += n.x; p.y += n.y; p.z += f * 3.4f * id * id; glow += f * .12f; }
  p = gathered(U, p, vec3{id, fract(id * 17.3f), fract(id * 5.7f)}, 46.f); o.m = seen(U, p);
  vec3 V = normalize(o.m * -1.f); vec3 lit = paint(U, in.three(10), part, N, V, ao, id) + mix(rgb(1.f, .66f, .24f), u3(veda), .7f) * glow;
  o.c = {film(lit.x), film(lit.y), film(lit.z)}; o.a = smoothstep(.0f, .16f, dot(N, V)) * seen_;
  F wide = pick(part < 1.5f, (F).176f, pick(part < 2.5f, (F).172f, pick(part < 3.5f, (F).104f, pick(part < 5.5f, (F).156f, pick(part < 6.5f, (F).080f, pick(part < 7.5f, (F).165f, (F).092f))))));
  F ex = (abs(position.x) - 3.6f) / 2.3f, ey = (position.y + .2f) / 1.6f; wide *= pick(part < 1.5f, mix(1.f, .80f, exp(-ex * ex - ey * ey)), (F)1.f);
  o.wide = dotSize(U, wide * u1(fill), o.m); o.a *= rises(U, high(U, o.m) - .05f * fract(id * 7.7f), .11f); return o;
}

static Dots brahma_eyes(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0); F lid = u1(lid), brow = u1(brow); vec2 gaze = u2(gaze); F side = position.z;
  F x = position.x, wide = pow(max(0.f, 1.f - x * x / 2.95f), .72f), outer = x * side, soft = .018f;
  F top = -.24f + .10f * outer * .5f + (.60f + .05f * brow) * wide, low = -.30f + .10f * outer * .5f - .56f * wide, edge = mix(top, low + .03f, clamp(max(lid, u1(wink) * side) * 1.06f, 0.f, 1.f));
  vec2 q = {x, mix(low - .05f, top + .06f, position.y)};
  F open = smoothstep(edge + soft, edge - soft, q.y) * smoothstep(low - soft, low + soft, q.y) * step(.0001f, wide);
  vec2 d = {q.x - gaze.x * .52f, q.y - (-.27f + gaze.y * .30f)}; F r = length(d), turn = atan(d.y, d.x), ray = .5f + .5f * sin(turn * 21.f + 2.6f * sin(turn * 5.f));
  vec3 c = mix(rgb(.93f, .90f, .85f), rgb(.80f, .58f, .50f), smoothstep(.85f, 1.68f, abs(x)));
  vec3 iris = mix(rgb(.20f, .095f, .035f), rgb(.56f, .31f, .12f), smoothstep(.24f, .56f, r) * (.45f + .55f * ray)) * (.80f + .55f * smoothstep(.35f, -.55f, d.y));
  c = mix(c, iris, smoothstep(.66f + soft, .66f - soft, r)); c = mix(c, rgb(.075f, .035f, .02f), smoothstep(.54f, .64f, r) * smoothstep(.71f, .64f, r) * .85f);
  c = mix(c, rgb(.018f, .012f, .012f), smoothstep(.29f + soft, .29f - soft, r));
  c *= mix(.42f, 1.f, smoothstep(0.f, .42f, edge - q.y)) * mix(.72f, 1.f, smoothstep(0.f, .16f, q.y - low));
  c += rgb(1.f, .97f, .90f) * (smoothstep(.135f + soft, .135f - soft, length(vec2{d.x + .21f, d.y - .23f})) * .95f + smoothstep(.07f + soft, .07f - soft, length(vec2{d.x - .22f, d.y + .24f})) * .35f);
  F over = (q.y - edge) / max(.05f, top - edge), skin = smoothstep(edge - soft, edge + soft, q.y) * smoothstep(top + .10f, top - .04f, q.y) * step(.0001f, wide) * smoothstep(.01f, .12f, top - edge);
  vec3 lidded = mix(rgb(.86f, .60f, .42f), rgb(.62f, .36f, .23f), smoothstep(.45f, 1.f, over) * .8f + .25f * abs(x) / 1.7f) * (1.f - .10f * side * step(0.f, side));
  F line = .055f + .05f * smoothstep(-1.2f, 1.5f, outer), lash = smoothstep(line + soft, line - soft, abs(q.y - edge - line * .5f)) * smoothstep(1.86f, 1.62f, abs(x));
  F under = smoothstep(.035f + soft, .02f, abs(q.y - low)) * smoothstep(1.7f, 1.3f, abs(x)) * .45f;
  o.a = max(max(open, skin), max(lash, under)); c = mix(lidded, c, open); c = mix(c, rgb(.34f, .17f, .11f), under * (1.f - lash)); o.c = mix(c, rgb(.075f, .045f, .038f), lash);
  F out_ = sqrt(3.46f - min(x * x, 3.2f)); o.m = seen(U, gathered(U, vec3{side * 3.56f + x, q.y, 7.70f + out_}, vec3{fract(x * 31.7f), fract(q.y * 17.3f), fract(x * 7.1f + position.y * 5.3f)}, 46.f));
  o.a *= smoothstep(.10f, .40f, faced(U, vec3{x * .35f, (F)0.f, (F)1.f}).z) * rises(U, high(U, o.m), .11f); o.wide = dotSize(U, .102f * u1(fine), o.m); o.a = pick(o.a < .15f, (F)0.f, o.a); return o;
}

static Dots brahma_mouth(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0); F jaw = u1(jaw), smile = u1(smile), tongue = u1(tongue);
  F half_ = 2.12f * (1.f + .24f * smile - .34f * u1(pout)), top = -7.02f + smile * .30f, low = -7.34f - jaw * 3.9f - smile * .16f + u1(bite) * .30f, mid = (top + low) * .5f, arch = sqrt(max(0.f, 1.f - position.x * position.x));
  vec2 q = {position.x * half_, mid + (position.y - .5f) * (top - low) * arch}; F soft = .05f, x = abs(q.x);
  o.a = smoothstep(.34f, .50f, top - low); vec3 c = mix(rgb(.20f, .045f, .045f), rgb(.07f, .012f, .015f), smoothstep(-.9f, .2f, q.y - low));
  F back = low + .42f + jaw * .75f + tongue * (.35f + jaw * 1.7f) * smoothstep(1.3f, 0.f, x), lies = smoothstep(soft, -soft, q.y - back + x * x * .32f) * smoothstep(1.62f, 1.45f, x);
  c = mix(c, mix(rgb(.50f, .15f, .15f), rgb(.80f, .37f, .35f), smoothstep(-.9f, 0.f, q.y - back + x * x * .32f)) * (1.f - .30f * exp(-x * x / .02f)), lies);
  F at = x / (.52f - .05f * x), mid_ = abs(fract(at) - .5f), gap = smoothstep(.0f, .13f, .5f - mid_), upper = top - .10f - .52f * (1.f - .10f * x) + .10f * (mid_ * 2.f) * (mid_ * 2.f) * (mid_ * 2.f), lower = low + .06f + .36f * (1.f - .12f * x);
  F shade = mix(1.f, .45f, smoothstep(.5f, 1.9f, x)), first = smoothstep(upper - soft, upper + soft, q.y), second = smoothstep(lower + soft, lower - soft, q.y) * smoothstep(.10f, .22f, jaw);
  c = mix(c, rgb(.93f, .88f, .79f) * (shade * mix(.72f, 1.f, gap) * mix(.70f, 1.f, smoothstep(0.f, .22f, top - q.y))), first); o.c = mix(c, rgb(.82f, .76f, .67f) * (shade * mix(.70f, 1.f, gap)), second * (1.f - first));
  o.m = seen(U, gathered(U, vec3{q.x, q.y, 9.15f - q.x * q.x * .16f - jaw * .5f}, vec3{fract(q.x * 31.7f), fract(position.y * 17.3f), fract(q.x * 7.1f)}, 46.f));
  o.a *= smoothstep(.15f, .50f, faced(U, rgb(0.f, 0.f, 1.f)).z) * rises(U, high(U, o.m), .11f); o.wide = dotSize(U, (.044f + .012f * (top - low)) * u1(fine), o.m); o.a = pick(o.a < .15f, (F)0.f, o.a); return o;
}

static Dots brahma_air(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0); vec4 w = u4(w); bool thinks = U.u[U_w][1] >= .5f; F t = u1(t);
  F q = fract(position.x + t * (thinks ? .10f + .07f * position.z : .20f + .10f * position.z)), ang = position.y * 6.283f - q * (thinks ? 5.5f : 4.5f); vec3 p;
  if (thinks) {
    F r = 25.f * pow(1.f - q, 1.35f); p = {cos(ang) * r, 2.2f + abs(sin(ang)) * r * .9f, 11.5f + 7.f * sin(3.14159f * q)};
    o.c = mix(rgb(1.f, .70f, .30f), rgb(1.f, .96f, .82f), q); o.a = (2.f * w.y - 1.f) * smoothstep(0.f, .25f, q) * smoothstep(1.f, .93f, q) * .9f;
  } else {
    F r = 1.2f + q * (8.f + 9.f * position.z); p = {cos(ang) * r, -7.4f + sin(ang) * r * .75f + q * q * 12.f, 11.f + q * 30.f};
    o.c = mix(u3(veda), rgb(1.f, .82f, .36f), u1(chant)); o.a = u1(strength) * (1.f - 2.f * w.y) * smoothstep(.10f, .30f, q) * (1.f - q) * .85f;
  }
  o.m = seen(U, p); o.a *= smoothstep(.9f, 1.f, u1(gather)); o.wide = dotSize(U, .20f + .18f * position.z, o.m); return o;
}

static Dots brahma_dust(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0); F t = u1(t), q = position.y * position.y, ang = position.x * 6.28318f, y = -12.f - q * 17.f, s = smoothstep(-13.f, -22.f, y), rx = mix(7.5f, 21.f, s * s * .35f + s * .65f), rz = mix(7.5f, 10.5f, s), sa = sin(ang), ca = cos(ang);
  vec3 n = normalize(vec3{sa * rz, .35f + s * .6f, ca * rx}), p = {sa * rx, y - .012f * (sa * rx) * (sa * rx) * s, ca * rz};
  F go = fract(position.z + t * .05f); p += n * (sin(t * .8f + position.z * 30.f) * .15f + q * go * 2.6f);
  p.y -= q * go * 5.f; F bare = smoothstep(0.f, 1.5f, abs(p.x) - 8.5f - (p.y + 12.f) * .65f); // None of it lies on his beard.
  o.m = seen(U, gathered(U, p, position, 50.f)); vec3 N = faced(U, n); F d = max(N.x * -.5f * 1.0017f + N.y * .5610f + N.z * .6611f, 0.f);
  o.a = bare * smoothstep(.05f, .35f, N.z) * (1.f - q) * (1.f - .7f * go * q) * smoothstep(1.f, .80f, fract(position.z * 7.3f) * q + q * .3f) * .9f * rises(U, high(U, o.m), .11f);
  o.c = mix(rgb(.40f, .20f, .10f), rgb(1.f, .74f, .40f), .15f + .85f * d); o.wide = dotSize(U, .24f * u1(near), o.m); return o;
}

static Dots brahma_halo(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0); F t = u1(t), level = u1(level), chant = u1(chant); vec4 w = u4(w);
  float rays = 110.f; F near_ = floor(position.y * rays / 6.28318f + .5f) * 6.28318f / rays, q = position.x, len = 26.5f + 2.2f * sin(near_ * 7.f) + 1.6f * sin(near_ * 23.f + t * .8f) + (level * chant * 2.2f + chant * 1.2f), r = 8.f + sqrt(q) * (len - 8.f), ang = mix(position.y, near_, .85f * smoothstep(19.f, 25.f, r)) + t * .02f;
  F k = smoothstep(0.f, 1.f, clamp(w.y * 1.5f - q * .5f, 0.f, 1.f)), edge = 0.f, tip = 0.f; vec3 p = {sin(ang) * r, 6.f + cos(ang) * r, -15.f + position.z};
  if (any(k > (F)0.f)) {
    F ring = floor(position.z * 2.999f), many = 8.f + 4.f * ring, own = fract(position.z * 2.999f), petal = floor(fract(position.y / 6.28318f * 7.f) * many), u = position.x, rim = step(.30f, own), v = pick(rim > .5f, pick(own > .65f, (F)1.f, (F)-1.f), own / .15f - 1.f);
    F breath = 1.f + .045f * sin(t * 1.5f - ring * .9f), long_ = 9.5f - ring, r2 = (8.5f + ring * 5.6f + long_ * u) * breath, half_ = 3.14159f / many * 1.12f * pow(max(sin(3.14159f * pow(u, .72f)), 0.f), .8f);
    F a2 = (petal + .5f * mod(ring, 2.f)) / many * 6.28318f + v * half_ + t * pick(ring == (F)1.f, (F)-.10f, (F).10f); edge = rim; tip = u;
    p = mix(p, vec3{sin(a2) * r2, 6.f + cos(a2) * r2, -15.f - ring * .6f + 2.5f * u * u}, k);
  }
  o.m = seen(U, gathered(U, p, vec3{position.x, position.z, position.y}, 56.f)); o.a = mix(smoothstep(len + .3f, len - 5.f, r) * .95f, pick(edge > .5f, (F).98f, (F).60f), k); o.a *= smoothstep(.92f, 1.12f, length(vec2{p.x / 12.5f, (p.y - 2.5f) / 27.f}));
  vec3 petals = mix(rgb(1.f, .80f, .30f), mix(rgb(1.f, .62f, .48f), rgb(1.f, .93f, .84f), edge), smoothstep(.15f, .95f, tip)) * pick(edge > .5f, (F)1.f, (F).72f);
  o.c = mix(mix(rgb(1.f, .60f, .07f), rgb(1.f, .80f, .13f), smoothstep(len, 12.f, r)) * (.90f + .14f * chant + level * chant * .2f), petals, k);
  o.wide = dotSize(U, mix(mix(.36f, .20f, smoothstep(14.f, len, r)), pick(edge > .5f, (F).33f, (F).22f), k) * u1(near), o.m); o.a *= rises(U, high(U, o.m), .11f); return o;
}

// ---- Plato ----

INL vec3 face(const Uniforms& U, vec3 p, F& seen_) {
  F jaw = u1(jaw), pout = u1(pout), smile = u1(smile), brow = u1(brow), frown = u1(frown), wide = u1(wide), press = u1(press), bite = u1(bite), wink = u1(wink);
  F front = smoothstep(70.f, 150.f, p.z), x = p.x + 2.f, ax = abs(x), line = -61.f - 9.f * (x / 45.f) * (x / 45.f), over = p.y - line; seen_ = 1.f;
  F lips = smoothstep(58.f, 42.f, ax), under = step(over, 0.f), drop = mix(smoothstep(15.f, -85.f, over), max(under, 0.f), lips) * smoothstep(210.f, 60.f, ax) * smoothstep(40.f, 150.f, p.z);
  F rounded = exp(-over * over / 900.f) * smoothstep(75.f, 30.f, ax) * front, corner = exp(-(ax - 47.f) * (ax - 47.f) / 520.f - over * over / 620.f) * front;
  p.y -= jaw * drop * (40.f + 10.f * under * lips); p.z -= jaw * drop * 12.f; p.y += jaw * 5.f * lips * (1.f - under) * smoothstep(26.f, 0.f, over) * front;
  p.x -= x * pout * .36f * rounded; p.z += pout * 13.f * rounded; p.x += sign(x) * smile * 9.f * corner; p.y += smile * 11.f * corner;
  p.x += x * wide * .42f * exp(-over * over / 1500.f) * smoothstep(105.f, 40.f, ax) * front; p.y -= over * wide * .22f * rounded;
  p.y += wide * pick(over > (F)0.f, (F)4.5f, (F)-4.5f) * lips * exp(-over * over / 260.f) * front; p.z -= wide * 6.f * corner;
  p.y -= over * press * .42f * rounded; p.z -= press * 4.f * rounded; p.y += bite * 9.f * under * rounded * lips; p.z -= bite * 9.f * under * rounded;
  F by = (p.y - 119.f) / 21.f, bx = (abs(p.x) - 24.f) / 24.f, b = exp(-by * by) * smoothstep(6.f, 26.f, abs(p.x)) * smoothstep(158.f, 112.f, abs(p.x)) * front, above = smoothstep(112.f, 135.f, p.y) * smoothstep(225.f, 150.f, p.y) * smoothstep(170.f, 100.f, abs(p.x)) * front, in_ = exp(-bx * bx);
  p.y += brow * (15.f * b + 8.f * above * (1.f - b)); p.x -= sign(p.x) * frown * 8.f * in_ * b; p.y -= frown * 8.f * in_ * b; p.z += frown * 5.f * in_ * b;
  I left = p.x < (F)0.f; vec2 q = {p.x - pick(left, (F)-72.f, (F)76.f), p.y - pick(left, (F)86.f, (F)90.f)}; F arch = sqrt(max(0.f, 1.f - q.x * q.x / 1764.f)), shut = max(u1(lid), pick(left, -wink, wink)), edge = (12.5f - 25.f * shut) * arch;
  I near_ = front > .3f & abs(q.x) < 41.f, lid_ = near_ & q.y > 12.f * arch & q.y < 38.f;
  p.y -= pick(lid_, shut * 24.f * arch * (38.f - q.y) / (38.f - 12.f * arch), (F)0.f); seen_ = pick(near_ & ~(q.y > 12.f * arch) & q.y > edge & q.y > -13.f * arch, (F)0.f, (F)1.f);
  return p;
}
// position 0, nor 3, tone 6, id 7
static Dots plato_stone(const Uniforms& U, Given in) {
  Dots o; vec3 nor = in.three(3), id = in.three(7), N = faced(U, nor); F tone = in(6), t = u1(t), level = u1(level); vec4 w = u4(w);
  F go = 0.f; if (U.u[U_w][1] > .002f) go = smoothstep(.0f, 1.f, w.y * 1.5f - id.y * .5f) * step(id.x, .26f);
  o.m = rgb(0.f, 0.f, -1.f); o.a = 0.f; o.wide = 0.f; o.c = rgb(0.f, 0.f, 0.f); if (U.u[U_gather][0] >= 1.f && all(N.z < -.22f & go <= (F)0.f)) return o;
  F seen_; vec3 p = face(U, in.three(0) / 50.f, seen_); F out_ = 0.f, glow = 0.f;
  if (U.u[U_w][0] * U.u[U_level][0] > .002f) { F v = .5f + .5f * sin(length(p.xy()) * .040f + t * 6.5f), in_ = v * v * v * v * v * w.x * level; out_ += in_ * 13.f; glow += in_ * .8f; }
  if (U.u[U_w][3] * U.u[U_level][0] > .002f) { F mouth = length(p - rgb(-2.f, -70.f, 240.f)), v = .5f + .5f * sin(mouth * .050f - t * 10.f), away = v * v * v * v * exp(-mouth * .0062f) * w.w * level; out_ += away * 7.f * smoothstep(40.f, 110.f, mouth); glow += away * .5f; }
  F hit = 0.f; if (U.u[U_beam][0] < 3000.f) { F h = (p.y - u1(beam)) / 17.f; hit = exp(-h * h); out_ += hit * (8.f + 46.f * id.y * id.y); glow += hit * 1.2f; }
  p += nor * (out_ + sin(t * 1.4f + id.x * 40.f) * .7f);
  if (any(go > (F)0.f)) {
    F turn = t * (.6f + .5f * id.z) + fract(id.y * 13.7f + id.z * 3.1f) * 6.283f, r = 330.f + 110.f * fract(id.y * 17.3f);
    p = mix(p, vec3{cos(turn) * r, 40.f + (fract(id.x * 91.7f) - .5f) * 600.f + 60.f * sin(turn * 2.f + id.y * 6.f), sin(turn) * r}, go); glow += go * .9f;
  }
  if (U.u[U_poke][2] > .002f) { vec3 poke = u3(poke); vec2 d = {p.x - poke.x, p.y - poke.y}; F f = exp(-dot(d, d) / 5200.f) * poke.z; vec2 n = normalize(vec2{d.x + .01f, d.y + .01f}) * (f * 46.f); p.x += n.x; p.y += n.y; p.z += f * 60.f * (id.z - .3f); glow += f * .5f; }
  o.m = seen(U, gathered(U, p, id, 620.f)); vec3 V = normalize(o.m * -1.f);
  F see = dot(N, V), light = .74f + .42f * max(N.x * -.5080f + N.y * .5588f + N.z * .6554f * 1.0009f, 0.f), rim = 1.f - max(see, 0.f); rim = rim * rim * rim;
  o.a = mix(smoothstep(.0f, .24f, see), .9f, max(go, 1.f - smoothstep(.6f, 1.f, u1(gather)))) * mix(1.f, seen_, 1.f - go) * mix(1.f, .62f, w.z * (1.f - hit));
  o.c = mix(rgb(.55f, .70f, 1.f), rgb(1.f, 1.f, 1.f), smoothstep(.25f, .85f, tone * light)) * (.55f + .55f * tone * light);
  o.c = mix(o.c, u3(tint), clamp(glow * .75f + rim * .45f * u1(amount), 0.f, .92f)); o.a *= min(1.f, .45f + .7f * tone * light + glow);
  o.wide = dotSize(U, (1.55f + 1.15f * tone) * u1(fill) * (1.f + .5f * min(glow, 1.f)), o.m); return o;
}

// position 0, q 3
static Dots plato_inner(const Uniforms& U, Given in) {
  Dots o; vec3 p = in.three(0); vec2 q = {in(3), in(4)}; F jaw = u1(jaw), wide = u1(wide), tongue = u1(tongue), x = p.x + 2.f, line = -61.f - 9.f * (x / 45.f) * (x / 45.f), top = line + jaw * 5.f + wide * 4.f, low = line - jaw * 45.f - wide * 4.f + u1(bite) * 7.f, side = 44.f * (1.f + wide * .36f - u1(pout) * .34f), arch = sqrt(max(0.f, 1.f - x * x / (side * side)));
  I teeth = q.x < .5f; F tip = q.y * q.y; p.y = pick(teeth, p.y + line, mix(low + min(12.f, (top - low) * .30f) * (.5f + .5f * q.y), top - 9.f, tongue * tip) - abs(x) * .10f);
  p.z += pick(teeth, (F)0.f, tongue * (1.f - tongue) * tip * 60.f); F mid = (top + low) * .5f, half_ = (top - low) * .5f * arch;
  o.a = smoothstep(half_ + .5f, half_ - 2.5f, abs(p.y - mid)) * step(2.5f, top - low) * smoothstep(.9f, 1.f, u1(gather)) * smoothstep(.2f, .6f, faced(U, rgb(0.f, 0.f, 1.f)).z); o.m = seen(U, p);
  o.c = pick(teeth, mix(rgb(.20f, .30f, .72f), rgb(.80f, .87f, 1.f), q.y), mix(rgb(.24f, .33f, .74f), rgb(.52f, .61f, .94f), q.y * (.5f + .5f * tongue))); o.wide = dotSize(U, pick(teeth, (F)1.75f, (F)2.3f), o.m); return o;
}

static Dots plato_eyes(const Uniforms& U, Given in) {
  Dots o; vec3 p = in.three(0); vec2 e = {in(3), in(4)}, gaze = u2(gaze); I left = e.x < .5f; p.x += gaze.x * 13.f; p.y += gaze.y * 5.5f; p.z -= dot(gaze, gaze) * 3.f;
  F y = p.y - pick(left, (F)86.f, (F)90.f), x = p.x - pick(left, (F)-72.f, (F)76.f), arch = sqrt(max(0.f, 1.f - x * x / 1764.f));
  o.a = e.y * smoothstep(.85f, 1.f, u1(gather)) * smoothstep(-1.5f, 1.5f, (12.5f - 25.f * max(u1(lid), pick(left, -u1(wink), u1(wink)))) * arch - y) * smoothstep(-1.5f, 1.5f, y + 13.f * arch);
  o.m = seen(U, p); o.a *= smoothstep(.15f, .5f, faced(U, rgb(0.f, 0.f, 1.f)).z); o.c = mix(rgb(1.f, .70f, .46f), mix(u3(tint), rgb(1.f, 1.f, 1.f), .25f), u1(amount)) * (1.f + .3f * u1(level)); o.wide = dotSize(U, 3.1f, o.m); return o;
}

static Dots plato_air(const Uniforms& U, Given in) {
  Dots o; vec3 id = in.three(0); F t = u1(t); I says = id.z <= .62f; F talk = pick(says, (F)1.f, (F)0.f), k = fract(t * pick(says, (F).42f, (F).07f) + id.x), ang = id.y * 6.283f;
  vec3 word = {-2.f + cos(ang) * (20.f + k * 330.f), -72.f + sin(ang) * (8.f + k * 220.f) - k * 40.f, 240.f + k * 190.f * (1.f - k) + sin(ang * 3.f + t) * 22.f * k};
  vec3 fall = {(fract(id.x * 7.13f + id.y * 3.7f) - .5f) * 300.f * (1.f + k * .8f) + sin(t + id.y * 30.f) * 14.f, -300.f - k * 230.f + 40.f * fract(id.y * 11.3f), 120.f + (fract(id.y * 5.9f) - .5f) * 220.f};
  o.m = seen(U, mix(fall, word, talk)); F begins = smoothstep(0.f, .1f, k); o.a = pick(says, u4(w).w * u1(level) * (1.f - k) * begins * .95f, (1.f - k) * begins * .5f) * smoothstep(.9f, 1.f, u1(gather));
  o.c = mix(rgb(.72f, .83f, 1.f), u3(tint), talk * .85f); o.wide = dotSize(U, pick(says, 2.2f + 2.2f * id.y, (F)2.3f), o.m); return o;
}

static Dots plato_solids(const Uniforms& U, Given in) {
  Dots o; o.m = seen(U, in.three(0)); vec4 w = u4(w); o.a = (.42f + .58f * max(w.y, w.z)) * smoothstep(-.9f, .7f, (o.m.z - U.view[14]) / scale(U)) * smoothstep(.7f, 1.f, u1(gather));
  o.c = mix(rgb(.86f, .92f, 1.f), u3(tint), u1(amount) * .7f); o.wide = max(1.6f, .030f * scale(U) / (u1(pixel) * -o.m.z) * u1(ratio)); return o;
}

// ---- Iris ----

INL F swept(const Uniforms& U, F a) { if (U.u[U_w][2] < .002f) return (F)0.f; F d = mod(a - u1(scan) + 3.14159f, 6.28318f) - 3.14159f; return exp(-d * d * 5.f); }
INL vec3 shape(const Uniforms& U, F s, F a, vec4 h, F& lit) {
  F t = u1(t), level = u1(level); vec4 w = u4(w); F side = pick(h.x > .5f, (F)1.f, (F)-1.f), k = swept(U, a); a += u1(spin) * side * (.4f + .6f * h.x);
  float tufts = 74.f; F tuft = (floor(a * tufts / 6.28318f) + .5f) * 6.28318f / tufts; a += (tuft - a) * s * .42f;
  F rise = mix(.04f, 1.22f, h.x * h.x * .55f + h.x * .45f) * (1.f + .07f * sin(t * .9f + h.y * 6.28f)), len = (.56f + .5f * h.y) * mix(1.06f, .74f, h.x);
  F sound = .5f; if (U.u[U_w][0] > .002f) sound += .5f * sin(a * 5.f + t * 3.1f) * sin(a * 3.f - t * 2.3f);
  rise += w.x * (.18f + .34f * level * sound); len *= 1.f + w.x * (level * (.06f + .36f * sound) - .08f);
  a += w.y * side * s * (1.15f + .35f * sin(t * 1.4f)); len *= 1.f - .10f * w.y; rise *= 1.f - .45f * w.z * (1.f - k); len *= 1.f - .30f * w.z + w.z * k * 1.0f;
  F ring = sin(s * 5.5f - t * 9.f + h.y * .8f) * level * w.w; len *= 1.f + .16f * level * w.w; lit = k * w.z + max(ring, 0.f) * .55f + w.x * level * sound * .22f;
  a += s * s * (.085f * sin(t * .8f + a * 3.f + h.z * 6.28f) + .05f * sin(t * 1.7f + h.w * 6.28f)) * (1.f - .5f * w.y); F e = rise * (1.f - .42f * s) + ring * .22f, r = u1(open) + len * s * cos(e);
  vec3 p = {cos(a) * r, sin(a) * r, len * s * sin(e) + ring * .06f * s};
  p.y += u1(happy) * smoothstep(.35f, -.75f, p.y) * (.62f - .34f * p.x * p.x) - u1(low) * smoothstep(-.25f, .85f, p.y) * (.50f - .22f * p.x * p.x);
  if (U.u[U_poke][2] > .002f) { vec3 poke = u3(poke); vec2 d = {p.x - poke.x, p.y - poke.y}; F f = exp(-dot(d, d) * 11.f) * poke.z * s; vec2 n = normalize(vec2{d.x + .0001f, d.y + .0001f}) * (f * .30f); p.x += n.x; p.y += n.y; p.z -= f * .34f; }
  return p;
}
INL vec3 rod(const Uniforms& U, F end, F a) {
  F t = u1(t), level = u1(level), k = swept(U, a), sound = .5f + .5f * sin(a * 5.f + t * 3.1f) * sin(a * 3.f - t * 2.3f); vec4 w = u4(w);
  F r = u1(open) + 1.06f + end * (.10f + .05f * step(.9f, mod(a * 96.f / 6.28318f + .5f, 8.f) / 8.f + .11f) + w.x * level * sound * .30f + w.z * k * .30f + w.w * level * .16f * (.5f + .5f * sin(a * 9.f + t * 7.f)) + w.y * .10f * (.5f + .5f * sin(a * 4.f - t * 4.f)));
  return {cos(a) * r, sin(a) * r, .02f + .12f * end};
}
INL vec3 rodded(const Uniforms& U) { return mix(rgb(.30f, .27f, .33f), u3(tint) * .72f, u1(amount) * .75f); }
static Dots iris_beads(const Uniforms& U, Given in) { Dots o; o.m = seen(U, rod(U, in(0), in(1))); o.wide = .034f / (u1(pixel) * -o.m.z); o.c = rodded(U); o.a = .85f; return o; }

// ---- Between him and a picture ----

// from 0, to 3, one 6, two 9
static Dots swarm(const Uniforms& U, Given in) {
  Dots o; vec3 from = in.three(0), to = in.three(3), me = u3(me); vec2 there = u2(there), room = u2(room); F k = clamp(u1(at) * 1.55f - from.z * .55f, 0.f, 1.f); k = k * k * (3.f - 2.f * k);
  F out_ = sin(k * 3.14159f), turn = to.z * 6.283f + k * 2.6f; vec2 start = {me.x + from.x * me.z, me.y + from.y * me.z}, end = {there.x + to.x, there.y + to.y}, p = mix(start, end, k), way = end - start;
  p += vec2{cos(turn), sin(turn)} * (out_ * (18.f + 46.f * from.z)); p += vec2{-way.y, way.x} * (out_ * .16f * (to.z - .3f));
  o.c = mix(in.three(6), in.three(9), smoothstep(.25f, .8f, k)); o.a = u1(see) * (.75f + .25f * to.z); o.wide = (1.7f + 1.5f * to.z + .8f * out_) * u1(ratio);
  o.m = {p.x / room.x * 2.f - 1.f, 1.f - p.y / room.y * 2.f, (F)0.f}; o.flat = (I)-1; return o;
}
