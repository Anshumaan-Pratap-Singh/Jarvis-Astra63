// The way in at the address that lasts: a key behind the # in the link, and then six digits from an authenticator app.
{
  const KEPT = 'jarvis-brain-key', EVERY_MS = 60_000, isKey = (text) => /^[\w-]{43}$/.test(text ?? '');
  const lasting = window.parent === window && location.pathname.replace(/\/$/, '') === '/brain';
  const stored = { get: () => { try { return localStorage.getItem(KEPT); } catch { return null; } }, set: (key) => { try { if (key) localStorage.setItem(KEPT, key); else localStorage.removeItem(KEPT); } catch { /* Then the link has to do. */ } } };
  const el = (name, more = {}, ...inside) => { const made = document.createElement(name); for (const [key, value] of Object.entries(more)) if (key.startsWith('on')) made[key] = value; else made.setAttribute(key, value); made.append(...inside); return made; };
  let key, mark;

  async function knock(sent) {
    const reply = await fetch('/brain', { method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + key }, body: JSON.stringify(sent) });
    if (reply.status === 401) return { state: 'gone' };
    const told = await reply.json();
    if (!reply.ok) throw new Error(told.error ?? 'Something went wrong.');
    return told;
  }

  const gate = el('section', { id: 'gate', 'aria-live': 'polite' });
  const cover = (...inside) => { gate.replaceChildren(el('div', {}, ...inside)); if (!gate.isConnected) document.body.append(gate); gate.querySelector('input')?.focus(); };
  const uncover = () => gate.remove();
  const note = (words = '') => el('p', { class: 'say', role: 'alert' }, words);
  const button = (words, onclick, kind = 'solid') => el('button', { class: kind, type: 'button', onclick }, words);
  const copying = (words, text) => { const made = button(words, async () => { try { await navigator.clipboard.writeText(text()); made.textContent = 'Copied'; } catch { made.textContent = 'Copy it from the address bar'; } }, 'plain'); return made; };

  /** Six digits. They are sent as soon as the last one is there. */
  function digits(send, told) {
    let busy = false;
    const field = el('input', { id: 'digits', inputmode: 'numeric', autocomplete: 'one-time-code', maxlength: 7, placeholder: '000000', 'aria-label': 'The 6-digit code' });
    const say = note(told);
    const go = async () => {
      const code = field.value.replace(/\D/g, ''); if (code.length !== 6 || busy) return;
      busy = true; field.disabled = true; say.textContent = 'Checking…';
      try { const answer = await send(code); if (answer) say.textContent = answer; } catch { say.textContent = 'I can’t reach the server. Try again in a moment.'; }
      busy = false; field.disabled = false; field.value = ''; if (field.isConnected) field.focus();
    };
    field.oninput = go;
    return [field, say];
  }

  const untilWords = (shut) => `Too many wrong codes. Try again after ${new Date(shut).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}${new Date(shut).toDateString() === new Date().toDateString() ? '' : ' tomorrow'}.`;

  function askKey(told = '') {
    const field = el('input', { id: 'key', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', placeholder: 'Key from Jarvis', 'aria-label': 'Key from Jarvis' }), say = note(told);
    const go = () => { const found = /(?:^|#)([\w-]{43})$/.exec(field.value.trim())?.[1]; if (found) begin(found); else say.textContent = 'That isn’t a whole key. Copy it again in Jarvis.'; };
    field.onkeydown = (e) => { if (e.key === 'Enter') go(); };
    cover(el('h1', {}, 'Your brain'), el('p', {}, 'Open your own link, or paste the key that Jarvis made for this page. In Jarvis’s settings, open “Other AIs”, type the name “Brain page”, choose “Only read” and press “Make a key”.'), field, button('Continue', go), say);
  }

  function setUp({ secret, uri, size, path }) {
    const NS = 'http://www.w3.org/2000/svg', picture = document.createElementNS(NS, 'svg'), squares = document.createElementNS(NS, 'path');
    picture.setAttribute('viewBox', `-3 -3 ${size + 6} ${size + 6}`); picture.setAttribute('role', 'img'); picture.setAttribute('aria-label', 'QR code for your authenticator app'); squares.setAttribute('d', path); picture.append(squares);
    const send = async (code) => {
      const answer = await knock({ do: 'protect', secret, code });
      if (answer.wrong) return 'That code isn’t right. Wait for the next one, and check that your phone sets its time by itself.';
      if (answer.state !== 'in') return meet(answer);
      cover(el('h1', {}, 'That’s your link'), el('p', {}, 'Save this page as a bookmark. To open it on another device, send yourself the link. It asks for a code there.'), copying('Copy my link', () => location.href), button('Open my brain', enter));
    };
    cover(el('h1', {}, 'Lock it with a code'), el('p', {}, 'Scan this with Google Authenticator, then type the 6 digits that it shows.'), picture,
      el('p', { class: 'small' }, 'On this phone? ', el('a', { href: uri }, 'Open your authenticator app'), ', or type this key into it: ', el('code', {}, secret.match(/.{4}/g).join(' '))), ...digits(send));
  }

  function askCode({ shut } = {}) {
    const send = async (code) => {
      const answer = await knock({ do: 'enter', code });
      if (answer.state === 'gone') return meet(answer);
      if (answer.shut) return untilWords(answer.shut);
      if (answer.wrong) return 'That code isn’t right. Each code works once, so wait for the next one.';
      if (answer.missed) return void cover(el('h1', {}, 'Was that you?'), el('p', {}, `Since you last signed in, ${answer.missed === 1 ? 'one wrong code was' : answer.missed + ' wrong codes were'} entered here. If that wasn’t you, somebody has your link. Cancel its key in Jarvis and make a new one.`), button('Open my brain', enter));
      return void await enter();
    };
    cover(el('h1', {}, 'Your brain'), el('p', {}, 'Type the 6 digits from your authenticator app.'), ...digits(send, shut ? untilWords(shut) : ''));
  }

  /** Shows what the server's answer calls for. */
  function meet(answer) {
    if (answer.state === 'in') return enter();
    if (answer.state === 'code') return askCode(answer);
    if (answer.state === 'new') return setUp(answer);
    if (answer.state === 'waiting') return cover(el('h1', {}, 'Nearly there'), el('p', {}, 'Open Jarvis on your phone once, wait a few seconds, and then go on here.'), button('Try again', () => begin(key)));
    stored.set(null); history.replaceState(null, '', '/brain');
    askKey(answer.state === 'taken' ? 'An AI already uses that key. Make a new one in Jarvis, only for this page.' : 'That key doesn’t work, or it was cancelled in Jarvis. Make a new one there.');
  }

  async function begin(with_) {
    key = with_;
    try {
      const answer = await knock({ do: 'look' });
      if (answer.state !== 'gone' && answer.state !== 'taken') { stored.set(key); history.replaceState(null, '', '/brain#' + key); }
      await meet(answer);
    } catch { cover(el('h1', {}, 'Your brain'), el('p', {}, 'I can’t reach the server.'), button('Try again', () => begin(key))); }
  }

  /** What lies behind it, or null when it is what the page has already. */
  async function brain() {
    const answer = await knock({ do: 'ask', name: 'brain_page_data', mark });
    if (answer.state !== 'in') { mark = undefined; meet(answer); return null; }
    if (answer.result?.isError) throw new Error(answer.result.content[0].text);
    mark = answer.mark;
    return answer.result?.structuredContent.brain ?? null;
  }

  async function enter() {
    mark = undefined;
    try {
      const all = await brain(); if (!all) return;
      uncover();
      await HOST.result({ structuredContent: { brain: all } });
    } catch (problem) { cover(el('h1', {}, 'Your brain'), el('p', {}, problem.message), button('Try again', enter)); }
  }

  /** Asks whether anything is new, for as long as somebody can see the page. */
  async function renew() {
    if (document.hidden || mark === undefined || gate.isConnected) return;
    try { const all = await brain(); if (all) HOST.fresh(all); } catch { /* The next time, then. */ }
  }

  window.DOOR = lasting ? {
    async start() {
      const linked = location.hash.slice(1), known = isKey(linked) ? linked : stored.get();
      setInterval(renew, EVERY_MS); addEventListener('visibilitychange', renew); addEventListener('hashchange', () => location.reload());
      if (isKey(known)) await begin(known); else askKey(linked ? 'This link isn’t complete. Copy all of it.' : '');
    },
    async tool(name, given) {
      const answer = await knock({ do: 'ask', name, given });
      if (answer.state !== 'in') { mark = undefined; meet(answer); throw new Error('Sign in again.'); }
      return answer.result;
    },
    async leave() { try { await knock({ do: 'leave' }); } finally { stored.set(null); location.replace('/brain'); } },
  } : null;
}
