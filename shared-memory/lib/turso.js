import { createClient } from "@libsql/client/web";
import { SharedMemory } from "./memory.js";

let made;

/** The owner's database, which Vercel names in these two settings when Turso is added to the project. */
export function memory() {
  made ??= new SharedMemory(createClient({ url: process.env.TURSO_DATABASE_URL, authToken: process.env.TURSO_AUTH_TOKEN, intMode: "number" }));
  return made;
}
