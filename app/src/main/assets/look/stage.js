// The stage inside the app. The app says who is on, what he is doing and where there is room for him.
// Each frame asks the app how loud the sound is and which word is being said, so that the lips fit the voice.
{
  const T = window.THREE, app = window.Jarvis, canvas = document.getElementById('c'), NAMES = ['idle', 'hear', 'think', 'search', 'speak'];
  const FILES = { Iris: ['iris.js'], Plato: ['plato-dots.js', 'plato.js'], Brahma: ['brahma-dots.js', 'brahma.js'] };
  const cast = {}, feel = { w: [1, 0, 0, 0, 0], chant: 0, panel: false, level: 0, mouth: [0, 0, 0, 0, 0, 0], gaze: [0, 0], poke: [9, 9, 0], turn: [0, 0], floor: -1, quality: 1 }, push = [0, 0], goal = { y: 200, r: 120, floor: 9999 }, put = { y: 200, r: 120 };
  let gl, scene, eye, W = 1, H = 1, wanted = null, on = null, state = 'idle', now = 0, last = 0, beat = 0, running = 0, show = 0, finger = null, fresh = true, still = false, moved = 0, lag = 16, drew = false, lazy = false;

  // ---- Who is on ----
  const script = (file) => new Promise((done, failed) => { const s = document.createElement('script'); s.src = file; s.onload = done; s.onerror = failed; document.head.append(s); });
  async function bring(name) {
    wanted = name; if (!cast[name]) { for (const file of FILES[name]) await script(file); const c = window.CHARACTERS.find((x) => x.name === name); cast[name] ??= { ...c, ...c.make({ T, small: Math.min(innerWidth, innerHeight) < 700 }) }; if (name === 'Plato') window.PLATO_DOTS = null; if (name === 'Brahma') window.BRAHMA = null; }
    if (wanted !== name || on === cast[name]) return; if (on) scene.remove(on.group); on = cast[name]; scene.add(on.group); show = still ? 1 : 0; fresh = true; feel.turn[0] = feel.turn[1] = 0; feel.quality = 1; lag = 16; lazy = false; wake();
  }

  // ---- What he says ----
  const voice = { version: '', text: '', end: -1, plan: null, t: 0, hush: 1 };
  function hearApp(dt) {
    const [loud, said, version] = app.beat().split('|'), level = +loud, end = +said; if (version !== voice.version) { voice.version = version; voice.text = app.words(); }
    // A new word: its own sounds, running on into the next one.
    if (end !== voice.end) { voice.end = end; const word = end > 0 && /\S+$/.exec(voice.text.slice(0, end)), next = /^\s*(\S+)/.exec(voice.text.slice(Math.max(0, end))); voice.plan = word ? window.MOUTH.plan(word[0] + (next ? ' ' + next[1] : ''), .92) : null; if (voice.plan) voice.plan.cues[0].s = voice.plan.cues[1].s; voice.t = 0; }
    voice.t += dt; voice.hush = level > .03 ? 0 : voice.hush + dt; const talks = state === 'speak' || state === 'chant';
    if (talks && voice.plan && voice.hush < .16) { window.MOUTH.at(voice.plan, voice.t, feel.mouth); feel.mouth[0] *= .45 + .55 * Math.min(1, level * 2.2); } else for (let i = 0; i < 6; i++) feel.mouth[i] *= Math.exp(-dt * 14);
    feel.level += (level - feel.level) * (1 - Math.exp(-dt * (level > feel.level ? 24 : 11)));
  }

  // ---- Drawing ----
  function size() { W = canvas.clientWidth; H = canvas.clientHeight; if (!W || !gl) return; gl.setPixelRatio(Math.min(2.5, devicePixelRatio || 1)); gl.setSize(W, H, false); eye.aspect = W / H; eye.updateProjectionMatrix(); wake(); }
  const busy = () => finger || state !== 'idle' || Math.abs(put.y - goal.y) + Math.abs(put.r - goal.r) > 1 || show < .98 || Math.abs(push[0]) > .002;
  // The model shares the graphics chip, so he takes only the frames that he needs, and rests when nobody has asked for anything.
  const gap = () => { if (lazy) return 900; if (finger || state === 'speak' || state === 'hear' || state === 'chant' || show < .98) return 15; if (busy()) return 32; const idle = beat - moved; return idle < 45e3 ? 32 : 66; };
  function draw(ms) {
    const dt = Math.min(.07, (ms - last) / 1000 || .016); last = ms; now += still ? 0 : dt; const ease = (r) => (still ? 1 : 1 - Math.exp(-dt * r));
    NAMES.forEach((n, i) => (feel.w[i] += ((n === state ? 1 : 0) - feel.w[i]) * ease(4.2))); feel.chant += ((state === 'chant' ? 1 : 0) - feel.chant) * ease(4.2); hearApp(dt);
    for (const i of [0, 1]) { feel.turn[i] += push[i]; push[i] *= Math.exp(-dt * 3); if (!finger && !(on.keepsTurn && i === 0)) feel.turn[i] *= Math.exp(-dt * 1.3); } feel.poke[2] += ((finger?.on ? 1 : 0) - feel.poke[2]) * ease(9);
    put.y += (goal.y - put.y) * ease(7); put.r += (goal.r - put.r) * ease(7); show += (1 - show) * ease(4); feel.floor = 1 - 2 * goal.floor / H;
    const far = eye.position.z, unit = 2 * far * Math.tan(eye.fov * Math.PI / 360) / H; if (on.pixel) on.pixel.value = unit / far; on.group.scale.setScalar(put.r * unit / on.size * (.3 + .7 * show)); on.group.position.set(0, (H / 2 - put.y) * unit, 0); on.move(dt, now, feel, fresh); fresh = false; gl.render(scene, eye);
  }
  function tick(ms) {
    running = 0; if (document.hidden || !on) return; const since = ms - beat; beat = ms;
    // How late the frame after a drawing comes shows how hard the drawing was. A phone that can't keep up draws fewer dots, then fewer frames.
    if (drew && since < 1500) { lag += (Math.min(since, 400) - lag) * .06; if (lag > 27 && feel.quality > .42) { feel.quality -= .15; lag = 16; } else if (lag > 110) lazy = true; }
    drew = false; if (ms - last >= gap() - 3) { draw(ms); drew = true; }
    // After a few quiet minutes he holds still. Anything that happens wakes him.
    if (still ? !busy() : !busy() && ms - moved > 18e4) return;
    running = requestAnimationFrame(tick);
  }
  function wake() { moved = performance.now(); if (!running && gl) { last = Math.min(last || moved, moved); beat = moved; drew = false; running = requestAnimationFrame(tick); } }
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { last = performance.now(); wake(); } });

  // ---- Fingers ----
  const aim = (e) => { const x = (e.offsetX - W / 2) / put.r, y = (put.y - e.offsetY) / put.r; feel.poke[0] = x * on.size; feel.poke[1] = y * on.size; feel.gaze = [Math.max(-1, Math.min(1, x)), Math.max(-1, Math.min(1, y))]; return Math.hypot(x, y) < 1.1; };
  canvas.onpointerdown = (e) => { if (!on) return; canvas.setPointerCapture(e.pointerId); finger = { x: e.offsetX, y: e.offsetY, far: 0, on: aim(e) }; push[0] = push[1] = 0; wake(); };
  canvas.onpointermove = (e) => { if (!finger) return; const dx = e.offsetX - finger.x, dy = e.offsetY - finger.y; finger.far += Math.abs(dx) + Math.abs(dy); finger.x = e.offsetX; finger.y = e.offsetY; finger.on = aim(e); push[0] = dx * (on.keepsTurn ? .0062 : .0035); push[1] = dy * .0030; };
  canvas.onpointerup = canvas.onpointercancel = (e) => { if (finger && finger.on && finger.far < 10 && e.type === 'pointerup') app.tap(); finger = null; wake(); };

  // ---- What the app can say ----
  window.face = {
    show: (name) => bring(name).catch((x) => app.failed(String(x))),
    state: (s) => { if (s !== state) { state = s; wake(); } },
    area: (y, r, floor) => { if (goal.r === 120 && goal.y === 200) { put.y = y; put.r = r; } goal.y = y; goal.r = r; goal.floor = floor; wake(); },
    still: (yes) => { still = yes; wake(); },
  };
  try {
    gl = new T.WebGLRenderer({ canvas, alpha: true, antialias: true, powerPreference: 'high-performance' }); scene = new T.Scene(); eye = new T.PerspectiveCamera(26, 1, .1, 60); eye.position.z = 12; size(); new ResizeObserver(size).observe(canvas); app.ready();
  } catch (x) { app.failed(String(x)); }
}
