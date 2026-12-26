/*
 * The phone's own rules for notes, from Privacy.kt in core/. The two must stay the same, because what the phone would turn
 * down must not be readable here until then.
 */

const phrase = (text, more = "") => new RegExp(`\\b(?:${text})\\b`, `i${more}`);

const RULES = [
  phrase(
    "pass ?(?:word|code|phrase|key)s?|pins?(?: (?:code|number)s?)?|cvv2?|cvc|security (?:code|number|answer|question)s?|" +
      "(?:card|account|sort|iban|national insurance|social security|ni|passport|driving licen[cs]e|tax|nhs) ?(?:number|code|no)s?|" +
      "iban|(?:credit|debit|bank) (?:card|details?)s?|(?:api|secret|private|encryption|licen[cs]e|recovery|backup) (?:key|code|token)s?|" +
      "seed phrase|recovery phrase|access token|auth(?:entication|enticator)? code|verification code|one[- ]time (?:code|password)|otp|2fa|" +
      "memorable (?:word|information|date)|log ?in (?:details|is|code)|" +
      "(?:door|gate|alarm|safe|entry|key ?pad|padlock|lock|access|unlock|garage|building|voicemail) (?:code|combination|combo)s?|" +
      "combination (?:to|for|is|of)|mother's maiden name|mum's maiden name",
  ),
  /(?<![\d+])(?:\d[ -]?){12,18}\d(?!\d)/,
  phrase("(?:(?:oh|zero|one|two|three|four|five|six|seven|eight|nine|double|triple)[ ,-]+){7,}\\w+"),
  // Eight or more characters mixing letters, digits and symbols, such as "Tr0ub4dor&3".
  /(?<!\S)(?=\S*[A-Za-z])(?=\S*\d)(?=\S*[!#$%^&*_=+?~|\\<>{}[\]])\S{8,}(?!\S)/,
  /\b(?=\w*[A-Za-z])(?=\w*\d)\w{20,}\b/,
  // A key that says whose it is, such as "sk-…" or "ghp_…".
  /\b(?:sk|pk|rk|xox[a-z]|gh[a-z]|github|glpat)[-_](?=[\w-]*\d)[\w-]{12,}/i,
];

const NOT_SECRET = phrase("(?:linear |convex |affine |good |best )?combination of", "g");
const FORMULA = /\S*[()=^{}<>|\\]\S*/g;

const tidy = (text) => text.replace(/[’‘]/g, "'").replace(/\s+/g, " ").trim();
const holds = (text) => RULES.some((rule) => rule.test(text));

/** Passwords, PINs, card numbers and the like. "P(A|B)=0.5" and "a linear combination of vectors" are mathematics. */
export function holdsSecret(text) {
  const plain = tidy(text).replace(NOT_SECRET, "");
  return holds(plain) && holds(plain.replace(FORMULA, "x"));
}
