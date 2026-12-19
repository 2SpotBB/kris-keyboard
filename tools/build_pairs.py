"""Builds app/src/main/assets/dict/th_pairs.bin from the Thai National Corpus bigram counts (CC0-1.0).

Usage: python3 tools/build_pairs.py <path to 201705_2gram.txt>
Get it with: pip install pythainlp; python3 -c "from pythainlp.corpus import tnc; tnc.bigram_word_freqs()"
(the file lands in ~/pythainlp-data/201705_2gram.txt).

Format: big-endian int32 count N, then N records sorted by (left, right):
int32 left word id, int32 right word id, uint16 count (capped at 65535).
Word ids are positions in th.tsv, counted the same way Dictionary counts ranks (unique, non-empty, file order).
"""
import struct
import sys
from pathlib import Path

MIN_COUNT = 10
root = Path(__file__).resolve().parent.parent / "app/src/main/assets/dict"
ids = {}
for line in (root / "th.tsv").read_text(encoding="utf-8").splitlines():
    w = line.split("\t")[0]
    if w and w not in ids:
        ids[w] = len(ids)

pairs = {}
for line in Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
    p = line.split("\t")
    if len(p) < 3:
        continue
    a, b = ids.get(p[0]), ids.get(p[1])
    if a is None or b is None:
        continue
    c = int(p[2])
    if c >= MIN_COUNT:
        pairs[(a, b)] = min(pairs.get((a, b), 0) + c, 65535)

out = bytearray(struct.pack(">i", len(pairs)))
for (a, b), c in sorted(pairs.items()):
    out += struct.pack(">iiH", a, b, c)
(root / "th_pairs.bin").write_bytes(bytes(out))
print(len(pairs), "pairs,", len(out) // 1024, "KB")
