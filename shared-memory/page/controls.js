// What only the owner can do, on the page that lasts: write, sort and delete memories, change categories, let AIs in, undo,
// save a copy and look after the lock. All of it goes through lib/control.js, and the page that an AI shows can't do any of it.
{
  const C = { all: null, at: 0, said: '', open: null, key: null, busy: '' };
  const V = () => window.VIEW, control = (name, given) => { if (!['look', 'place', 'copy'].includes(name)) C.at = 0; return HOST.control(name, given); };
  const button = (words, onclick, kind = '') => V().h('button', { class: ('chip ' + kind).trim(), type: 'button', onclick }, words);
  const field = (label, input) => V().h('label', { class: 'field' }, label, input);

  /** A form in the sheet. [save] does the work, and what goes wrong stands above the buttons. */
  function form(title, parts, save, { words = 'Save', more = [], back = () => V().close() } = {}) {
    const { h, icon, lay } = V(), said = h('p', { class: 'said', role: 'alert', hidden: true }), go = h('button', { class: 'chip solid', type: 'submit' }, words);
    const made = h('form', { onsubmit: async (e) => {
      e.preventDefault(); if (go.disabled) return; go.disabled = true; said.hidden = true;
      try { await save(); V().close(); await DOOR.renew(); } catch (problem) { said.textContent = problem.message; said.hidden = false; go.disabled = false; }
    } }, parts, said, h('div', { class: 'acts' }, go, button('Cancel', back), more));
    lay(h('div', { class: 'head' }, h('h2', { tabindex: -1 }, title), icon('Close', 'M6 6l12 12M18 6L6 18', () => V().close())), made);
    made.querySelector('input,textarea')?.focus({ preventScroll: true });
    return said;
  }

  /** Every category as something to press. [chosen] is a set of ids, which changes with it. */
  function picker(chosen) {
    const { h, shelves, path } = V();
    return h('div', { class: 'pick', role: 'group', 'aria-label': 'Categories' }, shelves().map((shelf) => { const chip = button(path(shelf), () => { if (!chosen.delete(shelf.id)) chosen.add(shelf.id); chip.setAttribute('aria-pressed', String(chosen.has(shelf.id))); }); chip.setAttribute('aria-pressed', String(chosen.has(shelf.id))); return chip; }));
  }

  /** Writes a new memory, or changes the one with this [index]. */
  async function write(index) {
    const { h, memory, shelves, open } = V(), one = index === null ? null : memory(index);
    // The page may have only the beginning of it, and saving that would lose the rest.
    let text;
    if (one) try { text = await whole(one.id); } catch (problem) { V().lay(h('p', {}, problem.message)); return; }
    const title = h('input', { maxlength: 200, value: one?.title ?? '' }), words = h('textarea', { maxlength: 20000 }), chosen = new Set(one ? shelves().filter((shelf) => shelf.members.includes(index)).map((shelf) => shelf.id) : []), before = [...chosen].sort().join();
    words.value = text ?? '';
    // The words of a file, and very long ones, only change in the app. A fact has no title.
    const fixed = one?.file || text?.length > 20000;
    form(one ? 'Change this memory' : 'New memory', [...(fixed ? [h('p', { class: 'quiet' }, one.file ? 'These are the words of a file, so only the categories can be changed.' : 'This is too long to change here. Its words can be changed in the app.')] : [field('What to remember', words), one?.kind !== 'fact' && field('Title, if it needs one', title)]), h('div', { class: 'field' }, 'Categories', picker(chosen))], async () => {
      let id = one?.id;
      if (!one) id = (await control('add', { text: words.value, title: title.value })).id;
      else if (!fixed && (words.value.trim() !== text.trim() || title.value.trim() !== (one.title ?? ''))) await control('edit', { id, text: words.value, title: title.value });
      if ([...chosen].sort().join() !== before) await control('sort', { id, shelves: [...chosen] });
    }, { back: () => (one ? open(index) : V().close()) });
  }

  /** All the words of a memory, however long. */
  async function whole(id) {
    let text = '', from = 0;
    do { const part = JSON.parse((await HOST.tool('read_memory', { id, from })).content[0].text); text += part.text; from = part.goesOnAt; } while (from);
    return text;
  }

  /** Chooses another memory to link this one to, or to take a link away from. */
  function join(index, beside) {
    const { h, S, memory, open } = V(), id = memory(index).id, chosen = new Set(beside), list = h('div', { class: 'pick' }), find = h('input', { type: 'search', placeholder: 'Search your memories' });
    const fill = () => {
      const words = find.value.toLowerCase().split(/\s+/).filter(Boolean), found = S.brain.memories.map((_, at) => at).filter((at) => at !== index && (words.length ? words.every((word) => `${memory(at).name} ${memory(at).begins}`.toLowerCase().includes(word)) : chosen.has(at) || at < 12)).slice(0, 30);
      list.replaceChildren(...found.map((at) => { const chip = button(memory(at).name, () => { if (!chosen.delete(at)) chosen.add(at); chip.setAttribute('aria-pressed', String(chosen.has(at))); }); chip.setAttribute('aria-pressed', String(chosen.has(at))); return chip; }));
    };
    find.oninput = fill; fill();
    form('Link it to', [field('Press a memory to link it, or again to unlink it', find), list], () => {
      const pairs = (some) => some.map((at) => [id, memory(at).id]);
      return control('link', { add: pairs([...chosen].filter((at) => !beside.includes(at))), away: pairs(beside.filter((at) => !chosen.has(at))) });
    }, { back: () => open(index) });
  }

  /** What stands below a memory. */
  function acts(index, beside) {
    const { h, memory } = V(), made = h('div', { class: 'acts' });
    const rest = () => made.replaceChildren(button('Change', () => write(index)), button('Link', () => join(index, beside)), button('Delete', () => made.replaceChildren(
      button('Delete it', async () => { try { await control('forget', { ids: [memory(index).id] }); V().close(); await DOOR.renew(); } catch (problem) { made.replaceChildren(h('p', { class: 'said' }, problem.message)); } }, 'solid'), button('Keep it', rest)), 'danger'));
    rest(); return made;
  }

  /** Makes a category, or changes this one. */
  function shelf(one) {
    const { h, shelves, inside, path } = V(), text = (value, more = {}) => h('input', { maxlength: 300, value: value ?? '', ...more });
    const below = (from) => [from, ...inside(from.id).flatMap(below)], own = one ? below(one) : [], deep = (from) => path(from).split(' › ').length;
    const name = text(one?.name, { maxlength: 60, required: true }), into = h('select', {}, h('option', { value: '' }, 'Nothing, it stands by itself'), shelves().filter((other) => !own.includes(other) && deep(other) < 3).map((other) => h('option', { value: other.id, selected: other.id === one?.parent }, path(other))));
    const goal = text(one?.goal), step = text(one?.step), due = text(one?.due, { type: 'date' });
    const drop = one && button('Remove', () => drop.replaceWith(h('span', { class: 'quiet' }, 'The memories in it stay, but aren’t sorted any more.'), button('Remove it', async () => { try { await control('dropShelf', { id: one.id }); V().close(); await DOOR.renew(); } catch (problem) { said.textContent = problem.message; said.hidden = false; } }, 'solid')), 'danger');
    const said = form(one ? 'Change ' + one.name : 'New category', [field('Name', name), field('Inside', into), ...(one ? [field('Goal', goal), field('Next step', step), field('Deadline', due)] : [])], () =>
      (one ? control('changeShelf', { id: one.id, name: name.value, inside: into.value || null, goal: goal.value, step: step.value, due: due.value }) : control('makeShelf', { name: name.value, inside: into.value || null })), { more: drop ? [drop] : [] });
  }

  // ---- The controls ----
  const redraw = () => { if (V().S.view === 'controls') V().show('controls'); };
  async function look() {
    C.at = Date.now();
    try { C.all = await control('look'); } catch (problem) { C.said = problem.message; }
    redraw();
    // What couldn't be placed in meaning when it was saved, such as after a backup came back, is placed now.
    if (C.all?.status.notYetSearchedByMeaning && !C.placing) { C.placing = true; try { while ((await control('place')).left); } catch { /* The next time, then. */ } C.placing = false; }
  }
  /** Does something and shows how things stand then. */
  const does = (work, words = '') => async () => { try { await work(); C.said = words; } catch (problem) { C.said = problem.message; } C.open = null; await look(); DOOR.renew(); };
  const ask = (name) => () => { C.open = name; C.said = ''; redraw(); };

  /** Asks for a new code before something that can't be undone or that changes the locks. */
  function withCode(words, name, work) {
    const { h } = V(), code = h('input', { inputmode: 'numeric', autocomplete: 'one-time-code', maxlength: 7, required: true });
    return h('div', { class: 'ask' }, h('p', {}, words), h('form', { onsubmit: async (e) => { e.preventDefault(); const typed = code.value.replace(/\D/g, ''); C.open = null; await does(() => work(typed))(); } }, field('A new 6-digit code from your authenticator app', code), h('div', { class: 'acts' }, h('button', { class: 'chip solid', type: 'submit' }, name), button('Cancel', ask(null)))));
  }

  const copied = (text) => { const made = button('Copy', async () => { try { await navigator.clipboard.writeText(text); made.textContent = 'Copied'; } catch { made.textContent = 'Select it and copy it by hand'; } }); return made; };

  /** Whether what is done here lasts: this has the main copy, or the phone's app is new enough to take it over. */
  const ready = () => C.all.ready, main = () => C.all.main;
  const when = (time) => V().said(V().key(new Date(time))), clock = (time) => new Date(time).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' });

  function ais() {
    const { h } = V(), { guests } = C.all, address = location.origin + '/mcp';
    const one = (guest) => h('div', { class: 'file' }, h('div', {}, h('b', {}, guest.name), h('small', {}, (guest.mine ? 'This page. ' : guest.page ? 'Another link to this page. ' : guest.mayAdd ? 'May read and change. ' : 'May only read. ') + (guest.used ? `Last here ${when(guest.used)}.` : 'Not here yet.'))), !guest.mine && (C.open === guest.id ?
      h('div', { class: 'acts' }, button('Disconnect it', does(() => control('sendAway', { id: guest.id }), `${guest.name} can’t get in any more.`), 'solid'), button('Keep it', ask(null))) :
      h('div', { class: 'acts' }, !guest.page && (guest.mayAdd || ready()) && button(guest.mayAdd ? 'Let it only read' : 'Let it change too', does(() => control('allow', { id: guest.id, mayAdd: !guest.mayAdd }))), button('Disconnect', ask(guest.id), 'danger'))));
    const name = h('input', { maxlength: 40, required: true, placeholder: 'Such as ChatGPT' });
    const make = (mayAdd) => async () => { if (!name.value.trim()) return name.focus(); try { C.key = { name: name.value.trim(), ...(await control('letIn', { name: name.value, mayAdd })) }; C.open = null; C.said = ''; } catch (problem) { C.said = problem.message; } await look(); };
    return h('section', { class: 'group' }, h('h2', {}, 'AIs that can use your memories'), h('p', { class: 'quiet' }, 'Make a key for an AI, then give it that key and this address.'), h('code', { class: 'address' }, address), h('div', { class: 'acts' }, copied(address), C.open !== 'key' && button('Make a key', ask('key'), 'solid')),
      C.key && h('div', { class: 'ask', style: 'margin-top:18px' }, h('h2', {}, `The key for ${C.key.name}`), h('p', {}, 'It is shown only now. It goes in as a bearer token: a header called Authorization, with “Bearer ”, a space and this key.'), h('code', { class: 'address' }, C.key.key), h('div', { class: 'acts' }, copied(C.key.key), button('Done', () => { C.key = null; redraw(); }))),
      C.open === 'key' && h('div', { class: 'ask', style: 'margin-top:18px' }, h('form', { onsubmit: (e) => { e.preventDefault(); make(false)(); } }, field('Which AI is it for?', name), !ready() && h('p', { class: 'quiet' }, 'An AI that may change things needs Saraswati preview 50 on your phone, opened once.'), h('div', { class: 'acts' }, ready() && button('It may read and change', make(true), 'solid'), button('It may only read', make(false)), button('Cancel', ask(null))))),
      h('div', { class: 'files' }, guests.map(one)));
  }

  function waiting() {
    const { h, many } = V(), { requests } = C.all, by = new Map();
    for (const one of requests) { const what = one.text === undefined ? 'delete' : 'change'; by.set(one.by + what, [...(by.get(one.by + what) ?? []), one]); }
    return by.size > 0 && h('section', { class: 'group' }, h('h2', {}, 'Asked for by an AI'), h('p', { class: 'quiet' }, main() ? 'An AI may delete a few memories by itself when you ask it to. Five or more in a day wait for you.' : 'Your phone does the first few by itself when it next syncs. Five or more deletions wait for you.'), [...by.values()].map((some) => { const ids = some.map((one) => one.id), away = some[0].text === undefined;
      return h('div', { class: 'ask' }, h('p', {}, `${some[0].by} wants to ${away ? 'delete' : 'change'} ${many(some.length, 'memory', 'memories')}:`), some.map((one) => h('p', { class: 'row' }, h('span', {}, away ? one.title ?? one.was : `${one.was} → ${one.text}`))),
        h('div', { class: 'acts' }, ready() && button(away ? 'Delete them' : 'Change them', does(() => control('settle', { ids, yes: true }), away ? 'They are deleted.' : 'They are changed.'), 'solid'), button(away ? 'Keep them' : 'Leave them as they are', does(() => control('settle', { ids, yes: false }), 'They stay as they are.')))); }));
  }

  function past() {
    const { h } = V(), { past } = C.all, some = C.more ? past : past.slice(0, 5);
    return h('section', { class: 'group' }, h('h2', {}, 'Changed and deleted'), h('p', { class: 'quiet' }, main() ? 'What you or an AI deleted, here or on any device, can be put back for 30 days. So can what was changed here or by an AI.' : 'What you did here, and what AIs did, can be put back for 30 days. What you did in the app isn’t in this list.'), h('div', { class: 'files' }, some.map((one) => h('div', { class: 'file' }, h('div', {}, h('b', {}, one.title ?? (one.text.length > 90 ? one.text.slice(0, 90) + '…' : one.text)), h('small', {}, `${one.what === 'deleted' ? 'Deleted' : 'Changed'} ${one.by?.startsWith('your ') ? 'on' : 'by'} ${one.by ?? 'you'}, ${when(one.at)}`)), ready() && button(one.what === 'deleted' ? 'Put it back' : 'Undo the change', does(() => control('putBack', { id: one.id }), 'It is back.')))), !past.length && h('p', { class: 'none' }, 'Nothing yet.')),
      h('div', { class: 'acts' }, some.length < past.length && button(`Show all ${past.length}`, () => { C.more = true; redraw(); }), past.length > 0 && (C.open === 'past' ? [main() && h('span', { class: 'quiet' }, 'This also deletes the copies that were made by themselves, because these are still in them.'), button('Forget them for good', does(() => control('emptyPast'), 'They are gone for good.'), 'solid'), button('Keep them', ask(null))] : button('Forget all of these', ask('past'), 'danger'))));
  }

  async function save() {
    C.busy = 'Fetching everything…'; redraw();
    try {
      const all = { made: new Date().toISOString(), memories: [] };
      for (let from = ''; from !== undefined;) { const { memories, next, ...more } = await control('copy', { from }); all.memories.push(...memories); Object.assign(all, more); from = next; }
      const from = URL.createObjectURL(new Blob([JSON.stringify(all, null, 1)], { type: 'application/json' })), link = V().h('a', { href: from, download: `my-memories-${all.made.slice(0, 10)}.json` }); document.body.append(link); link.click(); link.remove(); setTimeout(() => URL.revokeObjectURL(from), 60_000);
      C.said = `${V().many(all.memories.length, 'memory is', 'memories are')} in the file. Anyone who has it can read them, so keep it safe.`;
    } catch (problem) { C.said = problem.message; }
    C.busy = ''; redraw();
  }
  /** Brings back what is missing from a file that was downloaded here, in parts that the server takes. */
  async function bring(file) {
    C.busy = 'Reading the file…'; C.said = ''; redraw();
    try {
      let all; try { all = JSON.parse(await file.text()); } catch { /* Not even JSON. */ }
      if (!Array.isArray(all?.memories)) throw new Error('That file isn’t a copy of your memories.');
      let ids = [], back = 0, part = [], size = 0;
      const send = async (given) => { const told = await control('bringBack', given); back += told.back; return told.ids; };
      const give = async () => { ids.push(...await send({ items: part })); part = []; size = 0; };
      for (const [at, one] of all.memories.entries()) {
        const long = JSON.stringify(one).length * 2; if (part.length && size + long > 2_000_000) { C.busy = `Bringing back… ${at} of ${all.memories.length}`; redraw(); await give(); }
        part.push(one); size += long;
      }
      if (part.length) await give();
      if (ids.length) await send({ links: all.links ?? [], shelves: all.categories ?? [], ids });
      C.said = back ? `${V().many(back, 'memory is', 'memories are')} back.` : 'Nothing was missing, so nothing has changed.';
    } catch (problem) { C.said = problem.message; }
    C.busy = ''; await look(); DOOR.renew();
  }

  function backups() {
    const { h, many } = V(), { copies } = C.all, some = C.older ? copies : copies.slice(0, 3), pick = h('input', { type: 'file', accept: '.json,application/json', hidden: true, onchange: () => { if (pick.files[0]) bring(pick.files[0]); } });
    const one = (made) => h('div', { class: 'file' }, h('div', {}, h('b', {}, `${when(made.at)}, ${clock(made.at)}`), h('small', {}, `${many(made.memories, 'memory', 'memories')}${made.why === 'daily' ? '' : `, ${made.why === 'handed over' ? 'from when your phone handed them over' : made.why}`}`)), C.open === 'copy' + made.at ?
      h('div', { class: 'acts' }, h('span', { class: 'quiet' }, 'What is missing now comes back. Nothing that you have now changes.'), button('Bring them back', async () => { try { const { back } = await control('restore', { at: made.at }); C.said = back ? `${many(back, 'memory is', 'memories are')} back.` : 'Nothing was missing, so nothing has changed.'; } catch (problem) { C.said = problem.message; } C.open = null; await look(); DOOR.renew(); }, 'solid'), button('Cancel', ask(null))) :
      h('div', { class: 'acts' }, button('Bring back', ask('copy' + made.at))));
    return h('section', { class: 'group' }, h('h2', {}, 'Backups'), h('p', { class: 'quiet' }, 'A copy of all memories, links and categories is made here by itself before the first change of each day, and the last ten are kept. They are on the same server, so download one now and then too. Pictures and uploaded files aren’t in them.'),
      C.busy ? h('p', { role: 'status' }, C.busy) : [h('div', { class: 'files' }, some.map(one)), h('div', { class: 'acts' }, some.length < copies.length && button(`Show all ${copies.length}`, () => { C.older = true; redraw(); }), button('Download a copy', save), button('Bring back from a file', () => pick.click()), pick)]);
  }

  function phones() {
    const { h } = V(), { phones: some } = C.all, address = C.phone && `${location.origin}/#${C.phone}`;
    return h('section', { class: 'group' }, h('h2', {}, 'Your phones'), h('p', { class: 'quiet' }, 'This website holds the main copy, and Saraswati on your phone connects to it. The phone that you began with stays connected. After a new installation, or for a new phone, connect it here.'),
      C.phone ? h('div', { class: 'ask' }, h('p', {}, 'On that phone, open Saraswati, then Settings, Other AIs, and paste this whole line where it asks for the address. It is shown only now. Anyone who has it can read and change everything, so don’t send it to anybody.'), h('code', { class: 'address' }, address), h('div', { class: 'acts' }, copied(address), button('Done', () => { C.phone = null; redraw(); }))) :
        C.open === 'phone' ? withCode('This phone will be able to read and change everything.', 'Connect a phone', async (code) => { C.phone = (await control('letPhoneIn', { code })).key; }) : h('div', { class: 'acts' }, button('Connect a phone', ask('phone'))),
      h('div', { class: 'files' }, some.map((one) => h('div', { class: 'file' }, h('div', {}, h('b', {}, one.name), h('small', {}, one.used ? `Last here ${when(one.used)}.` : 'Not here yet.')), C.open === one.id ?
        h('div', { class: 'acts' }, button('Disconnect it', does(() => control('sendAway', { id: one.id }), 'That phone can’t get in any more. What it has stays on it.'), 'solid'), button('Keep it', ask(null))) : h('div', { class: 'acts' }, button('Disconnect', ask(one.id), 'danger'))))));
  }

  function copy() {
    const { h } = V();
    if (main()) return backups();
    return h('section', { class: 'group' }, h('h2', {}, 'A copy to keep'), h('p', { class: 'quiet' }, 'Every memory, link and category in one file that you can read. To bring a backup back, use Settings, Backup in the app.'), C.busy ? h('p', { role: 'status' }, C.busy) : h('div', { class: 'acts' }, button('Download a copy', save)));
  }

  function locks() {
    const { h } = V();
    return h('section', { class: 'group' }, h('h2', {}, 'Your lock'), h('p', { class: 'quiet' }, 'This page asks for a code each time you open it, and again after 5 minutes in the background.'),
      C.open === 'link' ? withCode('Your old link stops working at once, on every device. Your AIs stay connected, and your authenticator app stays as it is.', 'Make a new link', async (code) => { DOOR.moved((await control('newLink', { code })).key); }) :
      h('div', { class: 'acts' }, button('Connect a device', () => HOST.mine()), button('Make a new link', ask('link')), button('Lock this page', () => location.reload())));
  }

  function state() {
    const { h, many } = V(), { status } = C.all, left = status.waitingForThePhone ?? {}, sum = left.changesFromThePc + left.changesToCategories, here = Date.parse(status.phoneLastHere);
    return h('p', { class: 'quiet' }, `${many(status.memories, 'memory', 'memories')} and ${many(status.files, 'file')}. Your phone was last here ${Number.isNaN(here) ? 'at a time I don’t know' : `${when(here)} at ${clock(here)}`}. ${main() ? 'The main copy is here.' : sum ? `${many(sum, 'change waits', 'changes wait')} for it, and it takes them over the next time Saraswati syncs.` : 'It has everything.'}`);
  }

  function controls() {
    const { h } = V();
    if (Date.now() - C.at > 20_000 && !C.busy && !C.open) look();
    if (!C.all) return [h('p', { class: 'none' }, C.said || 'Looking…')];
    return [C.said && h('p', { class: 'said', role: 'status' }, C.said), !ready() && h('p', { class: 'said' }, 'To add, change, sort and delete memories here, install Saraswati preview 50 on your phone and open it once.'), waiting(), h('section', { class: 'group' }, h('h2', {}, 'Memories and categories'), h('p', { class: 'quiet' }, 'To change, link or delete a memory, open it. Categories are changed under Layers.'), h('div', { class: 'acts' }, button('New memory', () => write(null), 'solid'), button('New category', () => shelf(null)))), ais(), past(), copy(), main() && phones(), locks(), state()];
  }

  window.OWNER = { write, acts, shelf, controls };
}
