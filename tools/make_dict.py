"""Build assets/words.txt from AOSP's en_wordlist.combined.gz.

usage: make_dict.py en_wordlist.combined.gz

Each output line is one frequency character ('!' = offensive, higher = more common)
followed by the word. Lines are sorted by keypad digits, then most common first,
which is the order Dictionary.java binary-searches.
"""
import gzip, os, re, sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets", "words.txt")
KEYS = dict(zip("abcdefghijklmnopqrstuvwxyz", "22233344455566677778889999"))
MIN_FREQ = 20        # below this it is mostly noise
MIN_FREQ_SHORT = 100  # two-letter entries are mostly obscure abbreviations...
KEEP_SHORT = {"hi", "ha", "ah", "yo", "um", "uh", "ox"}  # ...except these

rows = []
for line in gzip.open(sys.argv[1], "rt", encoding="utf-8"):
    if not line.startswith(" word="):
        continue
    f = dict(p.split("=", 1) for p in line.strip().split(",") if "=" in p)
    word, freq, flags = f["word"], int(f["f"]), f.get("flags", "")
    if not re.fullmatch(r"[A-Za-z]+('[A-Za-z]+)*", word) or "not_a_word" in f or "nonword" in flags:
        continue
    if len(word) == 1 and word not in ("a", "I"):
        continue  # Dictionary.java offers every single letter itself
    if freq < (MIN_FREQ_SHORT if len(word) == 2 and word not in KEEP_SHORT else MIN_FREQ):
        continue
    bad = "offensive" in flags or "possibly_offensive" in f
    digits = "".join(KEYS[c] for c in word.lower() if c != "'")
    rows.append((digits, bad, -freq, word))
rows.sort()
with open(OUT, "w", encoding="ascii", newline="\n") as o:
    for _, bad, freq, word in rows:
        o.write(("!" if bad else chr(34 + -freq // 3)) + word + "\n")
print(len(rows), "words")
