// Every shader of the characters, once more for the processor. The originals are in assets/figures, and both must show the same.
#pragma once
#include <algorithm>
#include <vector>

#include "glsl.h"

/** The numbers that a shader shares for all its dots. */
enum Dial {
  U_t, U_level, U_gather, U_pixel, U_ratio, U_amount, U_beam, U_w, U_poke, U_tint, U_jaw, U_pout, U_smile, U_press, U_bite, U_fill, U_brow, U_own, U_chant, U_near,
  U_floor_, U_veda, U_lid, U_wink, U_fine, U_gaze, U_tongue, U_wide, U_frown, U_open, U_spin, U_scan, U_happy, U_low, U_strength, U_far, U_glow, U_room, U_me, U_there,
  U_at, U_see, U_be, U_pose, U_sinks, U_brighter, U_clearer, U_dense, U_nosed, U_eared, U_mold, U_behind, U_mid, U_late,
  U_body, U_stream, U_quiet, U_ink, U_tone, U_pale, U_hot, U_touch, U_gust, U_voice, U_amid,
  U_act, U_moves, U_up0, U_up1, U_up2, U_low0, U_low1, U_low2, U_solid, U_dimmed, U_sways, U_load, DIALS, M_view = DIALS, M_lens, M_normal, M_heard, M_drops, ALL_DIALS
};
static const char* const NAMES[] = {
  "t", "level", "gather", "pixel", "ratio", "amount", "beam", "w", "poke", "tint", "jaw", "pout", "smile", "press", "bite", "fill", "brow", "own", "chant", "near",
  "floor_", "veda", "lid", "wink", "fine", "gaze", "tongue", "wide", "frown", "open", "spin", "scan", "happy", "low", "strength", "far", "glow", "room", "me", "there",
  "at", "see", "be", "pose", "sinks", "brighter", "clearer", "dense", "nosed", "eared", "mold", "behind", "mid", "late",
  "body", "stream", "quiet", "ink", "tone", "pale", "hot", "touch", "gust", "voice", "amid",
  "act", "moves", "up0", "up1", "up2", "low0", "low1", "low2", "solid", "dimmed", "sways", "load", "modelViewMatrix", "projectionMatrix", "normalMatrix", "heard", "drops"
};
/** [even] makes a normal as long as before after [normal] has turned it. It is 0 when that also squashes it, so that each one needs a number of its own. */
struct Uniforms { float u[DIALS][4] = {}, view[16] = {}, lens[16] = {}, normal[9] = {}, heard[48] = {}, drops[24] = {}, even = 1; };

#define u1(name) ((F)U.u[U_##name][0])
#define u2(name) vec2{(F)U.u[U_##name][0], (F)U.u[U_##name][1]}
#define u3(name) vec3{(F)U.u[U_##name][0], (F)U.u[U_##name][1], (F)U.u[U_##name][2]}
#define u4(name) vec4{(F)U.u[U_##name][0], (F)U.u[U_##name][1], (F)U.u[U_##name][2], (F)U.u[U_##name][3]}

/** What a shader makes of eight dots: where they are before the eye, how wide they are, their colour and how much covers. */
struct Dots { vec3 m; F wide, a; vec3 c; I flat = (I)0; Bits packed = (Bits)0; bool done = false; };

/** The light on dots, kept from an earlier picture. It changes so slowly that each picture only works out a part of it anew, when it is [fresh]. */
struct Kept { float* lit[3] = {}; uint32_t* colour = nullptr; bool fresh = true; };

/** Gives a shader the numbers of eight dots, and in [has] what at least one of them has. */
struct Given {
  const float* const* from; int at; unsigned has = 0; const Kept* kept = nullptr;
  F operator()(int k) const { return load(from[k] + at); } vec3 three(int k) const { return {(*this)(k), (*this)(k + 1), (*this)(k + 2)}; }
};
/** A dial this near to 0 moves nothing by as much as the eye can see. */
INL bool on(const Uniforms& U, int dial) { return std::fabs(U.u[dial][0]) > .0004f; }

INL Bits packed(vec3 c) {
  auto byte = [](F v) { return __builtin_convertvector(clamp(v, 0.f, 1.f) * 255.f + .5f, Bits); }; return byte(c.x) | byte(c.y) << 8 | byte(c.z) << 16 | 0xff000000u;
}

INL vec3 unpacked(Bits c) { auto part = [&](int by) { return __builtin_convertvector(c >> (uint32_t)by & 255u, F) * (1.f / 255.f); }; return {part(0), part(8), part(16)}; }

INL vec3 seen(const Uniforms& U, vec3 p) {
  const float* m = U.view; return {m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12], m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13], m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14]};
}
INL vec3 faced(const Uniforms& U, vec3 n) {
  const float* m = U.normal; return normalize(vec3{m[0] * n.x + m[3] * n.y + m[6] * n.z, m[1] * n.x + m[4] * n.y + m[7] * n.z, m[2] * n.x + m[5] * n.y + m[8] * n.z});
}
/** The same for a normal that is exactly 1 long. */
INL vec3 turned(const Uniforms& U, vec3 n) {
  const float* m = U.normal; const float k = U.even; if (k == 0.f) return faced(U, n); return {(m[0] * n.x + m[3] * n.y + m[6] * n.z) * k, (m[1] * n.x + m[4] * n.y + m[7] * n.z) * k, (m[2] * n.x + m[5] * n.y + m[8] * n.z) * k};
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

/** The colour that the owner asked for, eight times: how much of it there is, and whether the dot is there at all. */
struct Dye { vec3 c; F share; I there; };
/** From four numbers of each dot, of which the first is [k]. */
INL Dye dye(const Given& in, int k) { const F a = in(k + 3) * 255.f; return {in.three(k), max(a - 1.f, 0.f) * (1.f / 254.f), a > .5f}; }
INL vec3 dyed(vec3 own, const Dye& dye, F light) { vec3 c = dye.c * light; return mix(own, vec3{min(c.x, 1.f), min(c.y, 1.f), min(c.z, 1.f)}, dye.share); }
INL F there(const Dye& dye) { return pick(dye.there, (F)1.f, (F)0.f); }

// ---- Brahma ----

/** [base] is his colour as the light sees it, which is its power of 2.2. */
INL vec3 paint(const Uniforms& U, vec3 base, F part, vec3 N, vec3 V, F ao, F id) {
  const float k = 1.f / std::sqrt(.5f * .5f + .56f * .56f + .66f * .66f); const vec3 L = rgb(-.50f * k, .56f * k, .66f * k);
  vec3 H = normalize(L + V);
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
/** Off by less than a thousandth from c = c * 1.05, c * (2.51 * c + .03) / (c * (2.43 * c + .59) + .14), and that to the power of 1 / 2.2. */
INL F film(F c) {
  F s = sqrt(min(c, 6.89f)); return min(s * (.67620684f + s * (1.31963607f + s * (14.91869781f + s * .02541085f))) / (1.f + s * (1.30677605f + s * (1.53929386f + s * 14.75301941f))), 1.f);
}
INL Bits filmed(vec3 c) { return packed(vec3{film(c.x), film(c.y), film(c.z)}); }

/** What the file says about his dots, as [settled] leaves it, and what some of them have. */
enum Brahma { B_at = 0, B_nor = 3, B_base = 6, B_part = 9, B_ao, B_id, B_wide, B_hair, B_beard, B_uneven, B_jaw, B_brow = B_jaw + 3, B_smile = B_brow + 3, B_pout = B_smile + 3, B_press = B_pout + 3, B_shown = B_press + 3, B_own, B_rows = B_own + 3, B_moves = 1, B_sways = 2, B_skin = 4 };
/** How far a larger or smaller nose and ears move what is there, and in [wider] how much wider its dots are. */
INL vec3 brahma_grown(const Uniforms& U, vec3 p, F part, F& wider) {
  vec3 n = p - rgb(0.f, -3.8f, 9.7f), e = {p.x - sign(p.x) * 8.9f, p.y + 1.f, p.z}; F a = u1(nosed) * step(part, (F)1.5f) * exp(-n.x * n.x / 2.9f - n.y * n.y / 4.6f) * smoothstep(-.3f, .9f, n.z), b = u1(eared) * (step(part, (F)1.5f) + step(3.5f, part) * step(part, (F)5.5f)) * exp(-dot(e, e) / 16.f);
  wider = 1.f + .8f * (a + b); return n * a + e * b;
}
static Dots brahma_dots(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(B_at), nor = in.three(B_nor); o.m = rgb(0.f, 0.f, -1.f); o.a = 0.f; o.wide = 0.f; o.c = rgb(0.f, 0.f, 0.f);
  vec3 N = turned(U, nor); if (all(N.z < -.22f)) return o;
  F id = in(B_id), glow = 0.f, t = u1(t), level = u1(level); vec4 w = u4(w); vec3 p = position; bool glows = false; const bool skins = in.has & B_skin;
  if (in.has & B_moves) {
    if (on(U, U_jaw)) p += in.three(B_jaw) * u1(jaw);
    if (on(U, U_brow)) p += in.three(B_brow) * u1(brow);
    if (on(U, U_smile)) p += in.three(B_smile) * u1(smile);
    if (on(U, U_pout)) p += in.three(B_pout) * u1(pout);
    if (on(U, U_press)) p += in.three(B_press) * u1(press);
    if (skins && on(U, U_bite)) { F by = (position.y + 8.0f) / .75f, lower = exp(-by * by) * smoothstep(2.6f, 1.2f, abs(position.x)) * step(in(B_part), 1.5f); p.y += u1(bite) * .42f * lower; p.z -= u1(bite) * .55f * lower; }
  }
  F wider = 1.f; if (on(U, U_nosed) || on(U, U_eared)) p += brahma_grown(U, position, in(B_part), wider);
  if (in.has & B_sways) { p.x += in(B_hair) * sin(t * .9f + position.y * .35f + position.x * .2f) * .22f; p.z += in(B_beard) * sin(t * .7f + position.x * .5f) * .18f; }
  const bool rings = U.u[U_own][0] * U.u[U_level][0] > .002f, hears = U.u[U_w][0] * U.u[U_level][0] > .002f;
  if (rings || hears) {
    F wave = 0.f, in_ = 0.f, part = in(B_part);
    if (rings) { F d = length(p - rgb(0.f, -7.3f, 9.f)), v = .5f + .5f * sin(d * .62f - t * 10.f); v = v * v * v; wave = v * v * exp(-d * .055f) * u1(own) * level * smoothstep(3.f, 7.f, d); }
    if (hears) in_ = pow(.5f + .5f * sin(length(p.xy()) * .55f + t * 6.f), 7.f) * w.x * level;
    F calm = (1.f - smoothstep(7.f, 3.f, length(vec2{position.x, position.y + 3.f})) * step(part, 1.5f)) * (1.f - step(5.5f, part) * step(part, 6.5f)) * (1.f - step(7.5f, part));
    p += nor * (wave * .45f + in_ * .5f * calm); glow += wave * .42f * (.35f + .65f * calm) + in_ * .30f * calm; glows = true;
  }
  if (skins && U.u[U_w][1] > .002f) {
    vec2 mark = {position.x, position.y - 2.2f}; F far = dot(mark, mark);
    if (any(far < 26.f)) { glow += w.y * step(0.f, position.z) * step(in(B_part), 1.5f) * (.55f + .45f * sin(t * 1.5f)) * (1.3f * exp(-far / .30f) + .30f * exp(-far / 5.f)); glows = true; }
  }
  if (U.u[U_beam][0] < 900.f) { F h = (p.y - u1(beam)) / 1.1f; if (any(abs(h) < 3.f)) { F hit = exp(-h * h); p += nor * (hit * id * id * 2.4f); glow += hit * .55f; glows = true; } }
  if (U.u[U_poke][2] > .002f) { vec3 poke = u3(poke); vec2 e = {p.x - poke.x, p.y - poke.y}; F f = exp(-dot(e, e) / 26.f) * poke.z; vec2 n = normalize(vec2{e.x + .001f, e.y + .001f}) * (f * 1.6f * id); p.x += n.x; p.y += n.y; p.z += f * 3.4f * id * id; glow += f * .12f; glows = true; }
  if (U.u[U_gather][0] < 1.f) p = gathered(U, p, vec3{id, fract(id * 17.3f), fract(id * 5.7f)}, 46.f);
  o.m = seen(U, p); vec3 V = normalize(o.m * -1.f); o.a = smoothstep(.0f, .16f, dot(N, V)) * in(B_shown); const Kept& kept = *in.kept; const int at = in.at; o.done = true;
  if (kept.fresh) { vec3 lit = paint(U, in.three(B_base), in(B_part), N, V, in(B_ao), id); store(kept.lit[0] + at, lit.x); store(kept.lit[1] + at, lit.y); store(kept.lit[2] + at, lit.z); o.packed = filmed(lit); memcpy(kept.colour + at, &o.packed, 32); }
  else memcpy(&o.packed, kept.colour + at, 32);
  if (glows && any(glow > .003f)) o.packed = filmed(vec3{load(kept.lit[0] + at), load(kept.lit[1] + at), load(kept.lit[2] + at)} + mix(rgb(1.f, .66f, .24f), u3(veda), .7f) * glow);
  o.wide = dotSize(U, in(B_wide) * wider * u1(fill), o.m); F y = high(U, o.m); if (any(y < U.u[U_floor_][0] + .17f)) o.a *= rises(U, y - in(B_uneven), .11f); return o;
}
/** His dot [n] takes on the colour [dye], of which the last number says how much there is of it. */
static void brahma_dyed(std::vector<std::vector<float>>& rows, int n, const uint8_t* dye) {
  const float share = std::max(dye[3] - 1, 0) / 254.f; for (int d = 0; d < 3; d++) { const float own = rows[B_own + d][n]; rows[B_base + d][n] = std::pow(own + (dye[d] / 255.f - own) * share, 2.2f); }
  rows[B_shown][n] = dye[3] ? 1.f : 0.f;
}
/** Works out once what never changes about each of his dots. Those that other shaders draw instead are left out. [share] gives its parts to a few threads, and [seen_] gets the numbers that those that stay had in the file. */
template <class Share> static int settled_brahma(std::vector<std::vector<float>>& rows, int many, const Share& share, std::vector<int>& seen_) {
  seen_.clear(); seen_.reserve(many); for (int i = 0; i < many; i++) if (const float part = rows[3][i]; !(part > 10.5f || (part > 5.5f && part < 6.5f && std::fabs(rows[0][i]) < 550.f && rows[1][i] < 72.f))) seen_.push_back(i);
  const int all = (int)seen_.size(), size = 4096; std::vector<std::vector<float>> to(B_rows, std::vector<float>(all + 8, 0.f));
  share((all + size - 1) / size, [&](int chunk) { for (int n = chunk * size; n < std::min(all, (chunk + 1) * size); n++) {
    const int i = seen_[n]; const float x = rows[0][i] / 100.f, y = rows[1][i] / 100.f, z = rows[2][i] / 100.f, part = rows[3][i], id = rows[5][i];
    const float nx = rows[6][i], ny = rows[7][i], nz = rows[8][i], one = 1.f / std::fmax(std::sqrt(nx * nx + ny * ny + nz * nz), 1e-6f); const bool beard = part > 1.5f && part < 2.5f, hair = part > 6.5f && part < 7.5f;
    float wide = part < 1.5f ? .190f : part < 2.5f ? .186f : part < 3.5f ? .104f : part < 5.5f ? .156f : part < 6.5f ? .080f : part < 7.5f ? .165f : .092f, k = std::fmin(std::fmax((-9.f - y) / 12.f, 0.f), 1.f), tip = k * k * (3.f - 2.f * k);
    if (part < 1.5f) { const float ex = (std::fabs(x) - 3.6f) / 2.3f, ey = (y + .2f) / 1.6f; wide *= 1.f - .20f * std::exp(-ex * ex - ey * ey); }
    const float is[] = {x, y, z, nx * one, ny * one, nz * one, 0.f, 0.f, 0.f, part, rows[4][i], id, wide, beard || hair ? tip : 0.f, beard ? tip : 0.f, .05f * (id * 7.7f - std::floor(id * 7.7f))};
    for (int r = 0; r < B_jaw; r++) to[r][n] = is[r];
    const int from[] = {12, 18, 21, 24, 27}; const float far[] = {4.f, 1.2f, 1.6f, 2.f, 1.f}; for (int g = 0; g < 5; g++) for (int d = 0; d < 3; d++) to[B_jaw + g * 3 + d][n] = rows[from[g] + d][i] * far[g];
    uint8_t dye[4]; for (int d = 0; d < 4; d++) dye[d] = (uint8_t)std::lround(rows[30 + d][i] * 255.f); for (int d = 0; d < 3; d++) to[B_own + d][n] = rows[9 + d][i]; brahma_dyed(to, n, dye);
  } });
  rows = std::move(to); return all;
}
static unsigned has_brahma(const std::vector<std::vector<float>>& rows, int i) {
  unsigned has = (rows[B_hair][i] > 0.f ? B_sways : 0) | (rows[B_part][i] < 1.5f ? B_skin : 0); for (int r = B_jaw; r < B_shown; r++) if (rows[r][i] != 0.f) has |= B_moves; return has;
}

// position 0, dye 3, dye2 7
static Dots brahma_eyes(const Uniforms& U, Given in) {
  Dots o; vec3 position = in.three(0); F lid = u1(lid), brow = u1(brow); vec2 gaze = u2(gaze); F side = position.z;
  F x = position.x, wide = pow(max(0.f, 1.f - x * x / 2.95f), .72f), outer = x * side, soft = .018f;
  F top = -.24f + .10f * outer * .5f + (.60f + .05f * brow) * wide, low = -.30f + .10f * outer * .5f - .56f * wide, edge = mix(top, low + .03f, clamp(max(lid, u1(wink) * side) * 1.06f, 0.f, 1.f));
  vec2 q = {x, mix(low - .05f, top + .06f, position.y)};
  F open = smoothstep(edge + soft, edge - soft, q.y) * smoothstep(low - soft, low + soft, q.y) * step(.0001f, wide);
  vec2 d = {q.x - gaze.x * .52f, q.y - (-.27f + gaze.y * .30f)}; F r = length(d), turn = atan(d.y, d.x), ray = .5f + .5f * sin(turn * 21.f + 2.6f * sin(turn * 5.f));
  vec3 c = mix(rgb(.93f, .90f, .85f), rgb(.80f, .58f, .50f), smoothstep(.85f, 1.68f, abs(x)));
  vec3 iris = mix(rgb(.20f, .095f, .035f), rgb(.56f, .31f, .12f), smoothstep(.24f, .56f, r) * (.45f + .55f * ray)) * (.80f + .55f * smoothstep(.35f, -.55f, d.y));
  iris = dyed(iris, dye(in, 3), (.42f + .62f * smoothstep(.24f, .56f, r) * (.45f + .55f * ray)) * (.80f + .55f * smoothstep(.35f, -.55f, d.y)));
  c = mix(c, iris, smoothstep(.66f + soft, .66f - soft, r)); c = mix(c, rgb(.075f, .035f, .02f), smoothstep(.54f, .64f, r) * smoothstep(.71f, .64f, r) * .85f);
  c = mix(c, rgb(.018f, .012f, .012f), smoothstep(.29f + soft, .29f - soft, r));
  c *= mix(.42f, 1.f, smoothstep(0.f, .42f, edge - q.y)) * mix(.72f, 1.f, smoothstep(0.f, .16f, q.y - low));
  c += rgb(1.f, .97f, .90f) * (smoothstep(.135f + soft, .135f - soft, length(vec2{d.x + .21f, d.y - .23f})) * .95f + smoothstep(.07f + soft, .07f - soft, length(vec2{d.x - .22f, d.y + .24f})) * .35f);
  F over = (q.y - edge) / max(.05f, top - edge), skin = smoothstep(edge - soft, edge + soft, q.y) * smoothstep(top + .10f, top - .04f, q.y) * step(.0001f, wide) * smoothstep(.01f, .12f, top - edge);
  vec3 lidded = mix(rgb(.86f, .60f, .42f), rgb(.62f, .36f, .23f), smoothstep(.45f, 1.f, over) * .8f + .25f * abs(x) / 1.7f) * (1.f - .10f * side * step(0.f, side));
  lidded = dyed(lidded, dye(in, 7), lidded.x * 1.1f);
  F line = .055f + .05f * smoothstep(-1.2f, 1.5f, outer), lash = smoothstep(line + soft, line - soft, abs(q.y - edge - line * .5f)) * smoothstep(1.86f, 1.62f, abs(x));
  F under = smoothstep(.035f + soft, .02f, abs(q.y - low)) * smoothstep(1.7f, 1.3f, abs(x)) * .45f;
  o.a = max(max(open, skin), max(lash, under)); c = mix(lidded, c, open); c = mix(c, rgb(.34f, .17f, .11f), under * (1.f - lash)); o.c = mix(c, rgb(.075f, .045f, .038f), lash);
  F out_ = sqrt(3.46f - min(x * x, 3.2f)); o.m = seen(U, gathered(U, vec3{side * 3.56f + x, q.y, 7.70f + out_}, vec3{fract(x * 31.7f), fract(q.y * 17.3f), fract(x * 7.1f + position.y * 5.3f)}, 46.f));
  o.a *= smoothstep(.10f, .40f, faced(U, vec3{x * .35f, (F)0.f, (F)1.f}).z) * rises(U, high(U, o.m), .11f); o.wide = dotSize(U, .102f * u1(fine), o.m); o.a = pick(o.a < .15f, (F)0.f, o.a); return o;
}

static Dots brahma_mouth(const Uniforms& U, Given in) {
  Dots o; const Dye gold = dye(in, 3); vec3 position = in.three(0); F jaw = u1(jaw), smile = u1(smile), pout = u1(pout), press = u1(press), bite = u1(bite), tongue = u1(tongue), u = position.x, u2_ = u * u, u4_ = u2_ * u2_, bone = -7.40f - jaw * 3.95f;
  F top = -7.28f - jaw * 1.40f * u4_ + smile * (.45f + .27f * u2_) + pout * (.37f - .50f * u2_) + press * (.02f + .45f * u2_);
  F low = -7.40f - jaw * (3.95f - 2.55f * u4_) + smile * (1.47f * u2_ - .75f) + pout * (.72f * u2_ - .82f) + press * (.15f + .32f * u2_) + bite * .22f * (1.f - u4_);
  F shut = -7.34f - jaw * 1.40f + smile * .72f - pout * .12f + press * .47f, ends = smoothstep(.80f, 1.f, abs(u)); top = mix(top, shut, ends); low = mix(low, shut, ends);
  F open = .12f + jaw * 3.95f + smile * 1.20f + pout * 1.19f - press * .13f - bite * .22f;
  vec2 q = {u * (2.30f - jaw * .33f * u2_ + smile * .58f * u2_ - pout * (.40f + .40f * abs(u))), mix(low, top, position.y)}; F soft = .05f, x = abs(q.x);
  o.a = smoothstep(.22f, .40f, open) * smoothstep(.0f, .06f, top - low); vec3 c = mix(rgb(.20f, .045f, .045f), rgb(.07f, .012f, .015f), smoothstep(-.9f, .2f, q.y - low));
  F back = bone + .42f + jaw * .75f + tongue * (.35f + jaw * 1.7f) * smoothstep(1.3f, 0.f, x), lies = smoothstep(soft, -soft, q.y - back + x * x * .32f) * smoothstep(1.62f, 1.45f, x);
  c = mix(c, mix(rgb(.50f, .15f, .15f), rgb(.80f, .37f, .35f), smoothstep(-.9f, 0.f, q.y - back + x * x * .32f)) * (1.f - .30f * exp(-x * x / .02f)), lies);
  F at = x / (.66f - .06f * x), side = floor(at), off = abs(fract(at) - .5f) * 2.f, gap = smoothstep(1.f, .80f, off), round_ = off * off * off, next = step(.5f, side) * step(side, (F)1.5f), eye = step(1.5f, side) * step(side, (F)2.5f);
  F upper = -7.74f + .035f * x * x + .06f * next + (.10f + .05f * eye) * round_, bite_ = abs(fract(x / (.47f - .03f * x)) - .5f) * 2.f, lower = bone - smile * .75f - pout * .82f + press * .15f + bite * .22f + .30f - .06f * bite_ * bite_ * bite_;
  F deep = mix(1.f, .16f, smoothstep(.55f, 2.05f, x)), first = smoothstep(upper - soft, upper + soft, q.y), second = smoothstep(lower + soft, lower - soft, q.y) * smoothstep(.10f, .24f, jaw); const vec3 dark = rgb(.19f, .05f, .045f);
  c = mix(c, mix(dark, dyed(rgb(.86f, .79f, .70f), gold, .86f), deep * mix(.40f, 1.f, smoothstep(1.f, .72f, bite_))), second);
  o.c = mix(c, mix(dark, dyed(rgb(1.f, .96f, .88f), gold, 1.f), deep * mix(.30f, 1.f, gap) * (1.f - .14f * off * off) * mix(.34f, 1.f, smoothstep(.02f, .34f, top - q.y))), first);
  F z = 10.f - .16f * q.x * q.x + pout * .95f - jaw * 1.95f * (1.f - position.y) * (1.f - .5f * u4_) - 3.f * position.y * (1.f - position.y) * (1.f - u2_);
  o.m = seen(U, gathered(U, vec3{q.x, q.y, z}, vec3{fract(q.x * 31.7f), fract(position.y * 17.3f), fract(q.x * 7.1f)}, 46.f));
  o.a *= smoothstep(.15f, .50f, faced(U, rgb(0.f, 0.f, 1.f)).z) * rises(U, high(U, o.m), .11f); o.wide = dotSize(U, (.070f + .012f * open + .030f * max(max(first, second), lies)) * u1(fine), o.m); o.a = pick(o.a < .15f, (F)0.f, o.a); return o;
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
  const Dye skin = dye(in, 3); o.c = dyed(mix(rgb(.40f, .20f, .10f), rgb(1.f, .74f, .40f), .15f + .85f * d), skin, .30f + .75f * d); o.a *= there(skin); o.wide = dotSize(U, .24f * u1(near), o.m); return o;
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
  o.c = mix(mix(rgb(1.f, .60f, .07f), rgb(1.f, .80f, .13f), smoothstep(len, 12.f, r)) * (.90f + .14f * chant + level * chant * .2f), petals, k); const Dye other = dye(in, 3); o.c = dyed(o.c, other, o.c.x); o.a *= there(other);
  o.wide = dotSize(U, mix(mix(.36f, .20f, smoothstep(14.f, len, r)), pick(edge > .5f, (F).33f, (F).22f), k) * u1(near), o.m); o.a *= rises(U, high(U, o.m), .11f); return o;
}

// ---- Plato ----

/** What the file says about his dots, as [settled] leaves it, and which parts of the face move them. */
enum Plato { P_at = 0, P_nor = 3, P_tone = 6, P_id = 7, P_dye = 10, P_mouth = 1, P_brow = 2, P_eye = 4, P_flies = 8 };
INL vec3 face(const Uniforms& U, vec3 p, F& seen_, unsigned has) {
  const vec3 mold = u3(mold); p.x *= mold.x;
  F front = smoothstep(70.f, 150.f, p.z); seen_ = 1.f;
  if (has & P_mouth && (on(U, U_jaw) || on(U, U_pout) || on(U, U_smile) || on(U, U_wide) || on(U, U_press) || on(U, U_bite))) {
    F jaw = u1(jaw), pout = u1(pout), smile = u1(smile), wide = u1(wide), press = u1(press), bite = u1(bite);
    F x = (p.x + 2.f) * mold.z, ax = abs(x), line = -61.f - mold.y * (x / 45.f) * (x / 45.f), over = p.y - line;
    F lips = smoothstep(58.f, 42.f, ax), under = step(over, 0.f), drop = mix(smoothstep(15.f, -85.f, over), max(under, 0.f), lips) * smoothstep(210.f, 60.f, abs(p.x + 2.f)) * smoothstep(40.f, 150.f, p.z);
    F rounded = exp(-over * over / 900.f) * smoothstep(75.f, 30.f, ax) * front, corner = exp(-(ax - 47.f) * (ax - 47.f) / 520.f - over * over / 620.f) * front;
    p.y -= jaw * drop * (40.f + 10.f * under * lips); p.z -= jaw * drop * 12.f; p.y += jaw * 5.f * lips * (1.f - under) * smoothstep(26.f, 0.f, over) * front;
    p.x -= x * pout * .36f * rounded / mold.z; p.z += pout * 13.f * rounded; p.x += sign(x) * smile * 9.f * corner / mold.z; p.y += smile * 11.f * corner;
    if (on(U, U_wide)) {
      p.x += x * wide * .42f * exp(-over * over / 1500.f) * smoothstep(105.f, 40.f, ax) * front / mold.z; p.y -= over * wide * .22f * rounded;
      p.y += wide * pick(over > (F)0.f, (F)4.5f, (F)-4.5f) * lips * exp(-over * over / 260.f) * front; p.z -= wide * 6.f * corner;
    }
    p.y -= over * press * .42f * rounded; p.z -= press * 4.f * rounded; p.y += bite * 9.f * under * rounded * lips; p.z -= bite * 9.f * under * rounded;
  }
  if (has & P_brow && (on(U, U_brow) || on(U, U_frown))) {
    F brow = u1(brow), frown = u1(frown), by = (p.y - 119.f) / 21.f, bx = (abs(p.x) - 24.f) / 24.f, b = exp(-by * by) * smoothstep(6.f, 26.f, abs(p.x)) * smoothstep(158.f, 112.f, abs(p.x)) * front, above = smoothstep(112.f, 135.f, p.y) * smoothstep(225.f, 150.f, p.y) * smoothstep(170.f, 100.f, abs(p.x)) * front, in_ = exp(-bx * bx);
    p.y += brow * (15.f * b + 8.f * above * (1.f - b)); p.x -= sign(p.x) * frown * 8.f * in_ * b; p.y -= frown * 8.f * in_ * b; p.z += frown * 5.f * in_ * b;
  }
  if (has & P_eye) {
    F wink = u1(wink); I left = p.x < (F)0.f; vec2 q = {p.x - pick(left, (F)-72.f, (F)76.f), p.y - pick(left, (F)86.f, (F)90.f)}; F arch = sqrt(max(0.f, 1.f - q.x * q.x / 1764.f)), shut = max(u1(lid), pick(left, -wink, wink)), edge = (12.5f - 25.f * shut) * arch;
    I near_ = front > .3f & abs(q.x) < 41.f, lid_ = near_ & q.y > 12.f * arch & q.y < 38.f;
    p.y -= pick(lid_, shut * 24.f * arch * (38.f - q.y) / (38.f - 12.f * arch), (F)0.f); seen_ = pick(near_ & ~(q.y > 12.f * arch) & q.y > edge & q.y > -13.f * arch, (F)0.f, (F)1.f);
  }
  p.x /= mold.x; return p;
}
/** The same for him as [brahma_grown]. */
INL vec3 plato_grown(const Uniforms& U, vec3 p, F& wider) {
  vec3 n = p - rgb(0.f, 24.f, 206.f), e = {p.x - sign(p.x) * 176.f, p.y - 44.f, p.z + 8.f}; F a = u1(nosed) * exp(-n.x * n.x / 1500.f - n.y * n.y / 2300.f) * smoothstep(-4.f, 20.f, n.z), b = u1(eared) * exp(-dot(e, e) / 5200.f);
  wider = 1.f + .8f * (a + b); return n * a + e * b;
}
static Dots plato_stone(const Uniforms& U, Given in) {
  Dots o; vec3 nor = in.three(P_nor), id = in.three(P_id), N = turned(U, nor); F tone = in(P_tone), t = u1(t), level = u1(level); vec4 w = u4(w);
  F go = 0.f; const bool flies = in.has & P_flies && U.u[U_w][1] > .002f; if (flies) go = smoothstep(.0f, 1.f, w.y * 1.5f - id.y * .5f) * step(id.x, .26f);
  o.m = rgb(0.f, 0.f, -1.f); o.a = 0.f; o.wide = 0.f; o.c = rgb(0.f, 0.f, 0.f); if (U.u[U_gather][0] >= 1.f && all(N.z < -.22f & go <= (F)0.f)) return o;
  F seen_, wider = 1.f; vec3 p = face(U, in.three(P_at), seen_, in.has); if (on(U, U_nosed) || on(U, U_eared)) p += plato_grown(U, in.three(P_at), wider); const Dye other = dye(in, P_dye); F out_ = 0.f, glow = 0.f;
  if (U.u[U_w][0] * U.u[U_level][0] > .002f) { F v = .5f + .5f * sin(length(p.xy()) * .040f + t * 6.5f), in_ = v * v * v * v * v * w.x * level; out_ += in_ * 13.f; glow += in_ * .8f; }
  if (U.u[U_w][3] * U.u[U_level][0] > .002f) { F mouth = length(p - rgb(-2.f, -70.f, 240.f)), v = .5f + .5f * sin(mouth * .050f - t * 10.f), away = v * v * v * v * exp(-mouth * .0062f) * w.w * level; out_ += away * 7.f * smoothstep(40.f, 110.f, mouth); glow += away * .5f; }
  F hit = 0.f; if (U.u[U_beam][0] < 3000.f) { F h = (p.y - u1(beam)) / 17.f; hit = exp(-h * h); out_ += hit * (8.f + 46.f * id.y * id.y); glow += hit * 1.2f; }
  p += nor * (out_ + sin(t * 1.4f + id.x * 40.f) * .7f);
  if (flies && any(go > (F)0.f)) {
    F turn = t * (.6f + .5f * id.z) + fract(id.y * 13.7f + id.z * 3.1f) * 6.283f, r = 330.f + 110.f * fract(id.y * 17.3f);
    p = mix(p, vec3{cos(turn) * r, 40.f + (fract(id.x * 91.7f) - .5f) * 600.f + 60.f * sin(turn * 2.f + id.y * 6.f), sin(turn) * r}, go); glow += go * .9f;
  }
  if (U.u[U_poke][2] > .002f) { vec3 poke = u3(poke); vec2 d = {p.x - poke.x, p.y - poke.y}; F f = exp(-dot(d, d) / 5200.f) * poke.z; vec2 n = normalize(vec2{d.x + .01f, d.y + .01f}) * (f * 46.f); p.x += n.x; p.y += n.y; p.z += f * 60.f * (id.z - .3f); glow += f * .5f; }
  if (U.u[U_gather][0] < 1.f) p = gathered(U, p, id, 620.f);
  o.m = seen(U, p); vec3 V = normalize(o.m * -1.f);
  F see = dot(N, V), light = .62f + .56f * max(N.x * -.5080f + N.y * .5588f + N.z * .6554f * 1.0009f, 0.f), rim = 1.f - max(see, 0.f), lit = tone * light; rim = rim * rim * rim;
  o.a = mix(smoothstep(.0f, .24f, see), .9f, max(go, 1.f - smoothstep(.6f, 1.f, u1(gather)))) * mix(1.f, seen_, 1.f - go) * mix(1.f, .62f, w.z * (1.f - hit));
  o.c = mix(rgb(.30f, .46f, .98f), rgb(1.f, 1.f, 1.f), smoothstep(.34f, .86f, lit)) * (.26f + .84f * lit); o.c = dyed(o.c, other, .30f + .80f * lit);
  o.c = mix(o.c, u3(tint), clamp(glow * .75f + rim * .45f * u1(amount), 0.f, .92f)); o.a *= min(1.f, mix(mix(.45f + .7f * lit, (F)1.f, .6f * other.share), clamp(1.55f - 1.05f * lit, .42f, 1.f), u1(dense)) + glow) * there(other);
  o.wide = dotSize(U, mix(2.85f + .70f * tone, 3.1f / max(tone, .5f), u1(dense)) * wider * u1(fill) * (1.f + .5f * min(glow, 1.f)), o.m); return o;
}
static int settled_plato(std::vector<std::vector<float>>& rows, int many) {
  for (int i = 0; i < many; i++) {
    float &x = rows[P_nor][i], &y = rows[P_nor + 1][i], &z = rows[P_nor + 2][i]; const float one = 1.f / std::fmax(std::sqrt(x * x + y * y + z * z), 1e-6f); x *= one; y *= one; z *= one; for (int d = 0; d < 3; d++) rows[P_at + d][i] /= 50.f;
  }
  return many;
}
static unsigned has_plato(const std::vector<std::vector<float>>& rows, int i) {
  const float x = rows[P_at][i], y = rows[P_at + 1][i], z = rows[P_at + 2][i], ax = std::fabs(x + 2.f);
  // As far as each of them reaches at most on any of the faces, with what the others may have moved a dot before.
  return (z > 40.f && ax < 250.f && y < 80.f ? P_mouth : 0) | (z > 70.f && y > 40.f && y < 245.f && ax < 210.f ? P_brow : 0) | (z > 60.f && ax > 12.f && ax < 155.f && std::fabs(y - 88.f) < 75.f ? P_eye : 0) | (rows[P_id][i] <= .26f ? P_flies : 0);
}

// position 0, q 3, dye 5
static Dots plato_inner(const Uniforms& U, Given in) {
  Dots o; vec3 p = in.three(0); vec2 q = {in(3), in(4)}; const vec3 mold = u3(mold); F jaw = u1(jaw), wide = u1(wide), tongue = u1(tongue), x = p.x + 2.f, line = -61.f - mold.y * (x / 45.f) * (x / 45.f), top = line + jaw * 5.f + wide * 4.f, low = line - jaw * 45.f - wide * 4.f + u1(bite) * 7.f, side = 44.f * (1.f + wide * .36f - u1(pout) * .34f), arch = sqrt(max(0.f, 1.f - x * x / (side * side)));
  I teeth = q.x < .5f; F tip = q.y * q.y; p.y = pick(teeth, p.y + line, mix(low + min(15.f, (top - low) * .36f) * q.y, top - 9.f, tongue * tip) - x * x * .005f);
  p.z += pick(teeth, (F)0.f, tongue * (1.f - tongue) * tip * 60.f); F mid = (top + low) * .5f, half_ = (top - low) * .5f * arch;
  F light = pick(teeth, q.y * mix(.55f, 1.f, smoothstep(0.f, 5.f, top - p.y)) * (1.f - .45f * u1(pout)), .12f + q.y * (.36f + .30f * tongue)); p.x = (x / mold.z - 2.f) / mold.x; o.m = seen(U, p);
  o.a = smoothstep(half_ + .5f, half_ - 2.5f, abs(p.y - mid)) * step(2.5f, top - low) * smoothstep(.9f, 1.f, u1(gather)) * (.10f + .90f * light) * smoothstep(.2f, .6f, faced(U, rgb(0.f, 0.f, 1.f)).z);
  const Dye other = dye(in, 5); o.c = dyed(mix(rgb(.46f, .60f, 1.f), rgb(1.f, 1.f, 1.f), light), other, .45f + .65f * light); o.a *= there(other); o.wide = dotSize(U, pick(teeth, 1.6f + .6f * light, (F)2.f), o.m); return o;
}

static Dots plato_eyes(const Uniforms& U, Given in) {
  Dots o; vec3 p = in.three(0); vec2 e = {in(3), in(4)}, gaze = u2(gaze); I left = e.x < .5f; p.x += gaze.x * 13.f; p.y += gaze.y * 5.5f; p.z -= dot(gaze, gaze) * 3.f;
  F y = p.y - pick(left, (F)86.f, (F)90.f), x = p.x - pick(left, (F)-72.f, (F)76.f), arch = sqrt(max(0.f, 1.f - x * x / 1764.f));
  o.a = e.y * smoothstep(.85f, 1.f, u1(gather)) * smoothstep(-1.5f, 1.5f, (12.5f - 25.f * max(u1(lid), pick(left, -u1(wink), u1(wink)))) * arch - y) * smoothstep(-1.5f, 1.5f, y + 13.f * arch);
  p.x /= U.u[U_mold][0]; o.m = seen(U, p); o.a *= smoothstep(.15f, .5f, faced(U, rgb(0.f, 0.f, 1.f)).z); o.c = mix(rgb(1.f, .70f, .46f), mix(u3(tint), rgb(1.f, 1.f, 1.f), .25f), u1(amount)) * (1.f + .3f * u1(level)); const Dye other = dye(in, 5); o.c = dyed(o.c, other, 1.1f + .3f * u1(level)); o.a *= there(other); o.wide = dotSize(U, 3.1f, o.m); return o;
}

static Dots plato_air(const Uniforms& U, Given in) {
  Dots o; vec3 id = in.three(0); F t = u1(t); I says = id.z <= .62f; F talk = pick(says, (F)1.f, (F)0.f), k = fract(t * pick(says, (F).42f, (F).07f) + id.x), ang = id.y * 6.283f;
  vec3 word = {-2.f + cos(ang) * (20.f + k * 330.f), -72.f + sin(ang) * (8.f + k * 220.f) - k * 40.f, 240.f + k * 190.f * (1.f - k) + sin(ang * 3.f + t) * 22.f * k};
  vec3 fall = {(fract(id.x * 7.13f + id.y * 3.7f) - .5f) * 300.f * (1.f + k * .8f) + sin(t + id.y * 30.f) * 14.f, -300.f - k * 230.f + 40.f * fract(id.y * 11.3f), 120.f + (fract(id.y * 5.9f) - .5f) * 220.f};
  o.m = seen(U, mix(fall, word, talk)); F begins = smoothstep(0.f, .1f, k); o.a = pick(says, u4(w).w * u1(level) * (1.f - k) * begins * .95f, (1.f - k) * begins * .5f) * smoothstep(.9f, 1.f, u1(gather));
  o.c = mix(dyed(rgb(.72f, .83f, 1.f), dye(in, 3), 1.f), u3(tint), talk * .85f); o.wide = dotSize(U, pick(says, 2.2f + 2.2f * id.y, (F)2.3f), o.m); return o;
}

static Dots plato_solids(const Uniforms& U, Given in) {
  Dots o; o.m = seen(U, in.three(0)); vec4 w = u4(w); o.a = (.42f + .58f * max(w.y, w.z)) * smoothstep(-.9f, .7f, (o.m.z - U.view[14]) / scale(U)) * smoothstep(.7f, 1.f, u1(gather)); const Dye other = dye(in, 3); o.a *= there(other);
  o.c = mix(dyed(rgb(.86f, .92f, 1.f), other, 1.f), u3(tint), u1(amount) * .7f); o.wide = max(1.6f, .030f * scale(U) / (u1(pixel) * -o.m.z) * u1(ratio)); return o;
}

// ---- What his dots can become, and what he wears ----

/** The order of the numbers is that of the inputs in Shape.kt. */
enum Form { F_at = 0, F_id = 3, F_from = 4, F_way = 7, F_col = 10, F_was = 13 };
static Dots form(const Uniforms& U, Given in) {
  Dots o; const float* pose = U.u[U_pose]; const float be = U.u[U_be][0]; const bool there = be >= 1.f, flies = U.u[U_w][1] > .002f; F id = in(F_id), other = fract(id * 57.31f), k = clamp(be * 1.6f - id * .6f, 0.f, 1.f), t = u1(t), level = u1(level); k = k * k * (3.f - 2.f * k); vec4 w = u4(w);
  auto posed = [&](vec3 p) { F x = pose[0] * p.x + pose[1] * p.z, z = pose[0] * p.z - pose[1] * p.x; return vec3{x, pose[2] * p.y - pose[3] * z, pose[3] * p.y + pose[2] * z}; };
  vec3 N = posed(in.three(F_way)), n = turned(U, N), was = in.three(F_was); o.m = rgb(0.f, 0.f, -1.f); o.a = 0.f; o.wide = 0.f; o.c = was;
  F go = 0.f; if (flies) go = smoothstep(0.f, 1.f, w.y * 1.5f - other * .5f) * step(fract(id * 13.7f), .10f);
  if (there && all(n.z < -.22f & go <= (F)0.f)) return o;
  vec3 p = in.three(F_at) * 2.f; if (on(U, U_sinks)) { F lips = U.u[U_sinks][1]; p.y -= u1(sinks) * smoothstep(lips + .02f, lips - .02f, p.y); } p = posed(p); F glow = 0.f, lift = sin(t * 1.4f + id * 40.f) * .002f;
  if (U.u[U_w][3] * U.u[U_level][0] > .002f) { F v = .5f + .5f * sin(length(p - rgb(0.f, 0.f, .8f)) * 11.f - t * 10.f), away = v * v * v * v * w.w * level; lift += away * .040f; glow += away * .35f; }
  if (U.u[U_w][0] * U.u[U_level][0] > .002f) { F v = .5f + .5f * sin(length(p.xy()) * 9.f + t * 6.5f), in_ = v * v * v * v * v * w.x * level; lift += in_ * .055f; glow += in_ * .45f; }
  if (U.u[U_beam][0] < 9.f) { F h = (p.y - u1(beam)) / .05f, hit = exp(-h * h); lift += hit * .05f; glow += hit * .5f; }
  p += N * lift;
  if (flies && any(go > (F)0.f)) { F turn = t * (.6f + .5f * other) + id * 43.98f, r = 1.02f + .22f * other; p = mix(p, vec3{cos(turn) * r, (fract(id * 91.7f) - .5f) * 1.5f, sin(turn) * r}, go); glow += go * .5f; }
  if (!there) { F out_ = sin(k * 3.14159f) * (.12f + .34f * other), round_ = id * 43.98f + k * 4.5f; p = mix(in.three(F_from) * 2.f, p, k) + vec3{cos(round_), .7f * sin(round_ * 1.3f), sin(round_)} * out_; }
  o.m = seen(U, p); const float one = 1.f / std::sqrt(.5f * .5f + .56f * .56f + .66f * .66f); const vec3 L = rgb(-.5f * one, .56f * one, .66f * one); vec3 V = normalize(o.m * -1.f); F see = dot(n, V), rim = 1.f - max(see, 0.f), shine = max(dot(n, normalize(L + V)), 0.f), s4 = shine * shine; s4 = s4 * s4; F s8 = s4 * s4;
  o.a = mix((F)1.f, smoothstep(-.02f, .14f, see), smoothstep(.75f, 1.f, k) * (1.f - go));
  vec3 lit = in.three(F_col) * (.34f + .78f * max(dot(n, L), 0.f)) + .15f * (s8 * s8 * s8 * s4) + rgb(.72f, .84f, 1.f) * (.045f + .24f * rim * rim * rim);
  o.c = there ? lit : mix(was, lit, smoothstep(.2f, .85f, k)); o.c = mix(o.c, u3(tint), clamp(glow, 0.f, .7f)); o.wide = dotSize(U, mix((F).0075f, u1(fill), k), o.m); return o;
}

// ---- The ball of dots, and the nerves round it ----

/** How loud it was at [q] of the last second, from 0, which is now, to 1. */
INL F said(const Uniforms& U, F q) {
  q = clamp(q, 0.f, 1.f) * 32.f; const F from = floor(q), k = q - from; F a, b; for (int i = 0; i < 8; i++) { const int at = (int)from[i]; a[i] = U.heard[at]; b[i] = U.heard[at + 1]; } return mix(a, b, k);
}
INL vec3 swung(vec3 p, F a) { F c = cos(a), s = sin(a); return {p.x * c + p.z * s, p.y, p.z * c - p.x * s}; }
/** at 0, id 3, dye 6 */
static Dots ball(const Uniforms& U, Given in) {
  const vec3 one = in.three(0), id = in.three(3); const Dye own = dye(in, 6); const float *act = U.u[U_act], *moves = U.u[U_moves], *w = U.u[U_w], t = U.u[U_t][0], level = U.u[U_level][0]; const bool solid = U.u[U_solid][0] > .5f; vec3 u = one, p = one; F glow = 0.f; Dots o;
  if (w[1] > .002f) {
    const float th = w[1]; F y = (one.y * .5f + .5f) * 7.f, b = min(floor(y), 6.f), q = (b + .5f + (y - b - .5f) * (1.f - .46f * th)) / 7.f * 2.f - 1.f, r = mix((F)1.f, sqrt(1.f - q * q) / max(sqrt(1.f - one.y * one.y), .02f), (F)th) * (1.f + th * .13f * sin(b * 2.3f + t * 1.7f));
    p = swung(vec3{one.x * r, mix(one.y, q, (F)th), one.z * r}, u1(spin) * (mod(b, 2.f) * 2.f - 1.f) * (1.f + step(1.5f, mod(b, 3.f)))); u = normalize(p); glow = th * .22f * (.5f + .5f * sin(b * 2.3f + t * 1.7f));
  }
  if (w[2] > .002f) {
    const float seeks = w[2]; F turn = atan(p.x, p.z), page = (floor(turn * 1.90986f) + .5f) / 1.90986f, d = mod(page * 2.f - t * 3.f + 3.14159f, (F)6.28318f) - 3.14159f, open = exp(d * d * -1.6f) * seeks;
    p = swung(p, (page - turn) * (.30f * seeks)); u = normalize(p); p.x *= 1.f + open * .34f; p.z *= 1.f + open * .34f; glow += open * .55f;
  }
  const vec3 n = u; const F front = atan(sqrt(1.f - u.z * u.z), u.z) * (1.f / 3.14159f); const float quick = t * moves[1], fine = moves[2];
  F sea = sin(u.x * (2.4f * fine) + quick * 1.1f) * cos(u.y * (3.1f * fine) - quick * .8f) + .6f * sin((u.z + u.y) * (2.7f * fine) + quick * .65f) + .35f * sin((u.x - u.z) * (5.3f * fine) - quick * 1.4f), off = moves[0] * (1.f - .8f * w[0]) * (1.f - .6f * w[1]) * sea;
  if (w[0] > .002f) { F in_ = said(U, 1.f - front * 2.f) * step(front, .5f) * w[0]; off += in_ * .17f; glow += in_ * .75f; }
  if (w[3] > .002f) { F away = said(U, front * 1.15f) * w[3]; off += away * (.30f - .16f * front) + w[3] * level * .085f * sin(u.x * (6.f * fine) + t * 5.f) * sin(u.y * (7.f * fine) - t * 6.f); glow += away * .55f; }
  if (w[2] > .002f) { F comb = (dot(p, rgb(.33f, .92f, .2f)) - u1(beam)) / .075f, hit = exp(-comb * comb) * w[2]; off += hit * .06f; glow += hit * 1.1f; }
  if (const float chants = U.u[U_chant][0]; chants > .002f) {
    F inner = 1.f - smoothstep(.24f, .30f, front), leaf = abs(cos((atan(u.y, u.x) + t * .12f) * 4.f + inner * 1.5708f)), side = smoothstep(.02f, .16f, front) * (1.f - smoothstep(.52f, .62f, front));
    off += chants * side * (leaf * .36f - .15f + inner * .10f) * (.75f + level * .6f); glow += chants * side * (.10f + level * .35f) * leaf * leaf;
  }
  if (act[2] > .002f) { off += act[2] * .42f * pow(max(.5f + .5f * sin(u.x * 8.f + t * 9.f) * sin(u.y * 9.f - t * 7.f) * sin(u.z * 8.f + t * 6.f), 1e-5f), 2.6f); glow += act[2] * .25f; }
  p += n * off; if (act[0] > .002f) p += u * (act[0] * (.12f + id.z * id.z * 1.25f));
  if (act[3] > .002f) { F by = 1.f - act[3] * (.62f * smoothstep(-.5f, 1.05f, p.y) - .10f); p.x *= by; p.z *= by; p.y += act[3] * (.22f * smoothstep(.1f, 1.f, p.y) - .12f); }
  if (std::fabs(act[1]) > .002f) p = swung(p, p.y * act[1]);
  F go = 0.f; if (w[1] > .002f) {
    go = smoothstep(0.f, 1.f, w[1] * 1.6f - id.y * .6f) * step(.87f, fract(id.z * 7.31f));
    if (any(go > (F)0.f)) { F turn = quick * 1.4f * (.55f + .5f * fract(id.y * 5.7f)) + id.y * 43.98f, r = 1.24f + .26f * fract(id.x * 17.3f); p = mix(p, vec3{cos(turn) * r, sin(turn * 2.f + id.x * 6.f) * .03f + .16f * cos(turn) + (fract(id.x * 91.7f) - .5f) * .05f, sin(turn) * r}, go); glow += go * .7f; }
  }
  if (const float loads = U.u[U_load][0]; loads > .002f && !solid) {
    F q = fract((u.y * .5f + .5f) * .62f - t * .36f + id.y * .05f), off_ = (1.f - smoothstep(.22f, .50f, q)) * smoothstep(0.f, .15f, q) * loads, edge = min(q, 1.f - q) * 20.f;
    p = swung(p * (1.f + off_ * (.10f + .62f * id.z * id.z)), off_ * (.9f + 1.3f * id.x)); p.y += off_ * .16f * id.x; glow += exp(-edge * edge) * .8f * loads + off_ * .25f; go = max(go, min(off_ * 3.f, 1.f));
  }
  if (U.u[U_poke][2] > .002f) {
    const float hold = U.u[U_poke][2]; vec2 d = {p.x - U.u[U_poke][0], p.y - U.u[U_poke][1]}; F near = length(d), press = exp(-near * near / .045f) * hold * step(-.1f, p.z), ring = (near - .40f) / .11f; ring = exp(-ring * ring) * hold * step(0.f, p.z);
    p.z -= press * .62f; F push = press * .10f / max(near, .01f); p.x += d.x * push; p.y += d.y * push; p += n * (ring * .09f); glow += ring * .25f;
  }
  p = gathered(U, p, id, 1.5f); vec3 m = seen(U, p), N = turned(U, n); const float gone = 1.f - smoothstep(.6f, 1.f, u1(gather))[0], free = std::fmax(std::fmin(1.f, act[0] * 2.5f), gone); const F faces = dot(N, normalize(m * -1.f)), loose = max(go, free);
  o.m = m; o.a = 0.f; o.wide = 0.f; o.c = one; if (all(faces < (F)-.02f & loose <= (F)0.f)) return o;
  F h = clamp(u.y * .5f + .5f, 0.f, 1.f) * 2.f, first = clamp(h, 0.f, 1.f), then = clamp(h - 1.f, 0.f, 1.f); vec3 low = mix(mix(u3(low2), u3(low1), first), u3(low0), then), up = mix(mix(u3(up2), u3(up1), first), u3(up0), then);
  F cx = p.x - .13f, cy = p.y - .10f, core = exp((cx * cx + cy * cy) * -9.f) * step(0.f, p.z) * (.55f + level * .9f + w[1] * .25f * (1.f + std::sin(t * 5.f)));
  const F shows = u1(see) * there(own);
  if (solid) { o.c = dyed(low * (F).42f, own, .30f) + u3(up1) * (core * .55f); o.a = shows * (1.f - loose) * smoothstep(.12f, .55f, faces); o.m.z -= .05f * scale(U); o.wide = dotSize(U, u1(fill) * (4.2f + U.u[U_chant][0] * 3.f), o.m); return o; }
  F lit = dot(N, rgb(-.5077f, .6295f, .6092f) / (F)1.0111f), x = smoothstep(-.35f, .92f, lit), rim = 1.f - clamp(faces, 0.f, 1.f);
  vec3 v = dyed(mix(low, up, x), own, .42f + .72f * x) + mix(up, rgb(1.f, 1.f, 1.f), (F).3f) * (rim * rim * rim * .35f); o.c = mix(v, u3(hot), clamp(glow + core * .62f, 0.f, .88f)) * (F)(1.f - U.u[U_dimmed][0] * .5f);
  o.a = shows * mix(smoothstep(-.02f, .22f, faces), (F)1.f, loose); o.wide = dotSize(U, u1(fill) * (.80f + .26f * x + .45f * min(glow, 1.f)) * (1.f - .25f * loose), o.m); return o;
}

INL vec3 flesh(vec3 n, vec3 own) {
  F rim = 1.f - max(n.z, 0.f), shine = max(n.x * -.3029f + n.y * .5554f + n.z * .8078f, 0.f), light = max(n.x * -.3980f + n.y * .6965f + n.z * .5970f, 0.f); shine *= shine; shine *= shine; shine *= shine; shine *= shine;
  return own * (.20f + .34f * light) + (own * (F).75f + .22f) * (rim * rim * .95f) + rgb(.9f, .97f, 1.f) * (shine * shine * .3f);
}
INL F calm(const Uniforms& U, F y) { const float* q = U.u[U_quiet]; return (1.f - smoothstep(q[1] - 46.f, q[1] - 4.f, y)) * mix((F)q[2], (F)1.f, smoothstep(q[0] - 22.f, q[0] + 6.f, y)); }
INL Dots put(const Uniforms& U, vec2 p, F wide, vec3 colour, float power) {
  Dots o; const float faint = std::fmin(std::fmax((1.f - power) * .86f, 0.f), .96f), k = std::fmin(std::fmax(power / .10f, 0.f), 1.f); o.c = mix(colour, u3(behind), (F)faint); o.a = k * k * (3.f - 2.f * k) * calm(U, p.y); o.wide = max((F)1.2f, wide * u1(ratio));
  o.m = {p.x / U.u[U_room][0] * 2.f - 1.f, 1.f - p.y / U.u[U_room][1] * 2.f, (F)0.f}; o.flat = (I)-1; return o;
}
INL F bump(F x, float sharp) { x = fract(x) - .5f; return exp(x * x * -sharp); }
INL F signal(const Uniforms& U, F d, F luck) {
  const float *w = U.u[U_w], t = U.u[U_t][0]; F run = 0.f; if (w[0] + w[3] < .998f) run += bump(d * .6f - t * .16f + luck, 300.f) * .7f * (1.f - w[0] - w[3]); if (w[1] > .002f) run += w[1] * 1.5f * bump(d * 1.1f - t * (.55f + .5f * luck) + luck * 7.f, 90.f);
  if (w[2] > .002f) { F seek = d - (std::sin(t * 2.1f) * .5f + .5f) * 1.1f; run += exp(seek * seek * -50.f) * 1.8f * w[2]; } if (w[3] > .002f) run += said(U, d) * w[3] * 1.9f; if (w[0] > .002f) run += said(U, 1.f - d) * w[0] * 1.7f; return run;
}
/** at 0, side 3, e 6, way, luck, thick */
static Dots nerve(const Uniforms& U, Given in) {
  const float *pose = U.u[U_pose], t = U.u[U_t][0], be = U.u[U_be][0], *me = U.u[U_me]; const vec3 at = in.three(0); const F e = in(6), way = in(7), luck = in(8); vec3 m = at;
  auto posed = [&](vec3 p) { p = {pose[0] * p.x - pose[1] * p.y, pose[1] * p.x + pose[0] * p.y, p.z}; return vec3{pose[2] * p.x + pose[3] * p.z, p.y, pose[2] * p.z - pose[3] * p.x}; };
  if (U.u[U_sways][0] > 0.f) { F far_ = max(length(at) - .8f, 0.f) * u1(sways); m.x += sin(t * .9f + at.y * 3.f + luck * 9.f) * far_; m.y += sin(t * .8f + at.x * 3.f + luck * 5.f) * far_; }
  m = posed(m * (F)(.36f + .64f * be)); vec3 out_ = posed(in.three(3)) * (F)be; F each = e / max(length(out_.xy()), 1e-5f); vec3 n = {out_.x * each, out_.y * each, sqrt(1.f - e * e)}, tint = u3(tint);
  F run = min(signal(U, way * .5f, luck), 1.15f) * u1(amount); return put(U, {me[0] + (m.x + out_.x * e) * me[2], me[1] - (m.y + out_.y * e) * me[2]}, in(9) * (me[2] * be), flesh(n, tint) + (tint * (F).8f + .22f) * run, U.u[U_see][0]);
}
/** place 0 */
static Dots axon(const Uniforms& U, Given in) {
  const float *b = U.u[U_body], *s_ = U.u[U_stream], t = U.u[U_t][0], dx = b[2] - b[0], dy = b[3] - b[1], bend = s_[0] * 6.2832f, first = .13f * std::sin(bend), many = std::fmax(2.f, std::floor(std::sqrt(dx * dx + dy * dy) / 24.f)); const F s = in(0), e = in(1);
  auto along = [&](F k) { F by = sin(k * 3.1416f) * (first + .055f * sin(k * 6.2832f + bend * 3.f) + .018f * sin(t * .7f + bend * 5.f + k * 4.f)); return vec2{b[0] + dx * k - dy * by, b[1] + dy * k + dx * by}; };
  F end = abs(s - .5f) * 2.f, piece = abs(fract(s * many) - .5f) * 2.f; end *= end; end *= end; piece *= piece; piece *= piece; piece *= piece; F half = s_[1] * ((.72f + .42f * (1.f - piece)) * (1.f - end) + 2.3f * end) * (1.f + s_[2] * .5f);
  vec2 p = along(s), way = normalize(along(s + .02f) - p); vec3 own = mix(u3(tint), u3(tone), s); F run = signal(U, .28f + s * .72f, (F)s_[0]) * (.45f + .55f * s_[2]); if (s_[2] > .002f) run += s_[2] * (.12f + bump(s * .8f - t * .9f, 70.f) * s_[2]);
  F by = e * half * .62f; return put(U, {p.x - way.y * by, p.y + way.x * by}, half * .95f + .5f, flesh(vec3{-way.y * e, way.x * e * -1.f, sqrt(1.f - e * e)}, own) * (F)1.05f + (own * (F).7f + .45f) * run + own * (F)(s_[2] * .25f), U.u[U_see][0]);
}
/** at 0, kind 3 */
static Dots cell(const Uniforms& U, Given in) {
  const float* me = U.u[U_me]; const vec3 at = in.three(0), tint = u3(tint); const F kind = in(3);
  vec3 own = pick(kind < .5f, tint * (F).92f + .10f, pick(kind < 1.5f, mix(tint * (F).46f, u3(behind), (F).18f), pick(kind < 2.5f, tint * (F).85f + .16f, rgb(1.f, .98f, .94f))));
  return put(U, {me[0] + at.x * me[2], me[1] - at.y * me[2]}, at.z * (2.f * me[2]), own + (tint * (F).4f + .1f) * u1(amount), U.u[U_see][0]);
}
static Dots halo(const Uniforms& U, Given) { const float *me = U.u[U_me], see = U.u[U_see][0]; Dots o = put(U, {(F)me[0], (F)me[1]}, (F)(me[2] * 2.f), u3(tint), 1.f); o.a *= (.30f + .40f * U.u[U_amount][0]) * see * see; return o; }

// ---- Iris ----

INL F swept(const Uniforms& U, F a) { if (U.u[U_w][2] < .002f) return (F)0.f; F d = mod(a - u1(scan) + 3.14159f, 6.28318f) - 3.14159f; return exp(-d * d * 5.f); }
/** One of his fibres, times eight: first what is the same all along it, and then where it is at [s]. */
struct Fibre {
  const Uniforms& U; vec4 h; F from, way, rise, len, lit, sway; bool rings;
  Fibre(const Uniforms& U, F a, vec4 h) : U(U), h(h) {
    F t = u1(t), level = u1(level); vec4 w = u4(w); F side = pick(h.x > .5f, (F)1.f, (F)-1.f), k = swept(U, a); a += u1(spin) * side * (.4f + .6f * h.x);
    const float tufts = 74.f; F tuft = (floor(a * tufts / 6.28318f) + .5f) * 6.28318f / tufts; from = a; way = (tuft - a) * .42f;
    rise = mix(.04f, 1.22f, h.x * h.x * .55f + h.x * .45f) * (1.f + .07f * sin(t * .9f + h.y * 6.28f)); len = (.56f + .5f * h.y) * mix(1.06f, .74f, h.x); lit = k * w.z;
    if (U.u[U_w][0] > .002f) { F b = a + way * .5f, sound = .5f + .5f * sin(b * 5.f + t * 3.1f) * sin(b * 3.f - t * 2.3f); rise += w.x * (.18f + .34f * level * sound); len *= 1.f + w.x * (level * (.06f + .36f * sound) - .08f); lit += w.x * level * sound * .22f; }
    way += w.y * side * (1.15f + .35f * sin(t * 1.4f)); len *= 1.f - .10f * w.y; rise *= 1.f - .45f * w.z * (1.f - k); len *= 1.f - .30f * w.z + w.z * k * 1.0f;
    rings = U.u[U_level][0] * U.u[U_w][3] > .0004f; len *= 1.f + .16f * level * w.w; sway = .05f * sin(t * 1.7f + h.w * 6.28f);
  }
  vec3 at(float s, F& glow) const {
    F t = u1(t), ring = 0.f; vec4 w = u4(w); glow = lit; if (rings) { ring = sin(s * 5.5f - t * 9.f + h.y * .8f) * u1(level) * w.w; glow += max(ring, 0.f) * .55f; }
    F a = from + way * s; a += s * s * (.085f * sin(t * .8f + a * 3.f + h.z * 6.28f) + sway) * (1.f - .5f * w.y); F e = rise * (1.f - .42f * s) + ring * .22f, r = u1(open) + len * s * cos(e);
    vec3 p = {cos(a) * r, sin(a) * r, len * s * sin(e) + ring * .06f * s};
    if (on(U, U_happy) || on(U, U_low)) p.y += u1(happy) * smoothstep(.35f, -.75f, p.y) * (.62f - .34f * p.x * p.x) - u1(low) * smoothstep(-.25f, .85f, p.y) * (.50f - .22f * p.x * p.x);
    if (U.u[U_poke][2] > .002f) { vec3 poke = u3(poke); vec2 d = {p.x - poke.x, p.y - poke.y}; F f = exp(-dot(d, d) * 11.f) * poke.z * s; vec2 n = normalize(vec2{d.x + .0001f, d.y + .0001f}) * (f * .30f); p.x += n.x; p.y += n.y; p.z -= f * .34f; }
    return p;
  }
};
INL vec3 rod(const Uniforms& U, F end, F a) {
  F t = u1(t), level = u1(level), k = swept(U, a), sound = .5f + .5f * sin(a * 5.f + t * 3.1f) * sin(a * 3.f - t * 2.3f); vec4 w = u4(w);
  F r = u1(open) + 1.06f + end * (.10f + .05f * step(.9f, mod(a * 96.f / 6.28318f + .5f, 8.f) / 8.f + .11f) + w.x * level * sound * .30f + w.z * k * .30f + w.w * level * .16f * (.5f + .5f * sin(a * 9.f + t * 7.f)) + w.y * .10f * (.5f + .5f * sin(a * 4.f - t * 4.f)));
  return {cos(a) * r, sin(a) * r, .02f + .12f * end};
}
INL vec3 rodded(const Uniforms& U, const Dye& dye) { return mix(dyed(rgb(.30f, .27f, .33f), dye, .85f), u3(tint) * .72f, u1(amount) * .75f); }
static Dots iris_beads(const Uniforms& U, Given in) { Dots o; o.m = seen(U, rod(U, in(0), in(1))); o.wide = .034f / (u1(pixel) * -o.m.z); o.c = rodded(U, dye(in, 2)); o.a = .85f; return o; }

// ---- Between him and a picture ----

// from 0, to 3, one 6, two 9
static Dots swarm(const Uniforms& U, Given in) {
  Dots o; vec3 from = in.three(0), to = in.three(3), me = u3(me); vec2 there = u2(there), room = u2(room); F k = clamp(u1(at) * 1.55f - from.z * .55f, 0.f, 1.f); k = k * k * (3.f - 2.f * k);
  F out_ = sin(k * 3.14159f), turn = to.z * 6.283f + k * 2.6f; vec2 start = {me.x + from.x * me.z, me.y + from.y * me.z}, end = {there.x + to.x, there.y + to.y}, p = mix(start, end, k), way = end - start;
  p += vec2{cos(turn), sin(turn)} * (out_ * (18.f + 46.f * from.z)); p += vec2{-way.y, way.x} * (out_ * .16f * (to.z - .3f));
  o.c = mix(in.three(6), in.three(9), smoothstep(.25f, .8f, k)); o.a = u1(see) * (.75f + .25f * to.z); o.wide = (1.7f + 1.5f * to.z + .8f * out_) * u1(ratio);
  o.m = {p.x / room.x * 2.f - 1.f, 1.f - p.y / room.y * 2.f, (F)0.f}; o.flat = (I)-1; return o;
}

// ---- The air ----

/** One line of the air at each of its points: how far down it is and half its width, both in pixels, and its colour and how much covers from there to the next. [first] and [last] are the rows that the piece after each point touches, and [top] and [end] those of the whole line. */
struct Line { static const int POINTS = 97, ROOM = 104; float y[ROOM], half[ROOM], a[ROOM]; uint32_t colour[ROOM]; int first[ROOM], last[ROOM], top, end; };
const F COUNTED = {0, 1, 2, 3, 4, 5, 6, 7};
INL float lucky(float n) { const float v = std::sin(n * 12.9898f) * 43758.5453f; return v - std::floor(v); }
/** Works out line [k]. [ratio] is how many pixels there are for a dp. */
static void air(const Uniforms& U, int k, float ratio, Line& to) {
  const float *body = U.u[U_body], *stream = U.u[U_stream], *quiet = U.u[U_quiet], *voice = U.u[U_voice], flow = stream[0], across = stream[3], part = k / (stream[1] - 1.f) - .5f;
  const float y0 = (part < 0.f ? -1.f : 1.f) * std::pow(std::fabs(part * 2.f), 1.12f) * stream[2], z = lucky((float)k), big = lucky(k + 71.f) >= .90f ? 1.f : 0.f, fades = 1.f - smoothstep((F).80f, (F)1.f, (F)(std::fabs(part) * 2.f))[0];
  const vec3 ink = u3(ink), pale = u3(pale), tone = u3(tone), hot = u3(hot); const float warm = z >= .945f ? .95f : 0.f, runs = z >= .62f ? 1.f : 0.f, thick = big > 0.f ? 1.5f : .55f;
  for (int at = 0; at < Line::ROOM; at += 8) {
    const F u = (COUNTED + (float)at) * (1.f / 96.f), x = (u * 2.f - 1.f) * (across * 1.08f), start = y0 + 1.56f * sin(x * .013f - flow * 1.3f + y0 * .021f) + 1.02f * sin(x * .021f - flow * 2.1f - y0 * .013f);
    const F qx = x / body[2], qy = start / body[3], s = pick(qy < (F)0.f, (F)-1.f, (F)1.f), y_ = abs(qy), x2 = qx * qx, least = sqrt(max((F)0.f, 1.f - x2)); F v = max(y_, least) + .02f;
    for (int i = 0; i < 5; i++) { const F r = x2 + v * v, over = 1.f / r, f = v * (1.f - over) - y_, g = 1.f - over + 2.f * v * v * over * over; v = max(v - f / max(g, (F).05f), least + .001f); }
    F y = s * v * body[3]; const F r = sqrt(x2 + v * v), away = sqrt(x * x + 900.f), q = clamp(away / (across * 1.3f) + max((F)0.f, r - 1.f) * .35f, 0.f, 1.f) * 45.f; F loud = (F)0.f;
    if (voice[1] > 0.f) { const I j = whole(q); const F f = q - ints(j), e = 1.f - f; F a, b, c; for (int i = 0; i < 8; i++) { a[i] = U.heard[j[i]]; b[i] = U.heard[j[i] + 1]; c[i] = U.heard[j[i] + 2]; } loud = (a * e * e + b * (1.f + 2.f * f * e) + c * f * f) * (.5f * voice[1]); }
    const F free = smoothstep((F)1.f, (F)1.5f, r); y += loud * sin(away * .055f - flow * 5.f + y0 * .05f) * 15.f * free; const F sx = body[0] + x; F sy = body[1] + y;
    const float *touch = U.u[U_touch], *gust = U.u[U_gust];
    if (touch[2] > .001f || std::fabs(gust[1]) > .1f) { const F dx = sx - touch[0], dy = sy - touch[1], near = dx * dx + dy * dy; sy += (exp(near * (-1.f / 5200.f)) * touch[2] * pick(dy < (F)0.f, (F)-34.f, (F)34.f) * (1.f - abs(dy) * .005f) + gust[1] * .35f * exp(near * (-1.f / 16000.f))) * free; }
    for (int i = 0; i < 6; i++) { const float* d = &U.drops[i * 4]; if (d[3] <= 0.f) continue; const F ax = sx - d[0], ay = sy - d[1], m = sqrt(ax * ax + ay * ay), b = (m - d[2] * 430.f) / 40.f; sy += ay / max(m, (F)1.f) * exp(-b * b - d[2] * 2.2f) * (d[3] * 20.f) * free; }
    const F far_x = (sx - body[0]) / body[2], far_y = (sy - body[1]) / body[3], r2 = sqrt(far_x * far_x + far_y * far_y), near = exp((r2 - 1.f) * -2.6f), along = x / across, a = (along - 1.5f * std::sin(flow * .35f + k * .012f)) / .34f, b = (along + 1.5f * std::sin(flow * .27f + k * .017f + 2.f)) / .22f;
    const F sweep = exp(-a * a) + .7f * exp(-b * b); F p = (F)0.f; if (runs > 0.f) { p = .5f + .5f * sin(along * 3.f - flow * 3.2f + z * 40.f); const F p2 = p * p, p4 = p2 * p2; p = p4 * p4 * p4 * p2; }
    const F light = .16f + .75f * sweep * (.35f + .65f * z) + .55f * near + p * .9f + loud * .62f; vec3 h = mix(tone, pale, clamp(sweep * .6f + near * .5f + loud * .6f, 0.f, 1.f)); h = mix(h, ink, clamp(sweep * sweep * (.55f * z) + p * .5f + big * .15f, 0.f, 1.f)); h = mix(h, hot, (F)warm);
    F shows = quiet[2] * fades * smoothstep((F)1.f, (F)1.045f, r2) * (1.f - smoothstep((F).74f, (F)1.02f, abs(u * 2.f - 1.f)));
    shows *= mix((F).10f, (F)1.f, smoothstep((F)(quiet[0] - 30.f), (F)(quiet[0] + 22.f), sy)) * mix((F).35f, (F)1.f, 1.f - smoothstep((F)(quiet[1] - 34.f), (F)quiet[1], sy));
    const F glow = min(light * (.75f + .5f * big), (F)1.6f); const Bits colour = packed(h * max(glow, (F)1.f)); store(&to.y[at], ((F)(U.u[U_room][1] * .5f) - sy) * ratio); store(&to.a[at], shows * min(glow, (F)1.f)); memcpy(&to.colour[at], &colour, 32); store(&to.half[at], (thick + loud * .55f) * (voice[0] * ratio));
  }
}
