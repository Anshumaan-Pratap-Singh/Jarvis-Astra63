import { brainDoor } from "../lib/doors.js";
import { memory } from "../lib/turso.js";

/** The page with the owner's brain at an address that lasts, behind a link and a code from their authenticator app. */
export default { fetch: (request) => brainDoor(request, memory()) };
