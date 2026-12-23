import { guestDoor } from "../lib/doors.js";
import { memory } from "../lib/turso.js";

/** For the AIs that the phone has given a key. */
export default { fetch: (request) => guestDoor(request, memory()) };
