import { createHash } from "node:crypto";
import { Refused } from "./refused.js";

/*
 * How an AI signs in by itself, as MCP and OAuth 2.1 say: it finds out where to ask, says who it is, sends the owner to their
 * own page, gets a code from there, and swaps that for a token. Nothing is stored until the owner has said yes.
 *
 * An AI's id holds what it said about itself, in plain sight. That needs no signature, because anybody may say anything
 * here. What counts is that the owner sees where the answer goes, and that it goes nowhere else.
 */

const SCOPE = "memory";
const LONGEST_ID = 4_000;
const MOST_ADDRESSES = 10;

/** Apps on the owner's computer that are called by an address of their own. No others, because some such addresses run code. */
const APPS = ["cursor:", "vscode:", "vscode-insiders:", "windsurf:", "claude:"];
const HERE = ["localhost", "127.0.0.1", "[::1]"];

const OPEN = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "Content-Type, Authorization, MCP-Protocol-Version", "Cache-Control": "no-store" };
const say = (thing, status = 200) => Response.json(thing, { status, headers: OPEN });
const wrong = (error, error_description, status = 400) => say({ error, error_description }, status);

/** Where an AI reads who lets it in. The server says so whenever it turns an AI away. */
export const RESOURCE_AT = "/.well-known/oauth-protected-resource/mcp";
/** For an AI whose owner gave it the address without /mcp. An AI refuses a server that says it is another one than it was given. */
export const WHOLE_AT = "/.well-known/oauth-protected-resource";
export const challenge = (site, at = RESOURCE_AT) => `Bearer resource_metadata="${site}${at}", scope="${SCOPE}"`;

const about = (resource, site) => say({ resource, authorization_servers: [site], scopes_supported: [SCOPE], bearer_methods_supported: ["header"], resource_name: "My brain" });
export const aboutResource = (site) => about(`${site}/mcp`, site);
export const aboutWhole = (site) => about(site, site);

export const aboutServer = (site) => say({
  issuer: site, authorization_endpoint: `${site}/brain`, token_endpoint: `${site}/token`, registration_endpoint: `${site}/register`, scopes_supported: [SCOPE],
  response_types_supported: ["code"], response_modes_supported: ["query"], grant_types_supported: ["authorization_code", "refresh_token"], token_endpoint_auth_methods_supported: ["none"],
  code_challenge_methods_supported: ["S256"], authorization_response_iss_parameter_supported: true,
});

/** An address that an answer may be sent to, or null. */
function addressOf(text) {
  if (typeof text !== "string" || text.length > 500 || !URL.canParse(text)) return null;
  const address = new URL(text);
  if (address.hash || address.username || address.password) return null;
  return address.protocol === "https:" || (address.protocol === "http:" && HERE.includes(address.hostname)) || APPS.includes(address.protocol) ? address : null;
}

const isHere = (address) => address.protocol === "http:";

export async function register(request) {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: OPEN });
  if (request.method !== "POST") return wrong("invalid_request", "Use POST.", 405);
  const sent = await request.json().catch(() => null);
  const addresses = sent?.redirect_uris;
  if (!Array.isArray(addresses) || !addresses.length || addresses.length > MOST_ADDRESSES || !addresses.every(addressOf)) return wrong("invalid_redirect_uri", "Give one to ten https or local addresses.");
  const name = typeof sent.client_name === "string" ? tidy(sent.client_name) : "";
  const client_id = Buffer.from(JSON.stringify({ n: name, r: addresses })).toString("base64url");
  if (client_id.length > LONGEST_ID) return wrong("invalid_client_metadata", "That is too long.");
  return say({ client_id, client_id_issued_at: Math.floor(Date.now() / 1000), client_name: name || undefined, redirect_uris: addresses, grant_types: ["authorization_code", "refresh_token"], response_types: ["code"], token_endpoint_auth_method: "none", scope: SCOPE }, 201);
}

const tidy = (name) => name.replace(/[^\p{L}\p{N} .,()&+-]/gu, "").replace(/\s+/g, " ").trim().slice(0, 40);

function clientOf(id) {
  try {
    if (typeof id !== "string" || id.length > LONGEST_ID) return null;
    const { n, r } = JSON.parse(Buffer.from(id, "base64url").toString());
    return typeof n === "string" && Array.isArray(r) && r.every(addressOf) ? { name: tidy(n), addresses: r } : null;
  } catch {
    return null;
  }
}

/** Whether [asked] is one of these. On the owner's own computer the port may be another each time (RFC 8252). */
function isAmong(asked, addresses) {
  if (addresses.includes(asked)) return true;
  const address = addressOf(asked);
  const plain = (one) => `${one.hostname}${one.pathname}${one.search}`;
  return address !== null && isHere(address) && addresses.map(addressOf).some((one) => isHere(one) && plain(one) === plain(address));
}

/** All of this site is one server, whichever of its addresses the AI was given. */
const fitsSite = (resource, site) => resource === undefined || (URL.canParse(resource) && new URL(resource).origin === site);

/** What an AI asks the owner for, checked. @param given What stood in the address that it sent the owner to. */
export function askedFor(given, site) {
  const client = clientOf(given?.client_id);
  if (!client) throw new Refused("This AI didn’t say who it is. Start again there.");
  if (!isAmong(given.redirect_uri, client.addresses)) throw new Refused("This request would send the answer somewhere else than the AI said before. Don’t go on with it.");
  if (given.response_type !== "code" || given.code_challenge_method !== "S256" || !/^[\w-]{43}$/.test(given.code_challenge ?? "")) throw new Refused("This AI asks in a way that isn’t safe enough.");
  if (!fitsSite(given.resource, site)) throw new Refused("This request is about another server.");
  const address = new URL(given.redirect_uri);
  return { name: client.name, to: address.host || address.protocol.replace(":", ""), here: isHere(address), client: given.client_id, address: given.redirect_uri, challenge: given.code_challenge, state: typeof given.state === "string" ? given.state : undefined };
}

/** Where the owner's browser goes with their answer. */
export function answerTo({ address, state }, site, answer) {
  const to = new URL(address);
  for (const [name, value] of Object.entries({ ...answer, state, iss: site })) if (value !== undefined) to.searchParams.set(name, value);
  return to.href;
}

export async function token(request, entry, site) {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: OPEN });
  if (request.method !== "POST") return wrong("invalid_request", "Use POST.", 405);
  const sent = Object.fromEntries(new URLSearchParams((await request.text()).slice(0, 20_000)));
  if (!fitsSite(sent.resource, site)) return wrong("invalid_target", "That is another server.");
  const isToken = (text) => /^[\w-]{43}$/.test(text ?? "");
  let given;
  if (sent.grant_type === "authorization_code") {
    const proof = createHash("sha256").update(sent.code_verifier ?? "").digest("base64url");
    given = isToken(sent.code) ? await entry.swap(sent.code, "code", (about) => about.client === sent.client_id && about.challenge === proof && (sent.redirect_uri === undefined || about.address === sent.redirect_uri)) : null;
  } else if (sent.grant_type === "refresh_token") {
    given = isToken(sent.refresh_token) ? await entry.swap(sent.refresh_token, "refresh", (about) => about.client === sent.client_id) : null;
  } else return wrong("unsupported_grant_type", "Use authorization_code or refresh_token.");
  return given ? say({ access_token: given.access, token_type: "Bearer", expires_in: given.seconds, refresh_token: given.refresh, scope: SCOPE }) : wrong("invalid_grant", "That code or token doesn't work any more.");
}
