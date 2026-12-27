import { createCipheriv, createDecipheriv, createHmac, createPrivateKey, createPublicKey, diffieHellman, generateKeyPairSync, hkdfSync, randomBytes } from "node:crypto";
import { deflateRawSync, inflateRawSync } from "node:zlib";

/*
 * Everything the owner said is stored locked. The key to it is worked out from the phone's own key, which arrives with
 * each request and is never stored. Another AI has a key of its own: a lock is worked out from it, and the phone's next
 * visit puts the key to the memories behind that lock. So whoever reads the database learns nothing, and an AI still
 * needs nothing but its key.
 */

/** Unpacking takes longer than unlocking, and a search opens every box, so what is short isn't packed. */
const SHORT = 2_000;

/** Stands before what isn't packed. Nothing that is packed can begin with it, so boxes from before stay readable. */
const PLAIN = Buffer.from([0x07]);

const derived = (secret, purpose, salt = "") => Buffer.from(hkdfSync("sha256", secret, salt, `jarvis memory: ${purpose}`, 32));

function locked(key, about, bytes) {
  const once = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", key, once).setAAD(Buffer.from(about));
  return Buffer.concat([once, cipher.update(bytes), cipher.final(), cipher.getAuthTag()]);
}

function unlocked(key, about, box) {
  const bytes = Buffer.from(box);
  const cipher = createDecipheriv("aes-256-gcm", key, bytes.subarray(0, 12), { authTagLength: 16 }).setAAD(Buffer.from(about)).setAuthTag(bytes.subarray(-16));
  return Buffer.concat([cipher.update(bytes.subarray(12, -16)), cipher.final()]);
}

/** For something that isn't for whoever has the vault's key, but for whoever has this one. */
export const closedWith = locked;
export const openedWith = unlocked;

export class Vault {
  constructor(key) {
    this.key = key;
    this.marking = derived(key, "marks");
  }

  static ofPhone(phoneKey) {
    return new Vault(derived(phoneKey, "memories"));
  }

  /** @param about What this is and whose, so that no box can be passed off as another. */
  close(about, thing) {
    const bytes = Buffer.from(JSON.stringify(thing));
    return locked(this.key, about, bytes.length > SHORT ? deflateRawSync(bytes) : Buffer.concat([PLAIN, bytes]));
  }

  open(about, box) {
    const bytes = unlocked(this.key, about, box);
    return JSON.parse(bytes[0] === PLAIN[0] ? bytes.toString("utf8", 1) : inflateRawSync(bytes));
  }

  /** For what needs no packing and is read as it is. */
  closeBytes(about, bytes) {
    return locked(this.key, about, bytes);
  }

  openBytes(about, box) {
    return unlocked(this.key, about, box);
  }

  /** A key for one picture only, so that a link can open it without opening anything else. */
  keyFor(picture) {
    return derived(this.key, `picture ${picture}`);
  }

  /** The same text always has the same mark, and nobody without the key can check a guess against it. */
  mark(text) {
    return createHmac("sha256", this.marking).update(text).digest("hex");
  }

  /** The key to this vault, for whoever has the guest's key that [lock] was made from. */
  behind(lock) {
    const once = generateKeyPairSync("x25519");
    const front = raw(once.publicKey);
    return Buffer.concat([front, locked(derived(diffieHellman({ privateKey: once.privateKey, publicKey: publicOf(lock) }), "guest", Buffer.concat([front, lock])), "guest", this.key)]);
  }

  static ofGuest(guestKey, box) {
    const bytes = Buffer.from(box);
    const front = bytes.subarray(0, 32);
    const shared = diffieHellman({ privateKey: privateOf(guestKey), publicKey: publicOf(front) });
    return new Vault(unlocked(derived(shared, "guest", Buffer.concat([front, lockOf(guestKey)])), "guest", bytes.subarray(32)));
  }
}

/** For what only whoever brings the guest's key may open, and nobody else who has the vault. */
export const keyOfPage = (guestKey) => derived(guestKey, "page");

/** Anyone may see it: things can be put behind it, and only the guest's key opens it. */
export const lockOf = (guestKey) => raw(createPublicKey(privateOf(guestKey)));

const raw = (publicKey) => publicKey.export({ format: "der", type: "spki" }).subarray(-32);
const publicOf = (bytes) => createPublicKey({ key: Buffer.concat([Buffer.from("302a300506032b656e032100", "hex"), bytes]), format: "der", type: "spki" });
const privateOf = (guestKey) => createPrivateKey({ key: Buffer.concat([Buffer.from("302e020100300506032b656e04220420", "hex"), derived(guestKey, "lock")]), format: "der", type: "pkcs8" });
