import { guestDoor } from "../lib/doors.js";
import { entry } from "../lib/turso.js";

/** For the AIs that the owner has let in. */
export default { fetch: (request) => guestDoor(request, entry()) };
