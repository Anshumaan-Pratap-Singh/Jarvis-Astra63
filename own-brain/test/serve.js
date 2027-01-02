import { createServer } from "node:http";
import { pathToFileURL } from "node:url";
import { createClient } from "@libsql/client";
import { brainDoor, guestDoor, homeDoor, seeDoor, siteOf } from "../lib/doors.js";
import { Entry } from "../lib/entry.js";
import { Store } from "../lib/memory.js";
import { aboutResource, aboutServer, aboutWhole, register, token } from "../lib/oauth.js";

// The real brain on this computer: node test/serve.js <database file> <port> <setup code>. For trying it out only.
const [file, port, code] = process.argv.slice(2);
const entry = new Entry(new Store(createClient({ url: pathToFileURL(file).href })), code);
const DOORS = {
  "/": (request) => homeDoor(request, entry),
  "/brain": (request) => brainDoor(request, entry), "/mcp": (request) => guestDoor(request, entry), "/see": seeDoor,
  "/token": (request) => token(request, entry, siteOf(request)), "/register": register,
  "/.well-known/oauth-protected-resource": (request) => aboutWhole(siteOf(request)), "/.well-known/oauth-protected-resource/mcp": (request) => aboutResource(siteOf(request)),
  "/.well-known/oauth-authorization-server": (request) => aboutServer(siteOf(request)),
};
createServer(async (asked, reply) => {
  const parts = [];
  for await (const part of asked) parts.push(part);
  const request = new Request(`http://localhost:${port}${asked.url}`, { method: asked.method, headers: asked.headers, body: parts.length ? Buffer.concat(parts) : undefined });
  const answer = await (DOORS[new URL(request.url).pathname] ?? (() => new Response(null, { status: 404 })))(request);
  reply.writeHead(answer.status, Object.fromEntries(answer.headers)).end(Buffer.from(await answer.arrayBuffer()));
}).listen(Number(port), "127.0.0.1", () => console.log(`http://localhost:${port}/brain`));
