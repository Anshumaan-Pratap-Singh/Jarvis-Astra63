// Draws the characters on the processor. The graphics chip belongs to the language model, which keeps it busy for so
// long at a time that nothing else on it can move evenly.
//
// It does what the class Gl asks of the chip: every draw call first works out where all dots are, then fills bands of
// the picture from top to bottom. Both steps are shared out over a few threads.
#include <jni.h>

#include <algorithm>
#include <atomic>
#include <condition_variable>
#include <functional>
#include <memory>
#include <mutex>
#include <thread>
#include <vector>

#include "shaders.h"
#ifdef __ANDROID__
#include <android/native_window_jni.h>
#include <sys/resource.h>
#endif

namespace {

/** A few threads that share out one job at a time. */
class Team {
 public:
  explicit Team(int extra) { for (int i = 0; i < extra; i++) hands.emplace_back([this] { serve(); }); }
  ~Team() {
    { std::lock_guard<std::mutex> hold(lock); done = true; round++; }
    wake.notify_all(); for (auto& hand : hands) hand.join();
  }
  template <class Work> void share(int parts, bool alone, const Work& work) {
    if (alone || parts < 2 || hands.empty()) { for (int i = 0; i < parts; i++) work(i); return; }
    { std::lock_guard<std::mutex> hold(lock); job = [&work](int i) { work(i); }; many = parts; next = 0; busy = (int)hands.size(); round++; }
    wake.notify_all(); for (int i; (i = next++) < parts;) work(i);
    std::unique_lock<std::mutex> hold(lock); rest.wait(hold, [this] { return busy == 0; });
  }

 private:
  void serve() {
#ifdef __ANDROID__
    setpriority(PRIO_PROCESS, 0, -4);
#endif
    unsigned seen_ = 0; std::unique_lock<std::mutex> hold(lock);
    while (true) {
      wake.wait(hold, [&] { return round != seen_; }); seen_ = round; if (done) return;
      hold.unlock(); for (int i; (i = next++) < many;) job(i); hold.lock();
      if (--busy == 0) rest.notify_one();
    }
  }
  std::vector<std::thread> hands; std::mutex lock; std::condition_variable wake, rest; std::function<void(int)> job;
  std::atomic<int> next{0}; int many = 0, busy = 0; unsigned round = 0; bool done = false;
};

enum Kind { Sky, Sun, Shadow, Lens, Fibres, Rods, Inside, Points };
typedef Dots (*Shade)(const Uniforms&, Given);
/** How a dot fades: from [edge] of its width outwards. Dots that cover less than [least] are left out. */
struct Made { const char* name; Kind kind; Shade shade; float edge, least; };
const Made MADE[] = {
  {"sky", Sky, nullptr, 0, 0}, {"brahma-sun", Sun, nullptr, 0, 0}, {"iris-shadow", Shadow, nullptr, 0, 0}, {"iris-lens", Lens, nullptr, 0, 0},
  {"iris-fibres", Fibres, nullptr, 0, 0}, {"iris-rods", Rods, nullptr, 0, 0}, {"brahma-inside", Inside, nullptr, 0, 0},
  {"brahma-dots", Points, brahma_dots, .40f, .04f}, {"brahma-eyes", Points, brahma_eyes, .36f, .015f}, {"brahma-mouth", Points, brahma_mouth, .36f, .015f},
  {"brahma-air", Points, brahma_air, .36f, .015f}, {"brahma-dust", Points, brahma_dust, .36f, .015f}, {"brahma-halo", Points, brahma_halo, .36f, .015f},
  {"plato-stone", Points, plato_stone, .36f, .015f}, {"plato-inner", Points, plato_inner, .36f, .015f}, {"plato-eyes", Points, plato_eyes, .36f, .015f},
  {"plato-air", Points, plato_air, .36f, .015f}, {"plato-solids", Points, plato_solids, .36f, .015f}, {"iris-beads", Points, iris_beads, .46f, 0}, {"swarm", Points, swarm, .30f, 0},
};

struct Program { const Made* made; Uniforms uniforms; };
struct Input { int many, kind, offset, normal; };
struct Source { int buffer, stride, each; std::vector<Input> inputs; };
struct Bytes { std::vector<uint8_t> data; int version = 0; };

/** The numbers of a layout one kind after another, so that eight dots are read at once. */
struct Layout {
  std::vector<Source> sources; int corners = 0; std::vector<int> versions; std::vector<std::vector<float>> rows; std::vector<const float*> at; bool sorted = false;
};

/** One dot on the screen. */
struct Spot { float x, y, z, r, a; uint32_t colour; };
/** One straight piece of a hair. */
struct Piece { float x0, y0, z0, x1, y1, z1, half; uint32_t c0, c1; };

const int LANES = 8, SIDE = 16, BAND = 24, BLOCK = 4096;

INL uint32_t packed(float r, float g, float b) {
  auto byte = [](float v) { return (uint32_t)(std::fmin(std::fmax(v, 0.f), 1.f) * 255.f + .5f); }; return byte(r) | byte(g) << 8 | byte(b) << 16 | 0xff000000u;
}
INL Bits packed(vec3 c) {
  auto byte = [](F v) { return __builtin_convertvector(clamp(v, 0.f, 1.f) * 255.f + .5f, Bits); }; return byte(c.x) | byte(c.y) << 8 | byte(c.z) << 16 | 0xff000000u;
}
/** [cover] goes from 0 to 256.f */
INL Bits blend(Bits under, Bits over, Bits cover) {
  Bits rest = 256u - cover, rb = ((under & 0xff00ffu) * rest + (over & 0xff00ffu) * cover) >> 8 & 0xff00ffu, g = ((under & 0xff00u) >> 8) * rest + ((over & 0xff00u) >> 8) * cover;
  return rb | (g & 0xff00u) | 0xff000000u;
}
const F COUNT = {0, 1, 2, 3, 4, 5, 6, 7};

class Face {
 public:
  Face(int threads) : team(threads - 1) { programs.reserve(64); }
  std::vector<Program> programs; std::vector<Bytes> buffers{1}; std::vector<Layout> layouts{1};
  int now = 0, wide = 0, high_ = 0; bool blends = false, tests = false, writes = false;

  void begin(int w, int h) {
    if (w != wide || h != high_) { wide = w; high_ = h; line = w + SIDE; colours.assign((size_t)line * (h + 1), 0xff000000u); far.assign((size_t)line * (h + 1), 1.f); sky.clear(); }
    clean = false;
  }

  void draw(int layout, int first, int count, int shape) {
    const Program& program = programs[now];
    switch (program.made->kind) {
      case Sky: return backdrop(program.uniforms);
      case Sun: return plane(program.uniforms, true);
      case Shadow: return plane(program.uniforms, false);
      case Rods: return rods(program.uniforms, layouts[layout], count);
      case Points: return points(program, layouts[layout], first, count);
      default: return;
    }
  }

  void corners(int layout, int count, int copies) {
    const Program& program = programs[now]; Layout& from = layouts[layout];
    switch (program.made->kind) {
      case Lens: return lens(program.uniforms);
      case Fibres: return fibres(program.uniforms, from, copies);
      case Inside: return inside(program.uniforms, from, count);
      default: return;
    }
  }

  /** Copies the picture to [to], whose rows are [stride] colours apart. */
  void copy(uint32_t* to, int stride, int w, int h) {
    int rows = h < high_ ? h : high_, columns = w < wide ? w : wide;
    team.share((rows + 63) / 64, false, [&](int part) { for (int y = part * 64; y < rows && y < part * 64 + 64; y++) memcpy(to + (size_t)y * stride, &colours[(size_t)y * line], columns * 4); });
  }

 private:
  Team team; int line = 0; bool clean = false; std::vector<uint32_t> colours, sky; std::vector<float> far; float skyNow[18] = {};
  std::vector<Spot> spots; std::vector<int> counts; std::vector<Piece> pieces; std::vector<std::vector<int>> bins;

  int bands() const { return (high_ + BAND - 1) / BAND; }
  /** The distances are only cleared when somebody wants them. */
  void depths() {
    if (clean || !(tests || writes)) return;
    clean = true; team.share(bands(), false, [&](int band) { size_t from = (size_t)band * BAND * line, to = std::min((size_t)(band + 1) * BAND, (size_t)high_) * line; std::fill(far.begin() + from, far.begin() + to, 1.f); });
  }

  // ---- What the numbers in the buffers mean ----

  static float number(const uint8_t* at, const Input& in, int k) {
    switch (in.kind) {
      case 0: { float v; memcpy(&v, at + k * 4, 4); return v; }
      case 1: { int16_t v; memcpy(&v, at + k * 2, 2); return in.normal ? std::fmax(v / 32767.f, -1.f) : v; }
      case 2: { uint16_t v; memcpy(&v, at + k * 2, 2); return in.normal ? v / 65535.f : v; }
      case 3: { int8_t v = (int8_t)at[k]; return in.normal ? std::fmax(v / 127.f, -1.f) : v; }
      default: return in.normal ? at[k] / 255.f : at[k];
    }
  }

  void read(Layout& layout, const Made* made) {
    bool same = layout.versions.size() == layout.sources.size(); for (size_t i = 0; same && i < layout.sources.size(); i++) same = layout.versions[i] == buffers[layout.sources[i].buffer].version;
    if (same) return;
    layout.versions.clear(); layout.rows.clear(); layout.at.clear(); std::vector<int> order;
    // Dots of the same sort that face the same way are read together, because most of the work then falls away for all eight.
    // Only within blocks, because a phone with less time draws just the first part of them all.
    int kindAt = !strcmp(made->name, "brahma-dots") ? 3 : -1, wayAt = kindAt > 0 ? 7 : !strcmp(made->name, "plato-stone") ? 3 : -1;
    for (const Source& source : layout.sources) {
      const Bytes& bytes = buffers[source.buffer]; layout.versions.push_back(bytes.version); int many = (int)(bytes.data.size() / source.stride);
      for (const Input& in : source.inputs) for (int k = 0; k < in.many; k++) {
        std::vector<float> row(many + LANES, 0.f); for (int i = 0; i < many; i++) row[i] = number(&bytes.data[(size_t)i * source.stride + in.offset], in, k); layout.rows.push_back(std::move(row));
      }
      if (wayAt > 0 && order.empty()) {
        order.resize(many); std::vector<int> key(many); auto& rows = layout.rows;
        for (int i = 0; i < many; i++) { float turn = std::atan2(rows[wayAt][i], rows[wayAt + 2][i]) * 5.1f + 16.f; key[i] = (int)turn + (kindAt > 0 ? (int)rows[kindAt][i] * 64 : 0); order[i] = i; }
        for (int from = 0; from < many; from += BLOCK) std::stable_sort(order.begin() + from, order.begin() + std::min(many, from + BLOCK), [&](int a, int b) { return key[a] < key[b]; });
        for (auto& row : rows) { std::vector<float> old = row; for (int i = 0; i < many; i++) row[i] = old[order[i]]; }
      }
    }
    for (auto& row : layout.rows) layout.at.push_back(row.data());
  }

  // ---- Dots ----

  void points(const Program& program, Layout& layout, int first, int count) {
    read(layout, program.made); if (count <= 0) return; depths();
    const Uniforms& U = program.uniforms; const int CHUNK = 512, chunks = (count + CHUNK - 1) / CHUNK; bool alone = count < 1500;
    if ((int)spots.size() < chunks * CHUNK) spots.resize(chunks * CHUNK); counts.assign(chunks, 0);
    float shows = program.made->shade == swarm || program.made->shade == iris_beads ? 1.f : smoothstep(0.f, .3f, u1(gather))[0], least = program.made->least;
    team.share(chunks, alone, [&](int chunk) {
      Spot* out = &spots[(size_t)chunk * CHUNK]; int n = 0, end = std::min(count, (chunk + 1) * CHUNK);
      for (int i = chunk * CHUNK; i < end; i += LANES) {
        Dots d = program.made->shade(U, {layout.at.data(), first + i}); I shown = d.a >= max((F)least, (F).004f);
        if (i + LANES > end) shown &= __builtin_convertvector(COUNT, I) < end - i;
        if (!any(shown)) continue;
        F w = pick(d.flat, (F)1.f, -d.m.z), x = pick(d.flat, d.m.x, d.m.x * U.lens[0] / w), y = pick(d.flat, d.m.y, d.m.y * U.lens[5] / w), z = pick(d.flat, (F)0.f, (d.m.z * U.lens[10] + U.lens[14]) / w), r = d.wide * .5f;
        x = (x * .5f + .5f) * (float)wide; y = (.5f - y * .5f) * (float)high_; shown &= x + r > (F)0.f & x - r < (F)(float)wide & y + r > (F)0.f & y - r < (F)(float)high_ & w > (F)0.f;
        if (!any(shown)) continue;
        Bits colour = packed(d.c); F a = min(d.a, 1.f) * shows;
        for (int k = 0; k < LANES; k++) if (shown[k]) out[n++] = {x[k], y[k], z[k], r[k], a[k], colour[k]};
      }
      counts[chunk] = n;
    });
    sorted(chunks, CHUNK); float edge = program.made->edge;
    team.share(bands(), alone, [&](int band) { int top = band * BAND, end = std::min(high_, top + BAND); for (int i : bins[band]) stamp(spots[i], edge, top, end); });
  }

  /** Which dots reach into which band. They stay in their order. */
  void sorted(int chunks, int size) {
    int all = bands(); if ((int)bins.size() < all) bins.resize(all); for (auto& bin : bins) bin.clear();
    for (int chunk = 0; chunk < chunks; chunk++) for (int i = chunk * size; i < chunk * size + counts[chunk]; i++) {
      const Spot& s = spots[i]; int from = std::max(0, (int)((s.y - s.r) / BAND)), to = std::min(all - 1, (int)((s.y + s.r) / BAND)); for (int b = from; b <= to; b++) bins[b].push_back(i);
    }
  }

  void stamp(const Spot& s, float edge, int top, int end) {
    int y0 = std::max(top, (int)std::ceil(s.y - s.r - .5f)), y1 = std::min(end - 1, (int)std::floor(s.y + s.r - .5f)), x0 = std::max(0, (int)std::ceil(s.x - s.r - .5f)), x1 = std::min(wide - 1, (int)std::floor(s.x + s.r - .5f));
    float full = s.a * 256.f, soft = 1.f / (s.r * (1.f - 2.f * edge)), r2 = s.r * s.r;
    for (int y = y0; y <= y1; y++) {
      float dy = y + .5f - s.y; uint32_t* row = &colours[(size_t)y * line]; float* deep = &far[(size_t)y * line];
      for (int x = x0; x <= x1; x += LANES) {
        F dx = COUNT + (x + .5f - s.x), d2 = dx * dx + dy * dy; I in = d2 <= r2 & __builtin_convertvector(COUNT, I) <= x1 - x;
        if (tests) { F was = load(deep + x); in &= was >= s.z; if (writes) store(deep + x, pick(in, (F)s.z, was)); }
        if (!any(in)) continue;
        F k = clamp((s.r - sqrt(d2)) * soft, 0.f, 1.f); k = k * k * (3.f - 2.f * k) * full; Bits cover = __builtin_convertvector(k + .5f, Bits) & (Bits)in, under; memcpy(&under, row + x, 32);
        under = blend(under, (Bits)s.colour, cover); memcpy(row + x, &under, 32);
      }
    }
  }

  // ---- Backgrounds and planes ----

  void backdrop(const Uniforms& U) {
    float want[18]; int n = 0; for (int d : {U_near, U_far, U_glow}) for (int k = 0; k < 3; k++) want[n++] = U.u[d][k]; want[n++] = U.u[U_room][0]; want[n++] = U.u[U_room][1];
    bool same = sky.size() == colours.size(); for (int i = 0; i < n; i++) same = same && std::fabs(want[i] - skyNow[i]) < .0006f;
    if (!same) { sky.resize(colours.size()); memcpy(skyNow, want, n * 4); }
    vec3 near = u3(near), far_ = u3(far), glow = u3(glow); float roomX = want[9], roomY = want[10], wx = roomX * .5f, wy = roomY, ww = wx * wx + wy * wy;
    team.share(bands(), false, [&](int band) {
      for (int y = band * BAND; y < std::min(high_, (band + 1) * BAND); y++) {
        uint32_t* row = &sky[(size_t)y * line];
        if (!same) for (int x = 0; x < wide; x += LANES) {
          F ax = (COUNT + (x + .5f)) / (float)wide, ay = (y + .5f) / high_; F along = clamp(((ax - .25f) * roomX * wx + ay * roomY * wy) / ww, 0.f, 1.f); vec3 c = mix(near, far_, along);
          F upper = length(vec2{(ax - .34f) / .9f, (ay - .22f) / .6f}), lower = length(vec2{(ax - .5f) / .4f, (ay - .97f) / .19f}); c = mix(c, near, 1.f - min(upper / .75f, 1.f)); c = mix(c, glow, .34f * (1.f - min(lower, 1.f)));
          // A little noise, because the eye sees steps in soft light.
          Bits seed = __builtin_convertvector(COUNT, Bits) + (uint32_t)(x + y * 7919); seed = (seed * 2654435761u) ^ (seed >> 13); seed = seed * 1597334677u; F noise = (__builtin_convertvector(seed >> 8, F) / 16777216.f - .5f) / 255.f;
          Bits colour = packed(c + noise); memcpy(row + x, &colour, 32);
        }
        memcpy(&colours[(size_t)y * line], row, wide * 4);
      }
    });
  }

  /** Where the look through a point of the screen meets the plane that he stands in, which gives a sun or a shadow its shape. */
  void plane(const Uniforms& U, bool sun) {
    depths(); const float* m = U.view; const float ex = 1.f / U.lens[0], ey = 1.f / U.lens[5];
    float a[9] = {m[0], m[1], m[2], m[4], m[5], m[6], m[12], m[13], m[14]}, b[9]; // Columns: across, up, middle.
    float c0 = a[4] * a[8] - a[7] * a[5], c1 = a[7] * a[2] - a[1] * a[8], c2 = a[1] * a[5] - a[4] * a[2], det = a[0] * c0 + a[3] * c1 + a[6] * c2; if (std::fabs(det) < 1e-12f) return;
    b[0] = c0 / det; b[1] = c1 / det; b[2] = c2 / det; b[3] = (a[6] * a[5] - a[3] * a[8]) / det; b[4] = (a[0] * a[8] - a[6] * a[2]) / det; b[5] = (a[3] * a[2] - a[0] * a[5]) / det;
    b[6] = (a[3] * a[7] - a[6] * a[4]) / det; b[7] = (a[6] * a[1] - a[0] * a[7]) / det; b[8] = (a[0] * a[4] - a[3] * a[1]) / det;
    float reach = sun ? 34.f : 3.f, size = std::sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]) * reach * 1.05f / -m[14], mx = m[12] / -m[14], my = m[13] / -m[14];
    int x0 = std::max(0, (int)(((mx - size) * U.lens[0] * .5f + .5f) * wide)), x1 = std::min(wide, (int)(((mx + size) * U.lens[0] * .5f + .5f) * wide) + 1), y0 = std::max(0, (int)((.5f - (my + size) * U.lens[5] * .5f) * high_)), y1 = std::min(high_, (int)((.5f - (my - size) * U.lens[5] * .5f) * high_) + 1);
    F gather = u1(gather), level = u1(level), chant = u1(chant), open = u1(open); vec4 w = u4(w); F whole_ = smoothstep(.55f, 1.f, gather) * (.92f + .2f * level * chant) * (1.f - .62f * w.y);
    team.share(bands(), false, [&](int band) {
      for (int y = std::max(y0, band * BAND); y < std::min(y1, (band + 1) * BAND); y++) {
        uint32_t* row = &colours[(size_t)y * line]; float* deep = &far[(size_t)y * line]; float up = 1.f - (y + .5f) / high_ * 2.f, ry = up * ey; F fades = sun ? rises(U, up, .16f) : (F)1.f;
        for (int x = x0; x < x1; x += LANES) {
          F rx = ((COUNT + (x + .5f)) / (float)wide * 2.f - 1.f) * ex; F k = b[2] * rx + b[5] * ry - b[8], px = (b[0] * rx + b[3] * ry - b[6]) / k, py = (b[1] * rx + b[4] * ry - b[7]) / k, z = m[2] * px + m[6] * py + m[14];
          F r = length(vec2{px, py}), cover; vec3 c; I in = z < (F)0.f & __builtin_convertvector(COUNT, I) < x1 - x;
          if (sun) { r /= 34.f; cover = (smoothstep(.80f, .60f, r) * .62f + smoothstep(1.f, .55f, r) * .16f) * fades * whole_; c = mix(rgb(1.f, .80f, .12f), rgb(1.f, .55f, .06f), smoothstep(.35f, .85f, r)); }
          else { cover = .46f * (1.f - smoothstep(.55f, open + 1.5f, r)) * smoothstep(0.f, open * .8f, r + .15f) * step(r, 4.f); c = rgb(.12f, .07f, .10f); }
          if (tests) in &= load(deep + x) >= (z * U.lens[10] + U.lens[14]) / -z;
          Bits cover_ = __builtin_convertvector(clamp(cover, 0.f, 1.f) * 256.f + .5f, Bits) & (Bits)in, under; memcpy(&under, row + x, 32); under = blend(under, packed(c), cover_); memcpy(row + x, &under, 32);
        }
      }
    });
  }

  // ---- What keeps the back of a head from showing ----

  void inside(const Uniforms& U, Layout& layout, int count) {
    if (U.u[U_gather][0] < .95f) return;
    read(layout, programs[now].made); depths(); const Bytes& order = buffers[layout.corners]; int many = (int)layout.rows[0].size() - LANES; std::vector<float> at((many + LANES) * 3);
    float drop = U.u[U_jaw][0] * 4, draw = U.u[U_smile][0] * 4, purse = U.u[U_pout][0] * 4, floor_ = (1.f - (U.u[U_floor_][0] + .05f)) * .5f * high_; Given all_{layout.at.data(), 0};
    for (int i = 0; i < many; i += LANES) {
      all_.at = i; vec3 m = seen(U, all_.three(0) / 100.f - rgb(0.f, 0.f, .45f) + all_.three(3) * drop + all_.three(6) * draw + all_.three(9) * purse); F w = -m.z;
      F x = (m.x * U.lens[0] / w * .5f + .5f) * (float)wide, y = (.5f - m.y * U.lens[5] / w * .5f) * (float)high_, z = (m.z * U.lens[10] + U.lens[14]) / w; store(&at[i], x); store(&at[many + LANES + i], y); store(&at[2 * (many + LANES) + i], z);
    }
    const float *X = at.data(), *Y = X + many + LANES, *Z = Y + many + LANES; const uint16_t* corner = (const uint16_t*)order.data.data(); count = std::min(count, (int)order.data.size() / 2);
    team.share(bands(), false, [&](int band) {
      float top = band * BAND, end = std::min(std::min((float)high_, top + BAND), floor_);
      for (int i = 0; i + 2 < count; i += 3) {
        int a = corner[i], b = corner[i + 1], c = corner[i + 2]; float ya = Y[a], yb = Y[b], yc = Y[c], lo = std::fmin(ya, std::fmin(yb, yc)), hi = std::fmax(ya, std::fmax(yb, yc)); if (hi < top || lo >= end) continue;
        float xa = X[a], xb = X[b], xc = X[c], area = (xb - xa) * (yc - ya) - (xc - xa) * (yb - ya); if (std::fabs(area) < 1e-4f) continue;
        float zx = ((Z[b] - Z[a]) * (yc - ya) - (Z[c] - Z[a]) * (yb - ya)) / area, zy = ((Z[c] - Z[a]) * (xb - xa) - (Z[b] - Z[a]) * (xc - xa)) / area;
        for (int y = std::max((int)top, (int)std::ceil(lo - .5f)); y < end && y + .5f <= hi; y++) {
          float at_ = y + .5f, left = 1e9f, right = -1e9f; const float ends[3][4] = {{xa, ya, xb, yb}, {xb, yb, xc, yc}, {xc, yc, xa, ya}};
          for (auto& e : ends) if ((e[1] <= at_) != (e[3] <= at_)) { float x = e[0] + (at_ - e[1]) / (e[3] - e[1]) * (e[2] - e[0]); left = std::fmin(left, x); right = std::fmax(right, x); }
          int x0 = std::max(0, (int)std::ceil(left - .5f)), x1 = std::min(wide - 1, (int)std::floor(right - .5f)); float* deep = &far[(size_t)y * line]; float z0 = Z[a] + zy * (at_ - ya) + zx * (.5f - xa);
          for (int x = x0; x <= x1; x++) deep[x] = std::fmin(deep[x], z0 + zx * x);
        }
      }
    });
  }

  // ---- Iris ----

  /** The lens is a part of a flattened ball, so the look through each point is followed to where it meets the ball. */
  void lens(const Uniforms& U) {
    depths(); const float *m = U.view, *n = U.normal; float i[9], det;
    { const float a = m[0], b = m[1], c = m[2], d = m[4], e = m[5], f = m[6], g = m[8], h = m[9], k = m[10]; det = a * (e * k - f * h) - d * (b * k - c * h) + g * (b * f - c * e); if (std::fabs(det) < 1e-15f) return;
      i[0] = (e * k - f * h) / det; i[1] = (c * h - b * k) / det; i[2] = (b * f - c * e) / det; i[3] = (f * g - d * k) / det; i[4] = (a * k - c * g) / det; i[5] = (c * d - a * f) / det; i[6] = (d * h - e * g) / det; i[7] = (b * g - a * h) / det; i[8] = (a * e - b * d) / det; }
    vec3 o = {(F)-(i[0] * m[12] + i[3] * m[13] + i[6] * m[14]), (F)-(i[1] * m[12] + i[4] * m[13] + i[7] * m[14]), (F)-(i[2] * m[12] + i[5] * m[13] + i[8] * m[14])};
    float size = 0; for (int c = 0; c < 3; c++) size = std::fmax(size, std::sqrt(m[c * 4] * m[c * 4] + m[c * 4 + 1] * m[c * 4 + 1] + m[c * 4 + 2] * m[c * 4 + 2])); size = size * 1.1f / -m[14]; float mx = m[12] / -m[14], my = m[13] / -m[14];
    int x0 = std::max(0, (int)(((mx - size) * U.lens[0] * .5f + .5f) * wide)), x1 = std::min(wide, (int)(((mx + size) * U.lens[0] * .5f + .5f) * wide) + 1), y0 = std::max(0, (int)((.5f - (my + size) * U.lens[5] * .5f) * high_)), y1 = std::min(high_, (int)((.5f - (my - size) * U.lens[5] * .5f) * high_) + 1);
    vec3 tint = u3(tint); F amount = u1(amount), level = u1(level), t = u1(t); vec4 w = u4(w);
    auto pane = [](vec2 q, float cx, float cy, float sx, float sy) { return 1.f - smoothstep(-.03f, .035f, max(abs(q.x - cx) - sx, abs(q.y - cy) - sy)); };
    team.share(bands(), false, [&](int band) {
      for (int y = std::max(y0, band * BAND); y < std::min(y1, (band + 1) * BAND); y++) {
        uint32_t* row = &colours[(size_t)y * line]; float* deep = &far[(size_t)y * line]; float ry = (1.f - (y + .5f) / high_ * 2.f) / U.lens[5];
        for (int x = x0; x < x1; x += LANES) {
          F rx = ((COUNT + (x + .5f)) / (float)wide * 2.f - 1.f) / U.lens[0]; vec3 d = {i[0] * rx + i[3] * ry - i[6], i[1] * rx + i[4] * ry - i[7], i[2] * rx + i[5] * ry - i[8]};
          F A = dot(d, d), B = dot(o, d), C = dot(o, o) - 1.f, q = B * B - A * C; I in = q > (F)0.f & __builtin_convertvector(COUNT, I) < x1 - x; if (!any(in)) continue;
          F k = (-B - sqrt(q)) / A; vec3 p = o + d * k; in &= p.y > .315f; if (!any(in)) continue;
          vec3 e = normalize(vec3{-rx, (F)-ry, (F)1.f}), N = normalize(vec3{n[0] * p.x + n[3] * p.y + n[6] * p.z, n[1] * p.x + n[4] * p.y + n[7] * p.z, n[2] * p.x + n[5] * p.y + n[8] * p.z}); F z = -k;
          F f = pow(1.f - max(dot(N, e), 0.f), 2.6f); vec3 c = mix(rgb(.035f, .02f, .05f), rgb(.22f, .12f, .16f), f); vec2 at_ = N.xy();
          F window = pane(at_, -.33f, .38f, .155f, .17f); window *= 1.f - .85f * (1.f - smoothstep(.0f, .02f, abs(at_.x + .33f) - .006f)); window *= 1.f - .85f * (1.f - smoothstep(.0f, .02f, abs(at_.y - .38f) - .006f));
          c += rgb(1.f, .98f, .95f) * (window * .92f); c += rgb(1.f, .62f, .18f) * (smoothstep(.45f, .95f, -at_.y * .75f + at_.x * .35f) * .75f); c += rgb(1.f, 1.f, 1.f) * (pane(at_, .34f, -.36f, .05f, .035f) * .35f);
          F far_ = length(vec2{p.x, p.z}), wave = far_ - fract(t * .7f) * 1.05f; c += tint * (amount * (.30f * exp(-far_ * far_ * 7.f) * (.6f + .6f * level) + w.z * .7f * exp(-wave * wave * 90.f)));
          F depth = (z * U.lens[10] + U.lens[14]) / -z, was = load(deep + x); in &= was >= depth; store(deep + x, pick(in, depth, was)); Bits under, colour = packed(c); memcpy(&under, row + x, 32); under = (colour & (Bits)in) | (under & ~(Bits)in); memcpy(row + x, &under, 32);
        }
      }
    });
  }

  void fibres(const Uniforms& U, Layout& layout, int copies) {
    read(layout, programs[now].made); depths(); const int STEPS = 6, size = 128, chunks = (copies + size - 1) / size; if ((int)pieces.size() < copies * STEPS + LANES * STEPS) pieces.resize(copies * STEPS + LANES * STEPS);
    // The first two numbers belong to the corners of one fibre, the other five to each fibre.
    vec3 light = normalize(rgb(-.55f, .75f, .62f)), tint = u3(tint); F amount = u1(amount), fill = u1(fill), pixel = u1(pixel);
    team.share(chunks, false, [&](int chunk) {
      for (int i = chunk * size; i < std::min(copies, (chunk + 1) * size); i += LANES) {
        Given in{layout.at.data(), i}; F a = in(2); vec4 h = {in(3), in(4), in(5), in(6)}; F lit[STEPS + 2]; vec3 p[STEPS + 2]; for (int k = 0; k <= STEPS + 1; k++) p[k] = seen(U, shape(U, (F)std::min(1.05f, k / 6.f), a, h, lit[k]));
        F X[STEPS + 1], Y[STEPS + 1], Z[STEPS + 1], W[STEPS + 1]; Bits C[STEPS + 1];
        for (int k = 0; k <= STEPS; k++) {
          float s = k / 6.f; vec3 m = p[k], T = normalize(p[k + 1] - m + rgb(0.f, 0.f, .00001f)), V = normalize(m * -1.f), H = normalize(light + V); F thick = max((.0105f + .007f * h.z) * (1.05f - s * .85f) * fill, pixel * -m.z);
          F tl = dot(T, light), th = dot(T, H), body = sqrt(1.f - tl * tl), shine = pow(sqrt(1.f - th * th), 46.f); F w = -m.z;
          X[k] = (m.x * U.lens[0] / w * .5f + .5f) * (float)wide; Y[k] = (.5f - m.y * U.lens[5] / w * .5f) * (float)high_; Z[k] = (m.z * U.lens[10] + U.lens[14]) / w; W[k] = thick * .5f / w * U.lens[5] * .5f * (float)high_;
          vec3 c = mix(rgb(.17f, .055f, .02f), rgb(.80f, .40f, .045f), smoothstep(.0f, .42f, s)); c = mix(c, rgb(1.f, .80f, .40f), smoothstep(.45f, 1.f, s)); c = mix(c, rgb(.10f, .47f, .47f), step(.93f, h.w) * .8f); c = mix(c, rgb(.88f, .28f, .17f), step(.93f, h.y) * .65f);
          c *= .74f + .5f * h.z; c = mix(c, tint * (F)(.45f + .75f * s), smoothstep(.22f, .85f, s) * amount * .66f); c *= .36f + .78f * body; c *= mix(.34f, 1.f, smoothstep(0.f, .34f, s)); c += rgb(1.f, .93f, .78f) * (shine * .50f * smoothstep(.12f, .5f, s)); c += mix(rgb(1.f, .75f, .35f), tint, amount) * (lit[k] * .55f);
          C[k] = packed(c);
        }
        for (int j = 0; j < LANES && i + j < copies; j++) for (int k = 0; k < STEPS; k++) pieces[(size_t)(i + j) * STEPS + k] = {X[k][j], Y[k][j], Z[k][j], X[k + 1][j], Y[k + 1][j], Z[k + 1][j], (W[k][j] + W[k + 1][j]) * .5f, C[k][j], C[k + 1][j]};
      }
    });
    strokes(copies * STEPS, 256);
  }

  void rods(const Uniforms& U, Layout& layout, int count) {
    read(layout, programs[now].made); depths(); vec3 c = rodded(U); uint32_t colour = packed(c)[0]; if ((int)pieces.size() < count) pieces.resize(count); int n = 0; float line_ = 1.f;
    for (int i = 0; i < count; i += LANES) {
      Given in{layout.at.data(), i}; vec3 m = seen(U, rod(U, in(0), in(1))); F w = -m.z, x = (m.x * U.lens[0] / w * .5f + .5f) * (float)wide, y = (.5f - m.y * U.lens[5] / w * .5f) * (float)high_, z = (m.z * U.lens[10] + U.lens[14]) / w;
      for (int k = 0; k + 1 < LANES && i + k + 1 < count; k += 2) pieces[n++] = {x[k], y[k], z[k], x[k + 1], y[k + 1], z[k + 1], line_ * .5f, colour, colour};
    }
    strokes(n, 218);
  }

  /** Straight pieces, each as wide as twice its [half], filled across the way that they mostly go. */
  void strokes(int many, uint32_t cover) {
    int all = bands(); if ((int)bins.size() < all) bins.resize(all); for (auto& bin : bins) bin.clear();
    for (int i = 0; i < many; i++) { const Piece& p = pieces[i]; float lo = std::fmin(p.y0, p.y1) - p.half * 1.5f - 1, hi = std::fmax(p.y0, p.y1) + p.half * 1.5f + 1; if (hi < 0 || lo >= high_ || !(lo < hi)) continue; for (int b = std::max(0, (int)(lo / BAND)); b <= std::min(all - 1, (int)(hi / BAND)); b++) bins[b].push_back(i); }
    team.share(all, many < 1000, [&](int band) {
      const int top = band * BAND, end = std::min(high_, top + BAND);
      // The colour and the distance change only along a piece, so they are worked out once for each step, eight steps at a
      // time. [low] and [high] are the edges of the band across the way of the piece, and [along] and [across] move one
      // pixel in each direction.
      auto put = [&](float a0, float a1, float b0, float slope, float half, int from, int to, int low, int high, ptrdiff_t along, ptrdiff_t across, const Piece& p) {
        const float once = 1.f / (a1 - a0), rise = p.z1 - p.z0;
        for (int s = from; s <= to; s += LANES) {
          const F t = COUNT + (s + .5f - a0), k = t * once, b = b0 + t * slope, z = p.z0 + rise * k;
          const I first = __builtin_convertvector(__builtin_elementwise_ceil(b - half - .5f), I), last = __builtin_convertvector(__builtin_elementwise_ceil(b + half - .5f), I);
          const Bits f = __builtin_convertvector(__builtin_convertvector(k * 256.f, I), Bits), g = 256u - f;
          const Bits c = (((p.c0 & 0xff00ff) * g + (p.c1 & 0xff00ff) * f) >> 8 & 0xff00ff) | ((((p.c0 & 0xff00) >> 8) * g + ((p.c1 & 0xff00) >> 8) * f) & 0xff00) | 0xff000000u;
          for (int j = 0, many_ = std::min(LANES, to - s + 1); j < many_; j++) {
            int n0 = std::max(low, first[j]), n1 = std::min(high, last[j]); const float d = z[j]; const uint32_t mine = c[j]; ptrdiff_t at = (s + j) * along + n0 * across;
            for (; n0 < n1; n0++, at += across) {
              if (far[at] < d) continue;
              if (writes) far[at] = d;
              if (cover >= 256) { colours[at] = mine; continue; }
              uint32_t u = colours[at], r = 256 - cover; colours[at] = (((u & 0xff00ff) * r + (mine & 0xff00ff) * cover) >> 8 & 0xff00ff) | ((((u & 0xff00) >> 8) * r + ((mine & 0xff00) >> 8) * cover) & 0xff00) | 0xff000000u;
            }
          }
        }
      };
      for (int i : bins[band]) {
        const Piece& p = pieces[i]; float dx = p.x1 - p.x0, dy = p.y1 - p.y0, long_ = std::sqrt(dx * dx + dy * dy); if (long_ < 1e-3f) continue;
        if (std::fabs(dx) >= std::fabs(dy)) {
          float slope = dy / dx, half = p.half * long_ / std::fabs(dx), lo = std::fmin(p.x0, p.x1), hi = std::fmax(p.x0, p.x1);
          if (std::fabs(slope) > .01f) { float a = (top - half - 1 - p.y0) / slope + p.x0, b = (end + half + 1 - p.y0) / slope + p.x0; lo = std::fmax(lo, std::fmin(a, b)); hi = std::fmin(hi, std::fmax(a, b)); }
          put(p.x0, p.x1, p.y0, slope, half, std::max(0, (int)std::ceil(lo - .5f)), std::min(wide - 1, (int)std::ceil(hi - .5f) - 1), top, end, 1, line, p);
        } else {
          float slope = dx / dy, half = p.half * long_ / std::fabs(dy), lo = std::fmin(p.y0, p.y1), hi = std::fmax(p.y0, p.y1);
          put(p.y0, p.y1, p.x0, slope, half, std::max(top, (int)std::ceil(lo - .5f)), std::min(end - 1, (int)std::ceil(hi - .5f) - 1), 0, wide, line, 1, p);
        }
      }
    });
  }
};

std::vector<uint8_t> taken(JNIEnv* env, jobject bytes, int from, int many) { auto* at = (const uint8_t*)env->GetDirectBufferAddress(bytes); return at ? std::vector<uint8_t>(at + from, at + from + many) : std::vector<uint8_t>(); }

}  // namespace

#define CALL(type, name) extern "C" JNIEXPORT type JNICALL Java_dev_jarvis_astra63_look_figure_Hand_##name
#define SELF ((Face*)self)

CALL(jlong, make)(JNIEnv*, jclass, jint threads) { return (jlong) new Face(threads); }
CALL(void, drop)(JNIEnv*, jclass, jlong self) { delete SELF; }
CALL(jint, program)(JNIEnv* env, jclass, jlong self, jstring name) {
  const char* wanted = env->GetStringUTFChars(name, nullptr); int found = -1;
  for (const Made& made : MADE) if (!strcmp(made.name, wanted)) { SELF->programs.push_back({&made, {}}); found = (int)SELF->programs.size() - 1; break; }
  env->ReleaseStringUTFChars(name, wanted); return found;
}
CALL(jint, place)(JNIEnv* env, jclass, jstring name) {
  const char* wanted = env->GetStringUTFChars(name, nullptr); int found = -1; for (int i = 0; i <= M_normal; i++) if (!strcmp(NAMES[i], wanted)) { found = i; break; }
  env->ReleaseStringUTFChars(name, wanted); return found;
}
CALL(void, use)(JNIEnv*, jclass, jlong self, jint program) { SELF->now = program; }
CALL(void, set)(JNIEnv* env, jclass, jlong self, jint place, jfloatArray values) {
  Uniforms& u = SELF->programs[SELF->now].uniforms; float* to = place == M_view ? u.view : place == M_lens ? u.lens : place == M_normal ? u.normal : u.u[place]; int most = place == M_normal ? 9 : place >= DIALS ? 16 : 4, many = env->GetArrayLength(values);
  env->GetFloatArrayRegion(values, 0, many < most ? many : most, to);
}
CALL(jint, buffer)(JNIEnv* env, jclass, jlong self, jobject bytes, jint from, jint many) { Bytes b; b.data = taken(env, bytes, from, many); SELF->buffers.push_back(std::move(b)); return (jint)SELF->buffers.size() - 1; }
CALL(void, change)(JNIEnv* env, jclass, jlong self, jint buffer, jobject bytes, jint from, jint many) { Bytes& b = SELF->buffers[buffer]; b.data = taken(env, bytes, from, many); b.version++; }
/** [plan] has for each source its buffer, stride, whether it is for each copy, how many inputs it has, and four numbers for each of them. */
CALL(jint, layout)(JNIEnv* env, jclass, jlong self, jintArray plan, jint corners) {
  int many = env->GetArrayLength(plan); std::vector<jint> p(many); env->GetIntArrayRegion(plan, 0, many, p.data()); Layout layout; layout.corners = corners;
  for (int i = 0; i < many;) { Source s{p[i], p[i + 1], p[i + 2], {}}; int inputs = p[i + 3]; i += 4; for (int k = 0; k < inputs; k++, i += 4) s.inputs.push_back({p[i], p[i + 1], p[i + 2], p[i + 3]}); layout.sources.push_back(s); }
  SELF->layouts.push_back(std::move(layout)); return (jint)SELF->layouts.size() - 1;
}
CALL(void, state)(JNIEnv*, jclass, jlong self, jboolean tests, jboolean writes) { SELF->tests = tests; SELF->writes = writes; }
CALL(void, begin)(JNIEnv*, jclass, jlong self, jint wide, jint high) { SELF->begin(wide, high); }
CALL(void, draw)(JNIEnv*, jclass, jlong self, jint shape, jint layout, jint first, jint count) { SELF->draw(layout, first, count, shape); }
CALL(void, corners)(JNIEnv*, jclass, jlong self, jint layout, jint count, jint copies) { SELF->corners(layout, count, copies); }
CALL(void, pixels)(JNIEnv* env, jclass, jlong self, jobject to) { SELF->copy((uint32_t*)env->GetDirectBufferAddress(to), SELF->wide, SELF->wide, SELF->high_); }
#ifdef __ANDROID__
CALL(jlong, window)(JNIEnv* env, jclass, jobject surface) { return (jlong)ANativeWindow_fromSurface(env, surface); }
CALL(void, leave)(JNIEnv*, jclass, jlong window) { ANativeWindow_release((ANativeWindow*)window); }
CALL(jboolean, show)(JNIEnv*, jclass, jlong self, jlong window) {
  auto* on = (ANativeWindow*)window; ANativeWindow_Buffer to; if (ANativeWindow_setBuffersGeometry(on, SELF->wide, SELF->high_, WINDOW_FORMAT_RGBX_8888) || ANativeWindow_lock(on, &to, nullptr)) return false;
  SELF->copy((uint32_t*)to.bits, to.stride, to.width, to.height); return ANativeWindow_unlockAndPost(on) == 0;
}
#endif
