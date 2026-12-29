// The way in for the owner: a key behind the # in their link, and then six digits from an authenticator app. When the page is
// opened for the first time, it makes both. A new device gets the key from one that has it, by a QR code. This is also where
// an AI sends the owner to be let in.
{
  const KEPT = 'my-brain-key', EVERY_MS = 60_000, isKey = (text) => /^[\w-]{43}$/.test(text ?? '');
  const lasting = window.parent === window && location.pathname.replace(/\/$/, '') === '/brain';
  const stored = { get: () => { try { return localStorage.getItem(KEPT); } catch { return null; } }, /** Whether the browser keeps it. If it doesn't, the key has to stay in the address. */
    set: (key) => { try { if (key) localStorage.setItem(KEPT, key); else localStorage.removeItem(KEPT); return true; } catch { return false; } } };
  const el = (name, more = {}, ...inside) => { const made = document.createElement(name); for (const [key, value] of Object.entries(more)) if (key.startsWith('on')) made[key] = value; else made.setAttribute(key, value); made.append(...inside); return made; };
  /** What an AI that sent the owner here asks for, see lib/oauth.js. */
  const wish = new URLSearchParams(location.search).has('client_id') ? Object.fromEntries(new URLSearchParams(location.search)) : null, HERE = '/brain' + (wish ? location.search : '');
  /** A code is asked for each time that the page is opened, so the pass that a code gives is only ever here, and after a while out of sight it goes too. */
  const AWAY_MS = 5 * 60_000; let guest, meeting = 0, key, mark, pass, left, used = 0, asked = wish;

  async function knock(sent) {
    const reply = await fetch('/brain', { method: 'POST', headers: { 'Content-Type': 'application/json', ...(key && { Authorization: 'Bearer ' + key }), ...(pass && { 'X-Pass': pass }) }, body: JSON.stringify(sent) });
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
  const copying = () => { const made = button('Copy my link', async () => { try { await navigator.clipboard.writeText(link()); made.textContent = 'Copied'; } catch { made.replaceWith(el('code', {}, link())); } }); return made; };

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
    return crypto.subtle.deriveKey({ name: 'HKDF', hash: 'SHA-256', salt: new Uint8Array(), info: new TextEncoder().encode(`own brain: new device ${from} ${to}`) }, shared, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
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
    const mine = ++meeting, first = () => button('Use my link instead', () => askKey(), 'small');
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

  /** One field for a key or the setup code. [send] gets what was typed, and gives what was wrong with it. */
  function asking({ label, words = 'Continue', secret }, send, told = '') {
    const field = el('input', { id: 'key', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', placeholder: label, 'aria-label': label, ...(secret && { type: 'password' }) }), say = note(told);
    const go = async () => { if (!field.value.trim()) return; say.textContent = 'Checking…'; try { say.textContent = (await send(field.value.trim())) ?? ''; } catch { say.textContent = 'I can’t reach the server. Try again in a moment.'; } };
    field.onkeydown = (e) => { if (e.key === 'Enter') go(); };
    return [field, button(words, go), say];
  }
  const wrongSetup = (answer) => (answer.shut ? untilWords(answer.shut) : 'That isn’t the setup code. In Vercel, open your project, then Settings and Environment Variables. It is the value of SETUP_CODE.');

  /** Nobody owns this brain yet. */
  function first() {
    const send = async (code) => {
      key = btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=/g, '');
      const answer = await knock({ do: 'begin', code });
      if (answer.wrong) { key = undefined; return wrongSetup(answer); }
      if (answer.state === 'new' && !stored.set(key)) history.replaceState(null, '', HERE + '#' + key);
      return void meet(answer);
    };
    cover(el('h1', {}, 'Your new brain'), el('p', {}, 'It is empty and belongs to nobody yet. Type the setup code that you made up in Vercel to make it yours.'), ...asking({ label: 'Setup code', secret: true }, send));
  }

  function askKey(told = '') {
    meeting++;
    const send = async (typed) => { const found = /(?:^|#)([\w-]{43})$/.exec(typed)?.[1]; if (!found) return 'That isn’t a whole link. Copy all of it, up to the last letter.'; await begin(found); };
    cover(el('h1', {}, 'Your brain'), el('p', {}, 'Paste your own link, which you saved when you set up this brain.'), ...asking({ label: 'Your link' }, send, told),
      guest ? el('p', { class: 'small' }, 'To connect the device whose code you scanned, use a phone where your brain opens already.') : button('Connect with a QR code instead', () => meetAnother(), 'small'));
  }

  /** The owner's link, which they must keep. Without it nobody can ever open the brain again. */
  function keep(title, go) {
    const on = button('Open my brain', go, 'plain'); on.disabled = true;
    const copy = copying(), file = button('Save it as a file', () => {
      const from = URL.createObjectURL(new Blob([`This link opens my brain, together with a code from my authenticator app.\nKeep it to yourself. Without it, nobody can open the brain again, not even me.\n\n${link()}\n`], { type: 'text/plain' }));
      const made = el('a', { href: from, download: 'my-brain-link.txt' }); document.body.append(made); made.click(); made.remove(); setTimeout(() => URL.revokeObjectURL(from), 60_000); on.disabled = false;
    });
    copy.addEventListener('click', () => { on.disabled = false; });
    cover(el('h1', {}, title), el('p', {}, 'Keep it in a safe place, such as a password manager. Everything in your brain is locked with it, so if you lose it, nobody can open your brain again. To use another device, open this page there and scan the QR code that it shows with this one.'), copy, file, on);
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
      if (answer.state !== 'in') return void meet(answer);
      keep('That’s your link', enter);
    };
    cover(el('h1', {}, 'Lock it with a code'), el('p', {}, 'Scan this with an authenticator app, such as Google Authenticator, then type the 6 digits that it shows.'), qr({ size, path }, 'QR code for your authenticator app'),
      el('p', { class: 'small' }, 'On your phone? ', el('a', { href: uri }, 'Open your authenticator app'), ', or type this key into it: ', el('code', {}, secret.match(/.{4}/g).join(' '))), ...digits(send));
  }

  function askCode({ shut } = {}, words = 'Type the 6 digits from your authenticator app.') {
    const send = async (code) => {
      const answer = await knock({ do: 'enter', code });
      if (answer.state === 'gone') return void meet(answer);
      if (answer.shut) return untilWords(answer.shut);
      if (answer.wrong) return 'That code isn’t right. Each code works once, so wait for the next one.';
      if (answer.missed) return void cover(el('h1', {}, 'Was that you?'), el('p', {}, `Since you last signed in, ${answer.missed === 1 ? 'one wrong code was' : answer.missed + ' wrong codes were'} entered here. If that wasn’t you, somebody has your link. Then make a new one under Controls.`), button('Open my brain', enter));
      return void await enter();
    };
    cover(el('h1', {}, 'Your brain'), el('p', {}, words), ...digits(send, shut ? untilWords(shut) : ''), button('I lost my authenticator app', lost, 'small'), button('Connect this device anew', forget, 'small'));
  }

  function lost() {
    const send = async (code) => { const answer = await knock({ do: 'lost app', code }); return answer.wrong ? wrongSetup(answer) : void meet(answer); };
    cover(el('h1', {}, 'Set up another app'), el('p', {}, 'Type your setup code. It is in Vercel: open your project, then Settings, Environment Variables, SETUP_CODE. The old app stops working then.'), ...asking({ label: 'Setup code', secret: true }, send), button('Back', () => askCode(), 'small'));
  }

  function forget() { stored.set(null); key = pass = undefined; history.replaceState(null, '', HERE); without(); }
  /** What a browser without a key shows. */
  const without = (told) => (guest ? askKey(told || 'This phone isn’t connected yet.') : meetAnother(told));

  /** Shows what the server's answer calls for. */
  function meet(answer, words) {
    if (answer.state === 'in') return enter();
    if (answer.state === 'code') return askCode(answer, words);
    if (answer.state === 'new') return setUp(answer);
    if (answer.state === 'setup') return first();
    if (answer.state === 'unready') return cover(el('h1', {}, 'One thing is missing'), el('p', {}, 'In Vercel, open your project, then Settings and Environment Variables. Add SETUP_CODE with a code of at least 8 characters that you make up. Then open Deployments and redeploy the newest one.'), button('Try again', () => begin(key)));
    const had = key; stored.set(null); key = pass = undefined; history.replaceState(null, '', HERE);
    without(had ? 'This device isn’t connected any more. You may have made a newer link.' : '');
  }

  async function begin(with_, words) {
    key = with_;
    try {
      const answer = await knock({ do: 'look' });
      if (key && !['gone', 'setup', 'unready'].includes(answer.state)) history.replaceState(null, '', stored.set(key) ? HERE : HERE + '#' + key);
      await meet(answer, words);
    } catch { cover(el('h1', {}, 'Your brain'), el('p', {}, 'I can’t reach the server.'), button('Try again', () => begin(key, words))); }
  }

  /** Asks the owner whether the AI that sent them here may come in. */
  async function decide() {
    try {
      const { result: { name, to, here } } = await signed({ do: 'who asks', asked });
      const say = note(), send = (yes, mayAdd) => async () => {
        try { const { result: { go } } = await signed({ do: 'answer', asked, yes, mayAdd }); asked = null; history.replaceState(null, '', '/brain'); cover(el('h1', {}, yes ? 'It’s connected' : 'It stays out'), el('p', {}, 'You can close this page now.'), button('Open my brain', enter, 'plain')); location.href = go; } catch (problem) { say.textContent = problem.message; }
      };
      cover(el('h1', {}, `Let ${name || to} in?`), el('p', {}, 'It says that it is ', el('b', {}, name || 'an AI'), ', and your answer goes to ', el('b', {}, to), '. Only go on if you just started this there.'),
        here ? el('p', { class: 'small' }, 'That is a program on this computer. Any program here could ask like this, so be sure that you started it.') : '',
        button('Yes, it may read and change', send(true, true)), button('Yes, but only read', send(true, false), 'plain'), button('No', send(false), 'plain'), say);
    } catch (problem) { cover(el('h1', {}, 'This AI can’t come in'), el('p', {}, problem.message), button('Open my brain', () => { asked = null; history.replaceState(null, '', '/brain'); enter(); })); }
  }

  /** What lies behind it, or null when it is what the page has already. */
  async function brain() {
    const answer = await knock({ do: 'ask', name: 'brain_page_data', mark });
    if (answer.state !== 'in') { mark = undefined; meet(answer); return null; }
    if (answer.result?.isError) throw new Error(answer.result.content[0].text);
    mark = answer.mark;
    return answer.result?.structuredContent.brain ?? null;
  }

  /** For everything that needs the owner to be signed in. */
  async function signed(sent) {
    const answer = await knock(sent);
    if (answer.state !== 'in') { mark = undefined; meet(answer); throw new Error('Sign in again.'); }
    return answer;
  }

  async function enter() {
    if (guest) return letIn();
    if (asked) return decide();
    mark = undefined;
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
  async function renew(now) {
    if ((document.hidden && now !== true) || mark === undefined || gate.isConnected) return;
    try { const all = await brain(); if (all) HOST.fresh(all); } catch { /* The next time, then. */ }
  }

  /** The owner's link, from now on another one. */
  const changed = (answer) => { key = answer.key; mark = undefined; if (!stored.set(key)) history.replaceState(null, '', '/brain#' + key); keep('That’s your new link', enter); };

  window.DOOR = lasting ? {
    async start() {
      const linked = location.hash.slice(1), scanned = /^new\.(.*)$/.exec(linked)?.[1]; if (POINT.test(scanned ?? '')) guest = scanned;
      const known = isKey(linked) ? linked : stored.get();
      setInterval(renew, EVERY_MS); document.addEventListener('visibilitychange', seen); addEventListener('pageshow', (e) => { if (e.persisted) shut(); }); addEventListener('hashchange', () => location.reload());
      if (linked && !isKey(linked) && !guest) askKey('This link isn’t complete. Copy all of it.'); else await begin(isKey(known) ? known : undefined);
    },
    tool: async (name, given) => (await signed({ do: 'ask', name, given })).result,
    /** Does something with the owner's files, see lib/files.js. */
    file: async (what) => { used = Date.now(); return (await signed({ do: 'file', file: what })).result; },
    /** Does something that only the owner may, see lib/control.js. */
    control: async (name, given = {}) => (await signed({ do: 'control', name, given })).result,
    /** Shows at once what was changed. */
    renew: () => renew(true),
    link: async (code) => changed(await signed({ do: 'new link', code })),
    signOutOthers: () => signed({ do: 'sign out others' }),
    /** The owner's link, which the address bar doesn't show, and the way out. The browser keeps the key, so coming back takes only a code. */
    mine() {
      cover(el('h1', {}, 'Another device'), el('p', {}, 'Open ', el('b', {}, location.host), ' there. It shows a QR code. Point the camera of this phone at it and tap the link that appears.'),
        el('p', { class: 'small' }, 'If that device has a camera and this one hasn’t, show your link as a QR code here instead. The link opens your brain together with a code from your authenticator app, so don’t give it to anyone.'), scanning(), copying(), button('Back to my brain', uncover, 'plain'), button('Lock this page', shut, 'small'));
    },
  } : null;
}
