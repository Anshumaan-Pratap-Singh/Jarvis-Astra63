// The page around the brain map: its views, and the sheet with one memory. What memories say is only ever put in as text.
{
  const $ = (id) => document.getElementById(id), canvas = $('c'), page = $('page'), sheet = $('sheet'), tip = $('tip'), wait = $('wait');
  const VIEWS = { map: 'Map', layers: 'Layers', tasks: 'Tasks', calendar: 'Calendar', charts: 'Charts', pictures: 'Pictures' }, PALETTE = ['#fff2e2', '#d8142a', '#ffb648', '#ff7a1c', '#080203', '#4d0312'];
  const S = { brain: null, view: 'map', open: null, kind: null, month: null, day: null, unfolded: new Set(), tables: new Set(), stage: false, broken: false };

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
  const row = (index, beside) => h('button', { class: 'row', onclick: () => open(index) }, h('span', {}, memory(index).name), beside && h('span', { class: 'quiet' }, beside));

  // ---- The map: the same one as in the app ----
  window.Jarvis = { ready() { S.stage = true; map(); }, picked(id) { const index = S.brain?.memories.findIndex((one) => one.id === id) ?? -1; if (index < 0) close(); else open(index); }, failed(why) { console.warn(why); S.broken = true; if (S.brain) show(S.view); } };
  const MOST_BALLS = 1000;
  function map() {
    if (!S.stage || !S.brain) return;
    const { memories, links } = S.brain, balls = memories.slice(0, MOST_BALLS), short = (name) => (name.length <= 26 ? name : name.slice(0, 26).replace(/\s+\S*$/, '') + '…');
    window.memory.dress(JSON.stringify(PALETTE)); window.memory.still(matchMedia('(prefers-reduced-motion: reduce)').matches);
    // The oldest first, as the app hands them over, so that they get the same places on the brain.
    window.memory.load(JSON.stringify({ nodes: [...balls].sort((a, b) => a.created - b.created).map((one) => [one.id, short(one.name), one.kind === 'fact' ? 0 : one.byJarvis ? 2 : 1]), links: links.filter((link) => link.every((index) => index < MOST_BALLS)).map((link) => link.map((index) => memories[index].id)), near: [] }));
    only(); area();
  }
  /** Lets what isn't in a category step back. */
  function only() {
    if (!S.stage) return; const inIt = S.kind && new Set([...within(S.kind)].map((index) => memory(index).id));
    for (const node of window.memory.nodes()) node.kind = inIt?.has(node.id) ? 7 : 0;
    window.memory.only(inIt ? 7 : -1);
  }
  function area() { if (!S.stage) return; const low = !sheet.hidden && innerWidth < 760 ? sheet.offsetTop : innerHeight - ($('kinds').hidden ? 8 : 52); window.memory.area(52, Math.max(low, 190)); }
  function kinds() {
    const tops = inside(undefined).filter((shelf) => within(shelf).size);
    $('kinds').replaceChildren(...(tops.length ? [null, ...tops] : []).map((shelf) => h('button', { class: 'chip', 'aria-pressed': String(S.kind === shelf), onclick: () => { S.kind = shelf; kinds(); only(); } }, shelf ? shelf.name : 'Everything')));
  }

  // ---- Layers ----
  function layers() {
    if (!S.brain.layers) return [h('p', { class: 'none' }, 'Your categories haven’t come from your phone yet. Open Jarvis there once.')];
    const fold = (id, name, count, parts) => {
      const open = S.unfolded.has(id), box = h('div', { class: 'inside', hidden: !open }, open ? parts() : null);
      const head = h('button', { class: 'row shelf', 'aria-expanded': String(open), onclick: () => { const now = box.hidden; box.hidden = !now; head.setAttribute('aria-expanded', String(now)); if (now) { S.unfolded.add(id); if (!box.childNodes.length) box.append(...parts()); } else S.unfolded.delete(id); } }, h('span', { class: 'say' }, name), h('span', { class: 'quiet' }, many(count, 'memory', 'memories')));
      return [head, box];
    };
    const plan = (shelf) => [shelf.goal && 'Goal: ' + shelf.goal, shelf.step && 'Next step: ' + shelf.step, shelf.due && 'Deadline: ' + (/^\d{4}-\d\d-\d\d$/.test(shelf.due) ? said(shelf.due) : shelf.due)].filter(Boolean).map((text) => h('p', { class: 'plan' }, text));
    const tree = (shelf) => fold(shelf.id, shelf.name, within(shelf).size, () => { const all = [...plan(shelf), ...inside(shelf.id).flatMap(tree), ...shelf.members.map((index) => row(index))]; return all.length ? all : [h('p', { class: 'none' }, 'Nothing in it yet.')]; });
    const { unsorted } = S.brain.layers;
    return [...inside(undefined).flatMap(tree), ...(unsorted.length ? fold('unsorted', 'Not sorted', unsorted.length, () => unsorted.map((index) => row(index))) : [])];
  }

  // ---- Tasks ----
  function tasks() {
    const now = today(), all = [...S.brain.tasks].sort((a, b) => ((a.due ?? '9') + (a.time ?? '99') < (b.due ?? '9') + (b.time ?? '99') ? -1 : 1));
    if (!all.length) return [h('p', { class: 'none' }, 'You have no tasks yet. Say “add a task” to Jarvis, or write a line that begins with - [ ] in a note.')];
    const card = (task) => { const late = task.due < now && task.state !== 'done'; return h('button', { class: 'task' + (task.state === 'done' ? ' done' : ''), onclick: () => open(task.in) }, task.words, (task.due || task.repeat) && h('small', { class: late ? 'late' : '' }, [task.due && (late ? 'Overdue since ' : 'Due ') + said(task.due) + (task.time ? ' at ' + task.time : ''), task.repeat].filter(Boolean).join(', ')), h('small', {}, memory(task.in).name)); };
    return [h('div', { id: 'board' }, [['to do', 'To do'], ['doing', 'Doing'], ['done', 'Done']].map(([state, title]) => { const some = all.filter((task) => task.state === state); return h('section', {}, h('h2', {}, title, h('span', { class: 'quiet' }, String(some.length))), some.map(card), !some.length && h('p', { class: 'none' }, 'Nothing here.')); }))];
  }

  // ---- Calendar ----
  function onDays(month) {
    const days = new Map(), add = (day, what) => { if (day?.startsWith(month)) days.set(day, [...(days.get(day) ?? []), what]); }, [year] = month.split('-').map(Number);
    for (const one of S.brain.birthdays) { const last = new Date(year, one.month, 0).getDate(); add(`${year}-${two(one.month)}-${two(Math.min(one.day, last))}`, { kind: 'born', words: `${one.who[0].toUpperCase() + one.who.slice(1)}’s birthday` + (one.year && year > one.year ? `, turning ${year - one.year}` : ''), in: one.in }); }
    for (const shelf of shelves()) add(shelf.due, { kind: 'due', words: 'Deadline of ' + shelf.name, go: () => { S.unfolded.add(shelf.id); for (let at = shelf; (at = shelves().find((one) => one.id === at.parent));) S.unfolded.add(at.id); show('layers'); } });
    for (const task of S.brain.tasks) add(task.due, { kind: 'due', words: (task.state === 'done' ? 'Done: ' : '') + task.words, beside: task.time, in: task.in });
    S.brain.memories.forEach((one, index) => add(key(new Date(one.created)), { kind: 'note', words: one.name, in: index }));
    return days;
  }
  function calendar() {
    const [year, month] = S.month.split('-').map(Number), days = onDays(S.month), first = (new Date(year, month - 1, 1).getDay() + 6) % 7, now = today(), turn = (by) => () => { const to = new Date(year, month - 1 + by, 1); S.month = key(to).slice(0, 7); S.day = null; show('calendar'); };
    S.day ??= now.startsWith(S.month) ? now : [...days.keys()].sort()[0] ?? null;
    const cells = Array.from({ length: new Date(year, month, 0).getDate() }, (_, at) => { const day = `${S.month}-${two(at + 1)}`, held = days.get(day) ?? []; return h('button', { class: day === now ? 'now' : '', 'aria-pressed': String(day === S.day), 'aria-label': said(day) + (held.length ? ', ' + many(held.length, 'thing') : ''), onclick: () => { S.day = day; show('calendar'); } }, String(at + 1), h('span', { class: 'dots' }, ['born', 'due', 'note'].filter((kind) => held.some((one) => one.kind === kind)).map((kind) => h('span', { class: 'dot ' + kind })))); });
    const held = days.get(S.day) ?? [];
    return [h('div', { id: 'month' }, h('h2', { 'aria-live': 'polite' }, new Date(year, month - 1, 1).toLocaleDateString('en-GB', { month: 'long', year: 'numeric' })), S.month !== now.slice(0, 7) && h('button', { class: 'chip', onclick: () => { S.month = now.slice(0, 7); S.day = now; show('calendar'); } }, 'Today'), icon('Month before', 'M15 5l-7 7 7 7', turn(-1)), icon('Next month', 'M9 5l7 7-7 7', turn(1))),
      h('div', { id: 'days' }, ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map((name) => h('i', {}, name)), Array.from({ length: first }, () => h('span')), cells),
      h('p', { class: 'key' }, [['note', 'Saved that day'], ['due', 'Task or deadline'], ['born', 'Birthday']].map(([kind, words]) => h('span', {}, h('span', { class: 'dot ' + kind }), words))),
      S.day && h('section', { id: 'held' }, h('h2', {}, date(S.day).toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })), held.map((one) => h('button', { class: 'row', onclick: one.go ?? (() => open(one.in)) }, h('span', { class: 'dot ' + one.kind }), h('span', { class: 'say' }, one.words), one.beside && h('span', { class: 'quiet' }, one.beside))), !held.length && h('p', { class: 'none' }, 'Nothing on this day.'))];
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
    return (wide) => {
      const line = 34, left = Math.min(wide * .42, 24 + 7.4 * Math.max(...all.map((one) => one.name.length))), most = Math.max(1, ...all.map((one) => one.value)), short = (name) => { const fit = Math.floor((left - 12) / 7); return name.length <= fit ? name : name.slice(0, fit - 1) + '…'; };
      return svg('svg', { height: all.length * line, role: 'img', 'aria-label': all.map((one) => `${one.name}: ${one.value}`).join(', ') }, ...all.map((one, at) => {
        const long = Math.max(one.value ? 3 : 0, (wide - left - 44) * one.value / most), y = at * line + 7, end = Math.min(4, long), group = svg('g', { style: 'cursor:pointer' }, svg('rect', { x: 0, y: at * line, width: wide, height: line, fill: 'transparent' }), svg('text', { x: 0, y: y + 15 }, short(one.name)), svg('path', { d: `M${left} ${y}h${long - end}a${end} ${end} 0 0 1 ${end} ${end}v${20 - 2 * end}a${end} ${end} 0 0 1 ${-end} ${end}h${end - long}z`, fill: 'var(--second)' }), svg('text', { x: left + long + 8, y: y + 15, class: 'value' }, number(one.value)));
        group.onpointermove = (e) => point(`${one.name}: ${number(one.value)}`, e.clientX, e.clientY); group.onpointerleave = away; group.onclick = () => { away(); one.go?.(); };
        return group;
      }));
    };
  }
  function trend(points, unit) {
    return (wide) => {
      const high = 170, right = wide - 12, marks = steps(Math.min(...points.map((one) => one.value)), Math.max(...points.map((one) => one.value))), left = 14 + 8 * Math.max(...marks.map((one) => number(one).length)), start = +date(points[0].day), span = +date(points.at(-1).day) - start || 1;
      const x = (one) => (points.length === 1 ? (left + right) / 2 : left + 6 + (right - left - 12) * (+date(one.day) - start) / span), y = (value) => 10 + high * (1 - (value - marks[0]) / (marks.at(-1) - marks[0]));
      const ring = svg('circle', { r: 6, fill: 'var(--second)', stroke: 'var(--ground)', 'stroke-width': 2, opacity: 0 }), cross = svg('line', { y1: 10, y2: 10 + high, stroke: 'var(--quiet)', opacity: 0 });
      const made = svg('svg', { height: high + 40, role: 'img', 'aria-label': points.map((one) => `${said(one.day)}: ${number(one.value)}`).join(', '), style: 'cursor:pointer' }, svg('rect', { width: wide, height: high + 40, fill: 'transparent' }), ...marks.flatMap((mark) => [svg('line', { class: 'grid', x1: left, x2: right, y1: y(mark), y2: y(mark) }), svg('text', { x: left - 8, y: y(mark) + 4, 'text-anchor': 'end' }, number(mark))]),
        cross, svg('polyline', { points: points.map((one) => `${x(one)},${y(one.value)}`).join(' '), fill: 'none', stroke: 'var(--second)', 'stroke-width': 2, 'stroke-linejoin': 'round', 'stroke-linecap': 'round' }), ...(points.length <= 14 ? points.map((one) => svg('circle', { cx: x(one), cy: y(one.value), r: 4, fill: 'var(--second)', stroke: 'var(--ground)', 'stroke-width': 2 })) : []), ring,
        svg('text', { x: left, y: high + 34 }, said(points[0].day)), ...(points.length > 1 ? [svg('text', { x: right, y: high + 34, 'text-anchor': 'end' }, said(points.at(-1).day))] : []));
      const nearest = (e) => { const at = e.clientX - made.getBoundingClientRect().left; return points.reduce((best, one) => (Math.abs(x(one) - at) < Math.abs(x(best) - at) ? one : best)); };
      made.onpointermove = made.onpointerdown = (e) => { const one = nearest(e), box = made.getBoundingClientRect(); for (const [mark, more] of [[ring, { cx: x(one), cy: y(one.value) }], [cross, { x1: x(one), x2: x(one) }]]) { for (const [name, value] of Object.entries(more)) mark.setAttribute(name, value); mark.setAttribute('opacity', 1); } point(`${said(one.day)}: ${number(one.value)}${unit ? ' ' + unit : ''}`, box.left + x(one), box.top + y(one.value)); };
      made.onpointerleave = () => { away(); ring.setAttribute('opacity', 0); cross.setAttribute('opacity', 0); }; made.onclick = (e) => { const one = nearest(e); if (e.detail === 2) { away(); open(one.in); } };
      return made;
    };
  }
  function charts() {
    later = []; const { memories, tracks } = S.brain, all = [];
    const tops = [...inside(undefined).map((shelf) => ({ name: shelf.name, value: within(shelf).size, go: () => { S.unfolded.add(shelf.id); show('layers'); } })), ...(S.brain.layers?.unsorted.length ? [{ name: 'Not sorted', value: S.brain.layers.unsorted.length, go: () => { S.unfolded.add('unsorted'); show('layers'); } }] : [])];
    for (const [at, track] of tracks.entries()) {
      const { points } = track, last = points.at(-1), first = points[0], unit = track.unit, told = (value) => ('£$€'.includes(unit) && unit ? unit + number(value) : number(value) + (unit ? ' ' + unit : ''));
      all.push(chart('track' + at, track.name, h('p', { style: 'margin:0 0 8px' }, h('span', { class: 'figure' }, told(last.value)), h('span', { class: 'quiet' }, ` on ${said(last.day)}` + (points.length > 1 ? `, from ${told(first.value)} on ${said(first.day)}` : ''))), trend(points, unit), points.toReversed().map((one) => [said(one.day), told(one.value)])));
    }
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
    const grid = h('div', { id: 'grid' }, all.map(([one, index]) => { const place = h('div', { class: 'thumb' }), card = h('button', { onclick: () => open(index) }, place, h('span', {}, one.name), h('small', { class: 'quiet' }, one.file === 'PDF' ? many(pictured(one), 'page') : one.file ? 'Picture' : many(pictured(one), 'sketch', 'sketches'))); card.look = async () => { try { place.replaceChildren(h('img', { src: await fetched(one, 0), alt: '' })); } catch { place.textContent = 'Not here yet'; } }; return card; }));
    // Only those that come into sight are fetched, a few at a time.
    const queue = []; let busy = 0; const next = () => { while (busy < 3 && queue.length) { busy++; queue.shift().look().finally(() => { busy--; next(); }); } };
    const eyes = new IntersectionObserver((some) => { for (const one of some) if (one.isIntersecting) { eyes.unobserve(one.target); queue.push(one.target); } next(); }, { root: page, rootMargin: '200px' }); for (const card of grid.children) eyes.observe(card);
    return [grid];
  }

  // ---- Search ----
  function search() {
    const list = h('div', { 'aria-live': 'polite' }), field = h('input', { id: 'find', type: 'search', placeholder: 'Search your memories', 'aria-label': 'Search your memories', autocomplete: 'off', enterkeyhint: 'search' });
    let asked = 0;
    const look = () => {
      const words = field.value.toLowerCase().split(/\s+/).filter(Boolean), mine = ++asked; S.asked = field.value;
      const found = words.length ? S.brain.memories.flatMap((one, index) => (words.every((word) => `${one.name} ${one.text ?? one.begins}`.toLowerCase().includes(word)) ? [index] : [])) : S.brain.memories.map((_, index) => index);
      const fill = (some) => list.replaceChildren(...some.slice(0, 100).map((index) => row(index, said(key(new Date(memory(index).updated))))), ...(some.length ? [] : [h('p', { class: 'none' }, 'Nothing found.')]));
      fill(found);
      // Jarvis's server also finds what means the same in other words.
      if (words.length && HOST.asks) setTimeout(async () => { if (mine !== asked) return; try { const answer = JSON.parse((await HOST.tool('search_memory', { query: S.asked, limit: 20 })).content[0].text); if (mine === asked) fill([...new Set([...answer.map((one) => S.brain.memories.findIndex((other) => other.id === one.id)).filter((index) => index >= 0), ...found])]); } catch { /* The words alone have to do. */ } }, 500);
    };
    field.oninput = look; field.value = S.asked ?? ''; look(); setTimeout(() => field.focus({ preventScroll: true }));
    return [field, list];
  }

  // ---- One memory ----
  async function open(index) {
    const one = memory(index), beside = [...new Set(S.brain.links.filter((link) => link.includes(index)).map(([a, b]) => (a === index ? b : a)))], on = shelves().filter((shelf) => shelf.members.includes(index)); S.open = index;
    const words = h('div', { id: 'words' }, one.text ?? one.begins);
    sheet.replaceChildren(h('div', { class: 'head' }, h('h2', { tabindex: -1 }, one.name), icon('Close', 'M6 6l12 12M18 6L6 18', close)), pictured(one) ? picture(one) : '', words, h('p', { class: 'quiet', style: 'margin:0;font-size:13px' }, `${one.file ? 'From a file, saved' : 'Saved'} ${said(key(new Date(one.created)))}` + (key(new Date(one.updated)) === key(new Date(one.created)) ? '' : `, changed ${said(key(new Date(one.updated)))}`)),
      ...(on.length ? [h('h3', {}, 'In'), ...on.map((shelf) => h('button', { class: 'row', onclick: () => { for (let at = shelf; at; at = shelves().find((other) => other.id === at.parent)) S.unfolded.add(at.id); close(); show('layers'); } }, path(shelf)))] : []), ...(beside.length ? [h('h3', {}, 'Linked to'), ...beside.map((other) => row(other))] : []));
    sheet.hidden = false; sheet.scrollTop = 0; sheet.querySelector('h2').focus({ preventScroll: true }); if (S.stage) window.memory.open(one.id); area(); HOST.looking(`The owner is looking at the memory “${one.name}” with the id ${one.id}.`);
    if (one.text === undefined && HOST.asks) try { one.text = JSON.parse((await HOST.tool('read_memory', { id: one.id })).content[0].text).text; if (S.open === index) words.textContent = one.text; } catch { if (S.open === index && one.begins.length >= 160) words.textContent = one.begins + '…'; }
  }
  function close() { sheet.hidden = true; S.open = null; if (S.stage) window.memory.open(''); area(); renewed(); }
  /** Puts in what came while a memory was open, which would have been taken away under the reader's eyes. */
  function renewed() {
    if (!S.next || S.open !== null) return;
    S.brain = S.next; S.next = null; seen.clear(); S.kind = shelves().find((shelf) => shelf.id === S.kind?.id) ?? null;
    kinds(); map(); show(S.view);
  }

  // ---- Which view ----
  function show(view) {
    const same = view === S.view, at = page.scrollTop; S.view = view; away(); if (!same && !sheet.hidden) close();
    for (const tab of $('tabs').children) tab.setAttribute('aria-selected', String(tab.dataset.view === view)); if (!S.brain) return;
    const isMap = view === 'map'; for (const one of [canvas, $('names'), $('kinds')]) one.style.visibility = isMap && !S.broken ? '' : 'hidden'; page.hidden = isMap && !S.broken;
    if (isMap && S.broken) page.replaceChildren(h('p', { class: 'none' }, 'The map can’t be drawn here. These are your memories, those with the most links first.'), ...S.brain.memories.map((_, index) => [index, S.brain.links.filter((link) => link.includes(index)).length]).sort((a, b) => b[1] - a[1]).map(([index, count]) => row(index, many(count, 'link'))));
    else if (!isMap) { later = []; page.replaceChildren(...{ layers, tasks, calendar, charts, pictures, search }[view]().flat().filter(Boolean)); for (const draw of later) draw(); page.scrollTop = same ? at : 0; }
    wait.hidden = !isMap || S.brain.memories.length > 0; if (!wait.hidden) wait.textContent = 'Nothing is saved yet.';
  }

  // ---- Beginning ----
  $('tabs').append(...Object.entries(VIEWS).map(([view, name]) => { const tab = h('button', { role: 'tab', 'aria-selected': String(view === 'map'), onclick: () => show(view) }, name); tab.dataset.view = view; return tab; }));
  $('bar').append(icon('Search', 'M16 16l5 5M10.5 18a7.5 7.5 0 1 1 0-15 7.5 7.5 0 0 1 0 15z', () => show('search')));
  const large = icon('Full screen', 'M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5', () => HOST.full()); large.hidden = true; $('bar').append(large);
  if (HOST.leave) $('bar').append(icon('Sign out', 'M14 4H6v16h8M10 12h11M17 8l4 4-4 4', HOST.leave));
  const HEIGHT = 600;
  HOST.fresh = (brain) => { S.next = brain; renewed(); };
  HOST.context = (more) => {
    if (more.availableDisplayModes) HOST.modes = more.availableDisplayModes; if (more.displayMode) HOST.mode = more.displayMode; large.hidden = !HOST.modes.includes('fullscreen');
    const room = more.containerDimensions ?? {}; if (room.maxHeight) HOST.most = room.maxHeight;
    // The frame is as tall as the page says it is, and everything longer scrolls inside it.
    if (HOST.mode !== 'fullscreen' && !('height' in room)) HOST.height(Math.min(HEIGHT, HOST.most ?? HEIGHT));
    const edge = more.safeAreaInsets; if (edge) document.documentElement.style.setProperty('--bar', 52 + (HOST.mode === 'fullscreen' ? edge.top : 0) + 'px'), $('bar').style.paddingTop = (HOST.mode === 'fullscreen' ? edge.top : 0) + 'px';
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
  addEventListener('keydown', (e) => { if (e.key === 'Escape' && !sheet.hidden) close(); });
  HOST.start().catch((problem) => { wait.textContent = ['OperationError', 'DataError', 'InvalidCharacterError'].includes(problem.name) ? 'This link isn’t complete. Copy all of it, or ask for a new one.' : problem.message; });
}
