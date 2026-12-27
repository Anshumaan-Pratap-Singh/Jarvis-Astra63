import { siteOf } from "../lib/doors.js";
import { aboutServer } from "../lib/oauth.js";

/** Tells an AI how to sign in. */
export default { fetch: (request) => aboutServer(siteOf(request)) };
