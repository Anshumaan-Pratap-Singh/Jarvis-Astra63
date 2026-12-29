// One ball for each thing saved, always of the same size, and a line only where two are linked. A few hang together as a web. As they grow into the hundreds, each one moves
// to its own place on a brain, so the shape comes only from what the owner has saved.
MEMORY.mind = async (rest) => {
  const { T, clamp, smooth, rgb, Spring, Turning, attribute, each, hash } = MEMORY, group = new T.Group();
  const u = { t: { value: 0 }, pixel: { value: .004 }, show: { value: 0 }, ratio: { value: 1 }, pal: { value: ['#fff6ee', '#ff5416', '#ffc67a', '#1fe0cf', '#070309', '#3d0a38'].map(rgb) } };
  let nodes = [], links = [], alike = [], energy = 0, size = .04, shape = 0, wide = .85, tall = .78, moving = 0, room = 1, crowd = 0; const d = new T.Vector3(), pull = { n: null, to: new T.Vector3() }, brain = new Spring(0, 7), grown = new Spring(.5, 7);

  // ---- The shape, for the half with x > 0 ----
  const LOBES = [[.31, .13, .50, .36, .48, .56], [.33, .24, -.12, .41, .53, .62], [.28, .04, -.62, .34, .43, .44], [.50, -.27, .14, .25, .25, .58], [.27, -.08, .1, .3, .3, .7]];
  const ell = (x, y, z, e) => { const a = (x - e[0]) / e[3], b = (y - e[1]) / e[4], c = (z - e[2]) / e[5], k0 = Math.hypot(a, b, c), k1 = Math.hypot(a / e[3], b / e[4], c / e[5]) || 1; return k0 * (k0 - 1) / k1; };
  const smin = (a, b, k) => { const h = Math.max(k - Math.abs(a - b), 0) / k; return Math.min(a, b) - h * h * k * .25; };
  const form = (x, y, z) => { let d = 9; for (let i = 0; i < 5; i++) d = smin(d, ell(x, y, z, LOBES[i]), i === 3 ? .07 : .16); return -smin(-d, x - .022, .06); };
  const f = (v) => v * v * v * (v * (v * 6 - 15) + 10), m = (p, q, w) => p + (q - p) * w;
  const noise = (x, y, z) => { const i = Math.floor(x), j = Math.floor(y), k = Math.floor(z), a = f(x - i), b = f(y - j), c = f(z - k);
    return m(m(m(hash(i, j, k), hash(i + 1, j, k), a), m(hash(i, j + 1, k), hash(i + 1, j + 1, k), a), b), m(m(hash(i, j, k + 1), hash(i + 1, j, k + 1), a), m(hash(i, j + 1, k + 1), hash(i + 1, j + 1, k + 1), a), b), c); };
  // The cells cover the folds and leave only the narrow furrows between them free. The folds follow the level lines of soft noise, so they wander and never cross.
  const crest = (x, y, z) => { const w = noise(x * 2.1 + 9, y * 2.1, z * 2.1), n = noise(x * 2.7 + w * 1.3, y * 2.7 + 4 + w, z * 2.3 + w * 1.1) + .28 * noise(x * 6 + 3, y * 6, z * 6); return Math.abs(Math.sin(n * 11)); };
  const near = (z, y, z1, y1, z2, y2) => { const a = z2 - z1, b = y2 - y1, k = clamp(((z - z1) * a + (y - y1) * b) / (a * a + b * b), 0, 1); return Math.hypot(z - z1 - a * k, y - y1 - b * k); };
  const furrow = (x, y, z) => x < .25 ? 1 : 1 - Math.max(Math.exp(-((near(z, y, .62, -.16, -.34, .10) / .034) ** 2)), .8 * Math.exp(-((near(z, y, -.10, .72, .10, .06) / .022) ** 2)));

  // ---- The places, in the order in which they are taken: each is the one farthest from all before it ----
  const places = [];
  for (let i = 0, n = 6500; i < n; i++) {
    if (i % 150 === 0) await rest();
    const b = 1 - 2 * (i + .5) / n, a = i * 2.39996323, q = Math.sqrt(1 - b * b); let dx = Math.cos(a) * q * .46, dy = b * .62, dz = Math.sin(a) * q; const l = Math.hypot(dx, dy, dz); dx /= l; dy /= l; dz /= l;
    let r = 1.35; for (let k = 0; k < 26; k++) { const d = form(.3 + dx * r, dy * r, dz * r); if (Math.abs(d) < .0015) break; r -= d * .8; }
    const x = .3 + dx * r, y = dy * r, z = dz * r, e = .006, d0 = form(x, y, z); if (x < .05) continue; // The two halves touch there, so nobody could see it.
    let nx = form(x + e, y, z) - d0, ny = form(x, y + e, z) - d0, nz = form(x, y, z + e) - d0; const s = Math.hypot(nx, ny, nz) || 1; nx /= s; ny /= s; nz /= s;
    if (furrow(x, y, z) < .72 || crest(x, y, z) < .34) continue; for (const k of [1, -1]) places.push([x * k, y, z, nx * k, ny, nz, 1]);
  }
  for (let i = 0, n = 700; i < n; i++) { // The little brain below, in its close level rows.
    const ny = Math.round((1 - 2 * (i + .5) / n) * 6) / 6.3, a = i * 2.39996323, q = Math.sqrt(1 - ny * ny), nx = Math.cos(a) * q, nz = Math.sin(a) * q;
    for (const k of [-1, 1]) { const x = k * .235 + nx * .33, y = -.44 + ny * .235, z = -.60 + nz * .30; if (x * k > .012 && form(Math.abs(x), y, z) > .02) places.push([x, y, z, nx, ny, nz, .86]); }
  }
  for (let i = 0, n = 160; i < n; i++) { const s = i / n, a = i * 2.39996, r = .135 - .05 * s; if (s > .2) places.push([Math.cos(a) * r, -.34 - s * .62, -.22 + Math.sin(a) * r - s * .13, Math.cos(a), 0, Math.sin(a), .9]); }
  const far = new Float32Array(places.length).fill(9), order = [];
  /** The place that comes at this number. The same number always gets the same one. */
  function spot(i) {
    while (order.length <= i && order.length < places.length) { let best = 0; if (order.length) { for (let k = 1; k < far.length; k++) if (far[k] > far[best]) best = k; } const p = places[best]; order.push(p); far[best] = -1; for (let k = 0; k < far.length; k++) if (far[k] > 0) { const o = places[k]; far[k] = Math.min(far[k], Math.max(1e-6, Math.hypot(o[0] - p[0], o[1] - p[1], o[2] - p[2]) * o[6])); } }
    return order[i % order.length];
  }

  // ---- How the web holds together ----
  // It spreads out flat towards whoever looks, as wide or as tall as the window is, so that few cells hide behind others.
  function step(h) {
    let sum = 0; const push = .058 * room ** 3, rest = .27 * room, wider = clamp(innerWidth / innerHeight, .55, 1.8) ** 1.5, big = grown.to; for (const n of nodes) n.force.set(0, 0, 0);
    for (let i = 0; i < nodes.length; i++) {
      const a = nodes[i]; if (a.alive.at < .01) continue;
      for (let j = 0; j < i; j++) { const b = nodes[j]; d.subVectors(a.x, b.x); const r2 = d.x * d.x * .2 + d.y * d.y + d.z * d.z + .004, k = Math.min(40, push * a.alive.at * b.alive.at / (r2 * Math.sqrt(r2))); d.multiplyScalar(k); a.force.add(d); b.force.sub(d); }
      // As it grows into a brain, each is drawn to its place there, and they still keep apart on the way.
      const web = 1 - crowd, s = a.spot; a.force.x -= a.x.x * 5 * web + (a.x.x - s[0] * big) * 9 * crowd; a.force.y -= a.x.y * 1.7 * wider * web + (a.x.y - s[1] * big) * 9 * crowd; a.force.z -= a.x.z * 1.7 / wider * web + (a.x.z - s[2] * big) * 9 * crowd;
    }
    for (const l of links) { d.subVectors(l.b.x, l.a.x); const r = d.length() || .01; d.multiplyScalar(5.2 * l.grown.at * (r - rest) / r / Math.sqrt(l.a.ties * l.b.ties)); l.a.force.add(d); l.b.force.sub(d); }
    // What is about the same thing gathers too, more loosely and with no line.
    for (const [a, b] of alike) { d.subVectors(b.x, a.x); const r = d.length() || .01; if (r > rest) { d.multiplyScalar(2.2 * (r - rest) / r / Math.sqrt(a.ties * b.ties)); a.force.add(d); b.force.sub(d); } }
    for (const n of nodes) { if (n === pull.n) { d.subVectors(pull.to, n.x); n.v.copy(d).multiplyScalar(.25 / h); n.x.addScaledVector(d, .5); sum += 1; continue; } n.v.addScaledVector(n.force, h).multiplyScalar(Math.exp(-h * 3.1)); const s = n.v.length(); if (s > 5) n.v.multiplyScalar(5 / s); n.x.addScaledVector(n.v, h); sum += s; }
    energy = sum / Math.max(1, nodes.length);
  }

  // ---- Balls: each is a square turned towards the owner and lit as a drop of glass, which looks the same as a real one and costs far less. What was learned, noted and kept have a colour each. ----
  let at, look, ends, depth, sorted = [];
  const balls = new T.Points(new T.BufferGeometry(), new T.ShaderMaterial({ transparent: true, depthTest: false, depthWrite: false, uniforms: u,
    vertexShader: `uniform float pixel, ratio; attribute float kind; attribute vec3 look; varying float near, a, wide, own;
      void main() { vec4 m = modelViewMatrix * vec4(position, 1.); near = look.y; own = kind; a = look.z; wide = max(3., 2. * look.x * length(modelViewMatrix[0].xyz) / (pixel * -m.z)) * ratio; gl_Position = look.x < .0001 ? vec4(2., 2., 2., 1.) : projectionMatrix * m; gl_PointSize = wide; }`,
    fragmentShader: `uniform vec3 pal[6]; varying float near, a, wide, own;
      void main() { vec2 p = (gl_PointCoord - .5) * vec2(2., -2.); float r2 = dot(p, p), r = sqrt(r2); if (r2 > 1.) discard; vec3 c = own < .5 ? pal[1] : own < 1.5 ? pal[2] : pal[3];
        // Clear and dark inside, with a thin bright rim, the light caught low in it, and a window's shine above.
        float rim = smoothstep(.62, 1., r), low = smoothstep(.62, 0., length((p - vec2(.10, -.52)) * vec2(.8, 1.25))), sky = smoothstep(.16, .60, p.y) * smoothstep(.95, .70, r) * smoothstep(.78, .20, abs(p.x + .10)), spot = smoothstep(.22, .08, length(p - vec2(-.32, .44)));
        vec3 q = mix(pal[4], pal[5], .55) * .8 + c * .13 + c * low * 1.05 + mix(c, pal[0], .18 + .30 * low) * rim * rim * (.42 + .58 * abs(p.y + .15)) + mix(c, pal[0], .55) * sky * .22 + pal[0] * spot * .9;
        gl_FragColor = vec4(mix(pal[4] + c * .07, q, near), a * smoothstep(1., 1. - 3.2 / wide, r2)); }` }));
  balls.frustumCulled = false; balls.renderOrder = 2; group.add(balls);

  // ---- Links ----
  const N = 10, strip = { p: [], index: [] }; for (let i = 0; i <= N; i++) strip.p.push(i / N, -1, 0, i / N, 1, 0); for (let i = 0; i < N; i++) { const j = i * 2; strip.index.push(j, j + 1, j + 2, j + 1, j + 3, j + 2); }
  const silk = new T.Mesh(new T.InstancedBufferGeometry(), new T.ShaderMaterial({ transparent: true, depthWrite: false, depthTest: false, side: T.DoubleSide, uniforms: { ...u, plain: { value: .5 } },
    vertexShader: `uniform float pixel, ratio; attribute vec3 from, to; attribute vec2 look; varying float s, edge, half_, lit, grown, far, luck;
      // A link bends outwards a little, as the lines of the wind do.
      vec3 along(float k) { vec3 m = from + to; return mix(from, to, k) + m / max(length(m), .4) * k * (1. - k) * length(to - from) * .55; }
      void main() { s = position.x; edge = position.y; lit = look.x; grown = look.y; luck = fract(sin(dot(from + to, vec3(12.9, 78.2, 37.7)) * .01) * 437.5); vec4 a = modelViewMatrix * vec4(along(s), 1.), b = modelViewMatrix * vec4(along(s + .01), 1.); far = smoothstep(-1.1, .7, (a.z - modelViewMatrix[3].z) / length(modelViewMatrix[0].xyz)); vec2 d = normalize(b.xy - a.xy + .00001);
        half_ = (.50 + .75 * clamp(lit, 0., 1.)) * ratio + .5; edge *= half_; a.xy += vec2(-d.y, d.x) * edge / ratio * pixel * -a.z; gl_Position = projectionMatrix * a; }`,
    fragmentShader: `uniform float t, show, plain; uniform vec3 pal[6]; varying float s, edge, half_, lit, grown, far, luck;
      void main() { if (s > grown * 1.001) discard; float l = clamp(lit, 0., 1.), run = pow(.5 + .5 * cos((s - t * (.10 + .35 * l) - luck) * 6.283), 14.);
        vec3 q = mix(mix(pal[1], pal[2], .55 + .45 * l), pal[0], clamp(run * .9 + l * .25, 0., 1.)); float light = plain * (.35 + .65 * far) * (.62 + .9 * run) * (1. + .8 * min(lit, 0.)); gl_FragColor = vec4(q, show * mix(light, 1., l) * clamp(half_ - abs(edge), 0., 1.)); }` }));
  silk.frustumCulled = false; silk.renderOrder = 1; group.add(silk);

  const turn = new Turning(-1.2, .14, 1.2), home = () => turn.aim(-1.2, .14);
  function build(all, joined, near) {
    const first = !nodes.length, fresh = all.filter((n) => !n.x).length; nodes = all; links = joined; alike = near; const count = nodes.length; crowd = smooth(60, 160, count); if (crowd > .5 && brain.to <= .5) home(); brain.to = crowd; if (first) brain.jump(crowd);
    // The brain grows with what it holds, and is large enough from the start for its cells to lie side by side.
    grown.to = clamp(.8 + .2 * (Math.sqrt(count / 500) - .4) / .6, .8, 1); if (first) grown.jump(grown.to);
    room = clamp((15 / Math.max(1, count)) ** (1 / 3), .8, 1.25);
    // Whatever is linked lies side by side, and what is about the same thing not far off. A ball keeps its place for as long as it is there.
    const beside = new Map(nodes.map((n) => [n, []])); for (const l of links) { beside.get(l.a).push(l.b); beside.get(l.b).push(l.a); } for (const [a, b] of alike) if (!beside.get(a).includes(b)) { beside.get(a).push(b); beside.get(b).push(a); }
    // The more a cell is tied to, the less each tie pulls. Otherwise a category that holds nearly everything draws itself into one lump.
    for (const n of nodes) n.ties = Math.max(1, beside.get(n).length);
    const used = new Set(nodes.map((n) => n.spot).filter(Boolean)), free = []; for (let i = 0, need = count - used.size + Math.min(12, count); free.length < need && i < places.length; i++) if (!used.has(spot(i))) free.push(spot(i));
    const settle = (first) => { const line = [first]; for (let i = 0; i < line.length; i++) { const n = line[i]; if (n.spot) continue; const by = beside.get(n).filter((o) => o.spot); let best = 0, d = 99; if (by.length) free.forEach((p, k) => { const far = by.reduce((sum, o) => sum + Math.hypot(o.spot[0] - p[0], o.spot[1] - p[1], o.spot[2] - p[2]), 0); if (far < d) { d = far; best = k; } }); n.spot = free.splice(best, 1)[0] ?? spot(0); line.push(...beside.get(n).filter((o) => !o.spot)); } };
    for (const n of nodes) if (!n.spot && beside.get(n).some((o) => o.spot)) settle(n); for (const n of nodes) if (!n.spot) settle(n);
    // Whoever comes last finds the good places gone, so when many come at once, pairs swap for as long as that shortens the way to their neighbours.
    if (first || fresh > 6) { const apart = (n, p) => { let sum = 0; for (const o of beside.get(n)) { const q = o.spot, d = Math.hypot(q[0] - p[0], q[1] - p[1], q[2] - p[2]); sum += d * d; } return sum; };
      for (let i = 0, tries = Math.min(30000, count * 60); i < tries && count > 2; i++) { const a = nodes[Math.floor(hash(i, 1, 5) * count)], b = nodes[Math.floor(hash(i, 2, 6) * count)]; if (a === b || beside.get(a).includes(b)) continue; const p = a.spot, q = b.spot; if (apart(a, q) + apart(b, p) < apart(a, p) + apart(b, q)) { a.spot = q; b.spot = p; } } }
    nodes.forEach((n, i) => {
      n.force ??= new T.Vector3(); n.v ??= new T.Vector3(); n.at ??= new T.Vector3(); n.on ??= new T.Vector3(n.spot[0], n.spot[1], n.spot[2]);
      if (!n.x) { const by = !first && links.find((l) => l.a === n || l.b === n), other = by && (by.a === n ? by.b : by.a); n.x = other?.x ? other.x.clone().add(new T.Vector3(hash(i, 4, 0) - .5, hash(i, 5, 0) - .5, hash(i, 6, 0) - .5).multiplyScalar(.7)) : new T.Vector3(hash(i, 1, 0) - .5, hash(i, 2, 0) - .5, hash(i, 3, 0) - .5).multiplyScalar(first ? 1.4 : 2.4); }
    });
    // Many at once are untangled before they are seen. One or two find their way in front of the owner.
    if ((first || fresh > 6) && crowd < 1) { const alive = nodes.map((n) => n.alive.at), grown = links.map((l) => l.grown.at); nodes.forEach((n) => (n.alive.at = 1)); links.forEach((l) => (l.grown.at = 1)); for (let i = 0, n = first ? (count > 90 ? 200 : 700) : 60; i < n; i++) step(.016); nodes.forEach((n, i) => (n.alive.at = alive[i])); links.forEach((l, i) => (l.grown.at = grown[i])); }
    energy = 1; for (const m of [balls, silk]) m.geometry.dispose();
    const g = balls.geometry = new T.BufferGeometry(); at = attribute(g, 'position', new Array(count * 3).fill(0), 3); look = attribute(g, 'look', new Array(count * 3).fill(0), 3); attribute(g, 'kind', nodes.map((n) => n.kind), 1); sorted = nodes.map((_, i) => i); depth = new T.BufferAttribute(new Uint16Array(count), 1); g.setIndex(depth);
    const t = silk.geometry = new T.InstancedBufferGeometry(); t.setIndex(strip.index); attribute(t, 'position', strip.p, 3); ends = { from: each(t, 'from', links.length, 3), to: each(t, 'to', links.length, 3), look: each(t, 'look', links.length, 2) }; t.instanceCount = links.length; silk.visible = links.length > 0; balls.visible = count > 0;
  }

  const q = new T.Vector3(); let sway = 0;
  return {
    group, u, build, get middle() { return -.06 * brain.at * grown.at; }, get wide() { return wide; }, get tall() { return tall; }, pulls: () => crowd < .5,
    place: (n, v) => v.copy(n.at), reach: () => size,
    /** From 0 behind the rest to 1 facing the owner. In a web everything shows, and on the brain only the near side does. */
    front(n) { q.copy(n.at).applyQuaternion(group.quaternion); const web = smooth(-1.6, .1, q.z), s = n.spot; q.set(s[0] * .3 + s[3], s[1] * .3 + s[4], s[2] * .3 + s[5]).applyQuaternion(group.quaternion); return web + (smooth(-.12, .28, q.z) - web) * brain.at; },
    grab(n) { pull.n = n; if (n) pull.to.copy(n.x); }, pullTo(p) { if (p.length() > wide * 1.2) p.setLength(wide * 1.2); pull.to.copy(p); },
    hold: (yes) => turn.hold(yes), drag: (dx, dy) => turn.drag(dx, dy),
    /** Turns the brain to a node that was opened, and shows it from the side again afterwards. A web is flat, so it stays turned to the owner. */
    choose(n) { if (!n || crowd <= .5) home(); else turn.aim(-Math.atan2(n.at.x, n.at.z), clamp(Math.atan2(n.at.y, Math.hypot(n.at.x, n.at.z)) * .7, -.6, .6)); },
    calm: () => turn.calm && brain.calm && grown.calm && moving < 1e-5 && (energy < .012 || crowd === 1) && !pull.n,
    move(dt, S) {
      if (S.still) { brain.jump(brain.to); grown.jump(grown.to); } const b = clamp(brain.step(dt), 0, 1), big = grown.step(dt); turn.step(dt, S.still); if (!S.still && !S.open && !turn.held) sway += dt;
      // A window that was turned gets a web of its own shape.
      if (Math.abs(innerWidth / innerHeight - shape) > .15) { shape = innerWidth / innerHeight; energy = 1; }
      if (crowd < 1 && nodes.length && (energy > .004 || pull.n)) { const n = nodes.length > 60 ? 1 : Math.max(1, Math.round(dt / .008)); if (S.still) for (let i = 0; i < 400 && energy > .004; i++) step(.016); else for (let i = 0; i < n; i++) step(Math.min(.02, dt / n)); }
      size = S.ball; const show = u.show.value; let w = .85, h = .78; moving = 0; const glide = S.still ? 1 : MEMORY.ease(dt, 5);
      nodes.forEach((n, i) => { const k = smooth(0, 1, show * 1.6 - hash(i, 9, 0) * .6), out = 1 + (1 - k) * 1.5, s = n.on, c = n.at; if (b) { q.set(n.spot[0], n.spot[1], n.spot[2]).sub(s); moving = Math.max(moving, q.lengthSq()); s.addScaledVector(q, glide); } c.set((n.x.x + (s.x * big - n.x.x) * b) * out, (n.x.y + (s.y * big - n.x.y) * b) * out, (n.x.z + (s.z * big - n.x.z) * b) * out); if (n !== pull.n && k > .99) { w = Math.max(w, Math.hypot(c.x, c.z) + size); h = Math.max(h, Math.abs(c.y) + size + .12 * Math.hypot(c.x, c.z)); } n.k = k; at.setXYZ(i, c.x, c.y, c.z); });
      if (!turn.held) { const k = S.still ? 1 : MEMORY.ease(dt, 3); wide += (w + (1.10 - w) * b - wide) * k; tall += (h + (.98 - h) * b - tall) * k; }
      silk.material.uniforms.plain.value = .90 - .10 * b;
      group.rotation.set(turn.pitch.at, turn.yaw.at + Math.sin(sway * .35) * .30, 0); group.updateMatrixWorld();
      nodes.forEach((n, i) => { const f = this.front(n), lit = clamp(n.heat - 1, 0, 1), seen = 1 - (1 - f) * (.45 + .40 * b); look.setXYZ(i, size * (.6 + .4 * n.alive.at), Math.max(seen * clamp(n.heat, .2, 1), lit), n.alive.at * n.k); }); if (nodes.length) at.needsUpdate = look.needsUpdate = true;
      // The far ones are drawn first. The order hardly changes from one frame to the next, so this is quick.
      const e = group.matrixWorld.elements; for (const n of nodes) n.far = e[2] * n.at.x + e[6] * n.at.y + e[10] * n.at.z; sorted.sort((a, b) => nodes[a].far - nodes[b].far); if (nodes.length) { depth.array.set(sorted); depth.needsUpdate = true; }
      links.forEach((l, i) => { ends.from.setXYZ(i, l.a.at.x, l.a.at.y, l.a.at.z); ends.to.setXYZ(i, l.b.at.x, l.b.at.y, l.b.at.z); ends.look.setXY(i, l.lit, l.grown.at); }); if (links.length) ends.from.needsUpdate = ends.to.needsUpdate = ends.look.needsUpdate = true;
    },
  };
};
