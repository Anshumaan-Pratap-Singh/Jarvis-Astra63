import { createHmac, hkdfSync, randomBytes, timingSafeEqual } from "node:crypto";
import qrcode from "qrcode-generator";

/*
 * The six digits that Google Authenticator and others like it show, as RFC 6238 says: a new code every 30 seconds, worked
 * out from the time and a secret that the app got once, from a QR code.
 */

const STEP_S = 30;
const LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

/** 160 random bits, as RFC 4226 advises, in letters that an app takes. */
export const newSecret = () => Array.from(randomBytes(32), (byte) => LETTERS[byte % 32]).join("");
export const isSecret = (text) => typeof text === "string" && /^[A-Z2-7]{32}$/.test(text);

const bytesOf = (secret) => {
  const bits = [...secret].map((letter) => LETTERS.indexOf(letter).toString(2).padStart(5, "0")).join("");
  return Buffer.from(bits.match(/.{8}/g).map((byte) => parseInt(byte, 2)));
};

export function codeAt(secret, step) {
  const count = Buffer.alloc(8);
  count.writeBigUInt64BE(BigInt(step));
  const sum = createHmac("sha1", bytesOf(secret)).update(count).digest();
  return String((sum.readUInt32BE(sum[19] & 15) & 0x7fffffff) % 1_000_000).padStart(6, "0");
}

export const stepAt = (time) => Math.floor(time / 1000 / STEP_S);

/**
 * Which step [code] belongs to, or null if it is wrong. A clock may be half a minute off.
 *
 * @param after The step of the last code that was taken. No code works twice, so one that somebody saw is worth nothing.
 */
export function stepOf(secret, code, after, time = Date.now()) {
  if (typeof code !== "string" || !/^\d{6}$/.test(code)) return null;
  const now = stepAt(time);
  return [now, now - 1, now + 1].find((step) => step > after && timingSafeEqual(Buffer.from(codeAt(secret, step)), Buffer.from(code))) ?? null;
}

/** What the app reads from the QR code, and the code itself. */
export function invitation(secret) {
  const uri = `otpauth://totp/My%20brain?secret=${secret}&issuer=My%20brain`;
  return { secret, uri, ...squares(uri) };
}

/** [text] as a QR code: how many squares wide it is, and the dark ones as an SVG path. */
export function squares(text) {
  const code = qrcode(0, "M");
  code.addData(text);
  code.make();
  const size = code.getModuleCount();
  let path = "";
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) if (code.isDark(y, x)) path += `M${x} ${y}h1v1h-1z`;
  return { size, path };
}

// ---- While the page is open ----

const signed = (secret, until) => createHmac("sha256", Buffer.from(hkdfSync("sha256", secret, "", "own brain: open page", 32))).update(String(until)).digest("base64url");

/** Proof that somebody gave a right code. Whoever has the link still can't make one, because it takes the secret. */
export const passFor = (secret, until) => `${until}.${signed(secret, until)}`;

/** @param since Passes that were given before this are worth nothing any more. */
export function isPass(secret, pass, lasts, since = 0, time = Date.now()) {
  const [, until, sign] = /^(\d{13})\.([\w-]{43})$/.exec(pass ?? "") ?? [];
  return until !== undefined && Number(until) > time && Number(until) - lasts >= since && timingSafeEqual(Buffer.from(sign), Buffer.from(signed(secret, until)));
}
