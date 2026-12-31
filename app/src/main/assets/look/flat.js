// The same memories as a flat map: a dot for each and a straight line for each link. Whoever taps a dot has everything else arranged
// in rings around it, first what is linked to it, then what is linked to that, and so on. It is drawn on a plain canvas, so it also
// works where the brain can't be drawn. The app has the same file. It is loaded before neuron.js, which hands over what the page asks for.
{
  const { Spring, clamp, smooth, ease, hash } = MEMORY, app = window.Jarvis, box = document.getElementById('map'), FONT = '"Hanken Grotesk", system-ui, sans-serif', TAU = Math.PI * 2;
  let still = matchMedia('(prefers-reduced-motion: reduce)').matches, brain = null, on = false, alone = false, ground = '#0a2140';
  let notes = [], links = [], alike = [], byId = new Map(), only = null, reading = null, centre = null, orbits = [], told = '', pointed = null, held = null;
  let W = innerWidth, H = innerHeight, free = { x: 0, y: 60, w: innerWidth, h: innerHeight - 150 }, heat = 0, hurry = 400, running = 0, last = 0, mine = false, apart = false, placed = false, labels = [];
  // Where the map is looked at from. The size is kept as a logarithm, so that near and far take equally long.
  const cam = { x: new Spring(0, 38), y: new Spring(0, 38), k: new Spring(0, 38), cx: new Spring(0, 45), cy: new Spring(0, 45), vx: 0, vy: 0 };

  // ---- What is around the canvas ----
  const make = (name, more = {}, ...inside) => { const made = Object.assign(document.createElement(name), more); made.append(...inside); return made; };
  const face = make('canvas', { id: 'flat', tabIndex: 0, hidden: true }), pen = face.getContext('2d');
  face.setAttribute('role', 'img'); face.setAttribute('aria-label', 'Your memories as a flat map. Arrow keys move it, and plus and minus zoom. The same memories are under Layers.');
  const pick = (words, flat) => { const made = make('button', { textContent: words, onclick: () => turn(flat) }); made.setAttribute('aria-label', flat ? 'Flat map' : 'Brain'); return made; };
  const solid = pick('3D', false), plain = pick('2D', true), choice = make('div', { id: 'flat-choice' }, solid, plain); choice.setAttribute('role', 'group'); choice.setAttribute('aria-label', 'How the map is drawn');
  const title = make('b'), counted = make('span'), read = make('button', { textContent: 'Read it', onclick: () => centre && app.picked(centre.id) }), around = make('div', { id: 'flat-around', hidden: true }, title, counted, make('div', {}, read, make('button', { textContent: 'Reset view', onclick: () => leave() }))); title.setAttribute('role', 'status');
  document.head.append(make('style', { textContent: `
#map [hidden]{display:none!important}#map #flat{width:100%;height:100%;cursor:grab}
#flat-choice,#flat-around{position:absolute;color:#eaf4fb;font:400 15px/1.35 ${FONT}}
#flat-choice{display:flex;padding:3px;border-radius:24px;background:#0a2140d9;box-shadow:inset 0 0 0 1.5px #8fc4e855}
#flat-choice button,#flat-around button{all:unset;box-sizing:border-box;cursor:pointer;min-height:42px;display:inline-grid;place-items:center;padding:0 15px;border-radius:21px;-webkit-tap-highlight-color:transparent;touch-action:manipulation}
#flat-choice [aria-pressed=true]{background:#52cbff;color:#041327;font-weight:700}
#flat-choice button:focus-visible,#flat-around button:focus-visible{outline:2.5px solid #eaf4fb;outline-offset:2px}
#flat-around{display:grid;width:fit-content;padding:12px 14px;border-radius:22px;background:#0a2140d0}#flat-around b{font-size:18px;line-height:1.25;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;overflow-wrap:anywhere}#flat-around span{color:#a3bcd1;margin-top:2px}
#flat-around div{display:flex;gap:8px;margin-top:8px}#flat-around b[hidden]~div{margin:0}#flat-around:has(b[hidden]){padding:0;background:none}#flat-around button{pointer-events:auto;background:#0a2140d9;box-shadow:inset 0 0 0 1.5px #8fc4e855}
body:has(#page:not([hidden])) :is(#flat-choice,#flat-around){display:none}` }));
  /** Puts the buttons into the part of the window that nothing covers. */
  function lay() {
    // While one is open to read, its name is there already, and on a phone the map only has a strip left.
    around.hidden = !on || !centre && !mine || reading !== null; title.hidden = counted.hidden = read.hidden = !centre; choice.hidden = alone || reading !== null && free.y < 40;
    // The map fades out behind what is above it.
    face.style.webkitMaskImage = face.style.maskImage = free.y < 40 ? '' : `linear-gradient(#0002 ${free.y * .7}px, #000 ${free.y + 14}px)`;
    choice.style.top = around.style.top = free.y + 8 + 'px'; choice.style.right = W - free.x - free.w + 14 + 'px'; around.style.left = free.x + 12 + 'px'; around.style.maxWidth = Math.max(120, Math.min(340, free.w - 136)) + 'px'; }

  // ---- The web. Linked dots pull each other close, all others keep apart, and it comes to rest ----
  function step() {
    const n = notes.length, reach = 420 * 420;
    for (let i = 0; i < n; i++) {
      const a = notes[i];
      for (let j = 0; j < i; j++) { const b = notes[j], dx = a.wx - b.wx, dy = a.wy - b.wy, d = dx * dx + dy * dy + 20; if (d > reach) continue; const f = heat * 190 / d; a.vx += dx * f; a.vy += dy * f; b.vx -= dx * f; b.vy -= dy * f; }
      const sink = heat * (a.ties ? .035 : .055); a.vx -= a.wx * sink * Math.min(1, H / W + .25); a.vy -= a.wy * sink * Math.min(1, W / H + .25);
    }
    const pull = (a, b, long, force) => { const dx = b.wx - a.wx, dy = b.wy - a.wy, d = Math.hypot(dx, dy) || 1, f = (d - long) / d * heat * force; if (f < 0 && force < .1) return; const part = (a.ties + 1) / (a.ties + b.ties + 2); b.vx -= dx * f * part; b.vy -= dy * f * part; a.vx += dx * f * (1 - part); a.vy += dy * f * (1 - part); };
    for (const { a, b } of links) pull(a, b, 62, 1 / Math.max(1, Math.min(a.ties, b.ties)) * .8);
    for (const [a, b] of alike) pull(a, b, 70, .06);
    for (const a of notes) { if (a === held?.n && !centre) { a.vx = a.vy = 0; continue; } a.vx *= .6; a.vy *= .6; a.wx += a.vx; a.wy += a.vy; }
    heat += ((held?.n && !centre ? .3 : 0) - heat) * .024;
  }

  // ---- The rings ----
  /** Puts a sorted row of dots as near as it can to where each wants to be, at least so far apart. */
  function spread(want, gap) {
    const blocks = []; want.forEach((w, i) => { let one = { sum: w - i * gap, n: 1 }; while (blocks.length && blocks.at(-1).sum / blocks.at(-1).n > one.sum / one.n) { const before = blocks.pop(); one = { sum: one.sum + before.sum, n: one.n + before.n }; } blocks.push(one); });
    const out = []; for (const { sum, n } of blocks) for (let i = 0; i < n; i++) out.push(sum / n + out.length * gap);
    // Where that goes further round than there is room, it is shared out evenly.
    const long = out.at(-1) - out[0]; if (long > TAU - gap) { const from = (out[0] + out.at(-1)) / 2 - Math.PI; return out.map((_, i) => from + i * TAU / out.length); } return out;
  }
  function arrange() {
    const level = new Map([[centre, 0]]), rows = [[centre]]; for (const n of notes) { n.up = null; n.level = -1; } centre.level = 0; centre.tx = centre.ty = 0; centre.turn = 0;
    for (let at = 0; rows[at]?.length; at++) { const next = []; for (const n of rows[at]) for (const o of n.beside) if (!level.has(o)) { level.set(o, at + 1); o.level = at + 1; o.up = n; next.push(o); } if (!next.length) break; rows.push(next); }
    const GAP = 25; let edge = 0; orbits = [];
    const ring = (all, gap, most, wide, loose) => {
      let lines = 1, r = edge + wide; while (all.length * gap / lines > TAU * r) { if (lines < most) lines++; else r = all.length * gap / lines / TAU; }
      // Dots that lie in several lines are set off against each other, like bricks.
      const angles = all.map((n) => n.want), place = spread(angles, gap / lines / r); all.forEach((n, i) => { n.turn = place[i]; const far = r + (i % lines) * 21; n.tx = Math.cos(n.turn) * far; n.ty = Math.sin(n.turn) * far; });
      edge = r + (lines - 1) * 21; orbits.push({ r, loose, end: edge });
    };
    rows.slice(1).forEach((all, i) => {
      if (!i) { // Everybody goes to the side on which it already is, so that few cross on their way. Whoever brings many more gets more room.
        for (const n of all) n.want = Math.atan2(n.y - centre.y, n.x - centre.x); all.sort((a, b) => a.want - b.want); const room = all.map((n) => 1 + Math.min(6, Math.sqrt([...n.beside].filter((o) => o.up === n).length))), sum = room.reduce((a, b) => a + b, 0); let from = all[0].want - room[0] / sum * Math.PI; all.forEach((n, k) => { n.want = from + room[k] / sum * Math.PI; from += room[k] / sum * TAU; });
      } else { // Everybody goes behind the one that it is linked to, next to its brothers.
        const kin = new Map(); for (const n of all) kin.set(n.up, [...(kin.get(n.up) ?? []), n]); const far = edge + 95, fan = GAP / far * clamp(TAU * far * .6 / (all.length * GAP), .5, 1.7);
        for (const [up, some] of kin) { some.sort((a, b) => Math.atan2(a.y - up.y, a.x - up.x) - Math.atan2(b.y - up.y, b.x - up.x)); some.forEach((n, k) => { n.want = up.turn + (k - (some.length - 1) / 2) * fan; }); }
        all.sort((a, b) => a.want - b.want);
        // The row begins behind the widest gap, so that it never has to be pushed across the place where it is cut open.
        let cut = 0, widest = all[0].want + TAU - all.at(-1).want; for (let k = 1; k < all.length; k++) if (all[k].want - all[k - 1].want > widest) { widest = all[k].want - all[k - 1].want; cut = k; } for (const n of all.splice(0, cut)) { n.want += TAU; all.push(n); }
      }
      ring(all, GAP, 4, i ? 95 : 118, false);
    });
    const loose = notes.filter((n) => n.level < 0); if (loose.length) { const kind = new Map(); for (const n of loose) kind.set(n.tone, [...(kind.get(n.tone) ?? []), n]); const all = [...kind.values()].flat(); all.forEach((n, i) => { n.want = -Math.PI / 2 + i * TAU / all.length; }); ring(all, 23, 5, 130, true); }
    const near = rows[1]?.length ?? 0, second = rows[2]?.length ?? 0, more = rows.slice(3).reduce((sum, all) => sum + all.length, 0);
    counted.textContent = [near ? `${near} linked to it` : 'Nothing is linked to it yet', second && `${second} two links away`, more && `${more} further`, loose.length && `${loose.length} not connected`].filter(Boolean).join(', ') + '.'; title.textContent = told = centre.name; lay();
  }
  /** Arranges everything around one memory. */
  function circle(id) {
    const n = byId.get(id); if (!n) return; if (n !== centre) { centre = n; arrange(); hurry = still ? 400 : 30; mine = false; app.around?.(id); } if (!mine) fit(); wake();
  }
  /** Back to the map as it opens: everything in its place, and all of it in sight. */
  function leave() {
    if (!centre && !mine) return; if (apart) { for (const n of notes) if (n.hx !== undefined) { n.wx = n.hx; n.wy = n.hy; n.vx = n.vy = 0; } heat = 0; apart = false; }
    centre = null; orbits = []; mine = false; lay(); pointed = null; hurry = still ? 400 : 30; fit(); wake();
  }
  /** The owner looks at it in their own way now, so it no longer fits itself to the window. */
  const moved = () => { if (!mine) { mine = true; lay(); } };
  /** Remembers where everything was, before the first dot is pulled away. */
  const keep = () => { if (!apart) { apart = true; for (const n of notes) { n.hx = n.wx; n.hy = n.wy; } } };

  // ---- Where it is looked at from ----
  function fit() {
    cam.cx.to = free.x + free.w / 2; cam.cy.to = free.y + free.h / 2; if (mine || !notes.length) return; cam.vx = cam.vy = 0;
    if (centre) { // The first two rings fill the window. What is further out is a pinch away.
      const second = orbits.filter((o) => !o.loose)[1] ?? orbits[0], r = (second?.end ?? 100) + 40; cam.x.to = cam.y.to = 0; cam.k.to = Math.log(clamp(Math.min(free.w, free.h) / 2 / r, .35, 1.5)); return; }
    let x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9; for (const n of notes) { x0 = Math.min(x0, n.wx); x1 = Math.max(x1, n.wx); y0 = Math.min(y0, n.wy); y1 = Math.max(y1, n.wy); }
    cam.x.to = (x0 + x1) / 2; cam.y.to = (y0 + y1) / 2; cam.k.to = Math.log(clamp(Math.min((free.w - 70) / (x1 - x0 + 40), (free.h - 90) / (y1 - y0 + 40)), .12, 1.7));
  }
  const at = (x, y) => { const k = Math.exp(cam.k.at); return [cam.cx.at + (x - cam.x.at) * k, cam.cy.at + (y - cam.y.at) * k]; }, back = (x, y) => { const k = Math.exp(cam.k.at); return [(x - cam.cx.at) / k + cam.x.at, (y - cam.cy.at) / k + cam.y.at]; };
  /** Nearer or further, while what is under the fingers stays there. */
  function zoom(by, x, y) { const [px, py] = back(x, y); cam.k.jump(clamp(cam.k.at + Math.log(by), Math.log(.06), Math.log(6))); const k = Math.exp(cam.k.at); cam.x.jump(px - (x - cam.cx.at) / k); cam.y.jump(py - (y - cam.cy.at) / k); cam.vx = cam.vy = 0; moved(); wake(); }

  // ---- One picture ----
  const size = (n, k) => (3.6 + 1.5 * Math.sqrt(Math.min(n.ties, 40)) + (n === centre ? 3 : 0)) * clamp(Math.sqrt(k), .42, 1.7), toward = (one, name, to, k) => { const by = to - one[name]; if (Math.abs(by) < .008) { one[name] = to; return false; } one[name] += by * k; return true; };
  function frame(dt) {
    let busy = false; const soft = still ? 1 : ease(dt, 13);
    if (!centre && heat > .004) { if (still) while (heat > .004) step(); else step(); busy = true; if (!mine) fit(); }
    if (hurry < 400 && !centre) { hurry = Math.min(400, hurry + dt * 420); busy = true; }
    // Each dot goes to its place on a spring, and can be sent elsewhere at any moment. The outer rings follow the inner ones.
    for (const n of notes) {
      const pulled = n === held?.n && held.far > 6, tx = centre ? n.tx : n.wx, ty = centre ? n.ty : n.wy; if (pulled) { n.x = held.x; n.y = held.y; n.sx = n.sy = 0; busy = true; continue; }
      if (still) { n.x = tx; n.y = ty; continue; } const p = centre ? 46 / (1 + .16 * Math.max(0, n.level < 0 ? 4 : n.level - 1)) : hurry, c = 2 * Math.sqrt(p);
      for (let i = 0, m = Math.ceil(dt / .009), h = dt / m; i < m; i++) { n.sx += ((tx - n.x) * p - n.sx * c) * h; n.sy += ((ty - n.y) * p - n.sy * c) * h; n.x += n.sx * h; n.y += n.sy * h; }
      if (Math.abs(tx - n.x) + Math.abs(ty - n.y) + Math.abs(n.sx) * .1 + Math.abs(n.sy) * .1 > .08) busy = true; else { n.x = tx; n.y = ty; n.sx = n.sy = 0; }
    }
    if (!placed) { for (const s of [cam.x, cam.y, cam.k, cam.cx, cam.cy]) s.jump(s.to); placed = true; }
    if (Math.hypot(cam.vx, cam.vy) > 4 && !held) { cam.x.jump(cam.x.at + cam.vx * dt / Math.exp(cam.k.at)); cam.y.jump(cam.y.at + cam.vy * dt / Math.exp(cam.k.at)); const slow = Math.exp(-dt * 5); cam.vx *= slow; cam.vy *= slow; busy = true; }
    for (const s of [cam.x, cam.y, cam.k, cam.cx, cam.cy]) { if (still) s.jump(s.to); if (!s.calm) { s.step(dt); busy = true; } else if (s.at !== s.to) s.jump(s.to); }

    // What is pointed at lights up with its links, and with its way to the centre. Without that, the centre does.
    const k = Math.exp(cam.k.at), main = (held?.n && held.far > 6 ? held.n : pointed) ?? centre, way = new Set(); if (centre && main) for (let n = main; n?.up; n = n.up) way.add(n).add(n.up);
    for (const n of notes) { const meant = only === null || only.has(n.id), to = n === main ? 1 : main && (main.beside.has(n) || way.has(n)) ? .8 : !meant ? .12 : centre ? (n.level < 0 ? .3 : main === centre ? .52 : .3) : main ? .2 : .72; if (toward(n, 'lit', to, soft)) busy = true; if (toward(n, 'grown', 1, soft)) busy = true; }
    const X = (n) => cam.cx.at + (n.x - cam.x.at) * k, Y = (n) => cam.cy.at + (n.y - cam.y.at) * k; for (const n of notes) { n.px = X(n); n.py = Y(n); n.r = size(n, k) * n.grown; }
    pen.setTransform(sharp, 0, 0, sharp, 0, 0); pen.clearRect(0, 0, W, H); pen.lineCap = 'round';
    if (centre) { const [ox, oy] = at(0, 0); pen.lineWidth = 1; for (const { r, loose } of orbits) { pen.strokeStyle = loose ? '#8fc4e814' : '#8fc4e82b'; pen.beginPath(); pen.arc(ox, oy, r * k, 0, TAU); pen.stroke(); } }
    // Lines of the same strength are drawn in one go.
    const quiet = new Path2D(), dim = new Path2D(), bright = new Map(); for (const l of links) {
      const { a, b } = l, own = main && (a === main || b === main), trail = way.has(a) && way.has(b) && (a.up === b || b.up === a), to = own || trail ? 1 : 0; if (toward(l, 'lit', to, soft)) busy = true;
      if (Math.max(a.px, b.px) < 0 || Math.min(a.px, b.px) > W || Math.max(a.py, b.py) < 0 || Math.min(a.py, b.py) > H) continue;
      const into = l.lit > .03 ? null : only && !(only.has(a.id) && only.has(b.id)) || main && main !== centre || centre && a.up !== b && b.up !== a ? dim : quiet;
      if (into) { into.moveTo(a.px, a.py); into.lineTo(b.px, b.py); } else { const tone = (a === main ? b : a).tone, key = tone + Math.round(l.lit * 5), one = bright.get(key) ?? { tone, lit: Math.round(l.lit * 5) / 5, path: new Path2D() }; one.path.moveTo(a.px, a.py); one.path.lineTo(b.px, b.py); bright.set(key, one); }
    }
    const thin = clamp(k, .55, 1.3), many = clamp(Math.sqrt(500 / Math.max(500, links.length)), .45, 1); pen.strokeStyle = '#a9c9e2'; pen.lineWidth = thin; pen.globalAlpha = .1 * many; pen.stroke(dim); pen.globalAlpha = (centre ? .3 : .36) * many; pen.stroke(quiet);
    for (const { tone, lit, path } of bright.values()) { pen.strokeStyle = tone; pen.globalAlpha = .25 + .65 * lit; pen.lineWidth = thin * (1 + .7 * lit); pen.stroke(path); }
    for (const n of notes) { if (n.px < -20 || n.px > W + 20 || n.py < -20 || n.py > H + 20) continue; // The ground shows through nothing, so no line runs across a dot.
      pen.globalAlpha = 1; pen.fillStyle = ground; pen.beginPath(); pen.arc(n.px, n.py, n.r + .8, 0, TAU); pen.fill(); pen.globalAlpha = clamp(.2 + n.lit, 0, 1); pen.fillStyle = n.tone; pen.beginPath(); pen.arc(n.px, n.py, n.r, 0, TAU); pen.fill();
      if (n === main || n === centre) { pen.globalAlpha = 1; pen.fillStyle = '#fff'; pen.beginPath(); pen.arc(n.px, n.py, n.r * .5, 0, TAU); pen.fill(); pen.strokeStyle = n.tone; pen.lineWidth = 1.5; pen.beginPath(); pen.arc(n.px, n.py, n.r + 4, 0, TAU); pen.stroke(); } }
    pen.globalAlpha = 1; if (names(main, k, soft)) busy = true; return busy;
  }
  /** Names lie under their dots. None covers another, and more of them show the nearer one looks. */
  function names(main, k, soft) {
    const rank = (n) => (n === main ? 1e6 : 0) + (n === centre ? 5e5 : 0) + (main?.beside.has(n) ? 1e4 : 0) + (centre && n.level > 0 ? 3e3 / n.level : 0) + (n.said > .5 ? 60 : 0) + n.ties * 10;
    const some = notes.filter((n) => n.px > free.x - 60 && n.px < free.x + free.w + 60 && n.py > free.y - 20 && n.py < free.y + free.h + 10 && (n === main || n === centre || only === null || only.has(n.id)) && !(centre && n.level < 0 && k < 1.1 && n !== main)).sort((a, b) => rank(b) - rank(a)), taken = [], most = Math.round(clamp(W * H / 14000, 14, 70)); let busy = false;
    if (!around.hidden) { const r = around.getBoundingClientRect(); taken.push([r.left, r.top, r.width, r.height]); } if (!choice.hidden) { const r = choice.getBoundingClientRect(); taken.push([r.left, r.top, r.width, r.height]); }
    // A name doesn't cover the dots that matter now, and goes to another side of its own where it would.
    const seen = some.length < 160 ? some : some.filter((n) => n === main || n === centre || main?.beside.has(n) || n.ties > 5); for (const n of seen) taken.push([n.px - n.r, n.py - n.r, n.r * 2, n.r * 2, n.ties]);
    // Far away, only the dots with many links have room for a name.
    const show = new Set(), need = centre || only ? 0 : k > .85 ? 0 : k > .5 ? 2 : 4; for (const n of some) {
      const first = n === main || n === centre; if (show.size >= most) break; if (!first && !main?.beside.has(n) && n.ties < need) continue; if (n.wide === undefined) { pen.font = `400 14px ${FONT}`; n.wide = pen.measureText(n.name).width; pen.font = `700 16px ${FONT}`; n.wider = pen.measureText(n.name).width; }
      const wide = (first ? n.wider : n.wide) + 10, high = first ? 23 : 19, sides = [[-wide / 2, n.r + 4], [-wide / 2, -n.r - 4 - high], [n.r + 5, -high / 2], [-n.r - 5 - wide, -high / 2]];
      const clear = ([x, y]) => { const l = n.px + x, t = n.py + y; return l > free.x && l + wide < free.x + free.w && t > free.y && t + high < free.y + free.h && !taken.some((o) => !(n.ties > 5 && o[4] < 4) && l < o[0] + o[2] && o[0] < l + wide && t < o[1] + o[3] && o[1] < t + high); };
      // It stays on its side for as long as it can, so that names don't jump about.
      const old = n.side ?? 0, side = clear(sides[old]) ? old : n.said > .5 && !first ? -1 : sides.findIndex(clear); if (side < 0 && !first) continue; n.side = Math.max(0, side); n.dx = sides[n.side][0]; n.dy = sides[n.side][1]; taken.push([n.px + n.dx, n.py + n.dy, wide, high]); show.add(n);
    }
    labels = []; pen.textAlign = 'center'; pen.textBaseline = 'middle';
    for (const n of notes) { if (toward(n, 'said', show.has(n) ? 1 : 0, soft)) busy = true; if (n.said < .03 || n.wide === undefined) continue; const first = n === main || n === centre, wide = (first ? n.wider : n.wide) + 10, x = n.px + n.dx, y = n.py + n.dy, high = first ? 23 : 19;
      pen.globalAlpha = n.said * .72; pen.fillStyle = ground; pen.beginPath(); if (pen.roundRect) pen.roundRect(x, y, wide, high, 6); else pen.rect(x, y, wide, high); pen.fill(); pen.globalAlpha = n.said * clamp(.35 + n.lit * .8, .3, 1); pen.fillStyle = '#f2f9fe'; pen.font = first ? `700 16px ${FONT}` : `400 14px ${FONT}`; pen.fillText(n.name, x + wide / 2, y + high / 2 + .5); if (show.has(n)) labels.push([x, y, wide, high, n]); }
    pen.globalAlpha = 1; return busy;
  }

  // ---- Time. Nothing runs while nothing moves ----
  let sharp = Math.min(2, devicePixelRatio || 1);
  const wake = () => { if (!on || running || document.hidden || box.hidden) return; last = performance.now() - 16; running = requestAnimationFrame(tick); };
  function tick(ms) { running = 0; if (!on || document.hidden || box.hidden) return; const dt = clamp((ms - last) / 1000, .001, .034); last = ms; if (frame(dt)) running = requestAnimationFrame(tick); }
  document.addEventListener('visibilitychange', wake); new MutationObserver(wake).observe(box, { attributeFilter: ['hidden'] });
  function measure() { W = innerWidth; H = innerHeight; if (!W || !H) return; sharp = Math.min(2, devicePixelRatio || 1); face.width = Math.round(W * sharp); face.height = Math.round(H * sharp); lay(); wake(); }

  // ---- Fingers: one moves the map or pulls a dot, two zoom ----
  {
    const down = new Map(); let pinch = null, before = 0;
    const hit = (e, reach) => { let best = null, d = reach; for (const n of notes) { const far = Math.hypot(n.px - e.clientX, n.py - e.clientY) - n.r; if (far < d) { d = far; best = n; } } return best ?? labels.find((r) => e.clientX >= r[0] && e.clientX <= r[0] + r[2] && e.clientY >= r[1] && e.clientY <= r[1] + r[3])?.[4] ?? null; };
    const middle = () => { const [a, b] = [...down.values()]; return { x: (a[0] + b[0]) / 2, y: (a[1] + b[1]) / 2, d: Math.hypot(a[0] - b[0], a[1] - b[1]) || 1 }; };
    const reach = (e) => (e.pointerType === 'mouse' ? 7 : 20);
    const slide = (dx, dy) => { const k = Math.exp(cam.k.at); cam.x.jump(cam.x.at - dx / k); cam.y.jump(cam.y.at - dy / k); moved(); };
    face.onpointerdown = (e) => { if (e.button > 0) return; face.setPointerCapture(e.pointerId); down.set(e.pointerId, [e.clientX, e.clientY]); cam.vx = cam.vy = 0; if (down.size === 2) { held = { n: null, far: 99 }; pointed = null; pinch = middle(); } else if (down.size === 1) { const n = hit(e, reach(e)); held = { n, far: 0, x: n?.x, y: n?.y }; if (n) pointed = n; before = performance.now(); } wake(); };
    face.onpointermove = (e) => {
      const o = down.get(e.pointerId); if (!o) { if (e.pointerType === 'mouse') { const n = hit(e, 7); if (n !== pointed) { pointed = n; face.style.cursor = n ? 'pointer' : ''; wake(); } } return; } const dx = e.clientX - o[0], dy = e.clientY - o[1]; down.set(e.pointerId, [e.clientX, e.clientY]);
      if (down.size === 2 && pinch) { const now = middle(); slide(now.x - pinch.x, now.y - pinch.y); zoom(now.d / pinch.d, now.x, now.y); pinch = now; return; } if (!held) return; held.far += Math.abs(dx) + Math.abs(dy); if (held.far <= 6) return;
      if (held.n) { [held.x, held.y] = back(e.clientX, e.clientY); if (!centre) { keep(); held.n.wx = held.x; held.n.wy = held.y; heat = Math.max(heat, .12); moved(); } } else { slide(dx, dy); const now = performance.now(), dt = Math.max(4, now - before) / 1000; before = now; cam.vx += (-dx / dt - cam.vx) * .4; cam.vy += (-dy / dt - cam.vy) * .4; }
      wake();
    };
    face.onpointerup = face.onpointercancel = (e) => {
      if (!down.delete(e.pointerId)) return; pinch = null; const was = held; if (down.size) { held = { n: null, far: 99 }; return; } held = null; if (e.pointerType !== 'mouse') pointed = null; if (performance.now() - before > 90 || still) cam.vx = cam.vy = 0; wake();
      if (was.far > 6 || e.type !== 'pointerup') return; cam.vx = cam.vy = 0; if (!was.n) return app.picked('');
      // The first tap arranges, and a tap on the centre opens it. While one is open to read, every tap opens the next one.
      if (was.n === centre || reading) app.picked(was.n.id); else circle(was.n.id);
    };
    face.onpointerleave = () => { if (!held && pointed) { pointed = null; wake(); } };
    face.addEventListener('wheel', (e) => { e.preventDefault(); zoom(Math.exp(-e.deltaY * (e.ctrlKey ? .01 : .0016)), e.clientX, e.clientY); }, { passive: false });
    face.onkeydown = (e) => { const by = { ArrowLeft: [40, 0], ArrowRight: [-40, 0], ArrowUp: [0, 40], ArrowDown: [0, -40] }[e.key]; if (by) slide(...by); else if ('+=-'.includes(e.key)) zoom(e.key === '-' ? .85 : 1.18, cam.cx.at, cam.cy.at); else return; e.preventDefault(); wake(); };
    addEventListener('keydown', (e) => { if (e.key === 'Escape' && on && !reading) leave(); }, true); addEventListener('resize', measure);
  }

  // ---- What the page can say. Both maps are told, so that either can be turned to at any time ----
  function load({ nodes, links: joined, near }) {
    const first = !notes.length, was = byId, lines = new Map(links.map((l) => [l.key, l])); notes = nodes.map(({ id, name, tone }) => { const n = was.get(id) ?? { id, vx: 0, vy: 0, sx: 0, sy: 0, lit: .72, said: 0, grown: 0 }; if (n.name !== name) n.wide = undefined; n.name = name; n.tone = tone; n.beside = new Set(); return n; }); byId = new Map(notes.map((n) => [n.id, n]));
    links = joined.map(([a, b]) => ({ lit: 0, ...lines.get(a + ' ' + b), key: a + ' ' + b, a: byId.get(a), b: byId.get(b) })).filter((l) => l.a && l.b && l.a !== l.b); for (const { a, b } of links) { a.beside.add(b); b.beside.add(a); } alike = near.map(([a, b]) => [byId.get(a), byId.get(b)]).filter(([a, b]) => a && b && a !== b);
    // Whoever is new comes in beside what it is linked to, and otherwise at a place of its own on a spiral.
    let fresh = 0; notes.forEach((n, i) => { n.ties = n.beside.size; if (n.wx !== undefined) return; fresh++; const by = !first && [...n.beside].find((o) => o.wx !== undefined), r = 14 * Math.sqrt(i + .5), a = i * 2.39996; n.wx = by ? by.wx + (hash(i, 1, 0) - .5) * 60 : r * Math.cos(a); n.wy = by ? by.wy + (hash(i, 2, 0) - .5) * 60 : r * Math.sin(a); n.x = by ? by.x : n.wx; n.y = by ? by.y : n.wy; });
    if (first || fresh || lines.size !== links.length) heat = first ? 1 : Math.max(heat, .25);
    if (first) { for (const until = performance.now() + 120; heat > .03 && performance.now() < until;) step(); for (const n of notes) { n.x = n.wx; n.y = n.wy; } }
    if (pointed) pointed = byId.get(pointed.id) ?? null; if (centre) { centre = byId.get(centre.id) ?? null; if (centre) arrange(); else { orbits = []; lay(); } } fit(); wake();
  }
  function turn(flat, chosen = true) {
    if (alone) flat = true; on = flat; face.hidden = !flat; brain?.rest(flat); solid.setAttribute('aria-pressed', String(!flat)); plain.setAttribute('aria-pressed', String(flat)); lay(); if (chosen) try { localStorage.setItem('map', flat ? 'flat' : 'brain'); } catch { /* It isn't kept where the page may keep nothing. */ }
    if (!flat) return; if (reading && centre?.id !== reading) circle(reading); placed = placed && notes.length > 0; fit(); wake();
  }
  window.FLAT = {
    /** Puts itself in front of the brain, and gives back what the page talks to. */
    over(made) {
      brain = made; measure(); const both = (name, own) => (what) => { made[name](what); own(what); };
      return { ...made, load: both('load', load), only: both('only', (ids) => { only = ids; wake(); }), still: both('still', (yes) => { still = yes; wake(); }), ground: both('ground', (colour) => { ground = colour; wake(); }), area: both('area', (where) => { free = where; lay(); fit(); wake(); }),
        open: both('open', (id) => { reading = id || null; lay(); if (id && on) circle(id); }) };
    },
    /** Shows the map as it was left, once the brain has put its own things into the page. */
    begin() { box.append(face, around, choice); let flat = false; try { flat = localStorage.getItem('map') === 'flat'; } catch { /* Then it is the brain. */ } turn(flat, false); document.fonts.load(`400 14px ${FONT}`).then(() => document.fonts.load(`700 16px ${FONT}`)).catch(() => {}).then(() => { for (const n of notes) n.wide = undefined; wake(); }); },
    /** The brain can't be drawn here, so this is the only map. */
    alone() { alone = true; lay(); if (face.isConnected) turn(true, false); },
  };
}
