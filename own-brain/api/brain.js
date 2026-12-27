import { brainDoor } from "../lib/doors.js";
import { entry } from "../lib/turso.js";

/** The owner's page. */
export default { fetch: (request) => brainDoor(request, entry()) };
