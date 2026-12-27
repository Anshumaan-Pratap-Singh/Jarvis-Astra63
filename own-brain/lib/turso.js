import { createClient } from "@libsql/client/web";
import { Entry } from "./entry.js";
import { Store } from "./memory.js";

let made;

/** The owner's database, which Vercel names in two settings when Turso is added to the project, and who gets in there. */
export function entry() {
  made ??= new Entry(new Store(createClient({ url: process.env.TURSO_DATABASE_URL, authToken: process.env.TURSO_AUTH_TOKEN, intMode: "number" })), process.env.SETUP_CODE);
  return made;
}
