// The page around the brain map: its views, and the sheet with one memory. What memories say is only ever put in as text.
{
  const $ = (id) => document.getElementById(id), page = $('page'), sheet = $('sheet'), tip = $('tip'), wait = $('wait');
  const VIEWS = { map: 'Map', layers: 'Layers', tasks: 'Tasks', calendar: 'Calendar', charts: 'Charts', pictures: 'Pictures', files: 'Files', ...(HOST.control && { controls: 'Controls' }) };
  /** A colour for each category, in their order: how it glows on the map, and as it is written on the page. */
  const TONES = [['#ff4f98', '#ff6aa8'], ['#ffa233', '#ffb24d'], ['#33bdff', '#52cbff'], ['#62db84', '#7fe39a'], ['#a77bff', '#bd9cff'], ['#ff6f52', '#ff8b72'], ['#e3dc4a', '#ece673'], ['#3fdcc8', '#67e6d6']], LOOSE = ['#93a5c4', '#a9b8d2'];
  const S = { brain: null, view: 'map', open: null, kind: null, month: null, day: null, whole: new Set(), tables: new Set(), stage: false, broken: false };

  /** An element with properties and what is in it. */
  const h = (name, more = {}, ...inside) => {
    const made = document.createElement(name);
    for (const [key, value] of Object.entries(more)) if (value !== undefined && value !== false) { if (key.startsWith('on')) made[key] = value; else if (key === 'class') made.className = value; else made.setAttribute(key, value === true ? '' : value); }
    made.append(...inside.flat().filter((one) => one !== null && one !== undefined && one !== false));
    return made;
  };
  const svg = (name, more = {}, ...inside) => { const made = document.createElementNS('http://www.w3.org/2000/svg', name); for (const [key, value] of Object.entries(more)) made.setAttribute(key, value); made.append(...inside); return made; };
  const icon = (words, path, onclick) => h('button', { class: 'icon', 'aria-label': words, title: words, onclick }, svg('svg', { viewBox: '0 0 24 24', 'aria-hidden': 'true' }, svg('path', { d: path })));

  // ---- Days, in the time zone of whoever looks ----
  const two = (n) => String(n).padStart(2, '0'), key = (date) => `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`, date = (day) => { const [y, m, d] = day.split('-').map(Number); return new Date(y, m - 1, d); };
  const said = (day, more = { year: 'numeric' }) => date(day).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', ...more }), today = () => key(new Date());
  const many = (count, one, more = one + 's') => `${count} ${count === 1 ? one : more}`;

  // ---- What there is ----
  const memory = (index) => S.brain.memories[index];
  const shelves = () => S.brain.layers?.shelves ?? [], inside = (id) => shelves().filter((shelf) => shelf.parent === id);
  const within = (shelf) => new Set([...shelf.members, ...inside(shelf.id).flatMap((one) => [...within(one)])]);
  const path = (shelf) => { const line = [shelf.name]; for (let at = shelf; (at = shelves().find((one) => one.id === at.parent)) && line.length < 5;) line.unshift(at.name); return line.join(' › '); };
  /** The number of the category that a memory is in, or -1. In several, the first counts. */
  const topOf = (index) => { let at = shelves().find((shelf) => shelf.members.includes(index)); for (let up; at && (up = shelves().find((one) => one.id === at.parent));) at = up; return at ? inside(undefined).indexOf(at) : -1; };
  const tone = (top, on = 1) => (top < 0 ? LOOSE : TONES[top % TONES.length])[on], coloured = (top) => ({ style: '--c:' + tone(top) });
  const row = (index, beside) => h('button', { class: 'row', ...coloured(topOf(index)), onclick: () => open(index) }, h('span', {}, memory(index).name), beside && h('small', {}, beside));

  // ---- The map ----
  window.Jarvis = { ready() { S.stage = true; map(); }, picked(id) { const index = S.brain?.memories.findIndex((one) => one.id === id) ?? -1; if (writing()) return; if (index >= 0) return open(index); if (S.open !== null) close(); else if (S.kind) { S.kind = null; kinds(); only(); } }, failed(why) { console.warn(why); S.broken = true; if (S.brain) show(S.view); } };
  const MOST_BALLS = 1000;
  /** A name for the map, without what its topic says already: "My garden project has a list of seeds" in Garden is "List of seeds". */
  function brief(index, most = 30) {
    const { name } = memory(index); let short = name.replace(/…$/, '').replace(/^Tracking: /, '');
    for (const shelf of shelves()) if (shelf.members.includes(index)) short = short.replace(new RegExp(`(?<![\\p{L}\\p{N}])(?:(?:in )?(?:my|the) )?${shelf.name.replace(/[^\p{L}\p{N} ]/gu, '.')}(?: project)?(?![\\p{L}\\p{N}])`, 'giu'), ' ');
    short = short.replace(/\s+/g, ' ').trim().replace(/^(?:is|has(?: an?)?|was|my|the|an?)\s+/i, '');
    if (short.length < 5 || /\s(?:called|is|spelt|with|for|in|of)$/i.test(short)) short = name.replace(/…$/, '');
    if (short.length > most) short = short.slice(0, most).replace(/[\s,:;(]+\S*$/, '') + '…';
    return short[0].toUpperCase() + short.slice(1);
  }
  function map() {
    if (!S.stage || !S.brain) return;
    const { memories, links } = S.brain, near = shelves().flatMap((shelf) => shelf.members.slice(1).map((index, at) => [shelf.members[at], index])), few = (all) => all.filter((pair) => pair.every((index) => index < MOST_BALLS)).map((pair) => pair.map((index) => memories[index].id));
    // The oldest first, as in the app, so that a memory keeps its place on the brain.
    window.memory.load({ nodes: memories.slice(0, MOST_BALLS).map((one, index) => ({ id: one.id, name: brief(index), tone: tone(topOf(index), 0), created: one.created })).sort((a, b) => a.created - b.created), links: few(links), near: few(near) });
    only(); area();
  }
  /** Lets what isn't in a category step back. */
  function only() { if (S.stage) window.memory.only(S.kind && new Set([...within(S.kind)].map((index) => memory(index).id))); }
  const small = () => innerWidth <= 900;
  /** Tells the map which part of the window nothing covers. */
  function area() {
    if (!S.stage) return; const bar = $('bar').offsetHeight, W = innerWidth, H = innerHeight;
    if (!sheet.hidden) { const box = sheet.getBoundingClientRect(); if (small()) return window.memory.area({ x: 0, y: 0, w: W, h: Math.max(110, box.top) }); if (S.view === 'map') return window.memory.area({ x: 0, y: bar + 6, w: box.left, h: H - bar - 80 }); }
    if (S.view === 'map') return window.memory.area({ x: 0, y: bar + 6, w: W, h: H - bar - (small() ? 122 : 80) });
    window.memory.area(small() ? { x: 0, y: bar - 4, w: W, h: Math.max(60, H * .28 - bar) } : { x: 0, y: bar + 6, w: W * .4, h: H - bar - 16 });
  }
  function kinds() {
    const tops = inside(undefined).filter((shelf) => within(shelf).size);
    $('kinds').replaceChildren(...(tops.length ? [null, ...tops] : []).map((shelf) => h('button', { class: 'chip', ...(shelf ? coloured(inside(undefined).indexOf(shelf)) : {}), 'aria-pressed': String(S.kind === shelf), onclick: () => { S.kind = shelf; if (S.open !== null) close(); kinds(); only(); } }, shelf ? shelf.name : 'Everything')));
    $('hint').textContent = `${many(S.brain.memories.length, 'memory', 'memories')}.`;
  }

  // ---- Layers ----
  const FIRST = 12;
  function layers() {
    if (!S.brain.layers) return [h('p', { class: 'none' }, 'Your categories haven’t come from your phone yet. Open Jarvis there once.')];
    const plan = (shelf) => [shelf.goal && 'Goal: ' + shelf.goal, shelf.step && 'Next step: ' + shelf.step, shelf.due && 'Deadline: ' + (/^\d{4}-\d\d-\d\d$/.test(shelf.due) ? said(shelf.due) : shelf.due)].filter(Boolean).map((text) => h('p', { class: 'plan' }, text));
    const rows = (id, all) => { const some = S.whole.has(id) || all.length <= FIRST + 2 ? all : all.slice(0, FIRST); return [h('div', { class: 'notes' }, some.map((index) => row(index)), some.length < all.length && h('button', { class: 'more', onclick: () => { S.whole.add(id); show('layers'); } }, `Show all ${all.length}`))]; };
    const block = (id, name, count, deep, ...parts) => h('section', { class: 'shelf deep' + deep, 'data-shelf': id }, h('h' + Math.min(4, deep + 2), {}, name, h('small', {}, many(count, 'memory', 'memories'))), id !== 'unsorted' && HOST.control && h('button', { class: 'more', 'aria-label': 'Change ' + name, onclick: () => OWNER.shelf(shelves().find((one) => one.id === id)) }, 'Change'), ...parts.flat().filter(Boolean));
    const tree = (shelf, deep) => { const below = inside(shelf.id); return block(shelf.id, shelf.name, within(shelf).size, deep, plan(shelf), below.length > 0 && h('div', { class: deep ? '' : 'topics' }, below.map((one) => tree(one, deep + 1))), shelf.members.length > 0 && rows(shelf.id, shelf.members), !below.length && !shelf.members.length && h('p', { class: 'none' }, 'Nothing in it yet.')); };
    const { unsorted } = S.brain.layers, all = inside(undefined).map((shelf, top) => { const made = tree(shelf, 0); made.setAttribute('style', '--c:' + tone(top)); return made; });
    if (unsorted.length) { const made = block('unsorted', 'Not sorted', unsorted.length, 0, rows('unsorted', unsorted)); made.setAttribute('style', '--c:' + tone(-1)); all.push(made); }
    return HOST.control ? [h('div', { class: 'acts top' }, h('button', { class: 'chip solid', onclick: () => OWNER.shelf(null) }, 'New category')), ...all] : all;
  }
  /** Opens the layers at one of them. */
  function toShelf(id) { show('layers'); page.querySelector(`[data-shelf="${CSS.escape(id)}"]`)?.scrollIntoView({ block: 'start' }); }

  // ---- Tasks ----
  function tasks() {
    const now = today(), all = [...S.brain.tasks].sort((a, b) => ((a.due ?? '9') + (a.time ?? '99') < (b.due ?? '9') + (b.time ?? '99') ? -1 : 1));
    if (!all.length) return [h('p', { class: 'none' }, 'You have no tasks yet. Say “add a task” to Jarvis, or write a line that begins with - [ ] in a note.')];
    const card = (task) => { const late = task.due < now && task.state !== 'done'; return h('button', { class: 'task ' + task.state.replace(' ', ''), ...coloured(topOf(task.in)), onclick: () => open(task.in) }, h('i', { 'aria-hidden': 'true' }), h('span', {}, task.words), (task.due || task.repeat) && h('small', { class: late ? 'late' : '' }, [task.due && (late ? 'Overdue since ' : 'Due ') + said(task.due) + (task.time ? ' at ' + task.time : ''), task.repeat].filter(Boolean).join(', ')), h('small', {}, memory(task.in).name)); };
    return [h('div', { id: 'board' }, [['to do', 'To do'], ['doing', 'Doing'], ['done', 'Done']].map(([state, title]) => { const some = all.filter((task) => task.state === state); return h('section', {}, h('h2', {}, title, h('small', {}, String(some.length))), some.map(card), !some.length && h('p', { class: 'none' }, 'Nothing here.')); }))];
  }

  // ---- Calendar ----
  function onDays(month) {
    const days = new Map(), add = (day, what) => { if (day?.startsWith(month)) days.set(day, [...(days.get(day) ?? []), what]); }, [year] = month.split('-').map(Number);
    for (const one of S.brain.birthdays) { const last = new Date(year, one.month, 0).getDate(); add(`${year}-${two(one.month)}-${two(Math.min(one.day, last))}`, { kind: 'born', words: `${one.who[0].toUpperCase() + one.who.slice(1)}’s birthday` + (one.year && year > one.year ? `, turning ${year - one.year}` : ''), in: one.in }); }
    for (const shelf of shelves()) add(shelf.due, { kind: 'due', words: 'Deadline of ' + shelf.name, go: () => toShelf(shelf.id) });
    for (const task of S.brain.tasks) add(task.due, { kind: 'due', words: (task.state === 'done' ? 'Done: ' : '') + task.words, beside: task.time, in: task.in });
    S.brain.memories.forEach((one, index) => add(key(new Date(one.created)), { kind: 'note', words: one.name, in: index }));
    return days;
  }
  function calendar() {
    const [year, month] = S.month.split('-').map(Number), days = onDays(S.month), first = (new Date(year, month - 1, 1).getDay() + 6) % 7, now = today(), turn = (by) => () => { const to = new Date(year, month - 1 + by, 1); S.month = key(to).slice(0, 7); S.day = null; show('calendar'); };
    S.day ??= now.startsWith(S.month) ? now : [...days.keys()].sort()[0] ?? null;
    const cells = Array.from({ length: new Date(year, month, 0).getDate() }, (_, at) => { const day = `${S.month}-${two(at + 1)}`, held = days.get(day) ?? []; return h('button', { class: 'day' + (day === now ? ' now' : '') + ['born', 'due', 'note'].filter((kind) => held.some((one) => one.kind === kind)).map((kind) => ' ' + kind).join(''), 'aria-pressed': String(day === S.day), 'aria-label': said(day) + (held.length ? ', ' + many(held.length, 'thing') : ''), onclick: () => { S.day = day; show('calendar'); } }, h('b', {}, String(at + 1)), held.length > 0 && h('span', {}, held.find((one) => one.kind !== 'note')?.words ?? many(held.length, 'memory', 'memories'))); });
    const held = days.get(S.day) ?? [];
    return [h('div', { id: 'month' }, h('h1', { 'aria-live': 'polite' }, new Date(year, month - 1, 1).toLocaleDateString('en-GB', { month: 'long', year: 'numeric' })), S.month !== now.slice(0, 7) && h('button', { class: 'chip', onclick: () => { S.month = now.slice(0, 7); S.day = now; show('calendar'); } }, 'Today'), icon('Month before', 'M15 5l-7 7 7 7', turn(-1)), icon('Next month', 'M9 5l7 7-7 7', turn(1))),
      h('div', { class: 'cal' }, h('div', {}, h('div', { id: 'days' }, ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map((name) => h('i', {}, name)), Array.from({ length: first }, () => h('span')), cells),
      h('p', { class: 'key' }, [['note', 'Saved that day'], ['due', 'Task or deadline'], ['born', 'Birthday']].map(([kind, words]) => h('span', {}, h('span', { class: 'dot ' + kind }), words)))),
      S.day && h('section', { id: 'held' }, h('h2', {}, date(S.day).toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })), held.map((one) => h('button', { class: 'row', onclick: one.go ?? (() => open(one.in)) }, h('span', { class: 'dot ' + one.kind }), h('span', { class: 'say' }, one.words), one.beside && h('small', {}, one.beside))), !held.length && h('p', { class: 'none' }, 'Nothing on this day.')))];
  }

  // ---- Charts ----
  const point = (words, x, y) => { tip.textContent = words; tip.hidden = false; const wide = tip.offsetWidth; tip.style.left = Math.max(6, Math.min(innerWidth - wide - 6, x - wide / 2)) + 'px'; tip.style.top = Math.max(6, y - tip.offsetHeight - 12) + 'px'; };
  const away = () => { tip.hidden = true; };
  const number = (value) => value.toLocaleString('en-GB', { maximumFractionDigits: Math.abs(value) >= 1000 ? 0 : 1 });
  /** Even steps that hold all of these, from a round number to a round number. */
  function steps(low, high) { const raw = (high - low || Math.abs(high) || 1) / 3, size = 10 ** Math.floor(Math.log10(raw)), step = [1, 2, 2.5, 5, 10].map((one) => one * size).find((one) => one >= raw), from = Math.floor(low / step) * step, all = []; for (let at = from; all.length < 8; at += step) { all.push(+at.toFixed(6)); if (at >= high) break; } if (all.length < 2) all.push(+(from + step).toFixed(6)); return all; }
  function chart(id, title, figure, draw, rows) {
    const table = S.tables.has(id), box = h('div');
    const made = h('section', { class: 'chart' }, h('div', { class: 'head' }, h('h2', {}, title), h('button', { onclick: () => { S.tables.has(id) ? S.tables.delete(id) : S.tables.add(id); show('charts'); } }, table ? 'Show the chart' : 'Show the numbers')), figure, box);
    if (table) box.append(h('table', { class: 'numbers' }, h('tbody', {}, rows.map((cells) => h('tr', {}, cells.map((cell) => h('td', {}, cell))))))); else later.push(() => box.append(draw(box.clientWidth)));
    return made;
  }
  let later = [];
  function bars(all) {
    const most = Math.max(1, ...all.map((one) => one.value));
    return () => h('div', {}, all.map((one) => h('button', { class: 'bar', style: `--long:${one.value / most};--c:${one.tone ?? tone(2)}`, onclick: one.go }, h('span', {}, one.name), h('i', { 'aria-hidden': 'true' }), h('b', {}, number(one.value)))));
  }
  function trend(points, unit, colour) {
    return (wide) => {
      const high = 170, right = wide - 12, marks = steps(Math.min(...points.map((one) => one.value)), Math.max(...points.map((one) => one.value))), left = 14 + 8 * Math.max(...marks.map((one) => number(one).length)), start = +date(points[0].day), span = +date(points.at(-1).day) - start || 1;
      const x = (one) => (points.length === 1 ? (left + right) / 2 : left + 6 + (right - left - 12) * (+date(one.day) - start) / span), y = (value) => 10 + high * (1 - (value - marks[0]) / (marks.at(-1) - marks[0]));
      const ring = svg('circle', { r: 6, fill: 'var(--second)', stroke: 'var(--ground)', 'stroke-width': 2, opacity: 0 }), cross = svg('line', { y1: 10, y2: 10 + high, stroke: 'var(--quiet)', opacity: 0 });
      const made = svg('svg', { height: high + 40, role: 'img', 'aria-label': points.map((one) => `${said(one.day)}: ${number(one.value)}`).join(', '), style: 'cursor:pointer;--c:' + colour }, svg('rect', { width: wide, height: high + 40, fill: 'transparent' }), ...marks.flatMap((mark) => [svg('line', { class: 'grid', x1: left, x2: right, y1: y(mark), y2: y(mark) }), svg('text', { x: left - 8, y: y(mark) + 4, 'text-anchor': 'end' }, number(mark))]),
        cross, svg('polyline', { class: 'line', points: points.map((one) => `${x(one)},${y(one.value)}`).join(' '), fill: 'none', stroke: 'var(--second)', 'stroke-width': 2, 'stroke-linejoin': 'round', 'stroke-linecap': 'round' }), ...(points.length <= 14 ? points.map((one) => svg('circle', { cx: x(one), cy: y(one.value), r: 4, fill: 'var(--second)', stroke: 'var(--ground)', 'stroke-width': 2 })) : []), ring,
        svg('text', { x: left, y: high + 34 }, said(points[0].day)), ...(points.length > 1 ? [svg('text', { x: right, y: high + 34, 'text-anchor': 'end' }, said(points.at(-1).day))] : []));
      const nearest = (e) => { const at = e.clientX - made.getBoundingClientRect().left; return points.reduce((best, one) => (Math.abs(x(one) - at) < Math.abs(x(best) - at) ? one : best)); };
      made.onpointermove = made.onpointerdown = (e) => { const one = nearest(e), box = made.getBoundingClientRect(); for (const [mark, more] of [[ring, { cx: x(one), cy: y(one.value) }], [cross, { x1: x(one), x2: x(one) }]]) { for (const [name, value] of Object.entries(more)) mark.setAttribute(name, value); mark.setAttribute('opacity', 1); } point(`${said(one.day)}: ${number(one.value)}${unit ? ' ' + unit : ''}`, box.left + x(one), box.top + y(one.value)); };
      made.onpointerleave = () => { away(); ring.setAttribute('opacity', 0); cross.setAttribute('opacity', 0); }; made.onclick = (e) => { const one = nearest(e); if (e.detail === 2) { away(); open(one.in); } };
      return made;
    };
  }
  function charts() {
    later = []; const { memories, tracks } = S.brain, all = [], lines = [];
    const tops = [...inside(undefined).map((shelf, top) => ({ name: shelf.name, value: within(shelf).size, tone: tone(top), go: () => toShelf(shelf.id) })), ...(S.brain.layers?.unsorted.length ? [{ name: 'Not sorted', value: S.brain.layers.unsorted.length, tone: tone(-1), go: () => toShelf('unsorted') }] : [])];
    for (const [at, track] of tracks.entries()) {
      const { points } = track, last = points.at(-1), first = points[0], unit = track.unit, told = (value) => ('£$€'.includes(unit) && unit ? unit + number(value) : number(value) + (unit ? ' ' + unit : ''));
      lines.push(chart('track' + at, track.name, h('p', { style: 'margin:0 0 8px' }, h('span', { class: 'figure' }, told(last.value)), h('span', { class: 'quiet' }, ` on ${said(last.day)}` + (points.length > 1 ? `, from ${told(first.value)} on ${said(first.day)}` : ''))), trend(points, unit, tone(at % 2 ? 1 : 2)), points.toReversed().map((one) => [said(one.day), told(one.value)])));
    }
    if (lines.length) all.push(h('div', { class: 'tracks' }, lines));
    if (tops.length) all.push(chart('tops', 'Memories in each category', null, bars(tops), tops.map((one) => [one.name, String(one.value)])));
    const months = new Map(); for (const one of memories) { const month = key(new Date(one.created)).slice(0, 7); months.set(month, (months.get(month) ?? 0) + 1); }
    const saved = [...months].sort().slice(-12).map(([month, value]) => ({ name: said(month + '-01', { day: undefined, month: 'short', year: 'numeric' }), value, go: () => { S.month = month; S.day = null; show('calendar'); } }));
    all.push(chart('saved', 'Saved each month', null, bars(saved), saved.map((one) => [one.name, String(one.value)])));
    if (!tracks.length) all.push(h('p', { class: 'none' }, 'Say “log sleep 7 hours” to Jarvis, and your numbers get a chart here.'));
    return all;
  }

  // ---- Pictures, sketches and pages ----
  const pictured = (one) => (one.pictures ?? []).reduce((sum, [pages]) => sum + pages, 0);
  const seen = new Map();
  /** Fetched once, and only when it is looked at. */
  const fetched = (one, number) => { const at = one.id + ' ' + number; if (!seen.has(at)) seen.set(at, HOST.picture(one, number).catch((problem) => { seen.delete(at); throw problem; })); return seen.get(at); };
  function picture(one, small) {
    const all = pictured(one), image = h('img', { alt: one.name, hidden: true }), told = h('p', { class: 'quiet', role: 'status' }, 'Fetching the picture…'), count = h('span', { class: 'say quiet' }); let at = 0;
    const turn = async (to) => { at = to; count.textContent = `${at + 1} of ${all}`; before.disabled = !at; after.disabled = at === all - 1; told.hidden = false; told.textContent = 'Fetching the picture…'; try { const from = await fetched(one, to); if (at !== to) return; image.src = from; image.hidden = false; told.hidden = true; } catch { if (at === to) told.textContent = 'This picture isn’t here yet. It comes from your phone the next time that Jarvis is open there.'; } };
    const before = icon('Picture before', 'M15 5l-7 7 7 7', () => turn(at - 1)), after = icon('Next picture', 'M9 5l7 7-7 7', () => turn(at + 1));
    image.onclick = () => enlarge(image.src, one.name); image.tabIndex = 0; image.onkeydown = (e) => { if (e.key === 'Enter') enlarge(image.src, one.name); }; turn(0);
    return h('div', { class: small ? 'picture small' : 'picture' }, image, told, all > 1 && h('div', { class: 'turn' }, before, count, after));
  }
  function enlarge(from, name) { const shut = () => { over.remove(); removeEventListener('keydown', leave, true); }, leave = (e) => { if (e.key === 'Escape') { e.stopPropagation(); shut(); } }, over = h('div', { id: 'over', role: 'dialog', 'aria-label': name }, h('div', {}, h('img', { src: from, alt: name })), icon('Close', 'M6 6l12 12M18 6L6 18', shut)); over.firstChild.onclick = () => over.classList.toggle('near'); addEventListener('keydown', leave, true); document.body.append(over); over.lastChild.focus(); }
  function pictures() {
    const all = S.brain.memories.map((one, index) => [one, index]).filter(([one]) => pictured(one)).sort((a, b) => b[0].created - a[0].created);
    if (!all.length) return [h('p', { class: 'none' }, 'There are no pictures here yet. Your sketches, pictures and PDFs come from your phone, with Jarvis Test 0.4.6 preview 35 or newer.')];
    const grid = h('div', { id: 'grid' }, all.map(([one, index]) => { const place = h('div', { class: 'thumb' }), card = h('button', { ...coloured(topOf(index)), onclick: () => open(index) }, place, h('span', {}, one.name), h('small', {}, one.file === 'PDF' ? many(pictured(one), 'page') : one.file ? 'Picture' : many(pictured(one), 'sketch', 'sketches'))); card.look = async () => { try { place.replaceChildren(h('img', { src: await fetched(one, 0), alt: '' })); } catch { place.textContent = 'Not here yet'; } }; return card; }));
    // Only those that come into sight are fetched, a few at a time.
    const queue = []; let busy = 0; const next = () => { while (busy < 3 && queue.length) { busy++; queue.shift().look().finally(() => { busy--; next(); }); } };
    const eyes = new IntersectionObserver((some) => { for (const one of some) if (one.isIntersecting) { eyes.unobserve(one.target); queue.push(one.target); } next(); }, { root: page, rootMargin: '200px' }); for (const card of grid.children) eyes.observe(card);
    return [grid];
  }

  // ---- Files that the owner uploaded ----
  const F = { all: null, used: 0, room: 0, largest: 0, at: 0, picked: null, sending: null, said: '', deleting: null };
  const size = (bytes) => (bytes < 1000 ? many(bytes, 'byte') : bytes < 1e6 ? `${Math.round(bytes / 1000)} kB` : bytes < 1e9 ? `${number(bytes / 1e6)} MB` : `${number(bytes / 1e9)} GB`);
  const redraw = () => { if (S.view === 'files') show('files'); };
  const coding = (bytes) => { let text = ''; for (let at = 0; at < bytes.length; at += 8192) text += String.fromCharCode(...bytes.subarray(at, at + 8192)); return btoa(text); };
  async function listFiles() {
    F.at = Date.now();
    try { const got = await HOST.file({ list: {} }); Object.assign(F, { all: got.files, used: got.used, room: got.room, largest: got.largest }); } catch (problem) { F.said = problem.message; F.all ??= []; }
    redraw();
  }
  /** Sends what the owner picked, after they said yes to exactly these. */
  async function send() {
    const some = F.picked; F.picked = null; F.said = ''; let sent = 0;
    for (const one of some) {
      const step = { name: one.name, part: 0, of: `${sent + 1} of ${some.length}`, stop: false }; F.sending = step; redraw(); let id;
      try {
        const begun = await HOST.file({ begin: { name: one.name.slice(0, 200), type: one.type, size: one.size } }); id = begun.id;
        for (let at = 0; at < one.size; at += begun.piece) {
          if (step.stop) throw new Error('You stopped it.');
          const put = { id, number: at / begun.piece, data: coding(new Uint8Array(await one.slice(at, at + begun.piece).arrayBuffer())) };
          // A connection may drop for a moment, and the same piece may come twice.
          for (let turn = 0; ; turn++) try { await HOST.file({ put }); break; } catch (problem) { if (turn === 2 || step.stop) throw problem; await new Promise((done) => setTimeout(done, 1500)); }
          step.part = Math.min(1, (at + begun.piece) / one.size); redraw();
        }
        await HOST.file({ finish: { id } }); sent++;
      } catch (problem) { if (id) HOST.file({ drop: { id } }).catch(() => {}); F.said = `${one.name} wasn’t uploaded. ${problem.message}`; if (step.stop) break; }
    }
    F.sending = null; if (sent) F.said = [`${many(sent, 'file is', 'files are')} uploaded.`, F.said].filter(Boolean).join(' '); await listFiles();
  }
  async function download(file) {
    try {
      const parts = []; let had = 0; F.sending = { name: file.name, part: 0, down: true }; redraw();
      for (let number = 0; had < file.size; number++) { const { data } = await HOST.file({ get: { id: file.id, number } }), bytes = Uint8Array.from(atob(data), (one) => one.charCodeAt(0)); if (F.sending.stop) throw new Error('You stopped it.'); parts.push(bytes); had += bytes.length; F.sending.part = had / file.size; redraw(); }
      // Never opened here, whatever is in it, so it is only ever saved.
      const from = URL.createObjectURL(new Blob(parts, { type: 'application/octet-stream' })), link = h('a', { href: from, download: file.name }); document.body.append(link); link.click(); link.remove(); setTimeout(() => URL.revokeObjectURL(from), 60_000); F.said = '';
    } catch (problem) { F.said = `${file.name} wasn’t downloaded. ${problem.message}`; }
    F.sending = null; redraw();
  }
  function files() {
    if (!HOST.file) return [h('p', { class: 'none' }, 'Your files open on your own brain page and in the app, not here. You can ask the AI what is in one of them.')];
    // Something may have come from the phone since.
    if (Date.now() - F.at > 20_000 && !F.sending) listFiles();
    if (!F.all) return [h('p', { class: 'none' }, 'Looking for your files…')];
    const pick = h('input', { type: 'file', multiple: true, hidden: true, 'aria-label': 'Files to upload' }), words = [];
    pick.onchange = () => { const some = [...pick.files], fine = some.filter((one) => one.size > 0 && one.size <= F.largest); F.picked = fine.length ? fine : null; F.said = fine.length < some.length ? `${some.filter((one) => !fine.includes(one)).map((one) => one.name).join(', ')} can’t be uploaded. A file can’t be empty or larger than ${size(F.largest)}.` : ''; redraw(); };
    if (F.sending) words.push(h('div', { class: 'ask', role: 'status' }, h('p', {}, `${F.sending.down ? 'Downloading' : 'Uploading'} ${F.sending.name}` + (F.sending.of && !F.sending.of.endsWith(' of 1') ? `, ${F.sending.of}` : '')), h('i', { class: 'part', style: `--part:${F.sending.part}` }), h('div', { class: 'acts' }, h('button', { class: 'chip', onclick: () => { F.sending.stop = true; } }, 'Stop'))));
    else if (F.picked) words.push(h('div', { class: 'ask' }, h('h2', { tabindex: -1 }, F.picked.length === 1 ? 'Upload this file?' : `Upload these ${F.picked.length} files?`), F.picked.map((one) => h('p', { class: 'row' }, h('span', {}, one.name), h('small', {}, size(one.size)))),
      h('p', { class: 'quiet' }, 'They are stored locked on your memory server. AIs that you gave a key can read them when you ask.'), h('div', { class: 'acts' }, h('button', { class: 'chip solid', onclick: send }, 'Upload'), h('button', { class: 'chip', onclick: () => { F.picked = null; redraw(); } }, 'Cancel'))));
    else words.push(h('div', { class: 'acts' }, h('button', { class: 'chip solid', onclick: () => pick.click() }, 'Choose files to upload'), pick));
    if (F.said) words.push(h('p', { class: 'said', role: 'status' }, F.said));
    const row = (file) => h('div', { class: 'file' }, h('div', {}, h('b', {}, file.name), h('small', {}, `${size(file.size)}, uploaded ${said(key(new Date(file.added)))}`)), F.deleting === file.id ?
      h('div', { class: 'acts' }, h('button', { class: 'chip solid', onclick: async () => { F.deleting = null; try { await HOST.file({ drop: { id: file.id } }); F.said = `${file.name} is deleted.`; } catch (problem) { F.said = problem.message; } await listFiles(); } }, 'Delete for good'), h('button', { class: 'chip', onclick: () => { F.deleting = null; redraw(); } }, 'Keep')) :
      h('div', { class: 'acts' }, h('button', { class: 'chip', 'aria-label': 'Download ' + file.name, disabled: Boolean(F.sending), onclick: () => download(file) }, 'Download'), h('button', { class: 'chip', 'aria-label': 'Delete ' + file.name, disabled: Boolean(F.sending), onclick: () => { F.deleting = file.id; redraw(); } }, 'Delete')));
    return [...words, F.all.length ? h('div', { class: 'files' }, F.all.map(row)) : h('p', { class: 'none' }, 'No files yet. Whatever you upload here also shows in the app.'), F.all.length > 0 && h('p', { class: 'quiet' }, `${size(F.used)} of ${size(F.room)} used.`)];
  }

  // ---- Search ----
  function search() {
    const list = h('div', { class: 'found', 'aria-live': 'polite' }), field = h('input', { id: 'find', type: 'search', placeholder: 'Search your memories', 'aria-label': 'Search your memories', autocomplete: 'off', enterkeyhint: 'search' });
    let asked = 0;
    const look = () => {
      const words = field.value.toLowerCase().split(/\s+/).filter(Boolean), mine = ++asked; S.asked = field.value;
      const found = words.length ? S.brain.memories.flatMap((one, index) => (words.every((word) => `${one.name} ${one.text ?? one.begins}`.toLowerCase().includes(word)) ? [index] : [])) : S.brain.memories.map((_, index) => index);
      const fill = (some) => list.replaceChildren(...some.slice(0, 100).map((index) => row(index, said(key(new Date(memory(index).updated))))), ...(some.length ? [] : [h('p', { class: 'none' }, 'Nothing found.')]));
      fill(found);
      // Jarvis's server also finds what means the same in other words.
      if (words.length && HOST.asks) setTimeout(async () => { if (mine !== asked) return; try { const answer = JSON.parse((await HOST.tool('search_memory', { query: S.asked, limit: 20, everywhere: true })).content[0].text); if (mine === asked) fill([...new Set([...answer.map((one) => S.brain.memories.findIndex((other) => other.id === one.id)).filter((index) => index >= 0), ...found])]); } catch { /* The words alone have to do. */ } }, 500);
    };
    field.oninput = look; field.value = S.asked ?? ''; look(); setTimeout(() => field.focus({ preventScroll: true }));
    return [field, list];
  }

  // ---- One memory ----
  /** The words of a memory, with a box to see in front of each task. */
  function lines(text) {
    const all = []; let plain = [], code = false; const flush = () => { if (plain.length) all.push(h('p', {}, plain.join('\n'))); plain = []; };
    for (const line of text.split('\n')) { if (/^\s*```/.test(line)) code = !code; const task = !code && /^\s*[-*+] \[([ xX/])\] (.*)$/.exec(line); if (!task) { plain.push(line); continue; } flush(); all.push(h('p', { class: 'tick' + (task[1] === ' ' ? '' : task[1] === '/' ? ' half' : ' full') }, h('i', { 'aria-hidden': 'true' }), h('span', {}, task[2]))); }
    flush(); return all;
  }
  async function open(index) {
    const one = memory(index), beside = [...new Set(S.brain.links.filter((link) => link.includes(index)).map(([a, b]) => (a === index ? b : a)))], on = shelves().filter((shelf) => shelf.members.includes(index)); S.open = index;
    const words = h('div', { id: 'words' }), tell = (text) => words.replaceChildren(...lines(text)); tell(one.text ?? one.begins); sheet.setAttribute('style', '--c:' + tone(topOf(index)));
    sheet.replaceChildren(h('div', { class: 'head' }, h('h2', { tabindex: -1 }, one.name), icon('Close', 'M6 6l12 12M18 6L6 18', close)), pictured(one) ? picture(one) : '', words, h('p', { class: 'quiet', style: 'margin:0;font-size:13px' }, `${one.file ? 'From a file, saved' : 'Saved'} ${said(key(new Date(one.created)))}` + (key(new Date(one.updated)) === key(new Date(one.created)) ? '' : `, changed ${said(key(new Date(one.updated)))}`)),
      ...(on.length ? [h('h3', {}, 'In'), ...on.map((shelf) => h('button', { class: 'row', ...coloured(topOf(index)), onclick: () => { close(); toShelf(shelf.id); } }, h('span', {}, path(shelf))))] : []), ...(beside.length ? [h('h3', {}, 'Linked to'), ...beside.map((other) => row(other))] : []), ...(HOST.control ? [OWNER.acts(index, beside)] : []));
    sheet.hidden = false; sheet.scrollTop = 0; document.body.classList.add('reading'); sheet.querySelector('h2').focus({ preventScroll: true }); if (S.stage) window.memory.open(one.id); area(); HOST.looking(`The owner is looking at the memory “${one.name}” with the id ${one.id}.`);
    if (one.text === undefined && HOST.asks) try { one.text = JSON.parse((await HOST.tool('read_memory', { id: one.id })).content[0].text).text; if (S.open === index) tell(one.text); } catch { if (S.open === index && one.begins.length >= 160) tell(one.begins + '…'); }
  }
  /** Whether the owner is writing something that must not be taken away. */
  const writing = () => document.querySelector('#sheet form, .ask form') !== null;
  function close() { sheet.hidden = true; sheet.replaceChildren(); document.body.classList.remove('reading'); S.open = null; if (S.stage) window.memory.open(''); area(); renewed(); }
  /** Puts in what came while a memory was open, which would have been taken away under the reader's eyes. */
  function renewed() {
    if (!S.next || S.open !== null || writing()) return;
    S.brain = S.next; S.next = null; seen.clear(); S.kind = shelves().find((shelf) => shelf.id === S.kind?.id) ?? null;
    kinds(); map(); show(S.view);
  }

  // ---- Which view ----
  const fill = (title, ...parts) => page.replaceChildren(h('div', { class: 'in in-' + S.view }, title && h('h1', {}, title), parts));
  function show(view) {
    const same = view === S.view, at = page.scrollTop; S.view = view; away(); if (!same && !sheet.hidden && !writing()) close();
    for (const tab of $('tabs').children) tab.setAttribute('aria-selected', String(tab.dataset.view === view)); if (!S.brain) return;
    const isMap = view === 'map'; $('map').hidden = S.broken; $('below').hidden = !isMap || S.broken; page.hidden = isMap && !S.broken; document.body.classList.toggle('flat', S.broken); if (S.stage && !same && S.kind) { S.kind = null; kinds(); only(); } area();
    if (isMap && S.broken) fill('Map', h('p', { class: 'none' }, 'The map can’t be drawn here. These are your memories, those with the most links first.'), ...S.brain.memories.map((_, index) => [index, S.brain.links.filter((link) => link.includes(index)).length]).sort((a, b) => b[1] - a[1]).map(([index, count]) => row(index, many(count, 'link'))));
    else if (!isMap) { later = []; fill(view === 'calendar' ? null : VIEWS[view] ?? 'Search', ...{ layers, tasks, calendar, charts, pictures, files, search, controls: () => OWNER.controls() }[view]().flat().filter(Boolean)); for (const draw of later) draw(); page.scrollTop = same ? at : 0; }
    wait.hidden = !isMap || S.brain.memories.length > 0; if (!wait.hidden) wait.textContent = HOST.control ? 'Nothing is saved yet. Add your first memory with the plus at the top.' : 'Nothing is saved yet.';
  }

  // ---- Beginning ----
  $('tabs').append(...Object.entries(VIEWS).map(([view, name]) => { const tab = h('button', { role: 'tab', 'aria-selected': String(view === 'map'), onclick: () => show(view) }, name); tab.dataset.view = view; return tab; }));
  const tools = h('div', { id: 'tools' }); $('bar').append(tools);
  tools.append(icon('Search', 'M16 16l5 5M10.5 18a7.5 7.5 0 1 1 0-15 7.5 7.5 0 0 1 0 15z', () => show('search')));
  const large = icon('Full screen', 'M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5', () => HOST.full()); large.hidden = true; tools.append(large);
  if (HOST.mine) tools.append(icon('Connect a device, and lock this page', 'M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3', HOST.mine));

  if (HOST.control) tools.prepend(icon('New memory', 'M12 5v14M5 12h14', () => OWNER.write(null)));
  /** For controls.js: what the owner can change here. */
  window.VIEW = {
    S, h, icon, many, said, key, memory, shelves, inside, path, sheet, show, close, open, row, size,
    /** Shows something in the sheet that isn't a memory. */
    lay(...parts) { S.open ??= -1; sheet.setAttribute('style', '--c:' + tone(2)); sheet.replaceChildren(...parts); sheet.hidden = false; sheet.scrollTop = 0; document.body.classList.add('reading'); area(); },
  };

  const HEIGHT = 600;
  HOST.fresh = (brain) => { S.next = brain; renewed(); };
  HOST.context = (more) => {
    if (more.availableDisplayModes) HOST.modes = more.availableDisplayModes; if (more.displayMode) HOST.mode = more.displayMode; large.hidden = !HOST.modes.includes('fullscreen');
    const room = more.containerDimensions ?? {}; if (room.maxHeight) HOST.most = room.maxHeight;
    // The frame is as tall as the page says it is, and everything longer scrolls inside it.
    if (HOST.mode !== 'fullscreen' && !('height' in room)) HOST.height(Math.min(HEIGHT, HOST.most ?? HEIGHT));
    const edge = more.safeAreaInsets; if (edge) document.documentElement.style.setProperty('--bar', (small() ? 56 : 64) + (HOST.mode === 'fullscreen' ? edge.top : 0) + 'px'), $('bar').style.paddingTop = (HOST.mode === 'fullscreen' ? edge.top : 0) + 'px';
  };
  HOST.result = async (result) => {
    const { view, month } = result.structuredContent ?? {}; S.month = /^\d{4}-\d\d$/.test(month) ? month : today().slice(0, 7);
    try {
      if (result.isError) throw new Error(result.content?.[0]?.text);
      S.brain = result._meta?.['jarvis/brain'] ?? result.structuredContent?.brain ?? (await HOST.tool('brain_page_data')).structuredContent.brain;
      kinds(); map(); show(Object.hasOwn(VIEWS, view ?? '') ? view : 'map');
    } catch (problem) { wait.hidden = false; wait.textContent = problem.message || 'Your memories didn’t arrive. Ask for the brain again.'; }
  };
  addEventListener('resize', () => { area(); if (S.view === 'charts') show('charts'); });
  addEventListener('keydown', (e) => { if (e.key === 'Escape' && !sheet.hidden && !writing()) close(); });
  HOST.start().catch((problem) => { wait.textContent = ['OperationError', 'DataError', 'InvalidCharacterError'].includes(problem.name) ? 'This link isn’t complete. Copy all of it, or ask for a new one.' : problem.message; });
}
