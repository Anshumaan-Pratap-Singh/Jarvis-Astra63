// The way in for the owner: a key behind the # in their link, and then six digits from an authenticator app. When the page is
// opened for the first time, it makes both. It is also where an AI sends the owner to be let in.
{
  const KEPT = 'my-brain-key', EVERY_MS = 60_000, isKey = (text) => /^[\w-]{43}$/.test(text ?? '');
  const lasting = window.parent === window && location.pathname.replace(/\/$/, '') === '/brain';
  const stored = { get: () => { try { return localStorage.getItem(KEPT); } catch { return null; } }, /** Whether the browser keeps it. If it doesn't, the key has to stay in the address. */
    set: (key) => { try { if (key) localStorage.setItem(KEPT, key); else localStorage.removeItem(KEPT); return true; } catch { return false; } } };
  const el = (name, more = {}, ...inside) => { const made = document.createElement(name); for (const [key, value] of Object.entries(more)) if (key.startsWith('on')) made[key] = value; else made.setAttribute(key, value); made.append(...inside); return made; };
  /** What an AI that sent the owner here asks for, see lib/oauth.js. */
  const wish = new URLSearchParams(location.search).has('client_id') ? Object.fromEntries(new URLSearchParams(location.search)) : null, HERE = '/brain' + (wish ? location.search : '');
  let key, mark, asked = wish;

  async function knock(sent) {
    const reply = await fetch('/brain', { method: 'POST', headers: { 'Content-Type': 'application/json', ...(key && { Authorization: 'Bearer ' + key }) }, body: JSON.stringify(sent) });
    const told = await reply.json();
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
    const send = async (typed) => { const found = /(?:^|#)([\w-]{43})$/.exec(typed)?.[1]; if (!found) return 'That isn’t a whole link. Copy all of it, up to the last letter.'; await begin(found); };
    cover(el('h1', {}, 'Your brain'), el('p', {}, 'Paste your own link, which you saved when you set up this brain.'), ...asking({ label: 'Your link' }, send, told));
  }

  /** The owner's link, which they must keep. Without it nobody can ever open the brain again. */
  function keep(title, go) {
    const on = button('Open my brain', go, 'plain'); on.disabled = true;
    const copy = copying(), file = button('Save it as a file', () => {
      const from = URL.createObjectURL(new Blob([`This link opens my brain, together with a code from my authenticator app.\nKeep it to yourself. Without it, nobody can open the brain again, not even me.\n\n${link()}\n`], { type: 'text/plain' }));
      const made = el('a', { href: from, download: 'my-brain-link.txt' }); document.body.append(made); made.click(); made.remove(); setTimeout(() => URL.revokeObjectURL(from), 60_000); on.disabled = false;
    });
    copy.addEventListener('click', () => { on.disabled = false; });
    cover(el('h1', {}, title), el('p', {}, 'Keep it in a safe place, such as a password manager. Everything in your brain is locked with it, so if you lose it, nobody can open your brain again. Another device needs it once, and then only asks for a code.'), copy, file, on);
  }

  function setUp({ secret, uri, size, path }) {
    const NS = 'http://www.w3.org/2000/svg', picture = document.createElementNS(NS, 'svg'), squares = document.createElementNS(NS, 'path');
    picture.setAttribute('viewBox', `-3 -3 ${size + 6} ${size + 6}`); picture.setAttribute('role', 'img'); picture.setAttribute('aria-label', 'QR code for your authenticator app'); squares.setAttribute('d', path); picture.append(squares); picture.setAttribute('class', 'qr');
    const send = async (code) => {
      const answer = await knock({ do: 'protect', secret, code });
      if (answer.wrong) return 'That code isn’t right. Wait for the next one, and check that your phone sets its time by itself.';
      if (answer.state !== 'in') return void meet(answer);
      keep('That’s your link', enter);
    };
    cover(el('h1', {}, 'Lock it with a code'), el('p', {}, 'Scan this with an authenticator app, such as Google Authenticator, then type the 6 digits that it shows.'), picture,
      el('p', { class: 'small' }, 'On your phone? ', el('a', { href: uri }, 'Open your authenticator app'), ', or type this key into it: ', el('code', {}, secret.match(/.{4}/g).join(' '))), ...digits(send));
  }

  function askCode({ shut } = {}) {
    const send = async (code) => {
      const answer = await knock({ do: 'enter', code });
      if (answer.state === 'gone') return void meet(answer);
      if (answer.shut) return untilWords(answer.shut);
      if (answer.wrong) return 'That code isn’t right. Each code works once, so wait for the next one.';
      if (answer.missed) return void cover(el('h1', {}, 'Was that you?'), el('p', {}, `Since you last signed in, ${answer.missed === 1 ? 'one wrong code was' : answer.missed + ' wrong codes were'} entered here. If that wasn’t you, somebody has your link. Then make a new one under Controls.`), button('Open my brain', enter));
      return void await enter();
    };
    cover(el('h1', {}, 'Your brain'), el('p', {}, 'Type the 6 digits from your authenticator app.'), ...digits(send, shut ? untilWords(shut) : ''), button('I lost my authenticator app', lost, 'small'), button('Use another link', forget, 'small'));
  }

  function lost() {
    const send = async (code) => { const answer = await knock({ do: 'lost app', code }); return answer.wrong ? wrongSetup(answer) : void meet(answer); };
    cover(el('h1', {}, 'Set up another app'), el('p', {}, 'Type your setup code. It is in Vercel: open your project, then Settings, Environment Variables, SETUP_CODE. The old app stops working then.'), ...asking({ label: 'Setup code', secret: true }, send), button('Back', () => askCode(), 'small'));
  }

  function forget() { stored.set(null); key = undefined; history.replaceState(null, '', HERE); askKey(); }

  /** Shows what the server's answer calls for. */
  function meet(answer) {
    if (answer.state === 'in') return enter();
    if (answer.state === 'code') return askCode(answer);
    if (answer.state === 'new') return setUp(answer);
    if (answer.state === 'setup') return first();
    if (answer.state === 'unready') return cover(el('h1', {}, 'One thing is missing'), el('p', {}, 'In Vercel, open your project, then Settings and Environment Variables. Add SETUP_CODE with a code of at least 8 characters that you make up. Then open Deployments and redeploy the newest one.'), button('Try again', () => begin(key)));
    const had = key; stored.set(null); key = undefined; history.replaceState(null, '', HERE);
    askKey(had ? 'That link doesn’t open this brain. You may have made a newer one.' : '');
  }

  async function begin(with_) {
    key = with_;
    try {
      const answer = await knock({ do: 'look' });
      if (key && !['gone', 'setup', 'unready'].includes(answer.state)) history.replaceState(null, '', stored.set(key) ? HERE : HERE + '#' + key);
      await meet(answer);
    } catch { cover(el('h1', {}, 'Your brain'), el('p', {}, 'I can’t reach the server.'), button('Try again', () => begin(key))); }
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
    if (asked) return decide();
    mark = undefined;
    try {
      const all = await brain(); if (!all) return;
      uncover();
      await HOST.result({ structuredContent: { brain: all } });
    } catch (problem) { cover(el('h1', {}, 'Your brain'), el('p', {}, problem.message), button('Try again', enter)); }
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
      const linked = location.hash.slice(1), known = isKey(linked) ? linked : stored.get();
      setInterval(renew, EVERY_MS); addEventListener('visibilitychange', renew); addEventListener('hashchange', () => location.reload());
      if (linked && !isKey(linked)) askKey('This link isn’t complete. Copy all of it.'); else await begin(isKey(known) ? known : undefined);
    },
    tool: async (name, given) => (await signed({ do: 'ask', name, given })).result,
    /** Does something with the owner's files, see lib/files.js. */
    file: async (what) => (await signed({ do: 'file', file: what })).result,
    /** Does something that only the owner may, see lib/control.js. */
    control: async (name, given = {}) => (await signed({ do: 'control', name, given })).result,
    /** Shows at once what was changed. */
    renew: () => renew(true),
    link: async (code) => changed(await signed({ do: 'new link', code })),
    signOutOthers: () => signed({ do: 'sign out others' }),
    /** The owner's link, which the address bar doesn't show, and the way out. The browser keeps the key, so coming back takes only a code. */
    mine() {
      const out = async () => { try { await knock({ do: 'leave' }); } finally { location.reload(); } };
      cover(el('h1', {}, 'Your link'), el('p', {}, 'It opens your brain on another device, together with a code from your authenticator app. Don’t give it to anyone.'), copying(), button('Back to my brain', uncover, 'plain'), button('Sign out', out, 'small'));
    },
  } : null;
}
