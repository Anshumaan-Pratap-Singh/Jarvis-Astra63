const EMPTY = new Set(("a an and any are as at be been but by can could did do does for from had has have he her him his how i if in is it its just me my of on or our she so " +
  "some tell that the their them then there these they this those to us was we were what when where which who whose why will with would you your about").split(" "));

/** The telling words of a text, without endings and accents, so that "Cafés" finds "cafe". Hindi keeps its marks, which are its vowels. */
export function wordsOf(text) {
  const plain = text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").normalize("NFC").toLowerCase().replace(/['’]s\b/g, "");
  return [...new Set((plain.match(/[\p{L}\p{M}\p{N}]+/gu) ?? []).filter((word) => !EMPTY.has(word)).map(stem))];
}

/** Rough, but the same for what is asked and what is stored, which is all it has to be. */
function stem(word) {
  if (word.length < 4 || !/^[a-z]+$/.test(word)) return word;
  let short = word;
  if (/(?:ss|sh|ch|x|z)es$/.test(short)) short = short.slice(0, -2);
  else if (/ies$/.test(short)) short = `${short.slice(0, -3)}y`;
  else if (/[^su]s$/.test(short)) short = short.slice(0, -1);
  for (const ending of ["ing", "ed"]) {
    if (short.endsWith(ending) && /[aeiouy].*$/.test(short.slice(0, -ending.length)) && short.length - ending.length > 2) {
      short = short.slice(0, -ending.length).replace(/([bdfgmnprt])\1$/, "$1");
      break;
    }
  }
  return short.length > 3 ? short.replace(/e$/, "").replace(/y$/, "i") : short;
}
