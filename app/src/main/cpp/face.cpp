// Draws the characters on the processor. The graphics chip belongs to the language model, which keeps it busy for so
// long at a time that nothing else on it can move evenly.
//
// It does what the class Gl asks of the chip, but not at once. The draw calls of a picture are only written down. When it
// is shown, a few threads first work out where all dots are, and then each of them takes one band of the picture after
// another, and draws everything in it from the background to the front. A band is so small that it stays in the memory
// next to the processor core, which matters most while the language model keeps the phone's main memory busy.
#include <jni.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <functional>
#include <memory>
#include <mutex>
#include <thread>
#include <vector>

#include "shaders.h"
#ifdef __ANDROID__
#include <android/native_window_jni.h>
#endif
#if defined(_WIN32)
// Only these three, because the whole of windows.h brings names of its own such as near and far.
extern "C" __declspec(dllimport) unsigned long __stdcall GetCurrentThreadId(void);
extern "C" __declspec(dllimport) void* __stdcall GetCurrentThread(void);
extern "C" __declspec(dllimport) uintptr_t __stdcall SetThreadAffinityMask(void*, uintptr_t);
#elif defined(__APPLE__)
#include <pthread.h>
#else
#include <sched.h>
#include <sys/resource.h>
#include <unistd.h>
#endif

namespace {

double now() { return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now().time_since_epoch()).count(); }

/** The thread that calls this stays on the processor cores in [cores], one bit for each. The phone may refuse. */
bool stay(uint64_t cores) {
#if defined(_WIN32)
  return SetThreadAffinityMask(GetCurrentThread(), (uintptr_t)cores) != 0;
#elif defined(__APPLE__)
  return false;
#else
  cpu_set_t set; CPU_ZERO(&set); for (int i = 0; i < 64; i++) if (cores >> i & 1) CPU_SET(i, &set); return sched_setaffinity(0, sizeof set, &set) == 0;
#endif
}

/** The number that the system knows this thread by. */
int number() {
#if defined(_WIN32)
  return (int)GetCurrentThreadId();
#elif defined(__APPLE__)
  uint64_t id = 0; pthread_threadid_np(nullptr, &id); return (int)id;
#else
  return gettid();
#endif
}

/** A few threads that share out one job at a time. */
class Team {
 public:
  /** Where the other threads belong from their next job on, or 0 before anybody has said it. */
  std::atomic<uint64_t> cores{0};
  /** The numbers that the phone knows them by. */
  std::vector<int> names() { std::lock_guard<std::mutex> hold(lock); return numbers; }

  explicit Team(int extra) {
    for (int i = 0; i < extra; i++) hands.emplace_back([this] { serve(); });
    std::unique_lock<std::mutex> hold(lock); rest.wait(hold, [&] { return (int)numbers.size() == extra; });
  }
  ~Team() {
    { std::lock_guard<std::mutex> hold(lock); done = true; round++; }
    wake.notify_all(); for (auto& hand : hands) hand.join();
  }
  template <class Work> void share(int parts, const Work& work) {
    if (parts < 2 || hands.empty()) { for (int i = 0; i < parts; i++) work(i); return; }
    { std::lock_guard<std::mutex> hold(lock); what = &work; job = [](const void* what, int i) { (*(const Work*)what)(i); }; many = parts; next = 0; busy = (int)hands.size(); round++; }
    wake.notify_all(); for (int i; (i = next++) < parts;) work(i);
    if (soon([this] { return busy == 0; })) return;
    std::unique_lock<std::mutex> hold(lock); rest.wait(hold, [this] { return busy == 0; });
  }

 private:
  /** The next step of a picture follows at once, and a thread that has gone to sleep needs longer to wake up than that takes. */
  template <class Ready> static bool soon(const Ready& ready) {
    for (const double until = now() + .08; now() < until;) for (int i = 0; i < 16; i++) {
      if (ready()) return true;
#ifdef __aarch64__
      __asm__ volatile("yield");
#endif
    }
    return false;
  }
  void serve() {
#ifdef __ANDROID__
    setpriority(PRIO_PROCESS, 0, -4);
#endif
    unsigned seen_ = 0; uint64_t mine = 0; { std::lock_guard<std::mutex> hold(lock); numbers.push_back(number()); } rest.notify_one();
    while (true) {
      soon([&] { return round != seen_; });
      { std::unique_lock<std::mutex> hold(lock); wake.wait(hold, [&] { return round != seen_; }); seen_ = round; if (done) return; }
      if (uint64_t now = cores; now != mine) stay(mine = now);
      for (int i; (i = next++) < many;) job(what, i);
      { std::lock_guard<std::mutex> hold(lock); if (--busy == 0) rest.notify_one(); }
    }
  }
  std::vector<std::thread> hands; std::mutex lock; std::condition_variable wake, rest; void (*job)(const void*, int) = nullptr; const void* what = nullptr;
  std::vector<int> numbers; std::atomic<int> next{0}, busy{0}; int many = 0; std::atomic<unsigned> round{0}; bool done = false;
};

struct Input { int many, kind, offset, normal; };
struct Source { int buffer, stride, each; std::vector<Input> inputs; };
struct Bytes { std::vector<uint8_t> data; int version = 0; };

const int LANES = 8, BAND = 32, BLOCK = 4096;

/** The numbers of a layout one kind after another, so that eight dots are read at once, and what each eight of them have. */
struct Layout {
  std::vector<Source> sources; int corners = 0, many = 0; std::vector<int> versions; std::vector<std::vector<float>> rows; std::vector<const float*> at; std::vector<uint8_t> has;
  /** The light on each dot, and in which picture each block of them was last lit. */
  std::vector<float> lit[3]; std::vector<uint32_t> colour; std::vector<unsigned> when;
  /** How many bytes each source had, and which place each dot had in them, when that isn't its own. */
  std::vector<size_t> sizes; std::vector<int> order;
  /** The colour that each of Brahma's dots was last given, because it takes long to work out what comes of it. */
  std::vector<uint32_t> dyes;
  /** In which picture each piece of a hair was last seen, whether all of them are drawn in this one, and how everything stood in the one before. */
  std::vector<unsigned> seen; bool all = true; float stood[19] = {};
};

/** One dot on the screen. One that is less than two pixels wide has a negative [r], the pixel at its upper left in [x] and [y], and in [cover] how much it covers of that one and the three next to it. */
struct Spot { float x, y, z, r; uint32_t colour; union { float a; uint32_t cover; }; };
/**
 * One straight piece of a hair, from [x0], [y0] on. A [steep] one goes over the rows [from] one [to] another, and another one over
 * these columns and the rows from [low] to [high]. In both, [back] is how far it moves sideways from one row to the next, and [reach]
 * how wide it is there to both sides. [once] and [rise] are for each step of the way that it mostly goes: its share, and how much farther away it gets.
 * [id] is its place among all pieces of the layout.
 */
struct Piece { float x0, y0, z0, back, reach, once, rise; uint32_t c0, c1; int from, to, low, high, id; bool steep; };
/** The dots or pieces of one part of a draw call, sorted by the band that they reach into. Within a band they stay in their order. */
template <class Thing> struct Sorted { std::vector<Thing> all; std::vector<int> starts; };

typedef float F4 __attribute__((ext_vector_type(4)));
typedef int32_t I4 __attribute__((ext_vector_type(4)));
typedef uint32_t Bits4 __attribute__((ext_vector_type(4)));
const F COUNT = {0, 1, 2, 3, 4, 5, 6, 7};
const F4 COUNT4 = {0, 1, 2, 3};

/** [cover] goes from 0 to 256. */
template <class V> INL V blend(V under, V over, V cover) {
  V rest = 256u - cover, rb = ((under & 0xff00ffu) * rest + (over & 0xff00ffu) * cover) >> 8 & 0xff00ffu, g = ((under & 0xff00u) >> 8) * rest + ((over & 0xff00u) >> 8) * cover;
  return rb | (g & 0xff00u) | 0xff000000u;
}
/** How much a dot covers of a point, from 0 to 1. [q] is the square of how far that is from its middle, with its edge at 1, and [soft] says how it fades. Off by less than .003 from smoothstep on the distance itself, and it needs no root. */
template <class V> INL V covers(V q, float soft) {
  V k = (1.f - (.31514096f + q * (.88570308f - .20138407f * q))) * soft; k = __builtin_elementwise_min(__builtin_elementwise_max(k, (V)0.f), (V)1.f); return k * k * (3.f - 2.f * k);
}

/** One band of the picture while it is drawn, with some room around it, so that small dots needn't be cut at its edges. */
struct Canvas {
  static const int SIDE = 16, OVER = 4; int line = 0, top = 0, end = 0, wide = 0; std::vector<uint32_t> colours; std::vector<float> far;
  void fit(int wide_) { if (wide == wide_) return; wide = wide_; line = (wide + 2 * SIDE + LANES - 1) / LANES * LANES; colours.assign((size_t)line * (BAND + 2 * OVER), 0xff000000u); far.assign(colours.size(), 1.f); }
  size_t at(int y) const { return (size_t)(y - top + OVER) * line + SIDE; }

};

/** What a draw call asked for, until the picture is shown. */
struct Layer; class Face;
enum Kind { Sky, Air, Shadow, Lens, Fibres, Rods, Points };
typedef int (*Cast)(const Uniforms&, Given, const uint8_t* has, int from, int to, const Layer&, int wide, int high, Spot* out);
template <Dots shade(const Uniforms&, Given)> int cast(const Uniforms& U, Given in, const uint8_t* has, int from, int to, const Layer& layer, int wide, int high, Spot* out);
/** How a dot fades: from [edge] of its width outwards. Dots that cover less than [least] are left out. */
struct Made { const char* name; Kind kind; Cast cast; float edge, least; bool gathers = true; };
const Made MADE[] = {
  {"sky", Sky, nullptr, 0, 0}, {"air", Air, nullptr, 0, 0}, {"iris-shadow", Shadow, nullptr, 0, 0}, {"iris-lens", Lens, nullptr, 0, 0},
  {"iris-fibres", Fibres, nullptr, 0, 0}, {"iris-rods", Rods, nullptr, 0, 0},
  {"brahma-dots", Points, cast<brahma_dots>, .40f, .04f}, {"brahma-eyes", Points, cast<brahma_eyes>, .36f, .015f}, {"brahma-mouth", Points, cast<brahma_mouth>, .36f, .015f},
  {"brahma-air", Points, cast<brahma_air>, .36f, .015f}, {"brahma-dust", Points, cast<brahma_dust>, .36f, .015f}, {"brahma-halo", Points, cast<brahma_halo>, .36f, .015f},
  {"plato-stone", Points, cast<plato_stone>, .36f, .015f}, {"plato-inner", Points, cast<plato_inner>, .36f, .015f}, {"plato-eyes", Points, cast<plato_eyes>, .36f, .015f},
  {"plato-air", Points, cast<plato_air>, .36f, .015f}, {"plato-solids", Points, cast<plato_solids>, .36f, .015f}, {"iris-beads", Points, cast<iris_beads>, .46f, 0, false}, {"swarm", Points, cast<swarm>, .30f, 0, false}, {"form", Points, cast<form>, .36f, .015f},
  {"ball", Points, cast<ball>, .36f, .015f}, {"nerve", Points, cast<nerve>, .36f, .015f, false}, {"axon", Points, cast<axon>, .36f, .015f, false}, {"cell", Points, cast<cell>, .465f, .015f, false}, {"halo", Points, cast<halo>, 0, .004f, false},
};
struct Program { const Made* made; Uniforms uniforms; };
struct Layer {
  const Made* made; Uniforms uniforms; int layout, first, count; bool tests, writes; int parts = 0;
  std::vector<Sorted<Spot>> spots; std::vector<Sorted<Piece>> pieces; std::vector<Line> lines; std::function<void(Canvas&)> paint;
  /** Sets [paint]. On Windows a function that keeps eight numbers at once would crash. */
  template <class What> void paints(What what) { static_assert(alignof(What) <= 16); paint = std::move(what); }
};

/** Works out some dots, eight at a time, and keeps those that can be seen. */
template <Dots shade(const Uniforms&, Given)> int cast(const Uniforms& U, Given in, const uint8_t* has, int from, int to, const Layer& layer, int wide, int high, Spot* out) {
  const float shows = (layer.made->gathers ? smoothstep(0.f, .3f, u1(gather))[0] : 1.f) * (1.f - U.u[U_clearer][0]), bright = 1.f + U.u[U_brighter][0], least = std::fmax(layer.made->least, .004f), soft = 1.f / (1.f - 2.f * layer.made->edge); int n = 0; 
  for (int i = from; i < to; i += LANES) {
    in.at = i; in.has = has ? has[i / LANES] : 0; const Dots d = shade(U, in); I shown = d.a >= least; if (i + LANES > to) shown &= __builtin_convertvector(COUNT, I) < to - i;
    if (!any(shown)) continue;
    const F w = pick(d.flat, (F)1.f, -d.m.z), once = 1.f / w, r = d.wide * .5f, x = (pick(d.flat, d.m.x, d.m.x * U.lens[0] * once) * .5f + .5f) * (float)wide, y = (.5f - pick(d.flat, d.m.y, d.m.y * U.lens[5] * once) * .5f) * (float)high;
    shown &= x + r > (F)0.f & x - r < (F)(float)wide & y + r > (F)0.f & y - r < (F)(float)high & w > (F)0.f; if (!any(shown)) continue;
    const F z = pick(d.flat, (F)0.f, (d.m.z * U.lens[10] + U.lens[14]) * once), a = min(d.a, 1.f) * shows; const Bits colour = d.done ? bright == 1.f ? d.packed : packed(unpacked(d.packed) * bright) : packed(d.c * bright); const I small = r < 1.f; Bits cover = 0; F px = x, py = y;
    if (any(small)) {
      px = floor(x - .5f); py = floor(y - .5f); const F each = 1.f / r, x0 = (x - .5f - px) * each, x1 = each - x0, y0 = (y - .5f - py) * each, y1 = each - y0, full = a * 255.f;
      auto byte = [&](F dx, F dy) { return __builtin_convertvector(covers(dx * dx + dy * dy, soft) * full + .5f, Bits); };
      cover = byte(x0, y0) | byte(x1, y0) << 8 | byte(x0, y1) << 16 | byte(x1, y1) << 24;
    }
    for (int k = 0; k < LANES; k++) if (shown[k]) { Spot& s = out[n++]; s.z = z[k]; s.colour = colour[k]; if (small[k]) { s.x = px[k]; s.y = py[k]; s.r = -1.f; s.cover = cover[k]; } else { s.x = x[k]; s.y = y[k]; s.r = r[k]; s.a = a[k]; } }
  }
  return n;
}

class Face {
 public:
  Face(int threads) : team(threads - 1) { programs.reserve(64); }
  std::vector<Program> programs; std::vector<Bytes> buffers{1}; std::vector<Layout> layouts{1};
  int now = 0, wide = 0, high = 0; bool tests = false, writes = false; Team team;

  void begin(int w, int h) { if (w != wide || h != high) { wide = w; high = h; sky.clear(); } many = 0; ready = false; }

  void ask(int layout, int first, int count) {
    if ((int)layers.size() <= many) layers.emplace_back(); Layer& layer = layers[many++]; const Program& program = programs[now];
    layer.made = program.made; layer.uniforms = program.uniforms; layer.layout = layout; layer.first = first; layer.count = count; layer.tests = tests; layer.writes = writes;
    const float* n = program.uniforms.normal; float long_[3]; for (int i = 0; i < 3; i++) long_[i] = std::sqrt(n[i * 3] * n[i * 3] + n[i * 3 + 1] * n[i * 3 + 1] + n[i * 3 + 2] * n[i * 3 + 2]);
    const bool squashed = std::fabs(long_[1] - long_[0]) + std::fabs(long_[2] - long_[0]) > .002f * long_[0]; layer.uniforms.even = squashed ? 0.f : 1.f / std::fmax(long_[0], 1e-20f);
  }

  /** Draws everything that was asked for into [to], whose rows are [stride] colours apart. */
  void show(uint32_t* to, int stride, int w, int h) {
    if (!ready) work(); ready = true; const int rows = std::min(h, high), columns = std::min(w, wide); bool deep = false; for (int i = 0; i < many; i++) deep |= layers[i].tests;
    team.share(bands(), [&](int band) {
      const int top = band * BAND, end = std::min(rows, top + BAND); thread_local Canvas canvas; canvas.fit(wide); canvas.top = top; canvas.end = std::min(high, top + BAND); if (deep) std::fill(canvas.far.begin(), canvas.far.end(), 1.f);
      for (int i = 0; i < many; i++) {
        const Layer& layer = layers[i]; if (layer.paint) { layer.paint(canvas); continue; } if (layer.made->kind == Air) { stream(canvas, layer); continue; }
        for (int part = 0; part < layer.parts; part++) if (layer.made->kind == Points) stamps(canvas, layer, layer.spots[part], band); else strokes(canvas, layer, layer.pieces[part], band);
      }
      for (int y = top; y < end; y++) memcpy(to + (size_t)y * stride, &canvas.colours[canvas.at(y)], columns * 4);
    });
  }

 private:
  std::vector<Layer> layers; int many = 0; bool ready = false; unsigned round = 0;
  std::vector<uint32_t> sky; float skyNow[21] = {}; int bands() const { return (high + BAND - 1) / BAND; }

  /** The first of the two steps: where everything is. */
  void work() {
    round++; struct Job { Layer* layer; int part; }; std::vector<Job> jobs;
    for (int i = 0; i < many; i++) {
      Layer& layer = layers[i]; layer.paint = nullptr; layer.parts = 0;
      switch (layer.made->kind) {
        case Sky: backdrop(layer); break;
        case Air: layer.parts = (layer.count + LINES - 1) / LINES; if ((int)layer.lines.size() < layer.count) layer.lines.resize(layer.count); break;
        case Shadow: shadow(layer); break;
        case Lens: lens(layer); break;
        case Points: read(layouts[layer.layout], layer.made); layer.count = std::min(layer.count, layouts[layer.layout].many - layer.first); layer.parts = (std::max(layer.count, 0) + BLOCK - 1) / BLOCK; if ((int)layer.spots.size() < layer.parts) layer.spots.resize(layer.parts); break;
        case Fibres: read(layouts[layer.layout], layer.made); settle(layer); layer.parts = (layer.count + HAIRS - 1) / HAIRS; if ((int)layer.pieces.size() < layer.parts) layer.pieces.resize(layer.parts); break;
        case Rods: read(layouts[layer.layout], layer.made); layer.parts = 1; if (layer.pieces.empty()) layer.pieces.resize(1); break;
      }
      for (int part = 0; part < layer.parts; part++) jobs.push_back({&layer, part});
    }
    team.share((int)jobs.size(), [&](int i) { Layer& layer = *jobs[i].layer; int part = jobs[i].part; if (layer.made->kind == Points) points(layer, part); else if (layer.made->kind == Fibres) fibres(layer, part); else if (layer.made->kind == Air) lines(layer, part); else rods(layer); });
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
    const size_t sources = layout.sources.size(); const bool first = layout.versions.size() != sources; bool same = !first, again = !first;
    for (size_t i = 0; !first && i < sources; i++) { const Bytes& bytes = buffers[layout.sources[i].buffer]; const bool changed = layout.versions[i] != bytes.version; same &= !changed; again &= !changed || (bytes.data.size() == layout.sizes[i] && (i > 0 || layout.order.empty())); }
    if (same) return;
    if (again) { repaint(layout, made); return; }
    struct Row { const Bytes* bytes; const Source* source; Input in; int k, many; }; std::vector<Row> plan; layout.versions.clear(); layout.sizes.clear(); layout.order.clear(); layout.many = 0;
    for (const Source& source : layout.sources) {
      const Bytes& bytes = buffers[source.buffer]; layout.versions.push_back(bytes.version); layout.sizes.push_back(bytes.data.size()); int many = (int)(bytes.data.size() / source.stride); if (source.each || layout.many == 0) layout.many = many;
      for (const Input& in : source.inputs) for (int k = 0; k < in.many; k++) plan.push_back({&bytes, &source, in, k, many});
    }
    auto& rows = layout.rows; rows.assign(plan.size(), {});
    team.share((int)plan.size(), [&](int r) { const Row& p = plan[r]; std::vector<float> row(p.many + LANES, 0.f); for (int i = 0; i < p.many; i++) row[i] = number(&p.bytes->data[(size_t)i * p.source->stride + p.in.offset], p.in, p.k); rows[r] = std::move(row); });
    const bool brahma = !strcmp(made->name, "brahma-dots"), plato = !strcmp(made->name, "plato-stone"); layout.has.clear();
    if (brahma || plato) {
      std::vector<int> whose; const int many = layout.many = brahma ? settled_brahma(rows, layout.many, [this](int parts, const auto& work) { team.share(parts, work); }, whose) : settled_plato(rows, layout.many), blocks = (many + BLOCK - 1) / BLOCK; std::vector<int> order(many), key(many); layout.has.assign(many / LANES + 1, 0); std::vector<uint8_t> each(many);
      // Dots that have the same and face the same way are read together, because most of the work then falls away for all
      // eight. Only within blocks, so that those that come later still lie over the ones before them.
      const int kind = brahma ? (int)B_part : -1, way = brahma ? (int)B_nor : (int)P_nor;
      team.share(blocks, [&](int block) {
        const int from = block * BLOCK, to = std::min(many, from + BLOCK);
        for (int i = from; i < to; i++) { each[i] = (uint8_t)(brahma ? has_brahma(rows, i) : has_plato(rows, i)); key[i] = (int)(std::atan2(rows[way][i], rows[way + 2][i]) * 5.1f + 16.f) + (each[i] + (kind >= 0 ? (int)rows[kind][i] * 16 : 0)) * 64; order[i] = i; }
        std::stable_sort(order.begin() + from, order.begin() + to, [&](int a, int b) { return key[a] < key[b]; });
        // With less detail only the first dots are drawn, so the eights are mixed: those of every side of him come early and late.
        const int eights = (to - from) / LANES, step = eights % 317 ? 317 : 1; const std::vector<int> was(order.begin() + from, order.begin() + to); for (int e = 0; e < eights; e++) std::copy_n(was.begin() + (size_t)e * step % eights * LANES, LANES, order.begin() + from + e * LANES);
        for (int i = from; i < to; i++) layout.has[i / LANES] |= each[order[i]];
      });
      team.share((int)rows.size(), [&](int r) { std::vector<float> row(many + LANES, 0.f); for (int i = 0; i < many; i++) row[i] = rows[r][order[i]]; rows[r] = std::move(row); });
      layout.order = order; if (brahma) for (int& i : layout.order) i = whose[i];
      layout.dyes.assign(brahma ? layout.many : 0, 0);
      if (brahma) { const Source& colours = layout.sources.back(); for (int n = 0; n < many; n++) memcpy(&layout.dyes[n], &buffers[colours.buffer].data[(size_t)layout.order[n] * colours.stride], 4); }
      if (brahma) { for (auto& lit : layout.lit) lit.assign(many + LANES, 0.f); layout.colour.assign(many + LANES, 0); layout.when.assign(blocks, 0); }
    }
    layout.at.clear(); for (auto& row : rows) layout.at.push_back(row.data());
  }

  /** Reads only the sources that have changed, which are the colours that somebody takes on while he is on the screen. */
  void repaint(Layout& layout, const Made* made) {
    const bool brahma = !strcmp(made->name, "brahma-dots"); int r = 0;
    for (size_t s = 0; s < layout.sources.size(); s++) {
      const Source& source = layout.sources[s]; const Bytes& bytes = buffers[source.buffer]; const bool changed = layout.versions[s] != bytes.version; layout.versions[s] = bytes.version; const int* order = layout.order.empty() ? nullptr : layout.order.data();
      if (brahma) {
        if (changed) team.share((layout.many + BLOCK - 1) / BLOCK, [&](int block) {
          for (int n = block * BLOCK; n < std::min(layout.many, (block + 1) * BLOCK); n++) {
            const uint8_t* dye = &bytes.data[(size_t)order[n] * source.stride]; uint32_t now; memcpy(&now, dye, 4);
            if (layout.dyes[n] != now) { layout.dyes[n] = now; brahma_dyed(layout.rows, n, dye); }
          }
        });
        continue;
      }
      for (const Input& in : source.inputs) for (int k = 0; k < in.many; k++, r++) if (changed) { std::vector<float>& row = layout.rows[r]; const int many = (int)row.size() - LANES; for (int n = 0; n < many; n++) row[n] = number(&bytes.data[(size_t)(order ? order[n] : n) * source.stride + in.offset], in, k); }
    }
  }

  /** Puts [things] in the order of the bands from [first] to [last] of each. One that reaches into two is in both. */
  template <class Thing, class Reach> void sorted(Sorted<Thing>& to, const Thing* things, int n, const Reach& reach) {
    const int all = bands(); to.starts.assign(all + 1, 0); int* starts = to.starts.data(); thread_local std::vector<std::pair<int16_t, int16_t>> spans; if ((int)spans.size() < n) spans.resize(n);
    for (int i = 0; i < n; i++) { float low, high_; reach(things[i], low, high_); int a = 0, b = -1; if (high_ >= 0.f && low < (float)high && low <= high_) { a = (int)std::fmax(low, 0.f) / BAND; b = (int)std::fmin(high_, high - 1.f) / BAND; } spans[i] = {(int16_t)a, (int16_t)b}; for (; a <= b; a++) starts[a + 1]++; }
    for (int b = 0; b < all; b++) starts[b + 1] += starts[b];
    if ((int)to.all.size() < starts[all]) to.all.resize(starts[all] + 256);
    thread_local std::vector<int> next; next.assign(starts, starts + all); for (int i = 0; i < n; i++) for (int b = spans[i].first; b <= spans[i].second; b++) to.all[next[b]++] = things[i];
  }

  // ---- Dots ----

  void points(Layer& layer, int part) {
    Layout& layout = layouts[layer.layout]; const int from = layer.first + part * BLOCK, to = std::min(layer.first + layer.count, from + BLOCK); thread_local std::vector<Spot> found; if ((int)found.size() < BLOCK + LANES) found.resize(BLOCK + LANES);
    Given in{layout.at.data(), 0}; Kept kept; in.kept = &kept;
    if (!layout.when.empty()) {
      // A quarter of the blocks are lit anew each time, and all of them after a break.
      unsigned& when = layout.when[part]; kept.fresh = when == 0 || round - when >= 4 || (round + part) % 4 == 0 || layer.uniforms.u[U_gather][0] < 1.f; if (kept.fresh) when = round; for (int k = 0; k < 3; k++) kept.lit[k] = layout.lit[k].data(); kept.colour = layout.colour.data();
    }
    const int n = layer.made->cast(layer.uniforms, in, layout.has.empty() ? nullptr : layout.has.data(), from, to, layer, wide, high, found.data());
    sorted(layer.spots[part], found.data(), n, [](const Spot& s, float& low, float& high) { if (s.r < 0.f) { low = s.y; high = s.y + 1.f; } else { low = std::ceil(s.y - s.r - .5f); high = std::floor(s.y + s.r - .5f); } });
  }

  void stamps(Canvas& to, const Layer& layer, const Sorted<Spot>& from, int band) {
    const Spot *s = from.all.data() + from.starts[band], *end = from.all.data() + from.starts[band + 1]; const float soft = 1.f / (1.f - 2.f * layer.made->edge);
    if (layer.tests && layer.writes) stamps<true, true>(to, s, end, soft); else if (layer.tests) stamps<true, false>(to, s, end, soft); else stamps<false, false>(to, s, end, soft);
  }
  /** What covers less of a point than this, from 0 to 256, doesn't hide what lies behind it. Otherwise the soft edges of the dots would be dark. */
  static const uint32_t HIDES = 72;
  template <bool TESTS, bool WRITES> static void stamps(Canvas& to, const Spot* s, const Spot* end, float soft) {
    const size_t line = to.line; uint32_t* colours = to.colours.data(); float* far = to.far.data();
    for (; s < end; s++) {
      if (s->r < 0.f) {
        // Two pixels of one row, and the two below them.
        const size_t at = to.at((int)s->y) + (int)s->x; uint32_t *up = colours + at, *down = up + line; typedef uint8_t B4 __attribute__((ext_vector_type(4))); B4 four; memcpy(&four, &s->cover, 4); Bits4 cover = __builtin_convertvector(four, Bits4); cover += cover >> 7;
        if (TESTS) {
          float *high = far + at, *low = high + line; F4 was; memcpy(&was, high, 8); memcpy((char*)&was + 8, low, 8); const I4 in = was >= s->z & (I4)(cover != 0u); cover &= (Bits4)in;
          if (WRITES) { const I4 thick = in & (I4)(cover > HIDES); const F4 is = (F4)(((I4)(F4)s->z & thick) | ((I4)was & ~thick)); memcpy(high, &is, 8); memcpy(low, (const char*)&is + 8, 8); }
        }
        Bits4 under; memcpy(&under, up, 8); memcpy((char*)&under + 8, down, 8); under = blend(under, (Bits4)s->colour, cover); memcpy(up, &under, 8); memcpy(down, (const char*)&under + 8, 8);
        continue;
      }
      const int y0 = std::max(to.top, (int)std::ceil(s->y - s->r - .5f)), y1 = std::min(to.end - 1, (int)std::floor(s->y + s->r - .5f)), x0 = std::max(0, (int)std::ceil(s->x - s->r - .5f)), x1 = std::min(to.wide - 1, (int)std::floor(s->x + s->r - .5f));
      const float each = 1.f / s->r, full = s->a * 256.f;
      if (x1 - x0 < 4) {
        const F4 dx = (COUNT4 + (x0 + .5f - s->x)) * each, dx2 = dx * dx;
        for (int y = y0; y <= y1; y++) {
          const float dy = (y + .5f - s->y) * each; const F4 q = dx2 + dy * dy; I4 in = q <= 1.f; const size_t at = to.at(y) + x0;
          Bits4 cover = __builtin_convertvector(covers(q, soft) * full + .5f, Bits4) & (Bits4)in;
          if (TESTS) { F4 was; memcpy(&was, far + at, 16); in &= was >= s->z; cover &= (Bits4)in; if (WRITES) { in &= (I4)(cover > HIDES); was = (F4)(((I4)(F4)s->z & in) | ((I4)was & ~in)); memcpy(far + at, &was, 16); } }
          Bits4 under; memcpy(&under, colours + at, 16); under = blend(under, (Bits4)s->colour, cover); memcpy(colours + at, &under, 16);
        }
      } else for (int y = y0; y <= y1; y++) {
        const float dy = (y + .5f - s->y) * each;
        for (int x = x0; x <= x1; x += LANES) {
          const F dx = (COUNT + (x + .5f - s->x)) * each, q = dx * dx + dy * dy; I in = q <= 1.f & __builtin_convertvector(COUNT, I) <= x1 - x; const size_t at = to.at(y) + x;
          Bits cover = __builtin_convertvector(covers(q, soft) * full + .5f, Bits) & (Bits)in;
          if (TESTS) { const F was = load(far + at); in &= was >= s->z; cover &= (Bits)in; if (WRITES) store(far + at, pick(in & (I)(cover > HIDES), (F)s->z, was)); }
          Bits under; memcpy(&under, colours + at, 32); under = blend(under, (Bits)s->colour, cover); memcpy(colours + at, &under, 32);
        }
      }
    }
  }

  // ---- The air ----

  /** So many lines are worked out by one thread at a time. */
  static const int LINES = 8;
  void lines(Layer& layer, int part) {
    const float ratio = (float)wide / layer.uniforms.u[U_room][0];
    for (int k = part * LINES; k < std::min(layer.count, (part + 1) * LINES); k++) { air(layer.uniforms, k, ratio, layer.lines[k]); rows(layer.lines[k]); }
  }
  float apart() const { return wide * .5f * 1.08f * 2.f / (Line::POINTS - 1); }
  /** Finds out which rows a line touches. That is done once here, because asking it of every piece again in every band took longer than drawing them. */
  void rows(Line& line) const {
    line.top = high; line.end = 0;
    for (int i = 0; i + 1 < Line::POINTS; i++) {
      line.first[i] = line.last[i] = 0; if (line.a[i] < .012f && line.a[i + 1] < .012f) continue;
      const float y0 = line.y[i], y1 = line.y[i + 1], rise = (y1 - y0) / apart(), over = (line.half[i] + .5f) * std::sqrt(1.f + rise * rise), low = std::fmin(y0, y1) - over, high_ = std::fmax(y0, y1) + over;
      if (!(high_ > 0.f && low < (float)high)) continue;
      line.first[i] = (int)std::ceil(std::fmax(low, 0.f) - .5f); line.last[i] = (int)std::floor(std::fmin(high_, (float)high) - .5f) + 1; if (line.first[i] >= line.last[i]) continue;
      line.top = std::min(line.top, line.first[i]); line.end = std::max(line.end, line.last[i]);
    }
  }

  /** All lines go from left to right and have their points above the same places, so between two of them each is straight, and its colour goes over from one to the next. */
  void stream(Canvas& to, const Layer& layer) {
    const float half = wide * .5f, step = apart(), left = half + layer.uniforms.u[U_body][0] * ((float)wide / layer.uniforms.u[U_room][0]) - half * 1.08f;
    for (int k = 0; k < layer.count; k++) {
      const Line& line = layer.lines[k]; if (line.top >= to.end || line.end <= to.top) continue;
      for (int i = 0; i + 1 < Line::POINTS; i++) {
        const int from = std::max(to.top, line.first[i]), end = std::min(to.end, line.last[i]); if (from >= end) continue;
        const float y0 = line.y[i], rise = (line.y[i + 1] - y0) / step, once = 1.f / std::sqrt(1.f + rise * rise), reach = line.half[i] + .5f;
        // The end is worked out just like the start of the next one, or a column between them would be drawn twice or not at all.
        const float x0 = left + i * step; const int n0 = std::max(0, (int)std::ceil(x0 - .5f)), n1 = std::min(wide, (int)std::ceil(left + (i + 1) * step - .5f)); const float full = line.a[i] * 256.f, fuller = (line.a[i + 1] - line.a[i]) * 256.f / step;
        const Bits c0 = (Bits)line.colour[i], c1 = (Bits)line.colour[i + 1];
        for (int n = n0; n < n1; n += LANES) {
          const F on = COUNT + (n + .5f - x0), along = on * rise + y0, shows = full + on * fuller; const Bits colour = blend(c0, c1, __builtin_convertvector(clamp(on / step, 0.f, 1.f) * 256.f, Bits)), in = (Bits)(__builtin_convertvector(COUNT, I) < n1 - n);
          for (int y = from; y < end; y++) {
            const Bits cover = __builtin_convertvector(clamp(reach - abs(y + .5f - along) * once, 0.f, 1.f) * shows, Bits) & in; uint32_t* row = &to.colours[to.at(y) + n]; Bits under; memcpy(&under, row, 32); under = blend(under, colour, cover); memcpy(row, &under, 32);
          }
        }
      }
    }
  }

  // ---- Backgrounds ----

  void backdrop(Layer& layer) {
    const Uniforms& U = layer.uniforms; float want[21]; int n = 0; for (int d : {U_near, U_mid, U_late, U_far, U_glow}) for (int k = 0; k < 3; k++) want[n++] = U.u[d][k]; for (int k = 0; k < 4; k++) want[n++] = U.u[U_amid][k] * (k < 3 ? .004f : 1.f); want[n++] = U.u[U_room][0]; want[n++] = U.u[U_room][1];
    const int line = (wide + LANES - 1) / LANES * LANES; bool same = sky.size() == (size_t)line * high; for (int i = 0; i < n; i++) same = same && std::fabs(want[i] - skyNow[i]) < .0009f;
    if (!same) { sky.resize((size_t)line * high); memcpy(skyNow, want, sizeof want); }
    layer.paints([this, same, line, &U](Canvas& to) {
      const vec3 near = u3(near), mid = u3(mid), late = u3(late), far_ = u3(far), glow = u3(glow); const float *amid = U.u[U_amid], each = 1.f / amid[2], right = U.u[U_room][0] / wide * each, down = U.u[U_room][1] / high * each, round = amid[3];
      auto soft = [](F x, F y) { return exp((x * x + y * y) * -.85f); };
      for (int y = to.top; y < to.end; y++) {
        uint32_t* row = &sky[(size_t)y * line];
        if (!same) for (int x = 0; x < wide; x += LANES) {
          const F px = (COUNT + (x + .5f)) * right - amid[0] * each, py = (F)(amid[1] * each - (y + .5f) * down), qy = py * .86f, along = mix((F)((y + .5f) / high), 1.f - exp((px * px + qy * qy) * -.62f), (F)round) * 3.f;
          vec3 c = mix(mix(mix(near, mid, min(along, 1.f)), late, clamp(along - 1.f, 0.f, 1.f)), far_, max(along - 2.f, (F)0.f));
          if (round > 0.f) c = mix(c, glow, (.16f * soft(px - .75f, py - .95f) + .07f * soft(px + .95f, py - .25f)) * round);
          // A little noise, because the eye sees steps in soft light.
          Bits seed = __builtin_convertvector(COUNT, Bits) + (uint32_t)(x + y * 7919); seed = (seed * 2654435761u) ^ (seed >> 13); seed = seed * 1597334677u; F noise = (__builtin_convertvector(seed >> 8, F) / 16777216.f - .5f) / 170.f;
          Bits colour = packed(c + noise); memcpy(row + x, &colour, 32);
        }
        memcpy(&to.colours[to.at(y)], row, wide * 4);
      }
    });
  }

  /** Where the look through a point of the screen meets the plane that he stands in, which gives a shadow its shape. */
  void shadow(Layer& layer) {
    layer.paints([](Canvas&) {}); const Uniforms& U = layer.uniforms; const float* m = U.view; const float ex = 1.f / U.lens[0], ey = 1.f / U.lens[5];
    const float a[9] = {m[0], m[1], m[2], m[4], m[5], m[6], m[12], m[13], m[14]}; std::array<float, 9> b; // Columns: across, up, middle.
    float c0 = a[4] * a[8] - a[7] * a[5], c1 = a[7] * a[2] - a[1] * a[8], c2 = a[1] * a[5] - a[4] * a[2], det = a[0] * c0 + a[3] * c1 + a[6] * c2; if (std::fabs(det) < 1e-12f) return;
    b[0] = c0 / det; b[1] = c1 / det; b[2] = c2 / det; b[3] = (a[6] * a[5] - a[3] * a[8]) / det; b[4] = (a[0] * a[8] - a[6] * a[2]) / det; b[5] = (a[3] * a[2] - a[0] * a[5]) / det;
    b[6] = (a[3] * a[7] - a[6] * a[4]) / det; b[7] = (a[6] * a[1] - a[0] * a[7]) / det; b[8] = (a[0] * a[4] - a[3] * a[1]) / det;
    float reach = 3.f, size = std::sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]) * reach * 1.05f / -m[14], mx = m[12] / -m[14], my = m[13] / -m[14];
    int x0 = std::max(0, (int)(((mx - size) * U.lens[0] * .5f + .5f) * wide)), x1 = std::min(wide, (int)(((mx + size) * U.lens[0] * .5f + .5f) * wide) + 1), y0 = std::max(0, (int)((.5f - (my + size) * U.lens[5] * .5f) * high)), y1 = std::min(high, (int)((.5f - (my - size) * U.lens[5] * .5f) * high) + 1);
    if (x1 <= x0) return;
    // It is so soft that it is only worked out for every sixteenth point of a row. Nothing has been drawn before it that could hide it.
    layer.paints([=, this, &U](Canvas& to) {
      const F open = u1(open); const int APART = 16, many = (x1 - x0 + APART - 1) / APART + 1; const Bits colour = packed(rgb(.12f, .07f, .10f)); const float *m = U.view, dark = .46f * (1.f - U.u[U_clearer][0]); thread_local std::vector<float> covers; if ((int)covers.size() < many + LANES) covers.resize(many + LANES);
      for (int y = std::max(y0, to.top); y < std::min(y1, to.end); y++) {
        uint32_t* row = &to.colours[to.at(y)]; float up = 1.f - (y + .5f) / high * 2.f, ry = up * ey;
        for (int i = 0; i < many; i += LANES) {
          F rx = (((COUNT + (float)i) * (float)APART + (x0 + .5f)) / (float)wide * 2.f - 1.f) * ex, k = b[2] * rx + b[5] * ry - b[8], px = (b[0] * rx + b[3] * ry - b[6]) / k, py = (b[1] * rx + b[4] * ry - b[7]) / k, z = m[2] * px + m[6] * py + m[14], r = length(vec2{px, py});
          store(&covers[i], pick(z < (F)0.f, dark * (1.f - smoothstep(.55f, open + 1.5f, r)) * smoothstep(0.f, open * .8f, r + .15f) * 256.f, (F)0.f));
        }
        for (int x = x0; x < x1; x += LANES) {
          const int i = (x - x0) / APART; const float from = covers[i], each = (covers[i + 1] - from) / APART; if (from <= 0.f && covers[i + 1] <= 0.f) continue;
          Bits cover = __builtin_convertvector(from + each * (COUNT + (float)(x - x0 - i * APART)) + .5f, Bits) & (Bits)(__builtin_convertvector(COUNT, I) < x1 - x), under; memcpy(&under, row + x, 32); under = blend(under, colour, cover); memcpy(row + x, &under, 32);
        }
      }
    });
  }

  // ---- Iris ----

  /** The lens is a part of a flattened ball, so the look through each point is followed to where it meets the ball. */
  void lens(Layer& layer) {
    layer.paints([](Canvas&) {}); const Uniforms& U = layer.uniforms; const float* m = U.view; std::array<float, 9> i; float det;
    { const float a = m[0], b = m[1], c = m[2], d = m[4], e = m[5], f = m[6], g = m[8], h = m[9], k = m[10]; det = a * (e * k - f * h) - d * (b * k - c * h) + g * (b * f - c * e); if (std::fabs(det) < 1e-15f) return;
      i[0] = (e * k - f * h) / det; i[1] = (c * h - b * k) / det; i[2] = (b * f - c * e) / det; i[3] = (f * g - d * k) / det; i[4] = (a * k - c * g) / det; i[5] = (c * d - a * f) / det; i[6] = (d * h - e * g) / det; i[7] = (b * g - a * h) / det; i[8] = (a * e - b * d) / det; }
    // Plain numbers, because what a std::function keeps isn't lined up for eight at once on Windows.
    const std::array<float, 3> eye = {-(i[0] * m[12] + i[3] * m[13] + i[6] * m[14]), -(i[1] * m[12] + i[4] * m[13] + i[7] * m[14]), -(i[2] * m[12] + i[5] * m[13] + i[8] * m[14])};
    float size = 0; for (int c = 0; c < 3; c++) size = std::fmax(size, std::sqrt(m[c * 4] * m[c * 4] + m[c * 4 + 1] * m[c * 4 + 1] + m[c * 4 + 2] * m[c * 4 + 2])); size = size * 1.1f / -m[14]; float mx = m[12] / -m[14], my = m[13] / -m[14];
    int x0 = std::max(0, (int)(((mx - size) * U.lens[0] * .5f + .5f) * wide)), x1 = std::min(wide, (int)(((mx + size) * U.lens[0] * .5f + .5f) * wide) + 1), y0 = std::max(0, (int)((.5f - (my + size) * U.lens[5] * .5f) * high)), y1 = std::min(high, (int)((.5f - (my - size) * U.lens[5] * .5f) * high) + 1);
    if (x1 <= x0) return;
    layer.paints([=, this, &U](Canvas& to) {
      const vec3 o = {(F)eye[0], (F)eye[1], (F)eye[2]};
      const float* n = U.normal; vec3 tint = u3(tint), behind = u3(behind); F amount = u1(amount), level = u1(level), t = u1(t), bright = 1.f + u1(brighter), clear = u1(clearer); vec4 w = u4(w);
      auto pane = [](vec2 q, float cx, float cy, float sx, float sy) { return 1.f - smoothstep(-.03f, .035f, max(abs(q.x - cx) - sx, abs(q.y - cy) - sy)); };
      for (int y = std::max(y0, to.top); y < std::min(y1, to.end); y++) {
        uint32_t* row = &to.colours[to.at(y)]; float* deep = &to.far[to.at(y)]; float ry = (1.f - (y + .5f) / high * 2.f) / U.lens[5];
        for (int x = x0; x < x1; x += LANES) {
          F rx = ((COUNT + (x + .5f)) / (float)wide * 2.f - 1.f) / U.lens[0]; vec3 d = {i[0] * rx + i[3] * ry - i[6], i[1] * rx + i[4] * ry - i[7], i[2] * rx + i[5] * ry - i[8]};
          F A = dot(d, d), B = dot(o, d), C = dot(o, o) - 1.f, q = B * B - A * C; I in = q > (F)0.f & __builtin_convertvector(COUNT, I) < x1 - x; if (!any(in)) continue;
          F k = (-B - sqrt(q)) / A; vec3 p = o + d * k; in &= p.y > .315f; if (!any(in)) continue;
          vec3 e = normalize(vec3{-rx, (F)-ry, (F)1.f}), N = normalize(vec3{n[0] * p.x + n[3] * p.y + n[6] * p.z, n[1] * p.x + n[4] * p.y + n[7] * p.z, n[2] * p.x + n[5] * p.y + n[8] * p.z}); F z = -k;
          F f = pow(1.f - max(dot(N, e), 0.f), 2.6f); vec3 c = mix(rgb(.035f, .02f, .05f), rgb(.22f, .12f, .16f), f); vec2 at_ = N.xy();
          F window = pane(at_, -.33f, .38f, .155f, .17f); window *= 1.f - .85f * (1.f - smoothstep(.0f, .02f, abs(at_.x + .33f) - .006f)); window *= 1.f - .85f * (1.f - smoothstep(.0f, .02f, abs(at_.y - .38f) - .006f));
          c += rgb(1.f, .98f, .95f) * (window * .92f); c += rgb(1.f, .62f, .18f) * (smoothstep(.45f, .95f, -at_.y * .75f + at_.x * .35f) * .75f); c += rgb(1.f, 1.f, 1.f) * (pane(at_, .34f, -.36f, .05f, .035f) * .35f);
          F far_ = length(vec2{p.x, p.z}), wave = far_ - fract(t * .7f) * 1.05f; c += tint * (amount * (.30f * exp(-far_ * far_ * 7.f) * (.6f + .6f * level) + w.z * .7f * exp(-wave * wave * 90.f))); c = mix(c * bright, behind, clear);
          F depth = (z * U.lens[10] + U.lens[14]) / -z, was = load(deep + x); in &= was >= depth; store(deep + x, pick(in, depth, was)); Bits under, colour = packed(c); memcpy(&under, row + x, 32); under = (colour & (Bits)in) | (under & ~(Bits)in); memcpy(row + x, &under, 32);
        }
      }
    });
  }

  static const int STEPS = 6, HAIRS = 256, TURNS = 4;
  /**
   * Three of four pieces lie behind others and can't be seen at all. Such a one is only tried again in every fourth
   * picture. When he moves fast, as when he blinks, everything is drawn, so that nothing comes out too late.
   */
  void settle(const Layer& layer) {
    Layout& layout = layouts[layer.layout]; const Uniforms& U = layer.uniforms; float* stood = layout.stood; const size_t many = (size_t)layer.count * STEPS; layout.all = layout.seen.size() != many; if (layout.all) layout.seen.assign(many, round);
    auto moved = [&](int k, float is, float most) { layout.all |= std::fabs(is - stood[k]) > most; stood[k] = is; };
    for (int k = 0; k < 16; k++) moved(k, U.view[k], .04f); moved(16, U.u[U_open][0], .02f); moved(17, U.u[U_t][0], .1f); moved(18, U.u[U_poke][2], .1f);
  }
  /** The first two numbers of a layout belong to the corners of one fibre, the other five to each fibre. Those that come last are nearest to the eye, so they are drawn first and hide the others. */
  void fibres(Layer& layer, int part) {
    const Uniforms& U = layer.uniforms; Layout& layout = layouts[layer.layout]; const int from = std::max(layer.count - (part + 1) * HAIRS, 0), to = layer.count - part * HAIRS; thread_local std::vector<Piece> found; if (found.empty()) found.resize((HAIRS + LANES) * STEPS); int n = 0;
    const vec3 light = normalize(rgb(-.55f, .75f, .62f)), tint = u3(tint), warm = mix(rgb(1.f, .75f, .35f), tint, u1(amount)) * .55f; const F amount = u1(amount), fill = u1(fill), pixel = u1(pixel), bright = 1.f + u1(brighter), clear = u1(clearer); const vec3 behind = u3(behind); const bool plain_ = !on(U, U_brighter) && !on(U, U_clearer);
    vec3 plain[STEPS + 1]; F tinted[STEPS + 1], shaded[STEPS + 1], shines[STEPS + 1], darker[STEPS + 1];
    for (int k = 0; k <= STEPS; k++) { const F s = k / 6.f; plain[k] = mix(mix(rgb(.17f, .055f, .02f), rgb(.80f, .40f, .045f), smoothstep(.0f, .42f, s)), rgb(1.f, .80f, .40f), smoothstep(.45f, 1.f, s)); tinted[k] = smoothstep(.22f, .85f, s) * amount * .66f; shaded[k] = mix(.34f, 1.f, smoothstep(0.f, .34f, s)); shines[k] = .50f * smoothstep(.12f, .5f, s); darker[k] = mix(.45f, 1.05f, smoothstep(.0f, .7f, s)); }
    for (int i = to - LANES; i > from - LANES; i -= LANES) {
      // The last eight may begin before the first fibre of this part.
      const int at = std::max(i, 0), skip = std::max(from - at, 0), end = std::min(LANES, i + LANES - at); const Given in{layout.at.data(), at}; const vec4 h = {in(3), in(4), in(5), in(6)}; const Fibre fibre(U, in(2), h); const Dye root = dye(in, 7), tip = dye(in, 11); const bool dyes = any(root.share + tip.share > (F)0.f);
      F X[STEPS + 1], Y[STEPS + 1], Z[STEPS + 1], W[STEPS + 1], glow; Bits C[STEPS + 1]; vec3 m = seen(U, fibre.at(0.f, glow));
      for (int k = 0; k <= STEPS; k++) {
        const float s = k / 6.f; F after; const vec3 next = seen(U, fibre.at(std::min(1.05f, (k + 1) / 6.f), after)), T = normalize(next - m + rgb(0.f, 0.f, .00001f)), V = normalize(m * -1.f), H = normalize(light + V); const F w = -m.z, once = 1.f / w, thick = max((.0105f + .007f * h.z) * (1.05f - s * .85f) * fill, pixel * w);
        const F tl = dot(T, light), th = dot(T, H), body = sqrt(1.f - tl * tl), s1 = max(1.f - th * th, 0.f), s2 = s1 * s1, s4 = s2 * s2, s16 = s4 * s4 * s4 * s4, shine = s16 * s4 * s2 * s1; // To the power of 23, and its root to that of 46.
        X[k] = (m.x * U.lens[0] * once * .5f + .5f) * (float)wide; Y[k] = (.5f - m.y * U.lens[5] * once * .5f) * (float)high; Z[k] = (m.z * U.lens[10] + U.lens[14]) * once; W[k] = thick * .5f * once * U.lens[5] * .5f * (float)high;
        vec3 c = mix(plain[k], rgb(.10f, .47f, .47f), step(.93f, h.w) * .8f); c = mix(c, rgb(.88f, .28f, .17f), step(.93f, h.y) * .65f); if (dyes) c = mix(c, mix(root.c, tip.c, (F)s) * darker[k], mix(root.share, tip.share, (F)s));
        c *= .74f + .5f * h.z; c = mix(c, tint * (F)(.45f + .75f * s), tinted[k]); c *= (.36f + .78f * body) * shaded[k]; c += rgb(1.f, .93f, .78f) * (shine * shines[k]); c += warm * glow; if (!plain_) c = mix(c * bright, behind, clear); C[k] = packed(c); m = next; glow = after;
      }
      Straight all[STEPS]; for (int k = 0; k < STEPS; k++) all[k] = Straight(X[k], Y[k], Z[k], X[k + 1], Y[k + 1], Z[k + 1], (W[k] + W[k + 1]) * .5f);
      for (int j = end - 1; j >= skip; j--) for (int k = 0; k < STEPS; k++) {
        const int id = (at + j) * STEPS + k; if (!layout.all && round - layout.seen[id] > 2 && (round + id) % TURNS) continue;
        found[n].id = id; n += all[k].piece(j, C[k][j], C[k + 1][j], found[n]);
      }
    }
    sorted(layer.pieces[part], found.data(), n, reaches);
  }

  void rods(Layer& layer) {
    // The ends of each are next to each other in the layout.
    const Uniforms& U = layer.uniforms; const Layout& layout = layouts[layer.layout]; const F bright = 1.f + u1(brighter); std::vector<Piece> found(layer.count + LANES); int n = 0;
    for (int i = 0; i < layer.count; i += LANES) {
      Given in{layout.at.data(), i}; const Bits colour = packed(rodded(U, dye(in, 2)) * bright); const vec3 m = seen(U, rod(U, in(0), in(1))); const F w = -m.z, x = (m.x * U.lens[0] / w * .5f + .5f) * (float)wide, y = (.5f - m.y * U.lens[5] / w * .5f) * (float)high, z = (m.z * U.lens[10] + U.lens[14]) / w;
      auto next = [](F v) { return __builtin_shufflevector(v, v, 1, 0, 3, 2, 5, 4, 7, 6); }; const Straight all(x, y, z, next(x), next(y), next(z), .5f); for (int k = 0; k + 1 < LANES && i + k + 1 < layer.count; k += 2) n += all.piece(k, colour[k], colour[k], found[n]);
    }
    sorted(layer.pieces[0], found.data(), n, reaches);
  }

  static void reaches(const Piece& p, float& low, float& high) { low = p.steep ? p.from : p.low; high = (p.steep ? p.to : p.high) - 1; }
  /** Eight straight pieces at once, each twice as wide as its [half] across the way that it mostly goes. */
  struct Straight {
    F x0, y0, z0, back, reach, once, rise, from, to, low, high; I steep, fine;
    Straight() = default;
    Straight(F x0, F y0, F z0, F x1, F y1, F z1, F half) : x0(x0), y0(y0), z0(z0) {
      auto up = [](F v) { return __builtin_elementwise_ceil(clamp(v, -30000.f, 30000.f) - .5f); }; const F dx = x1 - x0, dy = y1 - y0, long_ = sqrt(dx * dx + dy * dy); steep = abs(dy) > abs(dx); fine = long_ >= 1e-3f;
      const F most = pick(steep, dy, dx); once = 1.f / most; rise = (z1 - z0) * once; const F wide = half * long_ * abs(once), some = pick(abs(dy) < 1e-4f * abs(dx), 1e-4f * abs(dx), dy); // One that is level has no sideways step.
      back = pick(steep, dx * once, dx / some); reach = pick(steep, wide, wide * abs(back)); from = pick(steep, up(min(y0, y1)), up(min(x0, x1))); to = pick(steep, up(max(y0, y1)), up(max(x0, x1))); low = up(min(y0, y1) - wide); high = up(max(y0, y1) + wide);
    }
    /** Writes number [k] of them to [p], and returns 1, or 0 when there is nothing to see of it. */
    int piece(int k, uint32_t c0, uint32_t c1, Piece& p) const {
      if (!fine[k] || !(from[k] < to[k])) return 0;
      p = {x0[k], y0[k], z0[k], back[k], reach[k], once[k], rise[k], c0, c1, (int)from[k], (int)to[k], (int)low[k], (int)high[k], p.id, steep[k] != 0}; return 1;
    }
  };

  void strokes(Canvas& to, const Layer& layer, const Sorted<Piece>& from, int band) {
    const Piece *p = from.all.data() + from.starts[band], *end = from.all.data() + from.starts[band + 1]; if (!layer.writes) { for (; p < end; p++) stroke<false>(to, *p, (uint32_t)(218.f * (1.f - layer.uniforms.u[U_clearer][0]))); return; }
    // Two bands may say of the same piece that it was seen, and then they say the same.
    unsigned* seen = layouts[layer.layout].seen.data(); for (; p < end; p++) if (stroke<true>(to, *p, 256)) __atomic_store_n(&seen[p->id], round, __ATOMIC_RELAXED);
  }
  /** A straight piece is filled row by row. Much of it lies behind others that were drawn before, so its colour is only worked out where it can be seen. Returns whether any of it can. */
  template <bool WHOLE> static bool stroke(Canvas& to, const Piece& p, uint32_t cover) {
    bool shows = false; const int left = -LANES, right = to.wide + LANES; const float reach = p.reach, back = p.back, rise = p.rise, x0 = p.x0, y0 = p.y0 - .5f; auto up = [](float v) { return (int)std::ceil(v - .5f); };
    if (p.steep) {
      // Each row has one colour and one distance, and is only a few pixels wide.
      for (int y = std::max(to.top, p.from), end = std::min(to.end, p.to); y < end; y++) {
        const float down = y - y0, x = x0 + down * back, z = p.z0 + down * rise; const int n0 = std::max(left, up(x - reach)), n1 = std::min(right, up(x + reach)); const size_t at = to.at(y);
        for (int n = n0; n < n1; n += 4) {
          float* deep = &to.far[at + n]; F4 was; memcpy(&was, deep, 16); const I4 in = was >= z & __builtin_convertvector(COUNT4, I4) < n1 - n; if (__builtin_reduce_or(in) == 0) continue; shows = true;
          const uint32_t f = (uint32_t)(int)(down * p.once * 256.f), g = 256 - f, c = (((p.c0 & 0xff00ff) * g + (p.c1 & 0xff00ff) * f) >> 8 & 0xff00ff) | ((((p.c0 & 0xff00) >> 8) * g + ((p.c1 & 0xff00) >> 8) * f) & 0xff00) | 0xff000000u;
          uint32_t* row = &to.colours[at + n]; Bits4 under; memcpy(&under, row, 16); const Bits4 over = WHOLE ? (Bits4)c : blend(under, (Bits4)c, (Bits4)cover);
          under = (over & (Bits4)in) | (under & ~(Bits4)in); memcpy(row, &under, 16); if (WHOLE) { was = (F4)(((I4)(F4)z & in) | ((I4)was & ~in)); memcpy(deep, &was, 16); }
        }
      }
    } else {
      const int lo = std::max(left, p.from), hi = std::min(right, p.to);
      for (int y = std::max(to.top, p.low), end = std::min(to.end, p.high); y < end; y++) {
        const float x = x0 + (y - y0) * back; const int n0 = std::max(lo, up(x - reach)), n1 = std::min(hi, up(x + reach)); const size_t at = to.at(y);
        for (int n = n0; n < n1; n += LANES) {
          const F along = COUNT + (n + .5f - x0), z = p.z0 + along * rise; float* deep = &to.far[at + n]; const F was = load(deep); const I in = was >= z & __builtin_convertvector(COUNT, I) < n1 - n; if (!any(in)) continue; shows = true;
          const Bits f = __builtin_convertvector(__builtin_convertvector(along * p.once * 256.f, I), Bits), g = 256u - f, c = (((p.c0 & 0xff00ff) * g + (p.c1 & 0xff00ff) * f) >> 8 & 0xff00ff) | ((((p.c0 & 0xff00) >> 8) * g + ((p.c1 & 0xff00) >> 8) * f) & 0xff00) | 0xff000000u;
          uint32_t* row = &to.colours[at + n]; Bits under; memcpy(&under, row, 32); const Bits over = WHOLE ? c : blend(under, c, (Bits)cover); under = (over & (Bits)in) | (under & ~(Bits)in); memcpy(row, &under, 32); if (WHOLE) store(deep, pick(in, z, was));
        }
      }
    }
    return shows;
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
  const char* wanted = env->GetStringUTFChars(name, nullptr); int found = -1; for (int i = 0; i < ALL_DIALS; i++) if (!strcmp(NAMES[i], wanted)) { found = i; break; }
  env->ReleaseStringUTFChars(name, wanted); return found;
}
CALL(void, use)(JNIEnv*, jclass, jlong self, jint program) { SELF->now = program; }
CALL(void, set)(JNIEnv* env, jclass, jlong self, jint place, jfloatArray values) {
  Uniforms& u = SELF->programs[SELF->now].uniforms; float* to = place == M_view ? u.view : place == M_lens ? u.lens : place == M_normal ? u.normal : place == M_heard ? u.heard : place == M_drops ? u.drops : u.u[place]; int most = place == M_normal ? 9 : place == M_heard ? 48 : place == M_drops ? 24 : place >= DIALS ? 16 : 4, many = env->GetArrayLength(values);
  env->GetFloatArrayRegion(values, 0, many < most ? many : most, to);
}
CALL(jint, buffer)(JNIEnv* env, jclass, jlong self, jobject bytes, jint from, jint many) { Bytes b; b.data = taken(env, bytes, from, many); SELF->buffers.push_back(std::move(b)); return (jint)SELF->buffers.size() - 1; }
CALL(void, change)(JNIEnv* env, jclass, jlong self, jint buffer, jobject bytes, jint from, jint many) { Bytes& b = SELF->buffers[buffer]; const auto* at = (const uint8_t*)env->GetDirectBufferAddress(bytes); if (at && b.data.size() == (size_t)many) memcpy(b.data.data(), at + from, many); else b.data = taken(env, bytes, from, many); b.version++; }
/** [plan] has for each source its buffer, stride, whether it is for each copy, how many inputs it has, and four numbers for each of them. */
CALL(jint, layout)(JNIEnv* env, jclass, jlong self, jintArray plan, jint corners) {
  int many = env->GetArrayLength(plan); std::vector<jint> p(many); env->GetIntArrayRegion(plan, 0, many, p.data()); Layout layout; layout.corners = corners;
  for (int i = 0; i < many;) { Source s{p[i], p[i + 1], p[i + 2], {}}; int inputs = p[i + 3]; i += 4; for (int k = 0; k < inputs; k++, i += 4) s.inputs.push_back({p[i], p[i + 1], p[i + 2], p[i + 3]}); layout.sources.push_back(s); }
  SELF->layouts.push_back(std::move(layout)); return (jint)SELF->layouts.size() - 1;
}
CALL(void, state)(JNIEnv*, jclass, jlong self, jboolean tests, jboolean writes) { SELF->tests = tests; SELF->writes = writes; }
CALL(void, begin)(JNIEnv*, jclass, jlong self, jint wide, jint high) { SELF->begin(wide, high); }
CALL(void, draw)(JNIEnv*, jclass, jlong self, jint shape, jint layout, jint first, jint count) { SELF->ask(layout, first, count); }
CALL(void, corners)(JNIEnv*, jclass, jlong self, jint layout, jint count, jint copies) { SELF->ask(layout, 0, copies); }
/** Keeps the thread that calls it, and the threads that it starts from now on, on some cores. */
CALL(jboolean, stay)(JNIEnv*, jclass, jlong cores) { return stay((uint64_t)cores); }
CALL(void, keep)(JNIEnv*, jclass, jlong self, jlong cores) { SELF->team.cores = (uint64_t)cores; }
CALL(jintArray, threads)(JNIEnv* env, jclass, jlong self) { std::vector<int> all = SELF->team.names(); all.push_back(number()); jintArray made = env->NewIntArray((jsize)all.size()); if (made) env->SetIntArrayRegion(made, 0, (jsize)all.size(), all.data()); return made; }
/** Draws the picture into [to] instead of a window, and says how many ms it took. */
CALL(jfloat, pixels)(JNIEnv* env, jclass, jlong self, jobject to) { const double began = now(); SELF->show((uint32_t*)env->GetDirectBufferAddress(to), SELF->wide, SELF->wide, SELF->high); return (jfloat)(now() - began); }
#ifdef __ANDROID__
CALL(jlong, window)(JNIEnv* env, jclass, jobject surface) { return (jlong)ANativeWindow_fromSurface(env, surface); }
CALL(void, leave)(JNIEnv*, jclass, jlong window) { ANativeWindow_release((ANativeWindow*)window); }
/** Draws the picture into the window. Says how many ms that took, without the wait for the window, or -1 when there is none any more. */
CALL(jfloat, show)(JNIEnv*, jclass, jlong self, jlong window) {
  auto* on = (ANativeWindow*)window; ANativeWindow_Buffer to; if (ANativeWindow_setBuffersGeometry(on, SELF->wide, SELF->high, WINDOW_FORMAT_RGBX_8888) || ANativeWindow_lock(on, &to, nullptr)) return -1;
  const double began = now(); SELF->show((uint32_t*)to.bits, to.stride, to.width, to.height); const double took = now() - began; return ANativeWindow_unlockAndPost(on) ? -1 : (jfloat)took;
}
#endif
