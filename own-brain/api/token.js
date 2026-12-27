import { siteOf } from "../lib/doors.js";
import { token } from "../lib/oauth.js";
import { entry } from "../lib/turso.js";

/** Where an AI swaps the owner's yes for a token. */
export default { fetch: (request) => token(request, entry(), siteOf(request)) };
