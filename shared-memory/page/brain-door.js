// The way in at the address that lasts: a key that this browser keeps, and then six digits from an authenticator app. A new
// device gets the key from one that has it, by a QR code.
{
  const KEPT = 'jarvis-brain-key', EVERY_MS = 60_000, isKey = (text) => /^[\w-]{43}$/.test(text ?? '');
  const lasting = window.parent === window && location.pathname.replace(/\/$/, '') === '/brain';
  const stored = { get: () => { try { return localStorage.getItem(KEPT); } catch { return null; } }, /** Whether the browser keeps it. If it doesn't, the key has to stay in the address. */
    set: (key) => { try { if (key) localStorage.setItem(KEPT, key); else localStorage.removeItem(KEPT); return true; } catch { return false; } } };
  const el = (name, more = {}, ...inside) => { const made = document.createElement(name); for (const [key, value] of Object.entries(more)) if (key.startsWith('on')) made[key] = value; else made.setAttribute(key, value); made.append(...inside); return made; };
  /** The owner wants to be asked for a code each time that the page is opened, so the pass that a code gives is only ever here, and after a while out of sight it goes too. */
  const AWAY_MS = 5 * 60_000; let guest, meeting = 0, key, mark, pass, left, used = 0;

  async function knock(sent) {
    const reply = await fetch('/brain', { method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + key, ...(pass && { 'X-Pass': pass }) }, body: JSON.stringify(sent) });
    if (reply.status === 401) return { state: 'gone' };
    const told = await reply.json(); if (told.pass) pass = told.pass;
    if (!reply.ok) throw new Error(told.error ?? 'Something went wrong.');
    return told;
  }

  const gate = el('section', { id: 'gate', 'aria-live': 'polite' });
  const cover = (...inside) => { gate.replaceChildren(el('div', { class: 'enter' }, ...inside)); if (!gate.isConnected) document.body.append(gate); gate.querySelector('input')?.focus(); };
  const uncover = () => gate.remove();
  const note = (words = '') => el('p', { class: 'say', role: 'alert' }, words);
  const button = (words, onclick, kind = 'solid') => el('button', { class: kind, type: 'button', onclick }, words);
  const link = () => `${location.origin}/brain#${key}`;
  const copying = () => { const made = button('Copy my link', async () => { try { await navigator.clipboard.writeText(link()); made.textContent = 'Copied'; } catch { made.replaceWith(el('code', {}, link())); } }, 'plain'); return made; };

  /** The same link for the camera of another phone or tablet, so that nobody has to send it anywhere. */
  const scanning = () => { const made = button('Show it as a QR code', async () => {
    made.disabled = true;
    try {
      const answer = await knock({ do: 'link' });
      if (answer.state !== 'in') return void meet(answer);
      made.replaceWith(el('p', { class: 'small' }, 'Point the camera of your other phone at this. Don’t let anyone else photograph it.'), qr(answer, 'QR code with your link'));
    } catch { made.disabled = false; made.textContent = 'That didn’t work. Try again'; }
  }, 'plain'); return made; };

  /** Six digits. They are sent as soon as the last one is there. */
  function digits(send, told) {
    let busy = false;
    const field = el('input', { id: 'digits', inputmode: 'numeric', autocomplete: 'one-time-code', maxlength: 7, placeholder: '000000', 'aria-label': 'The 6-digit code' });
    const say = note(told), boxes = Array.from({ length: 6 }, () => el('span', { 'aria-hidden': 'true' }));
    const paint = () => { const typed = field.value.replace(/\D/g, ''); boxes.forEach((box, at) => { box.textContent = typed[at] ?? ''; box.classList.toggle('at', at === Math.min(5, typed.length)); }); };
    const go = async () => {
      const code = field.value.replace(/\D/g, ''); if (code.length !== 6 || busy) return;
      busy = true; field.disabled = true; say.textContent = 'Checking…';
      try { const answer = await send(code); if (answer) say.textContent = answer; } catch { say.textContent = 'I can’t reach the server. Try again in a moment.'; }
      busy = false; field.disabled = false; field.value = ''; paint(); if (field.isConnected) field.focus();
    };
    field.oninput = () => { paint(); go(); }; paint();
    return [el('label', { class: 'digits' }, ...boxes, field), say];
  }

  const untilWords = (shut) => `Too many wrong codes. Try again after ${new Date(shut).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}${new Date(shut).toDateString() === new Date().toDateString() ? '' : ' tomorrow'}.`;

  // ---- A new device ----

  /*
   * The new device makes a pair of keys and shows the public one as a QR code. The one that scans it locks the key to this
   * page so that only the new device can open it, and the server passes that on without being able to read it.
   */
  const POINT = /^B[A-P][\w-]{85}$/, CURVE = { name: 'ECDH', namedCurve: 'P-256' }, FETCH_MS = 2_000, MEET_MS = 10 * 60_000;
  const toText = (bytes) => btoa(String.fromCharCode(...new Uint8Array(bytes))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  const toBytes = (text) => Uint8Array.from(atob(text.replace(/-/g, '+').replace(/_/g, '/')), (letter) => letter.charCodeAt(0));
  const makePair = () => crypto.subtle.generateKey(CURVE, false, ['deriveBits']);
  const pointOf = async (pair) => toText(await crypto.subtle.exportKey('raw', pair.publicKey));
  /** What both can work out, and nobody who only sees the two public keys. */
  async function lockFor(pair, theirs, from, to) {
    const other = await crypto.subtle.importKey('raw', toBytes(theirs), CURVE, false, []);
    const shared = await crypto.subtle.importKey('raw', await crypto.subtle.deriveBits({ name: 'ECDH', public: other }, pair.privateKey, 256), 'HKDF', false, ['deriveKey']);
    return crypto.subtle.deriveKey({ name: 'HKDF', hash: 'SHA-256', salt: new Uint8Array(), info: new TextEncoder().encode(`jarvis brain: new device ${from} ${to}`) }, shared, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
  }
  async function lockedFor(to, words) {
    const pair = await makePair(), from = await pointOf(pair), once = crypto.getRandomValues(new Uint8Array(12));
    const box = await crypto.subtle.encrypt({ name: 'AES-GCM', iv: once }, await lockFor(pair, to, from, to), new TextEncoder().encode(words));
    return from + toText(once) + toText(box);
  }
  async function openedFrom(pair, to, box) {
    const from = box.slice(0, 87);
    return new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: toBytes(box.slice(87, 103)) }, await lockFor(pair, from, from, to), toBytes(box.slice(103))));
  }
  /** Four digits that both devices show, so that the owner sees that they mean each other. */
  const numberOf = async (point) => String(new DataView(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(point))).getUint32(0) % 10_000).padStart(4, '0');
  const ask = async (sent) => { const reply = await fetch('/brain', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(sent) }); if (!reply.ok) throw new Error('No answer'); return reply.json(); };

  async function meetAnother(told = '') {
    const mine = ++meeting, first = () => button('This is my first device', () => askKey(), 'small');
    try {
      const pair = await makePair(), to = await pointOf(pair), picture = await ask({ do: 'meet', to }), until = Date.now() + MEET_MS;
      const number = await numberOf(to); if (mine !== meeting) return;
      const say = note(told);
      cover(el('h1', {}, 'Connect this device'), el('p', {}, 'Take a phone where your brain opens already, point its camera at this, and tap the link that appears.'), qr(picture, 'QR code for connecting this device'),
        el('p', {}, 'Your phone should show ', el('b', { class: 'number' }, number)), say, first());
      const look = async () => {
        if (mine !== meeting) return;
        if (Date.now() > until) return cover(el('h1', {}, 'Connect this device'), el('p', {}, 'That took a while, so the QR code has ended.'), button('Show a new one', () => meetAnother()), first());
        if (!document.hidden) try {
          const { box } = await ask({ do: 'fetch', to });
          if (mine !== meeting) return;
          if (box) {
            const found = await openedFrom(pair, to, box).catch(() => null);
            if (isKey(found)) { meeting++; return void await begin(found, 'This device is connected. Type the next 6 digits from your authenticator app. Each code works once.'); }
            return void meetAnother('That didn’t work. Scan this new code.');
          }
        } catch { /* The next time, then. */ }
        setTimeout(look, FETCH_MS);
      };
      setTimeout(look, FETCH_MS);
    } catch { if (mine === meeting) cover(el('h1', {}, 'Your brain'), el('p', {}, 'I can’t reach the server.'), button('Try again', () => meetAnother()), first()); }
  }

  /** The owner has scanned the code of a new device with this one, and has given a code here. */
  async function letIn() {
    const to = guest, say = note(), number = await numberOf(to);
    const no = () => { guest = undefined; enter(); };
    const yes = button('Yes, connect it', async () => {
      yes.disabled = true; say.textContent = 'Connecting…';
      try {
        const answer = await knock({ do: 'hand', to, box: await lockedFor(to, key) });
        if (answer.state !== 'in') return void meet(answer);
        guest = undefined;
        cover(el('h1', {}, 'It’s connected'), el('p', {}, 'Go on at your other device. It asks for a code, and takes the next one that your authenticator app shows.'), button('Open my brain here', enter, 'plain'));
      } catch { yes.disabled = false; say.textContent = 'That didn’t work. Scan the code again.'; }
    });
    cover(el('h1', {}, 'Connect a new device?'), el('p', {}, 'It has to be yours, in front of you, and show this number:'), el('b', { class: 'number big' }, number),
      el('p', { class: 'small' }, 'Did somebody send you this code or link? Then press No. The device could open your brain together with a code from your authenticator app.'), yes, button('No', no, 'plain'), say);
  }

  function askKey(told = '') {
    meeting++;
    const field = el('input', { id: 'key', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', placeholder: 'Key from Jarvis', 'aria-label': 'Key from Jarvis' }), say = note(told);
    const go = () => { const found = /(?:^|#)([\w-]{43})$/.exec(field.value.trim())?.[1]; if (found) begin(found); else say.textContent = 'That isn’t a whole key. Copy it again in Jarvis.'; };
    field.onkeydown = (e) => { if (e.key === 'Enter') go(); };
    cover(el('h1', {}, 'Your first device'), el('p', {}, 'Paste the key that Jarvis made for this page. This browser then remembers it, and only asks for a code.'), field, button('Continue', go), say,
      el('p', { class: 'small' }, 'No key yet? In Jarvis’s settings, open “Other AIs”, type the name “Brain page”, choose “Only read” and press “Make a key”.'),
      guest ? el('p', { class: 'small' }, 'To connect the device whose code you scanned, use a phone where your brain opens already.') : button('My brain opens on another device already', () => meetAnother(), 'small'));
  }

  /** A QR code, from what the server made of it. */
  function qr({ size, path }, label) {
    const NS = 'http://www.w3.org/2000/svg', picture = document.createElementNS(NS, 'svg'), squares = document.createElementNS(NS, 'path');
    picture.setAttribute('viewBox', `-3 -3 ${size + 6} ${size + 6}`); picture.setAttribute('role', 'img'); picture.setAttribute('aria-label', label); squares.setAttribute('d', path); picture.append(squares); picture.setAttribute('class', 'qr');
    return picture;
  }

  function setUp({ secret, uri, size, path }) {
    const send = async (code) => {
      const answer = await knock({ do: 'protect', secret, code });
      if (answer.wrong) return 'That code isn’t right. Wait for the next one, and check that your phone sets its time by itself.';
      if (answer.state !== 'in') return meet(answer);
      cover(el('h1', {}, 'That’s it'), el('p', {}, 'In this browser, the address of this page and a code are enough from now on. For another device, open the same address there, and scan the QR code that it shows with this one.'), button('Open my brain', enter), copying());
    };
    cover(el('h1', {}, 'Lock it with a code'), el('p', {}, 'Scan this with Google Authenticator, then type the 6 digits that it shows.'), qr({ size, path }, 'QR code for your authenticator app'),
      el('p', { class: 'small' }, 'On this phone? ', el('a', { href: uri }, 'Open your authenticator app'), ', or type this key into it: ', el('code', {}, secret.match(/.{4}/g).join(' '))), ...digits(send));
  }

  function askCode({ shut } = {}, words = 'Type the 6 digits from your authenticator app.') {
    const send = async (code) => {
      const answer = await knock({ do: 'enter', code });
      if (answer.state === 'gone') return meet(answer);
      if (answer.shut) return untilWords(answer.shut);
      if (answer.wrong) return 'That code isn’t right. Each code works once, so wait for the next one.';
      if (answer.missed) return void cover(el('h1', {}, 'Was that you?'), el('p', {}, `Since you last signed in, ${answer.missed === 1 ? 'one wrong code was' : answer.missed + ' wrong codes were'} entered here. If that wasn’t you, somebody has your link. Cancel its key in Jarvis and make a new one.`), button('Open my brain', enter));
      return void await enter();
    };
    cover(el('h1', {}, 'Your brain'), el('p', {}, words), ...digits(send, shut ? untilWords(shut) : ''), button('Connect this device anew', forget, 'small'));
  }

  function forget() { stored.set(null); history.replaceState(null, '', '/brain'); without(); }
  /** What a browser without a key shows. */
  const without = (told) => guest ? askKey(told || 'This phone isn’t connected yet.') : meetAnother(told);

  /** Shows what the server's answer calls for. */
  function meet(answer, words) {
    if (answer.state === 'in') return enter();
    if (answer.state === 'code') return askCode(answer, words);
    if (answer.state === 'new') return setUp(answer);
    if (answer.state === 'waiting') return cover(el('h1', {}, 'Nearly there'), el('p', {}, 'Open Jarvis on your phone once, wait a few seconds, and then go on here.'), button('Try again', () => begin(key)));
    stored.set(null); history.replaceState(null, '', '/brain');
    if (answer.state === 'taken') askKey('An AI already uses that key. Make a new one in Jarvis, only for this page.');
    else without('This device isn’t connected any more.');
  }

  async function begin(with_, words) {
    key = with_;
    try {
      const answer = await knock({ do: 'look' });
      if (answer.state !== 'gone' && answer.state !== 'taken') history.replaceState(null, '', stored.set(key) ? '/brain' : '/brain#' + key);
      await meet(answer, words);
    } catch { cover(el('h1', {}, 'Your brain'), el('p', {}, 'I can’t reach the server.'), button('Try again', () => begin(key, words))); }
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
    mark = undefined; if (guest) return letIn();
    try {
      const all = await brain(); if (!all) return;
      uncover();
      await HOST.result({ structuredContent: { brain: all } });
    } catch (problem) { cover(el('h1', {}, 'Your brain'), el('p', {}, problem.message), button('Try again', enter)); }
  }

  /** Shuts the page. What was on it goes as well, so that nobody finds it there. */
  function shut() { pass = mark = undefined; location.reload(); }
  /** Whoever comes back after a while has to give a code again, unless files are on their way. What is being written stays there under the question. */
  function seen() {
    if (document.hidden) { left = Date.now(); return; }
    if (pass && left && Date.now() - left > AWAY_MS && Date.now() - used > 60_000) {
      left = pass = undefined;
      return document.querySelector('#sheet form, .ask form') ? askCode() : shut();
    }
    left = undefined; renew();
  }

  /** Asks whether anything is new, for as long as somebody can see the page. */
  async function renew() {
    if (document.hidden || mark === undefined || gate.isConnected) return;
    try { const all = await brain(); if (all) await HOST.fresh(all); } catch { /* The next time, then. */ }
  }

  window.DOOR = lasting ? {
    async start() {
      const linked = location.hash.slice(1), scanned = /^new\.(.*)$/.exec(linked)?.[1]; if (POINT.test(scanned ?? '')) guest = scanned;
      const known = isKey(linked) ? linked : stored.get();
      setInterval(renew, EVERY_MS); document.addEventListener('visibilitychange', seen); addEventListener('pageshow', (e) => { if (e.persisted) shut(); }); addEventListener('hashchange', () => location.reload());
      if (isKey(known)) await begin(known); else without(linked && !guest ? 'That link isn’t complete.' : '');
    },
    async tool(name, given) {
      const answer = await knock({ do: 'ask', name, given });
      if (answer.state !== 'in') { mark = undefined; meet(answer); throw new Error('Sign in again.'); }
      return answer.result;
    },
    /** Does something with the owner's files, see lib/files.js. */
    async file(what) {
      used = Date.now();
      const answer = await knock({ do: 'file', file: what });
      if (answer.state !== 'in') { mark = undefined; meet(answer); throw new Error('Sign in again.'); }
      return answer.result;
    },
    /** Does something that only the owner can do, see lib/control.js. */
    async control(name, given) {
      const answer = await knock({ do: 'control', name, given });
      if (answer.state !== 'in') { mark = undefined; meet(answer); throw new Error('Sign in again.'); }
      return answer.result;
    },
    renew,
    /** Goes on with a new link, once the old one is worth nothing. */
    moved(next) { key = next; if (!stored.set(key)) history.replaceState(null, '', '/brain#' + key); DOOR.mine('Now connect your other devices again'); },
    /** The owner's link, which the address bar doesn't show, and the way out. The browser keeps the key, so coming back takes only a code. */
    mine(title) {
      cover(el('h1', {}, typeof title === 'string' ? title : 'Another device'), el('p', {}, 'Open ', el('b', {}, location.host), ' there. It shows a QR code. Point the camera of this phone at it and tap the link that appears.'),
        el('p', { class: 'small' }, 'If that device has a camera and this one hasn’t, show your link as a QR code here instead. The link opens your brain together with a code from your authenticator app, so don’t give it to anyone.'), scanning(), copying(), button('Back to my brain', uncover, 'plain'), button('Lock this page', shut, 'small'));
    },
  } : null;
}
