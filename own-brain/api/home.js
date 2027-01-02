import { homeDoor } from "../lib/doors.js";
import { entry } from "../lib/turso.js";

/** The bare address: to the page for a browser, and the same as /mcp for an AI. */
export default { fetch: (request) => homeDoor(request, entry()) };
