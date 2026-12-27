/** A mistake in what was sent, in words that the sender may see. */
export class Refused extends Error {}

/** The memories here were locked by a phone with another key, so this one can neither read nor replace them by accident. */
export class OtherPhone extends Error {}
