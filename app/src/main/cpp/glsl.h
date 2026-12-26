// The parts of the shader language that the characters use, for eight dots at a time on the processor.
// Names follow that language on purpose, so that each shader here can be compared line by line with its original.
#pragma once
#include <cmath>
#include <cstdint>
#include <cstring>

typedef float F __attribute__((ext_vector_type(8)));
typedef int32_t I __attribute__((ext_vector_type(8)));
typedef uint32_t Bits __attribute__((ext_vector_type(8)));
#define INL static inline __attribute__((always_inline))

INL F pick(I m, F a, F b) { return (F)(((I)a & m) | ((I)b & ~m)); }
INL F load(const float* p) { F v; memcpy(&v, p, 32); return v; }
INL void store(float* p, F v) { memcpy(p, &v, 32); }
INL bool any(I m) { return __builtin_reduce_or(m) != 0; }
INL bool all(I m) { return __builtin_reduce_and(m) != 0; }
INL F ints(I v) { return __builtin_convertvector(v, F); }
INL I whole(F v) { return __builtin_convertvector(v, I); }

INL F min(F a, F b) { return __builtin_elementwise_min(a, b); }
INL F max(F a, F b) { return __builtin_elementwise_max(a, b); }
INL F abs(F a) { return __builtin_elementwise_abs(a); }
INL F floor(F a) { return __builtin_elementwise_floor(a); }
INL F sqrt(F a) { return __builtin_elementwise_sqrt(max(a, (F)0.f)); }
INL F fract(F a) { return a - floor(a); }
INL F mod(F a, F b) { return a - b * floor(a / b); }
INL F clamp(F a, F lo, F hi) { return min(max(a, lo), hi); }
INL F mix(F a, F b, F k) { return a + (b - a) * k; }
INL F step(F edge, F x) { return pick(x >= edge, (F)1.f, (F)0.f); }
INL F sign(F x) { return pick(x > (F)0.f, (F)1.f, pick(x < (F)0.f, (F)-1.f, (F)0.f)); }
INL F smoothstep(F a, F b, F x) { F k = clamp((x - a) / (b - a), (F)0.f, (F)1.f); return k * k * (3.f - 2.f * k); }

/** Off by less than one part in a thousand, which no eye can see. */
INL F exp2(F x) {
  x = clamp(x, (F)-126.f, (F)126.f); F whole_ = floor(x), f = x - whole_;
  F p = 1.f + f * (.6931472f + f * (.2402265f + f * (.0555041f + f * (.0096181f + f * .0013333f))));
  return (F)((I)p + (whole(whole_) << 23));
}
INL F exp(F x) { return exp2(x * 1.4426950f); }
INL F log2(F x) {
  I bits = (I)max(x, (F)1e-30f); F e = ints((bits >> 23) - 127), m = (F)((bits & 0x7fffff) | 0x3f800000);
  F k = (m - 1.4142136f) / (m + 1.4142136f), k2 = k * k, p = .5f + 2.8853901f * k * (1.f + k2 * (.3333333f + k2 * (.2f + k2 * .1428571f)));
  return e + p;
}
INL F pow(F x, F y) { return exp2(y * log2(x)); }
INL F sin(F x) {
  F n = floor(x * .31830989f + .5f), r = x - n * 3.1415927f, r2 = r * r;
  F p = r * (1.f + r2 * (-.16666667f + r2 * (.0083333f + r2 * (-.00019841f + r2 * .0000026f)))); I odd = (whole(n) & 1) << 31;
  return (F)((I)p ^ odd);
}
INL F cos(F x) { return sin(x + 1.5707963f); }
INL F atan(F y, F x) {
  F ax = abs(x), ay = abs(y), hi = max(ax, ay) + 1e-12f, lo = min(ax, ay), q = lo / hi, q2 = q * q;
  F a = q * (.99997726f + q2 * (-.33262347f + q2 * (.19354346f + q2 * (-.11643287f + q2 * (.05265332f - q2 * .01172120f)))));
  a = pick(ay > ax, 1.5707963f - a, a); a = pick(x < (F)0.f, 3.1415927f - a, a); return pick(y < (F)0.f, -a, a);
}

struct vec2 { F x, y; };
struct vec3 { F x, y, z; vec2 xy() const { return {x, y}; } };
struct vec4 { F x, y, z, w; vec3 xyz() const { return {x, y, z}; } };

#define EACH(op) \
  INL vec2 operator op(vec2 a, vec2 b) { return {a.x op b.x, a.y op b.y}; } \
  INL vec2 operator op(vec2 a, F b) { return {a.x op b, a.y op b}; } \
  INL vec3 operator op(vec3 a, vec3 b) { return {a.x op b.x, a.y op b.y, a.z op b.z}; } \
  INL vec3 operator op(vec3 a, F b) { return {a.x op b, a.y op b, a.z op b}; } \
  INL vec3 operator op(F a, vec3 b) { return {a op b.x, a op b.y, a op b.z}; }
EACH(+) EACH(-) EACH(*) EACH(/)
#undef EACH
INL vec3& operator+=(vec3& a, vec3 b) { a = a + b; return a; }
INL vec3& operator*=(vec3& a, F b) { a = a * b; return a; }
INL vec2& operator+=(vec2& a, vec2 b) { a = a + b; return a; }
INL F dot(vec2 a, vec2 b) { return a.x * b.x + a.y * b.y; }
INL F dot(vec3 a, vec3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
INL F length(vec2 a) { return sqrt(dot(a, a)); }
INL F length(vec3 a) { return sqrt(dot(a, a)); }
INL vec2 normalize(vec2 a) { return a / max(length(a), (F)1e-9f); }
INL vec3 normalize(vec3 a) { return a / max(length(a), (F)1e-9f); }
INL vec3 mix(vec3 a, vec3 b, F k) { return a + (b - a) * k; }
INL vec2 mix(vec2 a, vec2 b, F k) { return a + (b - a) * k; }
INL vec3 pick(I m, vec3 a, vec3 b) { return {pick(m, a.x, b.x), pick(m, a.y, b.y), pick(m, a.z, b.z)}; }
INL vec3 rgb(float r, float g, float b) { return {(F)r, (F)g, (F)b}; }
