// The stage inside the app. The app says who is on, what he is doing and where there is room for him.
// Each frame asks the app how loud the sound is and what the mouth is doing, so that the lips fit the voice.
{
  const T = window.THREE, app = window.Jarvis, canvas = document.getElementById('c'), NAMES = ['idle', 'hear', 'think', 'search', 'speak'];
  const FILES = { Iris: ['iris.js'], Plato: ['plato-dots.js', 'plato.js'], Brahma: ['brahma-dots.js', 'brahma.js'] };
  const cast = {}, feel = { w: [1, 0, 0, 0, 0], chant: 0, panel: false, level: 0, mouth: [0, 0, 0, 0, 0, 0], whole: 1, mood: [1, 0, 0, 0, 0, 0, 0], stress: 0, gaze: [0, 0], poke: [9, 9, 0], turn: [0, 0], floor: -1, quality: .5 }, push = [0, 0], goal = { y: 200, r: 120, floor: 9999 }, put = { y: 200, r: 120 };
  let gl, scene, eye, W = 1, H = 1, wanted = null, on = null, state = 'idle', now = 0, last = 0, beat = 0, running = 0, show = 0, finger = null, fresh = true, still = false, moved = 0, lag = 0, drew = false, pace = 'full', manner = 0;

  // ---- Who is on ----
  const script = (file) => new Promise((done, failed) => { const s = document.createElement('script'); s.src = file; s.onload = done; s.onerror = failed; document.head.append(s); });
  async function bring(name) {
    wanted = name; if (!cast[name]) { for (const file of FILES[name]) await script(file); const c = window.CHARACTERS.find((x) => x.name === name); cast[name] ??= { ...c, ...c.make({ T, small: Math.min(innerWidth, innerHeight) < 700 }) }; if (name === 'Plato') window.PLATO_DOTS = null; if (name === 'Brahma') window.BRAHMA = null; }
    if (wanted !== name || on === cast[name]) return; if (on) scene.remove(on.group); on = cast[name]; scene.add(on.group); show = still ? 1 : 0; fresh = true; feel.turn[0] = feel.turn[1] = 0; work.begin(name); wake();
  }

  // ---- What he says ----
  // The app listens to the voice and says how the mouth is now: loudness, six parts of its shape, the stress on this word and the feeling.
  function hearApp(dt) {
    const said = app.beat().split('|'), level = +said[0], talks = state === 'speak' || state === 'chant', known = talks && said.length > 1;
    // Before the sounds are known, the jaw at least follows the loudness.
    for (let i = 0; i < 6; i++) { const to = known ? +said[i + 1] * (i ? 1 : .55 + .45 * Math.min(1, level * 2.4)) : talks && i === 0 ? Math.min(.7, level * .9) : 0; feel.mouth[i] += (to - feel.mouth[i]) * (1 - Math.exp(-dt * (known ? 60 : 14))); }
    feel.stress += ((known ? +said[7] : 0) - feel.stress) * (1 - Math.exp(-dt * 12)); const now_ = known && +said[8] ? +said[8] : manner; for (let i = 0; i < 7; i++) feel.mood[i] += ((i === now_ ? 1 : 0) - feel.mood[i]) * (1 - Math.exp(-dt * 4));
    feel.level += (level - feel.level) * (1 - Math.exp(-dt * (level > feel.level ? 24 : 11)));
  }

  // ---- How much this phone can draw ----
  // The page shares the graphics chip with the rest of the app and often with the language model, so he may only take a part of each frame,
  // however short this screen makes them. He begins with few dots and gets more while they are drawn quickly. An amount that was once too
  // much isn't tried again, so he doesn't go back and forth over the edge. What the phone managed is kept for next time.
  // Twice as many points as dp are as sharp as the eye can tell here, and cost less than smoothing the edges of fewer.
  const LEAST = .22, SHARP = 2, work = {
    name: '', sharp: SHARP, slow: 1, cost: 0, tries: 0, waiting: false, good: 0, frame: 16.7, most: 1,
    begin(name) { this.name = name; feel.quality = Math.max(LEAST, Math.min(1, app.known(name) || .3)); this.sharp = SHARP; this.slow = 1; this.good = 0; this.most = 1; lag = 0; size(); },
    /** The time that one drawing may take, in milliseconds. */
    get may() { return Math.min(7, this.frame * .45); },
    // One drawing in six is timed until the chip has finished it.
    time() {
      const x = gl.getContext(); if (++this.tries % 6 || this.waiting || !x.fenceSync) return; const sync = x.fenceSync(x.SYNC_GPU_COMMANDS_COMPLETE, 0), from = performance.now(); x.flush(); this.waiting = true;
      look = () => { const ms = performance.now() - from; if (x.getSyncParameter(sync, x.SYNC_STATUS) !== x.SIGNALED && ms < 400) return ms < 12 ? again.port2.postMessage(0) : setTimeout(look, 4); x.deleteSync(sync); this.waiting = false; this.judge(ms); }; again.port2.postMessage(0);
    },
    // The model takes most of the chip while it thinks and speaks. That says nothing about what the phone can do at other times.
    shared: () => state === 'think' || state === 'speak' || state === 'chant',
    judge(ms) {
      this.cost = ms; if (ms > this.may) this.less(Math.max(.4, Math.min(.88, this.may / ms * .92))); else if (ms < this.may * .6) { if (++this.good < 4) return; this.good = 0; if (this.slow > 1) this.slow = Math.max(1, this.slow / 1.5); else if (this.sharp < SHARP) { this.sharp = SHARP; size(); } else if (feel.quality < this.most) { feel.quality = Math.min(this.most, feel.quality * 1.1); if (!this.shared()) app.learn(this.name, feel.quality); } } else this.good = 0;
    },
    less(by) {
      this.good = 0; if (feel.quality > LEAST) { if (!this.shared()) this.most = Math.max(LEAST, Math.min(this.most, feel.quality * .92)); feel.quality = Math.max(LEAST, feel.quality * by); if (!this.shared()) app.learn(this.name, feel.quality); }
      else if (this.sharp > 1) { this.sharp = 1; size(); } else this.slow = Math.min(12, this.slow * 1.5);
    },
    /** How long after the last frame this one came. A late one after a drawing also shows that it was too much. */
    beat(ms) {
      if (ms > 4 && ms < 40) this.frame += (Math.max(6, ms) - this.frame) * (ms < this.frame ? .2 : .01);
      if (!drew || ms > 1500) return; lag += ((ms > this.frame * 1.6 ? 1 : 0) - lag) * .1; if (lag > .4) { this.less(.75); lag = 0; }
    },
  };
  let look = null; const again = new MessageChannel(); again.port1.onmessage = () => look?.();

  // ---- Coming apart ----
  // His dots fly off and become a picture that the app draws, and later they fly back. way is 1 while they go and -1 while they return.
  // at is how far they are: 0 is all of him, and 1 is the picture.
  const swarm = { way: 0, at: 0, points: null, u: null };
  function scatter(packed) {
    const raw = Uint8Array.from(atob(packed), (c) => c.charCodeAt(0)), view = new DataView(raw.buffer), many = raw.length / 8, mine = on.dots(4500), n = mine.length / 5; if (!many || !n) return false;
    const me = new Float32Array(n * 3), to = new Float32Array(n * 3), one = new Float32Array(n * 3), two = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) { const k = Math.floor((i * .618034 + .3) % 1 * many) * 8; me.set([mine[i * 5], mine[i * 5 + 1], (i * .754877) % 1], i * 3); to.set([view.getInt16(k, true) / 10, view.getInt16(k + 2, true) / 10, (i * .56984) % 1], i * 3); one.set(mine.subarray(i * 5 + 2, i * 5 + 5), i * 3); two.set([raw[k + 4] / 255, raw[k + 5] / 255, raw[k + 6] / 255], i * 3); }
    const g = new T.BufferGeometry(); for (const [name, a] of Object.entries({ position: me, to, one, two })) g.setAttribute(name, new T.BufferAttribute(a, 3));
    if (!swarm.points) {
      swarm.u = { me: { value: new T.Vector3() }, there: { value: new T.Vector2() }, at: { value: 0 }, see: { value: 0 }, view: { value: new T.Vector2() }, ratio: window.DOTS.ratio };
      swarm.points = new T.Points(g, new T.ShaderMaterial({ uniforms: swarm.u, transparent: true, depthTest: false, depthWrite: false, fragmentShader: 'varying vec3 c; varying float a; void main() { float r = length(gl_PointCoord - .5); if (r > .5) discard; gl_FragColor = vec4(c, a * (1. - smoothstep(.3, .5, r))); }', vertexShader: `
        uniform vec3 me; uniform vec2 there, view; uniform float at, see, ratio; attribute vec3 to, one, two; varying vec3 c; varying float a;
        void main() {
          float k = clamp(at * 1.55 - position.z * .55, 0., 1.); k = k * k * (3. - 2. * k); float out_ = sin(k * 3.14159), turn = to.z * 6.283 + k * 2.6; vec2 from = me.xy + position.xy * me.z, p = mix(from, there + to.xy, k);
          // They swirl round the way there instead of going straight.
          p += vec2(cos(turn), sin(turn)) * out_ * (18. + 46. * position.z); vec2 way = there + to.xy - from; p += vec2(-way.y, way.x) * out_ * .16 * (to.z - .3);
          c = mix(one, two, smoothstep(.25, .8, k)); a = see * (.75 + .25 * to.z); gl_PointSize = (1.7 + 1.5 * to.z + .8 * out_) * ratio; gl_Position = vec4(p.x / view.x * 2. - 1., 1. - p.y / view.y * 2., 0., 1.);
        }` })); swarm.points.frustumCulled = false; swarm.points.renderOrder = 9; scene.add(swarm.points);
    } else { swarm.points.geometry.dispose(); swarm.points.geometry = g; }
    return true;
  }
  const away = () => swarm.way !== 0, gone = () => swarm.way > 0 && swarm.at >= 1, ramp = (x, a, b) => { const k = Math.max(0, Math.min(1, (x - a) / (b - a))); return k * k * (3 - 2 * k); };
  function fly(dt) {
    if (!swarm.way) return; swarm.at = Math.max(0, Math.min(1, swarm.at + swarm.way * dt / 1.15)); const x = swarm.at; feel.whole = 1 - ramp(x, .02, .34);
    swarm.u.at.value = x; swarm.u.see.value = ramp(x, 0, .07) * (swarm.way > 0 ? 1 - ramp(x, .88, 1) : 1); swarm.u.me.value.set(W / 2, put.y, put.r); swarm.u.view.value.set(W, H); swarm.points.visible = swarm.u.see.value > 0;
    if (swarm.way < 0 && x <= 0) { swarm.way = 0; swarm.points.visible = false; feel.whole = 1; }
  }

  // ---- Drawing ----
  function size() { W = canvas.clientWidth; H = canvas.clientHeight; if (!W || !gl) return; const sharp = Math.min(work.sharp, devicePixelRatio || 1); window.DOTS.ratio.value = sharp; gl.setPixelRatio(sharp); gl.setSize(W, H, false); eye.aspect = W / H; eye.updateProjectionMatrix(); wake(); }
  const busy = () => finger || away() || state !== 'idle' || Math.abs(put.y - goal.y) + Math.abs(put.r - goal.r) > 1 || show < .98 || Math.abs(push[0]) > .002;
  // Lips and fingers need every frame that the eye can follow. Breathing doesn't, and nothing moves while a sheet or a page slides over him.
  const gap = () => { if (pace === 'hold' && !away()) return 1e9; const base = finger || state === 'speak' || state === 'hear' || state === 'chant' || show < .98 || away() ? 15 : busy() || beat - moved < 45e3 ? 32 : 66; return Math.max(base, pace === 'aside' && !away() ? 48 : 0) * work.slow; };
  function draw(ms) {
    const dt = Math.min(.07, (ms - last) / 1000 || .016); last = ms; now += still ? 0 : dt; const ease = (r) => (still ? 1 : 1 - Math.exp(-dt * r));
    NAMES.forEach((n, i) => (feel.w[i] += ((n === state ? 1 : 0) - feel.w[i]) * ease(4.2))); feel.chant += ((state === 'chant' ? 1 : 0) - feel.chant) * ease(4.2); hearApp(dt);
    for (const i of [0, 1]) { feel.turn[i] += push[i]; push[i] *= Math.exp(-dt * 3); if (!finger && !(on.keepsTurn && i === 0)) feel.turn[i] *= Math.exp(-dt * 1.3); } feel.poke[2] += ((finger?.on ? 1 : 0) - feel.poke[2]) * ease(9);
    // While he is a picture his old place stays, and on the way back he goes straight to the new one.
    if (swarm.way <= 0) { put.y += (goal.y - put.y) * ease(swarm.way ? 14 : 7); put.r += (goal.r - put.r) * ease(swarm.way ? 14 : 7); } fly(dt); on.group.visible = feel.whole > .01; show += (1 - show) * ease(4); feel.floor = 1 - 2 * goal.floor / H;
    const far = eye.position.z, unit = 2 * far * Math.tan(eye.fov * Math.PI / 360) / H; if (on.pixel) on.pixel.value = unit / far; on.group.scale.setScalar(put.r * unit / on.size * (.3 + .7 * show) * (on.shrinks ? Math.max(.001, feel.whole) : 1)); on.group.position.set(0, (H / 2 - put.y) * unit, 0); on.move(dt, now, feel, fresh); fresh = false; gl.render(scene, eye); work.time();
  }
  function tick(ms) {
    running = 0; if (document.hidden || !on) return; const since = ms - beat; beat = ms;
    work.beat(since); drew = false; if (ms - last >= gap() - 3) { draw(ms); drew = true; }
    if (gone() && drew || pace === 'hold' && !away()) return;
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
    // The dots of the picture, and where it is. False when he can't, and then the picture simply appears.
    become: (packed) => { if (!on || still || show < .5 || !scatter(packed)) return false; swarm.way = 1; swarm.at = 0; wake(); return true; },
    there: (x, y) => { if (swarm.u) swarm.u.there.value.set(x, y); },
    back: () => { if (!swarm.way) return; swarm.way = -1; if (still) swarm.at = 0; wake(); },
    mood: (i) => { manner = i; wake(); },
    pace: (p) => { pace = p; if (p !== 'hold') wake(); },
  };
  try {
    gl = new T.WebGLRenderer({ canvas, alpha: true, antialias: false, powerPreference: 'high-performance' }); scene = new T.Scene(); eye = new T.PerspectiveCamera(26, 1, .1, 60); eye.position.z = 12; size(); new ResizeObserver(size).observe(canvas); app.ready();
  } catch (x) { app.failed(String(x)); }
}
