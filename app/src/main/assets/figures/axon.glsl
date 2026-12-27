#use heard
#use flesh
// A nerve in its sheath, from the ball to a cell. body: where it begins and ends. stream: its own bend, half its width, how much it is lit up, and whether it has a sheath.
uniform vec4 body, stream; uniform vec3 tone; attribute vec2 place;
vec2 along(float k) { vec2 d = body.zw - body.xy; float u = stream.x * 6.2832; return mix(body.xy, body.zw, k) + vec2(-d.y, d.x) * sin(k * 3.1416) * (.13 * sin(u) + .055 * sin(k * 6.2832 + u * 3.) + .018 * sin(t * .7 + u * 5. + k * 4.)); }
void main() {
  float s = place.x, e = place.y, end = abs(s - .5) * 2., piece = abs(fract(s * max(2., floor(length(body.zw - body.xy) / 24.))) - .5) * 2.; end *= end; end *= end; piece *= piece; piece *= piece; piece *= piece;
  float half_ = stream.y * ((.72 + .42 * (1. - piece)) * (1. - end) + 2.3 * end) * (1. + stream.z * .5); vec2 p = along(s), way = normalize(along(s + .02) - p + 1e-5), out_ = vec2(-way.y, way.x);
  vec3 own = mix(tint, tone, s); float run = signal(.28 + s * .72, stream.x) * (.45 + .55 * stream.z) + stream.z * (.12 + bump(s * .8 - t * .9, 70.) * stream.z);
  put(p + out_ * e * half_ * .62, half_ * .95 + .5, flesh(vec3(out_.x * e, -out_.y * e, sqrt(max(0., 1. - e * e))), own) * 1.05 + (own * .7 + .45) * run + stream.z * own * .25, see * smoothstep(0., .10, s));
}
// ---- fragment ----
#use dots-plain
