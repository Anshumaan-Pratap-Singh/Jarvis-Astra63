// Mouths for the Vedas that Brahma recites to himself while he thinks. What he says aloud is timed by the app, which listens to the voice.
// MOUTH.plan lays out the shape of the mouth for every sound of a verse; MOUTH.at gives the shape at any moment.
// A shape is [jaw, wide, round, press, bite, tongue]: EE is wide, OO is round, M, B and P press the lips, F and V bite the lower lip, L lifts the tongue.
window.MOUTH = (() => {
  const S = {
    AA: [.90, .12, 0, 0, 0, 0, 160], AE: [.66, .48, 0, 0, 0, 0, 140], EH: [.44, .52, 0, 0, 0, .05, 120], EE: [.26, 1, 0, 0, 0, .12, 165], IH: [.26, .62, 0, 0, 0, .10, 95], OH: [.56, 0, .70, 0, 0, 0, 160], OO: [.20, 0, 1, 0, 0, 0, 165], UH: [.42, .10, .10, 0, 0, 0, 95],
    M: [0, .02, .04, 1, 0, 0, 90], F: [.10, .20, 0, 0, 1, 0, 90], TH: [.30, .20, 0, 0, 0, .55, 95], CH: [.16, 0, .60, 0, 0, .15, 95], R: [.20, 0, .45, 0, 0, .20, 80], L: [.48, .28, 0, 0, 0, 1, 115], T: [.24, .34, 0, 0, 0, .92, 70], S: [.10, .50, 0, 0, 0, .20, 85], K: [.24, .16, 0, 0, 0, 0, 65], W: [.12, 0, 1, 0, 0, 0, 90], rest: [0, 0, 0, 0, 0, 0, 0],
  };
  // Sanskrit is written as it sounds, so its letters are enough.
  const VOWELS = { a: 'UH', 'a:': 'AA', i: 'IH', 'i:': 'EE', u: 'OO', 'u:': 'OO', e: 'EH EE', o: 'OH', ai: 'AA EE', au: 'AA OO' };
  const sounds = (word) => [...word.normalize('NFD').toLowerCase().replace(/[^a-z\u0304]/g, '').replace(/\u0304/g, ':').matchAll(/ai|au|[aeiou]:?|[^aeiou:]h?/g)].flatMap(([c]) => {
    if (VOWELS[c]) return VOWELS[c].split(' '); const k = c[0]; return [/[mbp]/.test(k) ? 'M' : k === 'v' ? 'F' : k === 'l' ? 'L' : k === 'r' ? 'R' : /[cj]/.test(k) ? 'CH' : k === 's' ? 'S' : k === 'y' ? 'IH' : /[tdn]/.test(k) ? 'T' : 'K'];
  });
  function plan(text, pace = 1) {
    const cues = [{ t: 0, s: S.rest }], words = []; let t = .06; for (const word of text.split(/\s+/).filter(Boolean)) { words.push({ t, word }); let last = ''; for (const n of sounds(word)) { if (n === last) continue; last = n; const d = S[n][6] / 1000 * pace; cues.push({ t: t + d * .5, s: S[n] }); t += d; } const gap = /[.?!:)]$/.test(word) ? .34 : /[,;]$/.test(word) ? .20 : .045; if (gap > .1) { cues.push({ t: t + .09, s: S.rest }, { t: t + gap - .05, s: S.rest }); } t += gap * pace; }
    cues.push({ t: t + .12, s: S.rest }); return { cues, words, end: t + .15 };
  }
  // Lips start each sound a little early, as real ones do, and always reach a full close on M, B and P.
  function at(p, time, out = [0, 0, 0, 0, 0, 0]) { const c = p.cues; time += .035; let i = p.i || 0; if (!c[i] || c[i].t > time) i = 0; while (i < c.length - 2 && c[i + 1].t <= time) i++; p.i = i; const a = c[i], b = c[i + 1] || a, k = Math.max(0, Math.min(1, (time - a.t) / Math.max(.02, b.t - a.t))), e = k * k * (3 - 2 * k); for (let n = 0; n < 6; n++) out[n] = a.s[n] + (b.s[n] - a.s[n]) * e; return out; }
  return { plan, at, sounds };
})();
