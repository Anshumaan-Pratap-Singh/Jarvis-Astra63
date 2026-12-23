import { ownerDoor } from "../lib/doors.js";
import { memory } from "../lib/turso.js";

/** For the phone. */
export default { fetch: (request) => ownerDoor(request, memory(), process.env.PHONE_CODE) };
