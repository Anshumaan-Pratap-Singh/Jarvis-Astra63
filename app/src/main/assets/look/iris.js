// Iris: an eye made of thousands of fibres round a glass pupil.
// A character is { look, make(stage) } and make() returns { group, size, move(dt, now, feel) }.
// feel = { w: [idle, hear, think, search, speak], level, gaze: [x, y], poke: [x, y, strength] }
(window.CHARACTERS = window.CHARACTERS || []).push({
  name: 'Iris',
  make({ T, small }) {
    const group = new T.Group(), COUNT = small ? 6200 : 9000, STEPS = small ? 6 : 9;
    const u = {
      t: { value: 0 }, level: { value: 0 }, open: { value: .42 }, w: { value: new T.Vector4() }, spin: { value: 0 }, scan: { value: 0 },
      poke: { value: new T.Vector3(9, 9, 0) }, tint: { value: new T.Color('#e89c14') }, amount: { value: 0 }, pixel: { value: .004 }, fill: { value: 1 },
    };
    // Where a fibre is at s, from its root at the pupil (0) to its tip (1).
    const SHAPE = `
      uniform float t, level, open, spin, scan; uniform vec4 w; uniform vec3 poke;
      float swept(float a) { float d = mod(a - scan + 3.14159, 6.28318) - 3.14159; return exp(-d * d * 5.); }
      vec3 shape(float s, float a, vec4 h, out float lit) {
        float side = h.x > .5 ? 1. : -1., k = swept(a);
        a += spin * side * (.4 + .6 * h.x);
        float tufts = 74., tuft = (floor(a * tufts / 6.28318) + .5) * 6.28318 / tufts;
        a += (tuft - a) * s * .42;
        float rise = mix(.04, 1.22, h.x * h.x * .55 + h.x * .45) * (1. + .07 * sin(t * .9 + h.y * 6.28));
        float len = (.56 + .5 * h.y) * mix(1.06, .74, h.x);
        // Listening: the fibres stand up towards the voice, and the sound runs round the ring.
        float sound = .5 + .5 * sin(a * 5. + t * 3.1) * sin(a * 3. - t * 2.3);
        rise += w.x * (.18 + .34 * level * sound); len *= 1. + w.x * (level * (.06 + .36 * sound) - .08);
        // Thinking: two layers wind up against each other.
        a += w.y * side * s * (1.15 + .35 * sin(t * 1.4)); len *= 1. - .10 * w.y;
        // Searching: a beam goes round, and the rest lies low.
        rise *= 1. - .45 * w.z * (1. - k); len *= 1. - .30 * w.z + w.z * k * 1.0;
        // Speaking: rings run out from the pupil.
        float ring = sin(s * 5.5 - t * 9. + h.y * .8) * level * w.w; len *= 1. + .16 * level * w.w;
        lit = k * w.z + max(ring, 0.) * .55 + w.x * level * sound * .22;
        a += s * s * (.085 * sin(t * .8 + a * 3. + h.z * 6.28) + .05 * sin(t * 1.7 + h.w * 6.28)) * (1. - .5 * w.y);
        float e = rise * (1. - .42 * s) + ring * .22;
        vec3 p = vec3(vec2(cos(a), sin(a)) * (open + len * s * cos(e)), len * s * sin(e) + ring * .06 * s);
        // A finger parts them.
        vec2 d = p.xy - poke.xy; float f = exp(-dot(d, d) * 11.) * poke.z * s;
        p.xy += normalize(d + .0001) * f * .30; p.z -= f * .34;
        return p;
      }`;
    const strip = new T.InstancedBufferGeometry(), at = [], index = [];
    for (let i = 0; i <= STEPS; i++) at.push(-1, i / STEPS, 0, 1, i / STEPS, 0);
    for (let i = 0; i < STEPS; i++) index.push(2 * i, 2 * i + 1, 2 * i + 2, 2 * i + 1, 2 * i + 3, 2 * i + 2);
    strip.setAttribute('position', new T.Float32BufferAttribute(at, 3)); strip.setIndex(index);
    const angle = new Float32Array(COUNT), seed = new Float32Array(COUNT * 4), rnd = (i, k) => (i * k + .137 * k) % 1;
    for (let i = 0; i < COUNT; i++) { angle[i] = i * 2.399963 % 6.283185; seed.set([(i + .5) / COUNT, rnd(i, .754877), rnd(i, .569840), rnd(i, .324718)], i * 4); }
    strip.setAttribute('a', new T.InstancedBufferAttribute(angle, 1)); strip.setAttribute('h', new T.InstancedBufferAttribute(seed, 4)); strip.instanceCount = COUNT;
    const fibres = new T.Mesh(strip, new T.ShaderMaterial({
      uniforms: u, side: T.DoubleSide,
      vertexShader: SHAPE + `
        attribute float a; attribute vec4 h; uniform float pixel, fill; varying float s, shine, body, glow; varying vec4 g;
        void main() {
          s = position.y; float lit, skip; vec3 p = shape(s, a, h, lit), q = shape(min(s + .05, 1.05), a, h, skip);
          vec4 m = modelViewMatrix * vec4(p, 1.), n = modelViewMatrix * vec4(q, 1.); vec3 T = normalize(n.xyz - m.xyz + vec3(0., 0., .00001));
          vec2 side = normalize(vec2(-T.y, T.x) + .00001); float thick = max((.0105 + .007 * h.z) * (1.05 - s * .85) * fill, pixel * -m.z);
          m.xy += side * position.x * thick * .5; gl_Position = projectionMatrix * m;
          vec3 L = normalize(vec3(-.55, .75, .62)), V = normalize(-m.xyz), H = normalize(L + V); float tl = dot(T, L), th = dot(T, H);
          body = sqrt(max(0., 1. - tl * tl)); shine = pow(sqrt(max(0., 1. - th * th)), 46.); glow = lit; g = h;
        }`,
      fragmentShader: `
        varying float s, shine, body, glow; varying vec4 g; uniform vec3 tint; uniform float amount;
        void main() {
          vec3 c = mix(vec3(.17, .055, .02), vec3(.80, .40, .045), smoothstep(.0, .42, s)); c = mix(c, vec3(1., .80, .40), smoothstep(.45, 1., s));
          c = mix(c, vec3(.10, .47, .47), step(.93, g.w) * .8); c = mix(c, vec3(.88, .28, .17), step(.93, g.y) * .65);
          c *= .74 + .5 * g.z; c = mix(c, tint * (.45 + .75 * s), smoothstep(.22, .85, s) * amount * .66);
          c *= .36 + .78 * body; c *= mix(.34, 1., smoothstep(0., .34, s)); c += vec3(1., .93, .78) * shine * .50 * smoothstep(.12, .5, s); c += mix(vec3(1., .75, .35), tint, amount) * glow * .55;
          gl_FragColor = vec4(c, 1.);
        }`,
    }));
    fibres.frustumCulled = false; group.add(fibres);

    // The pupil: a dark glass lens that reflects a window and the fibres round it.
    const lens = new T.Mesh(new T.SphereGeometry(1, 64, 40, 0, 6.2832, 0, 1.25), new T.ShaderMaterial({
      uniforms: { tint: u.tint, amount: u.amount, level: u.level, t: u.t, w: u.w },
      vertexShader: 'varying vec3 n, e; varying vec3 p; void main() { p = position; vec4 m = modelViewMatrix * vec4(position, 1.); n = normalize(normalMatrix * normal); e = normalize(-m.xyz); gl_Position = projectionMatrix * m; }',
      fragmentShader: `
        varying vec3 n, e; varying vec3 p; uniform vec3 tint; uniform float amount, level, t; uniform vec4 w;
        float pane(vec2 q, vec2 c, vec2 s) { vec2 d = abs(q - c) - s; return 1. - smoothstep(-.03, .035, max(d.x, d.y)); }
        void main() {
          vec3 N = normalize(n), r = reflect(-e, N); float f = pow(1. - max(dot(N, e), 0.), 2.6);
          vec3 c = mix(vec3(.035, .02, .05), vec3(.22, .12, .16), f); vec2 q = N.xy;
          float window = pane(q, vec2(-.33, .38), vec2(.155, .17)); window *= 1. - .85 * (1. - smoothstep(.0, .02, abs(q.x + .33) - .006)); window *= 1. - .85 * (1. - smoothstep(.0, .02, abs(q.y - .38) - .006));
          c += vec3(1., .98, .95) * window * .92; c += vec3(1., .62, .18) * smoothstep(.45, .95, -q.y * .75 + q.x * .35) * .75; c += vec3(1.) * pane(q, vec2(.34, -.36), vec2(.05, .035)) * .35;
          float d = length(p.xz); c += tint * amount * (.30 * exp(-d * d * 7.) * (.6 + .6 * level) + w.z * .7 * exp(-pow(d - fract(t * .7) * 1.05, 2.) * 90.));
          gl_FragColor = vec4(c, 1.);
        }`,
    }));
    lens.rotation.x = Math.PI / 2; const socket = new T.Group(); socket.add(lens); group.add(socket);

    // Fine steel pins round the outside, each with a bead. They feel the sound first.
    const PINS = 96, pin = [], tip = [], turn = [];
    for (let i = 0; i < PINS; i++) { const a = i / PINS * 6.28318; pin.push(0, 0, 0, 0, 0, 0); tip.push(0, 1); turn.push(a, a); }
    const PLACE = SHAPE + `attribute float end, a; vec3 place() { float k = swept(a), sound = .5 + .5 * sin(a * 5. + t * 3.1) * sin(a * 3. - t * 2.3);
      float r = open + 1.06 + end * (.10 + .05 * step(.9, mod(a * 96. / 6.28318 + .5, 8.) / 8. + .11) + w.x * level * sound * .30 + w.z * k * .30 + w.w * level * .16 * (.5 + .5 * sin(a * 9. + t * 7.)) + w.y * .10 * (.5 + .5 * sin(a * 4. - t * 4.))); return vec3(cos(a) * r, sin(a) * r, .02 + .12 * end); }`;
    const pins = new T.BufferGeometry(); pins.setAttribute('position', new T.Float32BufferAttribute(pin, 3)); pins.setAttribute('end', new T.Float32BufferAttribute(tip, 1)); pins.setAttribute('a', new T.Float32BufferAttribute(turn, 1));
    const steel = 'uniform vec3 tint; uniform float amount; void main() { gl_FragColor = vec4(mix(vec3(.30, .27, .33), tint * .72, amount * .75), .85); }';
    const rods = new T.LineSegments(pins, new T.ShaderMaterial({ uniforms: u, transparent: true, vertexShader: PLACE + 'void main() { gl_Position = projectionMatrix * modelViewMatrix * vec4(place(), 1.); }', fragmentShader: steel }));
    const beads = new T.BufferGeometry(); beads.setAttribute('position', new T.Float32BufferAttribute(new Array(PINS * 3).fill(0), 3)); beads.setAttribute('end', new T.Float32BufferAttribute(new Array(PINS).fill(1), 1)); beads.setAttribute('a', new T.Float32BufferAttribute(turn.filter((_, i) => i % 2), 1));
    const dots = new T.Points(beads, new T.ShaderMaterial({ uniforms: u, transparent: true, vertexShader: PLACE + 'uniform float pixel; void main() { vec4 m = modelViewMatrix * vec4(place(), 1.); gl_PointSize = .034 / (pixel * -m.z); gl_Position = projectionMatrix * m; }', fragmentShader: steel.replace('void main() {', 'void main() { if (length(gl_PointCoord - .5) > .5) discard;') }));
    rods.frustumCulled = dots.frustumCulled = false; group.add(rods, dots);

    // Its shadow on the wall behind.
    const shadow = new T.Mesh(new T.PlaneGeometry(6, 6), new T.ShaderMaterial({ transparent: true, depthWrite: false, uniforms: { open: u.open }, vertexShader: 'varying vec2 q; void main() { q = position.xy; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.); }', fragmentShader: 'varying vec2 q; uniform float open; void main() { float r = length(q); gl_FragColor = vec4(.12, .07, .10, .46 * (1. - smoothstep(.55, open + 1.5, r)) * smoothstep(0., open * .8, r + .15)); }' }));
    shadow.position.set(.30, -.36, -.42); shadow.renderOrder = -1; group.add(shadow);

    const colours = ['#e89c14', '#078c86', '#7a4dff', '#2a7fff', '#ff5233'].map((c) => new T.Color(c)), mix = new T.Color();
    let lid = 1, next = 3, look = [0, 0], goal = [0, 0], glance = 0;
    return {
      group, size: 1.72, pixel: u.pixel, shrinks: true,
      dots(n) { const out = new Float32Array(n * 5); for (let i = 0; i < n; i++) { const a = i * 2.399963, s = Math.sqrt(rnd(i, .754877)), r = (.42 + 1.05 * s) / 1.72, k = rnd(i, .56984); out.set([Math.cos(a) * r, Math.sin(a) * r, .55 + .45 * s, .2 + .5 * s + .1 * k, .04 + .3 * s * k], i * 5); } return out; },
      move(dt, now, feel) {
        const [idle, hear, think, search, speak] = feel.w, [, happy, sad, wow, grave, curious, asleep] = feel.mood, say = feel.mouth, share = .2 + .8 * feel.quality; strip.instanceCount = Math.floor(COUNT * share); u.fill.value = 1 / Math.sqrt(share); u.t.value = now; u.level.value = feel.level; u.w.value.set(hear, think, search, speak);
        u.spin.value += dt * (think * .55 + search * .06); u.scan.value = (u.scan.value + dt * 2.3 * search) % 6.28318;
        // It blinks: the fibres close over the lens and open again.
        next -= dt; if (next < 0) { next = 2.5 + Math.abs(Math.sin(now * 12.9)) * 4; lid = 0; } lid = Math.min(1, lid + dt * 4.4); const shut = 1 - Math.sin(Math.PI * Math.min(1, lid)) * .86 * (1 - think * .5);
        const wide = (.42 + hear * (.12 + feel.level * .05) - think * .13 - search * .05 + speak * (say[0] * .13 - say[2] * .07 - say[3] * .10) + wow * .10 + happy * .03 - grave * .05 - asleep * .16 - sad * .05 + Math.sin(now * .9) * .008) * shut; u.open.value += (wide - u.open.value) * Math.min(1, dt * 22);
        // It looks at the finger. When it searches it looks about.
        glance -= dt; if (glance < 0) { glance = search > .5 ? .45 : 2.2; goal = search > .5 ? [Math.sin(now * 7.3) * .5, Math.cos(now * 5.1) * .32] : think > .5 ? [.22, .34] : [Math.sin(now * 3.1) * .07, Math.cos(now * 2.3) * .05]; }
        const to = feel.poke[2] > .05 ? feel.gaze : goal; for (const i of [0, 1]) look[i] += (to[i] - look[i]) * Math.min(1, dt * 7);
        group.rotation.set(-look[1] * .62 + feel.turn[1] + feel.stress * .10 + sad * .16 - wow * .08, look[0] * .62 + feel.turn[0] + curious * .16, 0); u.poke.value.set(feel.poke[0], feel.poke[1], feel.poke[2]);
        const r = Math.max(.02, u.open.value * 1.06); socket.scale.set(r, r, r * .62); socket.position.set(look[0] * .05, look[1] * .05, -r * .20);
        mix.setRGB(0, 0, 0); feel.w.forEach((v, i) => { mix.r += colours[i].r * v; mix.g += colours[i].g * v; mix.b += colours[i].b * v; }); u.tint.value.copy(mix); u.amount.value = 1 - idle;
      },
    };
  },
});
