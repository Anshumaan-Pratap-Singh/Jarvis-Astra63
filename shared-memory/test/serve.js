import { createHash } from "node:crypto";
import { createServer } from "node:http";
import { pathToFileURL } from "node:url";
import { createClient } from "@libsql/client";
import { brainDoor, guestDoor, ownerDoor, seeDoor } from "../lib/doors.js";
import { SharedMemory } from "../lib/memory.js";

// The real server on this computer, for core's TwoDevicesTest: node serve.js <database file>. It prints its port, lets the
// first phone in that comes, and ends together with whoever started it.
const memory = new SharedMemory(createClient({ url: pathToFileURL(process.argv[2]).href }), async () => null);
let code;
// With "before", it answers as a server from before 5.0 does, which doesn't take the main copy.
const before = process.argv[3] === "before";
const server = createServer(async (asked, reply) => {
  const parts = [];
  for await (const part of asked) parts.push(part);
  const request = new Request(`http://here${asked.url}`, { method: asked.method, headers: asked.headers, body: parts.length ? Buffer.concat(parts) : undefined });
  if (asked.url === "/owner") code ??= createHash("sha256").update(asked.headers.authorization.slice("Bearer ".length)).digest("hex");
  if (before && asked.url === "/owner" && Buffer.concat(parts).toString().startsWith('{"main"')) return void reply.writeHead(400).end("{}");
  const answer = asked.url === "/owner" ? await ownerDoor(request, memory, code) : asked.url.startsWith("/see") ? seeDoor() : asked.url === "/brain" ? await brainDoor(request, memory) : await guestDoor(request, memory);
  reply.writeHead(answer.status, Object.fromEntries(answer.headers)).end(Buffer.from(await answer.arrayBuffer()));
}).listen(0, "127.0.0.1", () => console.log(server.address().port));
process.stdin.on("end", () => process.exit()).resume();
