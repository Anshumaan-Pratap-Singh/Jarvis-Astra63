import { siteOf } from "../lib/doors.js";
import { aboutResource } from "../lib/oauth.js";

/** Tells an AI who lets it in here. */
export default { fetch: (request) => aboutResource(siteOf(request)) };
