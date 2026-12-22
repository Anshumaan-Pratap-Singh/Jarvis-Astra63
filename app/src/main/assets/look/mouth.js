// Words to mouths. MOUTH.plan reads a line of text and lays out the shape of the mouth for every sound; MOUTH.at gives the shape at any moment.
// A shape is [jaw, wide, round, press, bite, tongue]: EE is wide, OO is round, M, B and P press the lips, F and V bite the lower lip, L lifts the tongue.
window.MOUTH = (() => {
  const S = {
    AA: [.90, .12, 0, 0, 0, 0, 160], AE: [.66, .48, 0, 0, 0, 0, 140], EH: [.44, .52, 0, 0, 0, .05, 120], EE: [.26, 1, 0, 0, 0, .12, 165], IH: [.26, .62, 0, 0, 0, .10, 95], OH: [.56, 0, .70, 0, 0, 0, 160], OO: [.20, 0, 1, 0, 0, 0, 165], UH: [.42, .10, .10, 0, 0, 0, 95],
    M: [0, .02, .04, 1, 0, 0, 90], F: [.10, .20, 0, 0, 1, 0, 90], TH: [.30, .20, 0, 0, 0, .55, 95], CH: [.16, 0, .60, 0, 0, .15, 95], R: [.20, 0, .45, 0, 0, .20, 80], L: [.48, .28, 0, 0, 0, 1, 115], T: [.24, .34, 0, 0, 0, .92, 70], S: [.10, .50, 0, 0, 0, .20, 85], K: [.24, .16, 0, 0, 0, 0, 65], W: [.12, 0, 1, 0, 0, 0, 90], rest: [0, 0, 0, 0, 0, 0, 0],
  };
  // Spelling to sounds: the first rule that fits wins. It is a sketch of English, good enough to read lips by.
  const RULES = [
    [/^tion/, 'CH UH T'], [/^sion/, 'CH UH T'], [/^eigh/, 'EH EE'], [/^ough/, 'OH'], [/^augh/, 'OH'], [/^igh/, 'AA EE'], [/^tch/, 'CH'], [/^th/, 'TH'], [/^(sh|ch|j)/, 'CH'], [/^ph/, 'F'], [/^wh/, 'W'], [/^wr/, 'R'], [/^kn/, 'T'], [/^qu/, 'K W'], [/^ng/, 'K'], [/^ck/, 'K'], [/^g(?=[eiy])/, 'CH'], [/^gh/, ''],
    [/^(ee|ea|ie(?=.))/, 'EE'], [/^(oo|ew|ue(?=$)|ui)/, 'OO'], [/^(ou|ow)/, 'AA OO'], [/^(oi|oy)/, 'OH EE'], [/^(ai|ay|ei|ey(?=.))/, 'EH EE'], [/^ey$/, 'EE'], [/^(au|aw)/, 'OH'], [/^al(?=[kl])/, 'OH'], [/^oa/, 'OH OO'], [/^ove$/, 'OO F'], [/^ie$/, 'AA EE'],
    [/^a(?=[^aeiouwxyr]e(s|d)?$)/, 'EH EE'], [/^i(?=[^aeiouwxy]e(s|d)?$)/, 'AA EE'], [/^o(?=[^aeiouwxy]e(s|d)?$)/, 'OH OO'], [/^u(?=[^aeiouwxy]e(s|d)?$)/, 'OO'], [/^e(?=[^aeiouwxy]e(s|d)?$)/, 'EE'], [/^a(?=r)/, 'AA'], [/^[eiu](?=r)/, 'UH'], [/^o(?=r)/, 'OH'],
    [/^a/, 'AE'], [/^e/, 'EH'], [/^i/, 'IH'], [/^o/, 'AA'], [/^u/, 'UH'], [/^y/, 'IH'], [/^[mbp]/, 'M'], [/^[fv]/, 'F'], [/^w/, 'W'], [/^r/, 'R'], [/^l/, 'L'], [/^[tdn]/, 'T'], [/^[szx]/, 'S'], [/^[ckghq]/, 'K'],
  ], WHOLE = { the: 'TH UH', a: 'UH', i: 'AA EE', me: 'M EE', he: 'K EE', she: 'CH EE', we: 'W EE', be: 'M EE', see: 'S EE', you: 'OO', to: 'T OO', two: 'T OO', do: 'T OO', who: 'K OO', of: 'UH F', so: 'S OH OO', no: 'T OH OO', go: 'K OH OO', by: 'M AA EE', my: 'M AA EE', why: 'W AA EE', they: 'TH EH EE', are: 'AA R', one: 'W UH T', is: 'IH S', his: 'K IH S', was: 'W AA S', what: 'W AA T', have: 'K AE F', over: 'OH OO F UH', only: 'OH OO T L EE', 'π': 'M AA EE', pi: 'M AA EE' };
  const NUMBER = ['zero', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine'];
  const sanskrit = (x) => /[\u0304\u0323\u0303\u0307\u0310]/.test(x.normalize('NFD'));
  function sounds(word, indic = sanskrit(word)) {
    const deep = word.normalize('NFD'); let w = deep.toLowerCase().replace(/\d/g, (d) => NUMBER[d]).replace(/[^a-zπ\u0304]/g, '');
    if (indic) return [...w.replace(/\u0304/g, ':').matchAll(/ai|au|[aeiou]:?|[^aeiou:]h?/g)].flatMap(([c]) => { const v = { a: 'UH', 'a:': 'AA', i: 'IH', 'i:': 'EE', u: 'OO', 'u:': 'OO', e: 'EH EE', o: 'OH', ai: 'AA EE', au: 'AA OO' }[c]; if (v) return v.split(' '); const k = c[0]; return [/[mbp]/.test(k) ? 'M' : k === 'v' ? 'F' : k === 'l' ? 'L' : k === 'r' ? 'R' : /[cj]/.test(k) ? 'CH' : k === 's' ? 'S' : k === 'y' ? 'IH' : /[tdn]/.test(k) ? 'T' : 'K']; });
    w = w.replace(/\u0304/g, ''); if (WHOLE[w]) return WHOLE[w].split(' '); const out = []; let i = 0, vowels = 0;
    while (i < w.length) { const left = w.slice(i); if (left === 'e' && vowels) break; if (left === 'y' && i > 2) { out.push('EE'); break; } if (/^(ed|es)$/.test(left) && vowels && !/[td]$/.test(w.slice(0, i))) { out.push(left === 'ed' ? 'T' : 'S'); break; } let hit = null; for (const [r, s] of RULES) { hit = r.exec(left); if (hit) { if (s) { out.push(...s.split(' ')); if (/^[aeiouy]/.test(hit[0])) vowels++; } break; } } i += hit ? hit[0].length : 1; }
    return out;
  }
  function plan(text, pace = 1) {
    const cues = [{ t: 0, s: S.rest }], words = []; let t = .06; const indic = sanskrit(text); let aside = false; for (const word of text.split(/\s+/).filter(Boolean)) { words.push({ t, word }); if (word[0] === '(') aside = true; let last = ''; for (const n of sounds(word, indic && !aside)) { if (n === last) continue; last = n; const d = S[n][6] / 1000 * pace; cues.push({ t: t + d * .5, s: S[n] }); t += d; } const gap = /[.?!:)]$/.test(word) ? .34 : /[,;]$/.test(word) ? .20 : .045; if (gap > .1) { cues.push({ t: t + .09, s: S.rest }, { t: t + gap - .05, s: S.rest }); } t += gap * pace; }
    cues.push({ t: t + .12, s: S.rest }); return { cues, words, end: t + .15 };
  }
  // Lips start each sound a little early, as real ones do, and always reach a full close on M, B and P.
  function at(p, time, out = [0, 0, 0, 0, 0, 0]) { const c = p.cues; time += .035; let i = p.i || 0; if (!c[i] || c[i].t > time) i = 0; while (i < c.length - 2 && c[i + 1].t <= time) i++; p.i = i; const a = c[i], b = c[i + 1] || a, k = Math.max(0, Math.min(1, (time - a.t) / Math.max(.02, b.t - a.t))), e = k * k * (3 - 2 * k); for (let n = 0; n < 6; n++) out[n] = a.s[n] + (b.s[n] - a.s[n]) * e; return out; }
  return { plan, at, sounds };
})();
