/** A mistake in what was sent, in words that the sender may see. */
export class Refused extends Error {}

/** The memories here were locked by a phone with another key, so this one can neither read nor replace them by accident. */
export class OtherPhone extends Error {}
/** The copy here is the real one since the owner's phone handed it over, so nobody may replace or delete it as a whole. */
export class Moved extends Error {}

/** What only makes sense once the copy here is the real one, which it isn't yet. */
export class NotMoved extends Error {}
