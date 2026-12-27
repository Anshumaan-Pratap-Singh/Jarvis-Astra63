import { seeDoor } from "../lib/doors.js";
import { entry } from "../lib/turso.js";

/** The page, for a link that an AI got for the owner. */
export default { fetch: (request) => seeDoor(request, entry().store) };
