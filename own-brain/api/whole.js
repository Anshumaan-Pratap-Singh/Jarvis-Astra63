import { siteOf } from "../lib/doors.js";
import { aboutWhole } from "../lib/oauth.js";

/** Tells an AI that was given the address without /mcp who lets it in here. */
export default { fetch: (request) => aboutWhole(siteOf(request)) };
