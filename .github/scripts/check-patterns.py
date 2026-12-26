"""Checks every text pattern with ICU, the engine that Android uses. Java accepts some that Android rejects, and then the
app crashes on the first request that needs one. AndroidPatternsTest writes the list. Needs PyICU."""
import base64
import pathlib
import re
import sys

import icu

FLAGS = (2, 4, 8, 16, 32)  # The same numbers in Java and ICU: ignore case, comments, many lines, literal, dot matches all.
found = [(int(flags), base64.b64decode(text).decode()) for flags, text in (line.split() for line in open("core/build/patterns.txt"))]
# Patterns that are made inside a function, where they hold nothing that is worked out at run time. One that is joined
# from several pieces is whole only in the list.
for file in [*pathlib.Path("core/src/main").rglob("*.kt"), *pathlib.Path("app/src/main").rglob("*.kt")]:
    for text in re.findall(r'\bRegex\(\s*"""((?:(?!""").)*)"""(?!\s*\+)', file.read_text(), re.S):
        if "$" not in re.sub(r"\$(?![{\w])", "", text):
            found.append((0, text))
rejected = 0
for flags, text in found:
    try:
        icu.RegexPattern.compile(text, sum(flag for flag in FLAGS if flags & flag))
    except icu.ICUError as error:
        rejected += 1
        print("Android rejects this pattern:", error, "\n   ", text)
print(len(found), "patterns checked,", rejected, "rejected")
sys.exit(1 if rejected or len(found) < 100 else 0)
