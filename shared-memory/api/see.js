import { seeDoor } from "../lib/doors.js";
import { memory } from "../lib/turso.js";

/** The page with the owner's brain, for a link that an AI got for them. */
export default { fetch: (request) => seeDoor(request, memory()) };
