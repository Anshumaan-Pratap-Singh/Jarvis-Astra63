// Plato: fifty thousand dots on his ancient portrait. The dots of the jaw, lips, lids and brows move, so he talks.
// Units: the head is 750 high, x to his left, y up, z towards you, and the bridge of the nose is near 0, 0.
(window.CHARACTERS = window.CHARACTERS || []).push({
  name: 'Plato',
  make({ T, small }) {
    const D = window.DOTS, group = new T.Group(), head = new T.Group(); group.add(head); head.scale.setScalar(.01);
    const u = Object.assign(D.uniforms(T), { jaw: { value: 0 }, pout: { value: 0 }, smile: { value: 0 }, brow: { value: 0 }, frown: { value: 0 }, lid: { value: 0 }, wide: { value: 0 }, press: { value: 0 }, bite: { value: 0 }, tongue: { value: 0 } }), rnd = (i, k) => (i * k + .5371 * k) % 1;
    const FACE = `uniform float jaw, pout, smile, brow, frown, lid, wide, press, bite; const vec2 LEFT = vec2(-72., 86.), RIGHT = vec2(76., 90.);
      // Moves a dot of the stone with the face. seen: 0 where a lid covers the eye.
      vec3 face(vec3 p, out float seen) {
        float front = smoothstep(70., 150., p.z), x = p.x + 2., ax = abs(x), line = -61. - 9. * (x / 45.) * (x / 45.), over = p.y - line; seen = 1.;
        float lips = smoothstep(58., 42., ax), under = step(over, 0.), drop = mix(smoothstep(15., -85., over), max(under, 0.), lips) * smoothstep(210., 60., ax) * smoothstep(40., 150., p.z);
        float round = exp(-over * over / 900.) * smoothstep(75., 30., ax) * front, corner = exp(-(ax - 47.) * (ax - 47.) / 520. - over * over / 620.) * front;
        p.y -= jaw * drop * (40. + 10. * under * lips); p.z -= jaw * drop * 12.; p.y += jaw * 5. * lips * (1. - under) * smoothstep(26., 0., over) * front;
        p.x -= x * pout * .36 * round; p.z += pout * 13. * round; p.x += sign(x) * smile * 9. * corner; p.y += smile * 11. * corner;
        // EE draws the corners out and thins the lips; M shuts and flattens them; F tucks the lower lip under the teeth.
        p.x += x * wide * .42 * exp(-over * over / 1500.) * smoothstep(105., 40., ax) * front; p.y -= over * wide * .22 * round; p.y += wide * (over > 0. ? 4.5 : -4.5) * lips * exp(-over * over / 260.) * front; p.z -= wide * 6. * corner; p.y -= over * press * .42 * round; p.z -= press * 4. * round; p.y += bite * 9. * under * round * lips; p.z -= bite * 9. * under * round;
        float b = exp(-pow((p.y - 119.) / 21., 2.)) * smoothstep(6., 26., abs(p.x)) * smoothstep(158., 112., abs(p.x)) * front, above = smoothstep(112., 135., p.y) * smoothstep(225., 150., p.y) * smoothstep(170., 100., abs(p.x)) * front, in_ = exp(-pow((abs(p.x) - 24.) / 24., 2.));
        p.y += brow * (15. * b + 8. * above * (1. - b)); p.x -= sign(p.x) * frown * 8. * in_ * b; p.y -= frown * 8. * in_ * b; p.z += frown * 5. * in_ * b;
        vec2 q = p.xy - (p.x < 0. ? LEFT : RIGHT); float arch = sqrt(max(0., 1. - q.x * q.x / 1764.)), edge = (12.5 - 25. * lid) * arch;
        if (front > .3 && abs(q.x) < 41.) { if (q.y > 12. * arch && q.y < 38.) p.y -= lid * 24. * arch * (38. - q.y) / (38. - 12. * arch); else if (q.y <= 12. * arch && q.y > edge && q.y > -13. * arch) seen = 0.; }
        return p;
      }`;
    const stone = new T.Points(D.read(T, window.PLATO_DOTS), new T.ShaderMaterial({ uniforms: u, transparent: true, depthWrite: false, fragmentShader: D.FRAG, vertexShader: D.HEAD + FACE + `
      attribute vec3 nor, id; attribute float tone; varying vec3 c; varying float a;
      void main() {
        float seen; vec3 p = face(position, seen), rest = p; float mouth = length(p - vec3(-2., -70., 240.)), out_ = 0., glow = 0.;
        // Listening: rings of sound close in on him. Speaking: they leave his mouth.
        float in_ = pow(.5 + .5 * sin(length(p.xy) * .040 + t * 6.5), 5.) * w.x * level, away = pow(.5 + .5 * sin(mouth * .050 - t * 10.), 4.) * exp(-mouth * .0062) * w.w * level; out_ += in_ * 13. + away * 7. * smoothstep(40., 110., mouth); glow += in_ * .8 + away * .5;
        // Searching: a line of light combs through him.
        float hit = exp(-pow((p.y - beam) / 17., 2.)); out_ += hit * (8. + 46. * id.y * id.y); glow += hit * 1.2;
        p += nor * out_ + nor * sin(t * 1.4 + id.x * 40.) * .7;
        // Thinking: some of his dots lift off and circle him.
        float go = smoothstep(.0, 1., w.y * 1.5 - id.y * .5) * step(id.x, .26), turn = t * (.6 + .5 * id.z) + fract(id.y * 13.7 + id.z * 3.1) * 6.283; vec3 ring = vec3(cos(turn) * (330. + 110. * fract(id.y * 17.3)), 40. + (fract(id.x * 91.7) - .5) * 600. + 60. * sin(turn * 2. + id.y * 6.), sin(turn) * (330. + 110. * fract(id.y * 17.3))); p = mix(p, ring, go); glow += go * .9;
        vec2 d = p.xy - poke.xy; float f = exp(-dot(d, d) / 5200.) * poke.z; p.xy += normalize(d + .01) * f * 46.; p.z += f * 60. * (id.z - .3); glow += f * .5;
        p = gathered(p, id, 620.);
        vec4 m = modelViewMatrix * vec4(p, 1.); vec3 N = normalize(normalMatrix * nor), V = normalize(-m.xyz); float see = dot(N, V), light = .74 + .42 * max(dot(N, normalize(vec3(-.5, .55, .67))), 0.), rim = pow(1. - max(see, 0.), 3.);
        a = mix(smoothstep(.0, .24, see), .9, max(go, 1. - smoothstep(.6, 1., gather))) * mix(1., seen, 1. - go) * mix(1., .62, w.z * (1. - hit));
        c = mix(vec3(.55, .70, 1.), vec3(1.), smoothstep(.25, .85, tone * light)) * (.55 + .55 * tone * light); c = mix(c, tint, clamp(glow * .75 + rim * .45 * amount, 0., .92)); a *= min(1., .45 + .7 * tone * light + glow);
        gl_PointSize = dotSize((1.55 + 1.15 * tone) * (1. + .5 * min(glow, 1.)), m); gl_Position = projectionMatrix * m;
      }` })); stone.frustumCulled = false; head.add(stone);

    // Inside his mouth: a row of teeth and a tongue. They show only between the lips, so they are cut to the gap.
    const inner = [], kind = []; for (let i = 0; i < 3000; i++) { const a = rnd(i, .754877) * 2 - 1, b = rnd(i, .56984); if (i < 1500) { const sizes = [0, 12.4, 22, 33, 43, 52], x = Math.abs(a) * 50, k = sizes.findIndex((s, j) => x < sizes[j + 1]), mid = (sizes[k] + sizes[k + 1]) / 2, u = Math.abs(x - mid) / (sizes[k + 1] - sizes[k]) * 2, tall = [15.5, 13.4, 15, 12.5, 11.5][k] * (1 - .20 * u * u * u); inner.push(-2 + a * 50, 8 - b * tall, 206 - a * a * 34); kind.push(0, (1 - .75 * Math.pow(u, 5)) * (1 - .55 * Math.abs(a)) * (.62 + .38 * b)); } else { inner.push(-2 + a * 34 * Math.sqrt(1 - .55 * b * b), 0, 170 + b * 38); kind.push(1, b); } }
    const ig = new T.BufferGeometry(); ig.setAttribute('position', new T.Float32BufferAttribute(inner, 3)); ig.setAttribute('q', new T.Float32BufferAttribute(kind, 2));
    const within = new T.Points(ig, new T.ShaderMaterial({ uniforms: u, transparent: true, depthWrite: false, fragmentShader: D.FRAG, vertexShader: D.HEAD + `uniform float jaw, wide, pout, press, bite, tongue; attribute vec2 q; varying vec3 c; varying float a; void main() { vec3 p = position; float x = p.x + 2., line = -61. - 9. * (x / 45.) * (x / 45.), top = line + jaw * 5. + wide * 4., low = line - jaw * 45. - wide * 4. + bite * 7., side = 44. * (1. + wide * .36 - pout * .34), arch = sqrt(max(0., 1. - x * x / (side * side)));
      if (q.x < .5) p.y += line; else { float tip = q.y * q.y; p.y = mix(low + min(12., (top - low) * .30) * (.5 + .5 * q.y), top - 9., tongue * tip) - abs(x) * .10; p.z += tongue * (1. - tongue) * tip * 60.; }
      float mid = (top + low) * .5, half_ = (top - low) * .5 * arch; a = smoothstep(half_ + .5, half_ - 2.5, abs(p.y - mid)) * step(2.5, top - low) * smoothstep(.9, 1., gather); vec4 m = modelViewMatrix * vec4(p, 1.); a *= smoothstep(.2, .6, normalize(normalMatrix * vec3(0., 0., 1.)).z); c = q.x < .5 ? mix(vec3(.20, .30, .72), vec3(.80, .87, 1.), q.y) : mix(vec3(.24, .33, .74), vec3(.52, .61, .94), q.y * (.5 + .5 * tongue)); gl_PointSize = dotSize(q.x < .5 ? 1.75 : 2.3, m); gl_Position = projectionMatrix * m; }` })); within.frustumCulled = false; head.add(within);

    // His gaze: a ring of light in each eye, on the surface that the dots there already have.
    const all = stone.geometry.attributes.position, depth = [[-72, 86], [76, 90]].map(([x, y]) => { let s = 0, n = 0; for (let i = 0; i < all.count; i++) if (all.getZ(i) > 90 && Math.hypot(all.getX(i) - x, all.getY(i) - y) < 14) { s += all.getZ(i); n++; } return n ? s / n : 200; });
    const eyes = [], which = []; [[-72, 86], [76, 90]].forEach(([x, y], e) => { for (let i = 0; i < 120; i++) { const a = i * 2.399963, r = i < 78 ? 9.2 + rnd(i, .7548) * 3.2 : i < 100 ? 4.8 : Math.sqrt(rnd(i, .57)) * 2.6; eyes.push(x + Math.cos(a) * r, y + Math.sin(a) * r, depth[e] + 6); which.push(e, i < 78 ? 1 : i < 100 ? .35 : 1.2); } });
    const eg = new T.BufferGeometry(); eg.setAttribute('position', new T.Float32BufferAttribute(eyes, 3)); eg.setAttribute('e', new T.Float32BufferAttribute(which, 2)); const gaze = { value: new T.Vector2() };
    const lights = new T.Points(eg, new T.ShaderMaterial({ uniforms: { ...u, gaze }, transparent: true, depthWrite: false, fragmentShader: D.FRAG, vertexShader: D.HEAD + `uniform float lid; uniform vec2 gaze; attribute vec2 e; varying vec3 c; varying float a; void main() { vec3 p = position; p.xy += gaze * vec2(13., 5.5); p.z -= dot(gaze, gaze) * 3.; float y = p.y - (e.x < .5 ? 86. : 90.), x = p.x - (e.x < .5 ? -72. : 76.), arch = sqrt(max(0., 1. - x * x / 1764.)); a = e.y * smoothstep(.85, 1., gather) * smoothstep(-1.5, 1.5, (12.5 - 25. * lid) * arch - y) * smoothstep(-1.5, 1.5, y + 13. * arch); vec4 m = modelViewMatrix * vec4(p, 1.); a *= smoothstep(.15, .5, normalize(normalMatrix * vec3(0., 0., 1.)).z); c = mix(vec3(1., .70, .46), mix(tint, vec3(1.), .25), amount) * (1. + .3 * level); gl_PointSize = dotSize(3.1, m); gl_Position = projectionMatrix * m; }` })); lights.frustumCulled = false; head.add(lights);

    // Words as dots that leave his mouth, and dust that falls from his beard.
    const DUST = small ? 1500 : 2400, dust = new T.BufferGeometry(), di = new Float32Array(DUST * 3); for (let i = 0; i < DUST * 3; i++) di[i] = rnd(i, [.754877, .56984, .324718][i % 3]); dust.setAttribute('position', new T.BufferAttribute(new Float32Array(DUST * 3), 3)); dust.setAttribute('id', new T.BufferAttribute(di, 3));
    const air = new T.Points(dust, new T.ShaderMaterial({ uniforms: u, transparent: true, depthWrite: false, fragmentShader: D.FRAG, vertexShader: D.HEAD + `attribute vec3 id; varying vec3 c; varying float a; void main() { float talk = step(id.z, .62), k = fract(t * (talk > .5 ? .42 : .07) + id.x); float ang = id.y * 6.283; vec3 word = vec3(-2., -72., 240.) + vec3(cos(ang) * (20. + k * 330.), sin(ang) * (8. + k * 220.) - k * 40., k * 190. * (1. - k) + sin(ang * 3. + t) * 22. * k), fall = vec3((fract(id.x * 7.13 + id.y * 3.7) - .5) * 300. * (1. + k * .8) + sin(t + id.y * 30.) * 14., -300. - k * 230. + 40. * fract(id.y * 11.3), 120. + (fract(id.y * 5.9) - .5) * 220.); vec3 p = mix(fall, word, talk); vec4 m = modelViewMatrix * vec4(p, 1.); a = talk > .5 ? w.w * level * (1. - k) * smoothstep(0., .1, k) * .95 : (1. - k) * smoothstep(0., .1, k) * .5; a *= smoothstep(.9, 1., gather); c = mix(vec3(.72, .83, 1.), tint, talk * .85); gl_PointSize = dotSize(talk > .5 ? 2.2 + 2.2 * id.y : 2.3, m); gl_Position = projectionMatrix * m; }` })); air.frustumCulled = false; head.add(air);

    // The five solids that carry his name, drawn in dots.
    const solids = [new T.TetrahedronGeometry(1), new T.BoxGeometry(1.16, 1.16, 1.16), new T.OctahedronGeometry(1), new T.DodecahedronGeometry(1), new T.IcosahedronGeometry(1)].map((g) => { const e = new T.EdgesGeometry(g).attributes.position, p = []; for (let i = 0; i < e.count; i += 2) for (let j = 0; j <= 15; j++) { const k = j / 15; p.push(e.getX(i) * (1 - k) + e.getX(i + 1) * k, e.getY(i) * (1 - k) + e.getY(i + 1) * k, e.getZ(i) * (1 - k) + e.getZ(i + 1) * k); } const o = new T.Points(new T.BufferGeometry().setAttribute('position', new T.Float32BufferAttribute(p, 3)), new T.ShaderMaterial({ uniforms: u, transparent: true, depthWrite: false, fragmentShader: D.FRAG, vertexShader: D.HEAD + 'varying vec3 c; varying float a; void main() { vec4 m = modelViewMatrix * vec4(position, 1.), o = modelViewMatrix[3]; a = (.42 + .58 * max(w.y, w.z)) * smoothstep(-.9, .7, (m.z - o.z) / length(modelViewMatrix[0].xyz)) * smoothstep(.7, 1., gather); c = mix(vec3(.86, .92, 1.), tint, amount * .7); gl_PointSize = max(1.6, .030 * length(modelViewMatrix[0].xyz) / (pixel * -m.z) * ratio); gl_Position = projectionMatrix * m; }' })); head.add(o); return o; });

    const tints = ['#ffd9c0', '#58f2d4', '#c9a2ff', '#ffe066', '#ffa36f'].map((c) => new T.Color(c)), n = { wide: 0, press: 0, bite: 0, tongue: 0, jaw: 0, pout: 0, smile: 0, brow: 0, frown: 0, lid: 0, yaw: 0, pitch: 0, roll: 0, gx: 0, gy: 0 }, k = { ...n }; let next = 2.4, blink = 1, ring = 0, made = 0;
    return {
      group, size: 4.15, pixel: u.pixel,
      move(dt, now, feel, fresh) {
        const [idle, hear, think, search, speak] = feel.w, L = feel.level, held = feel.poke[2]; if (fresh) made = 0; made = Math.min(1, made + dt * .55); stone.geometry.setDrawRange(0, Math.floor(all.count * feel.quality)); u.gather.value = made; u.t.value = now; u.level.value = L; u.w.value.set(hear, think, search, speak);
        next -= dt; if (next < 0) { next = 1.9 + Math.abs(Math.sin(now * 7.7)) * 3.4; blink = 0; } blink = Math.min(1, blink + dt * 5.4); const shut = Math.sin(Math.PI * blink);
        const say = feel.mouth; k.jaw = speak * say[0] * .92 + hear * .03; k.wide = speak * say[1]; k.pout = speak * say[2] + think * .18; k.press = speak * say[3]; k.bite = speak * say[4]; k.tongue = speak * say[5]; k.smile = idle * .10 + hear * .42 + speak * .06 - think * .25; k.brow = hear * (.85 + .2 * Math.sin(now * 1.1)) + speak * (.25 + .75 * Math.sin(now * 1.3) * Math.sin(now * .47)) + search * .5 - think * .15; k.frown = think + search * .3 + speak * .3 * Math.max(0, Math.sin(now * .8)); k.lid = think * .52 + idle * .05 - hear * .05;
        k.yaw = Math.sin(now * .43) * .16 * idle + hear * .14 - think * .30 + search * Math.sin(now * 1.25) * .50 + speak * Math.sin(now * .9) * .17 + held * feel.gaze[0] * .42; k.pitch = -Math.sin(now * .6) * .025 + hear * .07 + think * .12 + speak * (Math.sin(now * 2.3) * .045 + L * .055) - held * feel.gaze[1] * .28; k.roll = hear * -.13 + think * .08 + speak * Math.sin(now * 1.1) * .035;
        k.gx = held * feel.gaze[0] + (1 - held) * (think * .7 + search * Math.sin(now * 1.25 + .8) + idle * Math.sin(now * .7) * .35); k.gy = held * feel.gaze[1] + (1 - held) * think * .9;
        for (const x in k) n[x] += (k[x] - n[x]) * (1 - Math.exp(-dt * ('jaw pout wide press bite tongue'.includes(x) ? 42 : x[0] === 'g' ? 10 : 5))); for (const x of ['jaw', 'pout', 'smile', 'brow', 'frown', 'wide', 'press', 'bite', 'tongue']) u[x].value = n[x]; u.lid.value = Math.max(0, n.lid + shut * (1 - n.lid)); gaze.value.set(n.gx, n.gy);
        head.rotation.set(n.pitch + feel.turn[1], n.yaw + feel.turn[0], n.roll); head.position.y = Math.sin(now * .8) * .05; u.poke.value.set(feel.poke[0] * 100, feel.poke[1] * 100, held * .9); u.beam.value = search > .03 ? 430 - (now * 330 % 1050) : 9999;
        const c = u.tint.value; c.setRGB(0, 0, 0); feel.w.forEach((w, i) => { c.r += tints[i].r * w; c.g += tints[i].g * w; c.b += tints[i].b * w; }); u.amount.value = 1 - idle;
        ring += dt * (.12 + think * .8 + search * .4); solids.forEach((o, i) => { const a = ring + i * 1.25664, r = 400 + 40 * think, s = 34 + think * 26 + search * 10; o.position.set(Math.sin(a) * r, 190 + Math.sin(a * 2 + i) * (40 + 90 * think) - 60 * think, Math.cos(a) * r * .92); o.rotation.set(now * .5 + i, now * .7 + i * 2, 0); o.scale.setScalar(s); });
      },
    };
  },
});
