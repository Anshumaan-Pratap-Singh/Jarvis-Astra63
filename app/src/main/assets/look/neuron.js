// The map on the web page. Every memory is a living cell: a round body with a nucleus, branches that grow out of it, and a
// signal that runs along each link. How the web holds together and becomes a brain comes from memory-mind.js. The app has the
// same file. There the app draws what is behind the map, and STEADY keeps it at 60 pictures a second.
{
  const { T, Spring, clamp, smooth, ease, hash } = MEMORY, app = window.Jarvis, box = document.getElementById('map'), over = document.createElement('div'), pen = document.createElement('canvas').getContext('2d'), STEADY = window.STEADY === true;
  let still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const DEEP = '#0a2140', KNOT = '#6fb2dc', FONT = '"Hanken Grotesk", system-ui, sans-serif', PLACES = 640, FULL = 120, GATHERS_AFTER = 2300;
  const S = { open: null, still, ball: .04 }, zoom = new Spring(1, 40), px = new Spring(0, 30), py = new Spring(0, 30), cx = new Spring(0, 45), cy = new Spring(0, 45), fit = new Spring(100, 45), arrived = new Spring(0, 7);
  let gl, face, W = 1, H = 1, unit = 1, mind, brainy = false, chosen = null, only = null, t = 0, rects = [], placed = false, running = 0, last = 0, moved = 0, free = { x: 0, y: 60, w: innerWidth, h: innerHeight - 150 };
  let notes = [], links = [], alike = [], strands = [], cells = null; const knots = Array.from({ length: PLACES }, (_, i) => ({ id: ' ' + i, kind: 0, alive: new Spring(0, 14), heat: 1, knot: true, luck: hash(i, 3, 8) }));
  const scene = new T.Scene(), eye = new T.PerspectiveCamera(26, 1, .1, 60), stage = new T.Group(); eye.position.z = 12; scene.add(stage);
  const hex = (h) => { const c = new T.Color(h); return [c.r, c.g, c.b]; }, blend = (a, b, k) => a.map((v, i) => v + (b[i] - v) * k), seedOf = (text) => { let n = 7; for (const one of text) n = (n * 31 + one.codePointAt(0)) % 99991; return n / 97; };
  /** The small dots are places that no memory has taken yet, so there are fewer of them the more there is. */
  const spare = () => knots.slice(0, Math.max(0, PLACES - notes.length)), neighbours = (n) => new Set(links.flatMap((l) => (l.a === n ? [l.b] : l.b === n ? [l.a] : [])));

  // ---- What the cells are made of ----
  const common = `uniform float t; uniform vec3 back; varying vec3 nor, eyeward, tone; varying float lit, dim, depth;
      float h1(vec3 p) { return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453); }
      float soft(vec3 p) { vec3 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); return mix(mix(mix(h1(i), h1(i + vec3(1,0,0)), f.x), mix(h1(i + vec3(0,1,0)), h1(i + vec3(1,1,0)), f.x), f.y), mix(mix(h1(i + vec3(0,0,1)), h1(i + vec3(1,0,1)), f.x), mix(h1(i + vec3(0,1,1)), h1(i + vec3(1,1,1)), f.x), f.y), f.z); }
      vec3 flesh(vec3 n, vec3 v, vec3 c) { float f = 1. - max(dot(n, v), 0.); return c * (.20 + .34 * max(dot(n, normalize(vec3(-.4, .7, .6))), 0.)) + (c * .75 + .22) * pow(f, 2.) * .95 + vec3(.9, .97, 1.) * pow(max(dot(n, normalize(vec3(-.3, .55, .8))), 0.), 40.) * .3; }`;
  // What is far off, or not meant just now, sinks into the dark.
  const sink = 'q = mix(q, back, clamp((1. - dim) * .86 + clamp(depth, 0., 1.) * .62 * (1. - lit), 0., .96)); gl_FragColor = vec4(q, 1.);';
  const u = { t: { value: 0 }, back: { value: new T.Color(DEEP) }, size: { value: 1 } };
  // How far back something is, from 0 at the front half to 1 at the far side. It is worked out here, so that turning costs nothing.
  const BACK = 'float behind(vec4 m) { return smoothstep(.35, -1., (m.z - modelViewMatrix[3].z) / length(modelViewMatrix[0].xyz)); }';
  const body = () => new T.ShaderMaterial({ uniforms: u,
    vertexShader: `${BACK} attribute vec3 tint, look; varying vec3 nor, eyeward, tone, own; varying float lit, dim, depth;
      void main() { vec4 m = modelViewMatrix * instanceMatrix * vec4(position, 1.); nor = normalize(mat3(modelViewMatrix) * position); own = position; eyeward = normalize(-m.xyz); tone = tint; lit = look.x; dim = look.y; depth = behind(modelViewMatrix * instanceMatrix[3]); gl_Position = projectionMatrix * m; }`,
    fragmentShader: `varying vec3 own; ${common} void main() { vec3 n = normalize(nor), v = normalize(eyeward), c = tone, q;
      float a = soft(own * 5.), b = soft(own * 13.); vec3 m = normalize(n + (vec3(a, b, 1. - a) - .5) * .42); q = flesh(m, v, c) * (.72 + .4 * b);
      // The nucleus, a little off the middle, with a bright spot in it.
      vec3 g = n - v * dot(n, v); float r = length(g - vec3(.10, .06, 0.)); q = mix(q, c * .85 + .16, smoothstep(.50, .40, r) * .85); q += (c * .5 + .25) * smoothstep(.06, .0, abs(r - .44)) * .5;
      q = mix(q, vec3(1., .98, .94), smoothstep(.17, .11, length(g - vec3(.15, .10, 0.))) * .92) + lit * (c * .4 + .1); ${sink} }` });
  // The small dots are flat squares that are lit as balls.
  const dot = () => new T.ShaderMaterial({ uniforms: { ...u, pixel: { value: 1 } },
    vertexShader: `${BACK} uniform float pixel; attribute vec3 tint; attribute vec2 look; varying vec3 tone; varying float dim, depth; void main() { vec4 m = modelViewMatrix * vec4(position, 1.); float r = look.x * length(modelViewMatrix[0].xyz); tone = tint; dim = look.y; depth = behind(m); gl_PointSize = r < 1e-6 ? 0. : max(2., 2. * r / (pixel * -m.z)); m.z += r * .7; gl_Position = r < 1e-6 ? vec4(2., 2., 2., 1.) : projectionMatrix * m; }`,
    fragmentShader: `${common.replace('varying vec3 nor, eyeward, tone; varying float lit, dim, depth;', 'varying vec3 tone; varying float dim, depth;')} void main() { vec2 p = (gl_PointCoord - .5) * vec2(2., -2.); float r = dot(p, p); if (r > 1.) discard; float lit = 0.; vec3 q = flesh(vec3(p, sqrt(1. - r)), vec3(0., 0., 1.), tone) + tone * .22; ${sink} }` });
  // Every thread is a ribbon that faces whoever looks, and is lit as if it were round. Across it goes from -1 to 1.
  const ROUND = 'vec3 v = normalize(eyeward), n = normalize(nor) * edge + v * sqrt(max(0., 1. - edge * edge));';
  const RIBBON = 'vec4 ribbon(vec3 a, vec3 ahead, float thick) { vec4 m = modelViewMatrix * vec4(a, 1.), o = modelViewMatrix * vec4(ahead, 1.); vec2 d = normalize(o.xy - m.xy + 1e-7); nor = vec3(-d.y, d.x, 0.); m.xyz += nor * edge * thick * length(modelViewMatrix[0].xyz); eyeward = -m.xyz; return m; }';
  /** A bent thread between two points. An axon has a sheath in pieces, and a thin strand has one bead on it. */
  const axon = (thin) => new T.ShaderMaterial({ side: T.DoubleSide, uniforms: { ...u, thin: { value: thin } },
    vertexShader: `${BACK} uniform float size, thin; attribute vec3 from, to, tint; attribute vec4 look; varying vec3 nor, eyeward, tone; varying float lit, dim, depth, s, grown, edge; ${RIBBON}
      float swell(float k) { float e = pow(abs(k - .5) * 2., 5.); if (thin > .5) return .55 + 2.6 * e + .9 * exp(-pow((k - .4) * 14., 2.)); float seg = abs(fract(k * 9.) - .5) * 2.; return (.72 + .42 * (1. - pow(seg, 8.))) * (1. - e) + 2.5 * e; }
      void main() { s = position.x; edge = position.y; lit = look.x; grown = look.y; dim = look.w; tone = tint; vec3 m = from + to, w = vec3(sin(from.y * 11. + to.x * 7.), sin(from.z * 9. + to.y * 12.), sin(from.x * 8. + to.z * 10.)), apart = to - from; float l = length(apart); m *= l * .5 / max(length(m), .4);
        vec3 w1 = w * l * .07, w2 = w.zxy * l * .035; float a1 = sin(s * 6.2832), a2 = sin(s * 12.566), up = sin(s * 3.1416), k = s + .02, b1 = sin(k * 6.2832), b2 = sin(k * 12.566), bup = sin(k * 3.1416);
        vec4 p = ribbon(from + apart * s + m * s * (1. - s) + (w1 * a1 + w2 * a2) * up, from + apart * k + m * k * (1. - k) + (w1 * b1 + w2 * b2) * bup, look.z * size * swell(s) * (1. + lit * .7)); depth = behind(p); gl_Position = projectionMatrix * p; }`,
    fragmentShader: `varying float s, grown, edge; ${common} void main() { if (s > grown * 1.001 || grown < .01) discard; ${ROUND} vec3 c = tone; float d = s - fract(t * .32 + c.r * 3.1 + c.b * 1.7) * 1.3 + .15, run = exp(-d * d * 260.) + .35 * smoothstep(-.22, 0., d) * step(d, 0.);
      vec3 q = flesh(n, v, c) * 1.05 + (c * .7 + .45) * run * (.55 + .9 * lit) + lit * c * .45; ${sink} }` });
  const branch = () => new T.ShaderMaterial({ side: T.DoubleSide, uniforms: u,
    vertexShader: `${BACK} attribute vec3 root, from, to, tint; attribute vec3 look; attribute vec2 thick; varying vec3 nor, eyeward, tone; varying float lit, dim, depth, edge; ${RIBBON}
      void main() { float s = position.x, k = s + .03; edge = position.y; lit = look.x; dim = look.y; tone = tint; vec3 w = vec3(sin(from.y * 9. + to.x * 7.), sin(from.z * 8. + to.y * 9.), sin(from.x * 7. + to.z * 8.)), w1 = w * .11, w2 = w.yzx * .05;
        vec4 p = ribbon(root + (mix(from, to, s) + w1 * sin(s * 3.1416) + w2 * sin(s * 6.2832)) * look.z, root + (mix(from, to, k) + w1 * sin(k * 3.1416) + w2 * sin(k * 6.2832)) * look.z, mix(thick.x, thick.y, sqrt(s)) * look.z); depth = behind(p); gl_Position = projectionMatrix * p; }`,
    fragmentShader: `varying float edge; ${common} void main() { ${ROUND} vec3 q = flesh(n, v, tone) + lit * tone * .4; ${sink} }` });
  // The light around a cell is added to what lies behind it and leaves the page's own background showing.
  const glow = () => new T.ShaderMaterial({ uniforms: { pixel: { value: 1 } }, transparent: true, depthWrite: false, depthTest: false, blending: T.CustomBlending, blendSrc: T.OneFactor, blendDst: T.OneFactor, blendSrcAlpha: T.ZeroFactor, blendDstAlpha: T.OneFactor,
    vertexShader: `${BACK} uniform float pixel; attribute vec3 tint; attribute vec2 look; varying vec3 tone; varying float k; void main() { vec4 m = modelViewMatrix * vec4(position, 1.); tone = tint; k = look.y * (1. - .7 * behind(m)); gl_Position = projectionMatrix * m; gl_PointSize = 2. * look.x * length(modelViewMatrix[0].xyz) / (pixel * -m.z); }`,
    fragmentShader: 'varying vec3 tone; varying float k; void main() { float f = max(0., 1. - length(gl_PointCoord - .5) * 2.); gl_FragColor = vec4(tone * f * f * f * k, 0.); }' });

  const each = (shape, name, count, size) => { const a = new T.InstancedBufferAttribute(new Float32Array(Math.max(1, count) * size), size); shape.setAttribute(name, a); return a; };
  function ribbon(steps, count) { const p = [], index = [], shape = new T.InstancedBufferGeometry(); for (let i = 0; i <= steps; i++) { p.push(i / steps, -1, 0, i / steps, 1, 0); if (i < steps) index.push(2 * i, 2 * i + 1, 2 * i + 2, 2 * i + 1, 2 * i + 3, 2 * i + 2); } shape.setIndex(index); shape.setAttribute('position', new T.Float32BufferAttribute(p, 3)); shape.instanceCount = count; return shape; }
  const put = (made, more = {}) => { made.frustumCulled = false; stage.add(made); return Object.assign(made, more); };
  const cords = (list, thin) => { const shape = ribbon(thin ? 10 : 20, list.length); return put(new T.Mesh(shape, axon(thin)), { from: each(shape, 'from', list.length, 3), to: each(shape, 'to', list.length, 3), tint: each(shape, 'tint', list.length, 3), look: each(shape, 'look', list.length, 4) }); };
  /** Points with a place, a colour and two numbers each. */
  function points(count, material) { const shape = new T.BufferGeometry(); for (const [name, size] of [['position', 3], ['tint', 3], ['look', 2]]) shape.setAttribute(name, new T.BufferAttribute(new Float32Array(Math.max(1, count) * size), size)); shape.setDrawRange(0, count); const { position: at, look, tint } = shape.attributes; return put(new T.Points(shape, material), { at, look, tint }); }
  const paint = (made, colours) => { colours.forEach((c, i) => made.tint.setXYZ(i, ...c)); made.tint.needsUpdate = true; };

  /** Branches that fork, fewer and simpler ones the more cells there are. */
  function twigsOf() {
    const all = [], many = notes.length, count = many <= 60 ? 7 : many <= 200 ? 6 : 4, forks = many <= 60 ? 2 : many <= 200 ? 1 : 0, side = new T.Vector3();
    const add = (n, a, d, long, thick, deep, seed) => { const b = a.clone().addScaledVector(d, long), end = thick * .52; all.push({ n, a, b, thick, end }); if (!deep) return; for (let i = 0, some = hash(seed, 5, 1) > .3 ? 2 : 1; i < some; i++) { side.set(hash(seed, i, 2) - .5, hash(seed, i, 3) - .5, hash(seed, i, 4) - .5).multiplyScalar(1.9); add(n, b, d.clone().add(side).normalize(), long * (.62 + .3 * hash(seed, i, 6)), end, deep - 1, seed * 1.7 + i * 3.1 + 1); } };
    for (const n of notes) { const own = seedOf(n.id); for (let k = 0; k < count; k++) { const y = 1 - 2 * (k + .5) / count, a = k * 2.4 + hash(own, 7, 1) * 6.3, r = Math.sqrt(1 - y * y), d = new T.Vector3(Math.cos(a) * r + (hash(own, k, 1) - .5) * .5, y + (hash(own, k, 2) - .5) * .5, Math.sin(a) * r + (hash(own, k, 3) - .5) * .5).normalize(); add(n, d.clone().multiplyScalar(.82), d, .75 + hash(own, k, 4) * .55, .25, forks, own + k * 2.3 + 1); } }
    return all;
  }
  /** Makes everything that is drawn, for what is there now. */
  function cast() {
    for (const one of [...stage.children]) { stage.remove(one); one.geometry.dispose(); one.material.dispose(); one.dispose?.(); }
    const fine = notes.length <= 60 ? [24, 16] : [14, 10], twigs = twigsOf(), shape = ribbon(4, twigs.length), ball = new T.SphereGeometry(1, ...fine), count = notes.length, tones = notes.map((n) => hex(n.tone));
    const tint = each(ball, 'tint', count, 3), look = each(ball, 'look', count, 3), bodies = put(new T.InstancedMesh(ball, body(), Math.max(1, count)), { tint, look }); bodies.count = count;
    cells = { twigs, bodies, dots: points(PLACES, dot()), axons: cords(links, 0), strands: null, arms: put(new T.Mesh(shape, branch()), { root: each(shape, 'root', twigs.length, 3), look: each(shape, 'look', twigs.length, 3), tint: each(shape, 'tint', twigs.length, 3) }), light: points(count, glow()) }; cells.light.renderOrder = -1;
    const from = each(shape, 'from', twigs.length, 3), to = each(shape, 'to', twigs.length, 3), thick = each(shape, 'thick', twigs.length, 2); twigs.forEach((w, i) => { from.setXYZ(i, w.a.x, w.a.y, w.a.z); to.setXYZ(i, w.b.x, w.b.y, w.b.z); thick.setXY(i, w.thick, w.end); });
    paint(cells.bodies, tones); paint(cells.light, tones); paint(cells.arms, twigs.map((w) => hex(w.n.tone))); paint(cells.axons, links.map((l) => blend(hex(l.a.tone), hex(l.b.tone), .5)));
  }
  /** On the brain every place is tied to the ones next to it, and takes a little of the colour of the nearest memory. */
  function weave(at) {
    const all = [...notes, ...spare()], tied = new Set(), apart = (a, b) => Math.hypot(a.spot[0] - b.spot[0], a.spot[1] - b.spot[1], a.spot[2] - b.spot[2]); strands = [];
    all.forEach((a, i) => { const near = []; all.forEach((b, j) => { if (i === j) return; const x = a.spot[0] - b.spot[0], y = a.spot[1] - b.spot[1], z = a.spot[2] - b.spot[2], d = x * x + y * y + z * z; if (d < .1156 && a.spot[3] * b.spot[3] + a.spot[4] * b.spot[4] + a.spot[5] * b.spot[5] > .1) near.push([d, j]); }); near.sort((p, q) => p[0] - q[0]); for (const [, j] of near.slice(0, 3)) { const key = Math.min(i, j) + ' ' + Math.max(i, j); if (tied.has(key)) continue; tied.add(key); strands.push({ a, b: all[j], grown: new Spring(at, 9), lit: 0, thin: true, luck: hash(i, j, 2) }); } });
    const base = hex(KNOT); for (const k of spare()) { let d = 9; k.near = null; for (const n of notes) { const e = apart(k, n); if (e < d) { d = e; k.near = n; } } k.colour = k.near ? blend(base, hex(k.near.tone), Math.max(0, 1 - d / .75) * .75) : base; }
    cells.strands = cords(strands, 1); paint(cells.dots, spare().map((k) => k.colour)); paint(cells.strands, strands.map((l) => (l.a.knot ? l.a : l.b).colour ?? hex(l.a.tone)));
  }
  function become(yes, at = 0) {
    brainy = yes || notes.length >= FULL; for (const k of knots) k.alive.to = 0; for (const k of spare()) k.alive.to = brainy ? 1 : 0; mind.build(brainy ? [...notes, ...spare()] : notes, links, alike);
    for (const l of strands) if (at) l.grown.jump(at); for (const l of strands) l.grown.to = brainy ? 1 : 0; app.formed?.(brainy, notes.length < FULL); wake();
  }

  // ---- What is saved ----
  function load({ nodes, links: joined, near }) {
    const first = !mind?.ran, before = new Map(notes.map((n) => [n.id, n])), known = new Map(links.map((l) => [l.key, l]));
    notes = nodes.map(({ id, name, tone }) => { const n = before.get(id) ?? { id, kind: 0, alive: new Spring(0, 14), heat: 1 }; n.name = name; n.tone = tone; n.alive.to = 1; return n; }); const byId = new Map(notes.map((n) => [n.id, n]));
    links = joined.map(([a, b]) => { const key = a + ' ' + b, l = known.get(key) ?? { key, grown: new Spring(0, 14), lit: 0 }; l.a = byId.get(a); l.b = byId.get(b); l.grown.to = 1; return l; }).filter((l) => l.a && l.b); alike = near.map(([a, b]) => [byId.get(a), byId.get(b)]).filter(([a, b]) => a && b);
    if (S.open) S.open = byId.get(S.open.id) ?? null; if (!mind) return;
    strands = []; mind.build(notes, links, alike); cast(); mind.ran = true;
    // The brain is prepared before anything moves, because it would hold up the picture later.
    if (!strands.length) { mind.build([...notes, ...spare()], links, alike); weave(first || !brainy ? 0 : 1); }
    if (!first) return become(brainy, brainy ? 1 : 0); if (chosen !== null) { arrived.to = 1; return become(chosen); }
    // It hangs loose first, so that its owner sees how it gathers.
    arrived.to = 1; become(still); if (!still) setTimeout(() => { if (chosen === null) become(true); }, GATHERS_AFTER);
  }
  function open(id) { const n = notes.find((one) => one.id === id) ?? null; if (n === S.open) return; S.open = n; mind?.choose(n); zoom.to = n ? (W < 900 ? 1.2 : brainy ? 1.4 : 1.3) : 1; wake(); }
  function lead(ids) { only = ids; zoom.to = 1; if (mind) { if (!ids) mind.choose(null); else { const c = new T.Vector3(); for (const n of notes) if (ids.has(n.id) && n.at) c.add(n.at); mind.choose({ at: c }); } } wake(); }

  // ---- One picture ----
  const m4 = new T.Matrix4(), v = new T.Vector3(), q = new T.Quaternion(), full = new T.Vector3(); let stirred = 2, named = 0;
  /** Goes a part of the way, and says whether there is still some way to go. */
  const toward = (one, name, to, k) => { const by = to - one[name]; if (Math.abs(by) < .004) { one[name] = to; return false; } one[name] += by * k; return true; };
  function frame(dt) {
    const note = S.open, near = note ? neighbours(note) : null, k = still ? 1 : ease(dt, 8), some = spare(); let busy = false; t += still ? 0 : dt; u.t.value = t % 1000;
    for (const n of notes) { const quiet = near ? n !== note && !near.has(n) : only !== null && !only.has(n.id); if (toward(n, 'heat', n === note ? 2 : quiet ? .25 : near ? 1.4 : 1, k)) busy = true; } for (const n of some) if (toward(n, 'heat', near ? .4 : only !== null ? (n.near && only.has(n.near.id) ? 1 : .3) : 1, k)) busy = true;
    for (const one of [...notes, ...some]) { const a = one.alive; if (still) a.jump(a.to); if (!a.calm) { a.step(dt); busy = true; } else if (a.at !== a.to) a.jump(a.to); } for (const l of [...links, ...strands]) { if (toward(l, 'lit', near && !l.thin && (l.a === note || l.b === note) ? 1 : 0, k)) busy = true; const a = l.grown; if (still) a.jump(a.to); if (!a.calm) { a.step(dt); busy = true; } else if (a.at !== a.to) a.jump(a.to); }
    cx.to = free.x + free.w / 2; cy.to = free.y + free.h / 2; fit.to = Math.max(20, Math.min((free.w / 2 - 18) / mind.wide, (free.h / 2 - 12) / mind.tall)); if (!placed || still) { for (const s of [cx, cy, fit]) s.jump(s.to); placed = true; } for (const s of [cx, cy, fit, zoom, px, py]) s.step(dt); if (still) arrived.jump(arrived.to); const show = clamp(arrived.step(dt), 0, 1); mind.u.show.value = show;
    const r = fit.at, ball = 11.6 * clamp(r / 200, .8, 1.7) / r * clamp(6 / Math.sqrt(Math.max(36, notes.length)), .45, 1); if (Math.abs(ball - S.ball) > ball * .002) { S.ball = ball; busy = true; } mind.move(dt, S);
    // While the web only turns, everything keeps its place in it, and nothing has to be sent to the graphics chip.
    if (busy || !arrived.calm || !settled(some)) stirred = 2;
    if (note) { v.copy(note.at).applyQuaternion(mind.group.quaternion); px.to = -v.x * .75; py.to = -v.y * .75; } else px.to = py.to = 0;
    const scale = r * unit * zoom.at; stage.scale.setScalar(scale); stage.quaternion.copy(mind.group.quaternion); stage.position.set((cx.at - W / 2) * unit + px.at * scale, (H / 2 - cy.at) * unit - (brainy ? mind.middle * r * unit : 0) + py.at * scale, 0); stage.updateMatrixWorld(true);
    const { dots, light } = cells; for (const n of notes) { v.copy(n.at).applyQuaternion(mind.group.quaternion); n.z = v.z; } if (stirred > 0) { stirred--; send(some, show); }
    light.material.uniforms.pixel.value = dots.material.uniforms.pixel.value = unit / 12 / gl.getPixelRatio();
    gl.render(scene, eye); if (performance.now() - named > 110) { named = performance.now(); choose(near, note); } write();
  }
  /** Whether every cell lies where it did when it was last sent. */
  function settled(some) { let calm = true; for (const all of [notes, some]) for (const n of all) { const was = n.sent ??= new T.Vector3(9, 9, 9); if (was.distanceToSquared(n.at) > 1e-7) { was.copy(n.at); calm = false; } } return calm; }
  function send(some, show) {
    const { bodies, dots, axons, arms, light, twigs } = cells;
    notes.forEach((n, i) => { const lit = clamp(n.heat - 1, 0, 1); n.big = S.ball * (.3 + .7 * clamp(n.alive.at, 0, 1)) * (1 + .35 * lit) * (brainy ? .92 : 1) * show; bodies.setMatrixAt(i, m4.compose(n.at, q.identity(), full.set(n.big, n.big, n.big))); bodies.look.setXYZ(i, lit, clamp(n.heat, 0, 1), 0);
      light.at.setXYZ(i, n.at.x, n.at.y, n.at.z); light.look.setXY(i, n.big * 3.5, .42 * clamp(n.heat, .1, 1.8) * show); }); for (const one of [bodies.instanceMatrix, bodies.look, light.at, light.look]) one.needsUpdate = true;
    twigs.forEach(({ n }, i) => { arms.root.setXYZ(i, n.at.x, n.at.y, n.at.z); arms.look.setXYZ(i, clamp(n.heat - 1, 0, 1), clamp(n.heat, 0, 1), n.big); }); arms.root.needsUpdate = arms.look.needsUpdate = true;
    const any = some.length > 0 && some[0].at !== undefined && (some[0].alive.at > .004 || some[0].alive.to > 0); dots.visible = any; dots.geometry.setDrawRange(0, some.length); if (cells.strands) cells.strands.visible = any || brainy;
    if (any) { some.forEach((n, i) => { if (!n.at) return; const a = clamp(n.alive.at, 0, 1); n.shown = (n.shown ?? new T.Vector3()).copy(n.at).multiplyScalar(brainy ? 1 : 1 + (1 - a) * .9); dots.at.setXYZ(i, n.shown.x, n.shown.y, n.shown.z); dots.look.setXY(i, S.ball * .26 * (.55 + n.luck * .7) * a, clamp(n.heat, 0, 1)); }); dots.at.needsUpdate = dots.look.needsUpdate = true; }
    const lay = (made, list, thick) => { list.forEach((l, i) => { const a = l.a.shown ?? l.a.at, b = l.b.shown ?? l.b.at; if (!a || !b) return; made.from.setXYZ(i, a.x, a.y, a.z); made.to.setXYZ(i, b.x, b.y, b.z); made.look.setXYZW(i, l.lit, clamp(l.grown.at, 0, 1), thick * (l.thin ? (.6 + l.luck * .7) * clamp(Math.min(l.a.alive.at, l.b.alive.at), 0, 1) : 1), clamp(l.lit > .3 ? 1 : Math.min(l.a.heat, l.b.heat), 0, 1)); }); made.from.needsUpdate = made.to.needsUpdate = made.look.needsUpdate = true; };
    u.size.value = S.ball; lay(axons, links, .085); if (cells.strands?.visible) lay(cells.strands, strands, .042);
  }

  // ---- Names. None covers another, or a memory. They are chosen a few times a second and follow in between ----
  const at = (n) => { v.copy(n.at).applyMatrix4(stage.matrixWorld).project(eye); return [(v.x + 1) * W / 2, (1 - v.y) * H / 2]; };
  function choose(near, note) {
    const taken = [], big = S.ball * fit.at * zoom.at, picked = []; if (arrived.at > .8) {
      const list = notes.filter((n) => (near ? n === note || near.has(n) : (only === null || only.has(n.id)) && (!brainy || n.z > -.05))).map((n) => ({ n, on: at(n), rank: n === note ? 9 : n.z + (n.el ? .15 : 0) })).sort((a, b) => b.rank - a.rank); for (const one of list) taken.push([one.on[0] - big * .7, one.on[1] - big * .7, big * 1.4, big * 1.4, one.n]);
      for (const { n, on: [x, y] } of list.slice(0, 80)) {
        if (picked.length >= (W > 900 ? 18 : 9)) break; const first = n === note, size = first ? 18 : 15; if (n.wide === undefined || n.first !== first || n.said !== n.name) { n.first = first; n.said = n.name; pen.font = `${first ? 700 : 400} ${size}px ${FONT}`; n.wide = pen.measureText(n.name).width; if (n.el) { n.el.textContent = n.name; n.el.classList.toggle('first', first); } }
        const w = n.wide, gap = big * (first ? 1.4 : 1.1) + 7;
        for (const left of n.left ? [x - gap - w, x + gap] : [x + gap, x - gap - w]) { const r = [left - 3, y - size * .65, w + 6, size * 1.3]; if (r[0] < free.x + 4 || r[0] + r[2] > free.x + free.w - 4 || r[1] < free.y || r[1] + r[3] > free.y + free.h || taken.some((o) => o[4] !== n && r[0] < o[0] + o[2] && o[0] < r[0] + r[2] && r[1] < o[1] + o[3] && o[1] < r[1] + r[3])) continue; taken.push(r); n.left = left < x; n.gap = gap; picked.push(n); break; }
      } }
    for (const n of rects.map(([, n]) => n)) if (!picked.includes(n) && n.el) { const { el } = n; n.el = null; el.classList.remove('on'); setTimeout(() => el.remove(), 200); }
    rects = picked.map((n) => { if (!n.el) { n.el = document.createElement('span'); n.el.textContent = n.name; n.el.classList.toggle('first', n.first); over.append(n.el); n.fresh = true; } return [[0, 0, n.wide + 6, 20], n]; });
  }
  function write() { for (const [r, n] of rects) { const [x, y] = at(n); r[0] = (n.left ? x - n.gap - n.wide : x + n.gap) - 3; r[1] = y - 10; n.el.style.transform = `translate(${(r[0] + 3).toFixed(1)}px,${(y - 11).toFixed(1)}px)`; if (n.fresh) { n.fresh = false; n.el.offsetWidth; n.el.classList.add('on'); } } }

  // ---- Time. It moves while somebody looks, and rests after a minute ----
  let sharp = Math.min(matchMedia('(pointer: coarse)').matches ? 1.5 : 1.75, devicePixelRatio || 1), lag = 16;
  const wake = () => { moved = performance.now(); if (!running && gl) { last = moved - 16; running = requestAnimationFrame(tick); } };
  function tick(ms) {
    running = 0; if (document.hidden || !mind?.ran || box.hidden) return; if (ms - moved > (still ? 900 : 6e4)) return; running = requestAnimationFrame(tick); const gap = ms - last; if (STEADY ? gap < 12 : ms - moved > 6000 && gap < 30) return; last = ms; frame(clamp(gap / 1000, .001, .05));
    // A phone that can't keep up draws fewer pixels, in a few steps, until it can.
    if (gap < 400 && (STEADY || ms - moved < 6000)) { lag += (Math.min(gap, STEADY ? 50 : 120) - lag) * .06; if (lag > (STEADY ? 19 : 27) && sharp > .75) { lag = 16; sharp = Math.max(.75, sharp * .8); size(); } }
  }
  document.addEventListener('visibilitychange', () => { if (!document.hidden) wake(); });
  function size() { W = innerWidth; H = innerHeight; if (!W || !H) return; gl.setPixelRatio(sharp); gl.setSize(W, H); eye.aspect = W / H; eye.updateProjectionMatrix(); unit = 2 * 12 * Math.tan(13 * Math.PI / 180) / H; wake(); }

  // ---- Fingers: one turns it or pulls a memory, two zoom ----
  function listen() {
    const down = new Map(), plane = new T.Plane(), ray = new T.Raycaster(); let grab = null, far = 0, pinch = 0;
    const hit = (e, reach = 26) => { const by = rects.find(([r]) => e.clientX >= r[0] && e.clientX <= r[0] + r[2] && e.clientY >= r[1] - 8 && e.clientY <= r[1] + r[3] + 8); if (by) return by[1]; let best = null, d = reach; for (const n of notes) { if (!n.at || (brainy && n.z < -.25)) continue; const [x, y] = at(n), k = Math.hypot(x - e.clientX, y - e.clientY) - n.z * 6; if (k < d) { d = k; best = n; } } return best; };
    face.onpointerdown = (e) => { if (!mind?.ran) return; face.setPointerCapture(e.pointerId); down.set(e.pointerId, [e.clientX, e.clientY]); wake(); if (down.size > 1) { mind.grab(null); grab = null; pinch = 0; far = 99; return; } far = 0; mind.hold(true); grab = brainy ? null : hit(e, 24); if (grab) { v.copy(grab.at).applyMatrix4(stage.matrixWorld); plane.set(new T.Vector3(0, 0, 1), -v.z); mind.grab(grab); } };
    face.onpointermove = (e) => { const o = down.get(e.pointerId); if (!mind?.ran) return; if (!o) { if (e.pointerType === 'mouse') face.style.cursor = hit(e) ? 'pointer' : 'grab'; return; } const dx = e.clientX - o[0], dy = e.clientY - o[1]; down.set(e.pointerId, [e.clientX, e.clientY]); wake(); if (down.size === 2) { const [a, b] = [...down.values()], d = Math.hypot(a[0] - b[0], a[1] - b[1]); if (pinch) zoom.jump(clamp(zoom.at * d / pinch, .6, 5)); pinch = d; return; } far += Math.abs(dx) + Math.abs(dy); if (far < 5) return; if (grab) { ray.setFromCamera({ x: e.clientX / W * 2 - 1, y: 1 - e.clientY / H * 2 }, eye); if (ray.ray.intersectPlane(plane, v)) mind.pullTo(stage.worldToLocal(v)); } else mind.drag(dx, dy); };
    face.onpointerup = face.onpointercancel = (e) => { if (!down.delete(e.pointerId) || !mind?.ran) return; pinch = 0; wake(); if (down.size) return; mind.grab(null); grab = null; mind.hold(false); if (far < 8 && e.type === 'pointerup') app.picked(hit(e, 30)?.id ?? ''); };
    face.addEventListener('wheel', (e) => { e.preventDefault(); zoom.jump(clamp(zoom.at * Math.exp(-e.deltaY * (e.ctrlKey ? .01 : .0013)), .6, 5)); wake(); }, { passive: false });
    face.onkeydown = (e) => { const by = { ArrowLeft: [-30, 0], ArrowRight: [30, 0], ArrowUp: [0, -24], ArrowDown: [0, 24] }[e.key]; if (!mind?.ran) return; if (by) mind.drag(...by); else if ('+=-'.includes(e.key)) zoom.jump(clamp(zoom.at * (e.key === '-' ? .87 : 1.15), .6, 5)); else return; e.preventDefault(); wake(); };
    addEventListener('resize', size);
  }

  // ---- What the page can say ----
  let waiting = null;
  window.memory = { load: (what) => { if (mind) load(what); else waiting = what; }, open, only: lead, form: (brain) => { chosen = brain; if (mind?.ran) become(brain); }, still: (yes) => { still = S.still = yes; wake(); },
    /** What the map lies on, into which far cells sink. */
    ground: (colour) => { u.back.value.set(colour); over.style.setProperty('--ground', colour); wake(); }, area: (where) => { free = where; wake(); }, count: () => notes.length };
  try {
    gl = new T.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' }); face = gl.domElement; face.tabIndex = 0; face.setAttribute('role', 'img'); face.setAttribute('aria-label', 'Your memories as a web. Arrow keys turn it, and plus and minus zoom. The same memories are under Layers.'); over.id = 'names'; over.setAttribute('aria-hidden', 'true'); box.append(face, over); listen(); size();
    // The places are worked out a little at a time, so that nothing else on the page has to wait.
    let due = performance.now() + 9; const rest = () => (performance.now() < due ? null : new Promise((go) => setTimeout(() => { due = performance.now() + 9; go(); })));
    MEMORY.mind(rest).then((made) => { mind = made; if (waiting) load(waiting); }).catch((x) => app.failed(String(x)));
    document.fonts.load('400 15px "Hanken Grotesk"').then(() => document.fonts.load('700 18px "Hanken Grotesk"')).catch(() => {}).then(() => { for (const n of notes) n.wide = undefined; wake(); }); app.ready();
  } catch (x) { app.failed(String(x)); }
}
