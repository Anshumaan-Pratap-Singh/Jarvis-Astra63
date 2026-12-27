// The stage for the dots. The app says what is saved, what is open and where there is room.
// The page says only which node was tapped.
{
  const { T, Spring, clamp, smooth, ease } = MEMORY, app = window.Jarvis, canvas = document.getElementById('c'), names = document.getElementById('names');
  const S = { open: null, only: -1, still: false, ball: .04 }, zoom = new Spring(1, 60), v = new T.Vector3(), top = new Spring(0, 70), floor = new Spring(600, 70), pen = document.createElement('canvas').getContext('2d');
  let gl, scene, eye, mind, stage, arrived = new Spring(0, 7), W = 1, H = 1, unit = 1, nodes = [], links = [], near = [], byId = new Map(), openId = '', placed = false, last = 0, drawn = 0, moved = 0, running = 0, lag = 16, dress = null, ratio = Math.min(1.75, devicePixelRatio || 1), quick = false;
  /** Half as wide as every ball on a phone, in dp. A larger screen has larger ones. */
  const BALL = 6.5;
  const neighbours = (n) => links.filter((l) => l.a === n || l.b === n).map((l) => (l.a === n ? l.b : l.a));

  // ---- What is saved ----
  function load(json) {
    const got = JSON.parse(json), first = !nodes.length, before = new Map(links.map((l) => [l.key, l])); byId = new Map(nodes.map((n) => [n.id, n]));
    nodes = got.nodes.map(([id, name, kind]) => { const n = byId.get(id) ?? { id, alive: new Spring(first ? 1 : 0, 40), heat: 1, wide: 0 }; if (n.name !== name) { n.name = name; n.wide = 0; if (n.el) n.el.textContent = name; } n.kind = kind; n.alive.to = 1; return n; });
    for (const old of byId.values()) if (!nodes.includes(old)) drop(old);
    byId = new Map(nodes.map((n) => [n.id, n])); links = got.links.map(([a, b]) => { const key = a + ' ' + b, l = before.get(key) ?? { key, grown: new Spring(first ? 1 : 0, 14), lit: 0 }; l.a = byId.get(a); l.b = byId.get(b); l.grown.to = 1; return l; }).filter((l) => l.a && l.b); near = (got.near ?? []).map(([a, b]) => [byId.get(a), byId.get(b)]).filter(([a, b]) => a && b);
    mind?.build(nodes, links, near); S.open = byId.get(openId) ?? null; wake();
  }
  function wear() { if (mind && dress) mind.u.pal.value = dress.map(MEMORY.rgb); wake(); }
  function open(id) { if (id === openId) return; openId = id; S.open = byId.get(id) ?? null; mind?.choose(S.open); if (S.open) zoom.to = 1; wake(); }
  /** Works out the places a little at a time, so that nothing else on the screen has to wait. */
  async function start() { let due = performance.now() + 9; const made = await MEMORY.mind(() => (performance.now() < due ? null : new Promise((go) => setTimeout(() => { due = performance.now() + 9; go(); })))); stage = new T.Group(); stage.add(made.group); scene.add(stage); made.build(nodes, links, near); mind = made; arrived.to = 1; wear(); }

  /** Not of the kind that the owner wants to see. */
  const other = (n) => S.only >= 0 && n.kind !== S.only && n !== S.open;

  // ---- Names beside the nodes. None may cover another, or a node that is lit. ----
  const drop = (n) => { if (n.el) { const el = n.el; n.el = null; el.className = ''; setTimeout(() => el.remove(), 200); } };
  function name(c) {
    const near = S.open ? new Set(neighbours(S.open)) : null, order = [], size = c.group.getWorldScale(new T.Vector3()).x, high = top.at + 4, low = floor.at - 4;
    for (const n of nodes) {
      c.place(n, v).applyMatrix4(c.group.matrixWorld); n.z = v.z; v.project(eye); n.sx = (v.x + 1) * W / 2; n.sy = (1 - v.y) * H / 2; n.px = Math.max(6, c.reach(n) * size / unit); n.f = c.front(n);
      const ok = other(n) ? false : n.alive.at > .5 && n.f > .55 && arrived.at > .85; n.rank = n === S.open ? 1e4 : !ok ? -1 : near ? (near.has(n) ? 100 + n.f : -1) : n.f * 2 + n.px * .05 + (n.el ? .6 : 0); if (n.rank > 0) order.push(n);
    }
    order.sort((a, b) => b.rank - a.rank); // In a crowd there is no free space, so names lie over what is behind them.
    const crowd = nodes.length > 90, taken = nodes.filter((n) => (!crowd || n === S.open) && n.f > .5 && n.alive.at > .5 && (!near || near.has(n) || n === S.open)).map((n) => [n.sx - n.px * .7, n.sy - n.px * .7, n.sx + n.px * .7, n.sy + n.px * .7, n]), shown = new Set();
    for (const n of order.slice(0, 60)) {
      if (shown.size >= (crowd && !near ? 6 : 12)) break; const lead = n === S.open, h = lead ? 24 : 19; if (!n.wide || n.lead !== lead) { n.lead = lead; pen.font = lead ? '700 18px Jarvis' : '500 14px Jarvis'; n.wide = Math.ceil(pen.measureText(n.name).width) + 1; if (n.el) n.el.classList.toggle('lead', lead); }
      let at = null; for (const left of n.left ? [true, false] : [false, true]) { const x = left ? n.sx - n.px - 7 - n.wide : n.sx + n.px + 7, y = n.sy - h / 2; if (x < 8 || x + n.wide > W - 8 || y < high || y + h > low || taken.some((t) => t[4] !== n && x < t[2] + 6 && x + n.wide > t[0] - 6 && y < t[3] + 3 && y + h > t[1] - 3)) continue; at = [x, y]; n.left = left; break; }
      if (!at && lead) at = [clamp(n.sx - n.wide / 2, 8, Math.max(8, W - n.wide - 8)), Math.max(high, n.sy - n.px - 32)]; if (!at) continue; taken.push([at[0], at[1], at[0] + n.wide, at[1] + h]); shown.add(n);
      if (!n.el) { n.el = document.createElement('span'); n.el.textContent = n.name; n.el.classList.toggle('lead', lead); names.append(n.el); n.el.offsetWidth; } n.el.classList.add('on'); n.el.style.transform = `translate(${at[0].toFixed(1)}px,${at[1].toFixed(1)}px)`;
    }
    for (const n of nodes) if (n.el && !shown.has(n)) drop(n);
  }

  // ---- Fingers: one turns or pulls, two zoom ----
  const down = new Map(), plane = new T.Plane(), ray = new T.Raycaster(), point = new T.Vector2(); let grab = null, far = 0, pinch = 0;
  const hit = (e, reach) => { let best = null, d = 1; for (const n of nodes) { if (n.alive.to < .5 || !(n.f > .25)) continue; const k = Math.hypot(n.sx - e.clientX, n.sy - e.clientY) / Math.max(reach, n.px + 8) - n.z * .02; if (k < d) { d = k; best = n; } } return best; };
  canvas.onpointerdown = (e) => { const c = mind; if (!c) return; canvas.setPointerCapture(e.pointerId); down.set(e.pointerId, { x: e.clientX, y: e.clientY }); wake(); if (down.size > 1) { c.grab(null); grab = null; pinch = 0; far = 99; return; } far = 0; c.hold(true); grab = c.pulls() ? hit(e, 24) : null;
    if (grab) { c.place(grab, v).applyMatrix4(c.group.matrixWorld); plane.set(new T.Vector3(0, 0, 1), -v.z); c.grab(grab); } };
  canvas.onpointermove = (e) => {
    const o = down.get(e.pointerId), c = mind; if (!o) return; const dx = e.clientX - o.x, dy = e.clientY - o.y; o.x = e.clientX; o.y = e.clientY; wake();
    if (down.size === 2) { const [a, b] = down.values(), d = Math.hypot(a.x - b.x, a.y - b.y); if (pinch) zoom.jump(clamp(zoom.at * d / pinch, .7, 4)); pinch = d; return; }
    far += Math.abs(dx) + Math.abs(dy); if (far < 5) return;
    if (grab) { ray.setFromCamera(point.set(e.clientX / W * 2 - 1, 1 - e.clientY / H * 2), eye); if (ray.ray.intersectPlane(plane, v)) c.pullTo(c.group.worldToLocal(v)); } else c.drag(dx, dy);
  };
  canvas.onpointerup = canvas.onpointercancel = (e) => { const c = mind; if (!down.delete(e.pointerId)) return; pinch = 0; wake(); if (down.size) return; c.grab(null); grab = null; c.hold(false); if (far < 8 && e.type === 'pointerup') app.picked(hit(e, 30)?.id ?? ''); };

  // ---- Drawing ----
  function size() { W = canvas.clientWidth; H = canvas.clientHeight; if (!W || !H || !gl) return; gl.setPixelRatio(ratio); gl.setSize(W, H, false); eye.aspect = W / H; eye.updateProjectionMatrix(); unit = 2 * 12 * Math.tan(13 * Math.PI / 180) / H; wake(); }
  function frame(dt) {
    const c = mind; if (!c) return; const near = S.open ? new Set(neighbours(S.open)) : null, k = S.still ? 1 : ease(dt, 9);
    for (const n of nodes) { n.heat += ((n === S.open ? 2 : near ? (near.has(n) ? 1.45 : .28) : other(n) ? .2 : 1) - n.heat) * k; if (S.still) n.alive.jump(n.alive.to); n.alive.step(dt); }
    for (const l of links) { l.lit += ((l.a === S.open || l.b === S.open ? 1 : S.open ? -1 : 0) - l.lit) * k; if (S.still) l.grown.jump(1); l.grown.step(dt); }
    if (S.still) for (const s of [top, floor, arrived]) s.jump(s.to); top.step(dt); floor.step(dt); const z = zoom.step(dt), mid = (top.at + floor.at) / 2;
    const g = clamp(arrived.step(dt), 0, 1), r = Math.max(20, Math.min((W / 2 - 14) / c.wide, ((floor.at - top.at) / 2 - 8) / c.tall)); S.ball = BALL * Math.max(1, Math.min((W / 2 - 14) / 1.1, ((floor.at - top.at) / 2 - 8) / .98) / 165) / r; c.u.show.value = g; c.u.t.value = (c.u.t.value + dt * (S.still ? 0 : 1)) % 1000; c.u.pixel.value = unit / 12; c.u.ratio.value = ratio;
    stage.scale.setScalar(r * unit * z); stage.position.set(0, (H / 2 - mid - c.middle * r) * unit, 0); stage.updateMatrixWorld(); c.move(dt, S);
    name(c); gl.render(scene, eye);
  }
  const settled = () => !down.size && mind.calm() && arrived.calm && floor.calm && top.calm && zoom.calm && nodes.every((n) => n.alive.calm);
  /** A phone that can't keep up draws fewer pixels, in a few steps, until it can. */
  function simpler() { lag = 16; if (ratio <= 1) return; ratio = Math.max(1, ratio * .8); size(); }
  function tick(ms) {
    running = 0; if (document.hidden || !mind) return; const quiet = settled(), since = ms - moved;
    // It drifts slowly while someone looks, and holds still after a minute or when animations are off.
    if (quiet && (S.still ? since > 500 : since > 6e4)) return; running = requestAnimationFrame(tick); if (quiet && ms - last < (lag < 20 ? 12 : 30)) return;
    const gap = ms - last; last = ms; frame(clamp(gap / 1000, .001, .05)); if (!quiet && quick && gap < 400) { lag += (Math.min(gap, 120) - lag) * .09; if (lag > 24) simpler(); } quick = !quiet;
  }
  function wake() { moved = performance.now(); if (!running && gl) { last = Math.max(last, moved - 30); running = requestAnimationFrame(tick); } }
  document.addEventListener('visibilitychange', () => { if (!document.hidden) wake(); });

  // ---- What the app can say ----
  const safe = (work) => (...a) => { try { return Promise.resolve(work(...a)).catch((x) => app.failed(String(x))); } catch (x) { app.failed(String(x)); } };
  window.memory = {
    load: safe(load), open: safe(open),
    /** The colours of whoever is on the screen: light, main, second, hot, ground and deep. */
    dress: safe((json) => { dress = JSON.parse(json); names.style.setProperty('--line', dress[0]); names.style.setProperty('--ground', dress[4]); wear(); }), still: (yes) => { S.still = yes; wake(); }, only: (kind) => { S.only = kind; wake(); },
    area: (from, to) => { if (!placed) { top.jump(from); floor.jump(to); placed = true; } top.to = from; floor.to = to; wake(); }, nodes: () => nodes, frame, ratio: () => ratio,
  };
  try {
    gl = new T.WebGLRenderer({ canvas, alpha: true, antialias: false, powerPreference: 'high-performance' }); scene = new T.Scene(); eye = new T.PerspectiveCamera(26, 1, .1, 60); eye.position.z = 12; size(); new ResizeObserver(size).observe(canvas); document.fonts.load('500 14px Jarvis').then(() => document.fonts.load('700 18px Jarvis')).catch(() => {}).then(() => { for (const n of nodes) n.wide = 0; wake(); }); start().catch((x) => app.failed(String(x))); app.ready();
  } catch (x) { app.failed(String(x)); }
}
