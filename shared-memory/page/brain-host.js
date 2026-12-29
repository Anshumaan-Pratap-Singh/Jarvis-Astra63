// Where the page is open: in an AI's chat, which it talks to as MCP Apps say, or in a browser with a link that
// an AI got, or at the address that lasts, see brain-door.js.
{
  const chat = window.parent !== window, open = new Map(), PROTOCOL = '2026-01-26';
  let count = 0;
  const say = (message) => window.parent.postMessage({ jsonrpc: '2.0', ...message }, '*');
  const ask = (method, params) => new Promise((done, failed) => { const id = ++count; open.set(id, { done, failed }); say({ id, method, params }); });

  const HOST = window.HOST = {
    chat, asks: chat || DOOR !== null, mine: DOOR?.mine, file: DOOR?.file, control: DOOR?.control, modes: [], mode: 'inline', result: () => {}, context: () => {},
    /** What a tool of Jarvis's server answers. Rejected when the AI doesn't let the page ask. */
    async tool(name, given = {}) {
      const checked = (answer) => { if (answer.isError) throw new Error(answer.content?.[0]?.text ?? 'Refused'); return answer; };
      if (DOOR) return checked(await DOOR.tool(name, given));
      return checked(await Promise.race([ask('tools/call', { name, arguments: given }), new Promise((_, failed) => setTimeout(failed, 25_000, new Error('No answer')))]));
    },
    /** The address of one of the pictures of a memory, counted from 0 through all of them. */
    async picture(memory, number) {
      if (HOST.asks) { const image = (await HOST.tool('see_picture', { id: memory.id, number: number + 1 })).content.find((one) => one.type === 'image'); if (!image) throw new Error('No picture came'); return 'data:image/jpeg;base64,' + image.data; }
      let page = number; const [, id, key] = memory.pictures.find(([pages]) => page < pages || ((page -= pages), false));
      const data = new Uint8Array(await fetched({ picture: id, page }, `picture ${id} ${page}`, key)); let text = ''; for (let at = 0; at < data.length; at += 8192) text += String.fromCharCode(...data.subarray(at, at + 8192)); return 'data:image/jpeg;base64,' + btoa(text);
    },
    /** Tells the AI what its owner is looking at, so that "this one" means something. */
    looking: (text) => { if (chat && HOST.can?.updateModelContext) ask('ui/update-model-context', { content: [{ type: 'text', text }] }).catch(() => {}); },
    full: () => ask('ui/request-display-mode', { mode: HOST.mode === 'fullscreen' ? 'inline' : 'fullscreen' }).then(({ mode }) => HOST.context({ displayMode: mode })).catch(() => {}),
    height: (height) => { if (chat) say({ method: 'ui/notifications/size-changed', params: { width: innerWidth, height } }); },
  };

  function heard({ source, data }) {
    if (source !== window.parent || data?.jsonrpc !== '2.0') return;
    if (data.method === undefined) {
      const waiting = open.get(data.id);
      open.delete(data.id);
      if (data.error) waiting?.failed(new Error(data.error.message)); else waiting?.done(data.result ?? {});
    } else if (data.method === 'ui/notifications/tool-result') HOST.result(data.params ?? {});
    else if (data.method === 'ui/notifications/host-context-changed') HOST.context(data.params ?? {});
    else if (data.id !== undefined) say(['ping', 'ui/resource-teardown'].includes(data.method) ? { id: data.id, result: {} } : { id: data.id, error: { code: -32601, message: 'There is no such method.' } });
  }

  const bytes = (text) => Uint8Array.from(atob(text.replace(/-/g, '+').replace(/_/g, '/')), (one) => one.charCodeAt(0));
  const fetched = async (what, about, key) => {
    const reply = await fetch('/see?' + new URLSearchParams({ box: linked(), ...what }));
    if (!reply.ok) throw new Error('This link has stopped working. Ask for a new one.');
    const box = new Uint8Array(await reply.arrayBuffer());
    return crypto.subtle.decrypt({ name: 'AES-GCM', iv: box.subarray(0, 12), additionalData: new TextEncoder().encode(about) }, await crypto.subtle.importKey('raw', bytes(key), 'AES-GCM', false, ['decrypt']), box.subarray(12));
  };
  const linked = () => new URLSearchParams(location.search).get('of');
  /** What lies behind the link. Its key stands behind the # and never leaves the browser. */
  async function behindLink() {
    const id = linked(), key = location.hash.slice(1);
    if (!id || !key) throw new Error('Ask an AI that Jarvis has let in to show your brain. It gives you a link to this page.');
    const opened = await fetched({}, 'view ' + id, key);
    return new Response(new Blob([opened]).stream().pipeThrough(new DecompressionStream('gzip'))).json();
  }

  HOST.start = async () => {
    if (DOOR) return DOOR.start();
    if (!chat) return HOST.result({ structuredContent: { brain: await behindLink() } });
    window.addEventListener('message', heard);
    const { hostContext = {}, hostCapabilities = {} } = await ask('ui/initialize', { protocolVersion: PROTOCOL, appInfo: { name: 'jarvis-brain', version: '1' }, appCapabilities: { availableDisplayModes: ['inline', 'fullscreen'] } });
    HOST.can = hostCapabilities;
    say({ method: 'ui/notifications/initialized' });
    HOST.context(hostContext);
  };
}
