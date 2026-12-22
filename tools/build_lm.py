"""Builds the autocorrect language model in app/src/main/assets/dict/.

  python3 tools/build_lm.py <201705_2gram.txt or -> <thai chat text> <symspell bigram file>

Thai: word and word-pair probabilities, half from the Thai National Corpus (CC0; th.tsv and the existing pair counts),
half from public social posts (wisesight-sentiment, CC0), so it knows how people chat as well as how they write.
English: word probabilities from en.tsv (wordfreq), pairs from SymSpell's bigram list (MIT).

tools/data/th_modern.txt: hand-written list of modern Thai words, loanwords and chat words, added at a modest frequency.

th_lm.tsv / en_lm.tsv: word TAB round(-100 ln p). th_pairs.bin / en_pairs.bin: big-endian int32 N, then N records
(int32 left id, int32 right id, uint16 round(-1000 ln p(right|left))) sorted by (left, right); ids are lines of *_lm.tsv.
"""
import math, re, struct, sys
from collections import Counter, defaultdict
from pathlib import Path
D = Path(__file__).resolve().parent.parent / "app/src/main/assets/dict"
tnc_file, chat_file, sym_file = sys.argv[1:4]
TYPOS = set("เปน อยุ่ ใด้ คุน เทอมินอล หงษ์ บุฟเฟ่ เด่ว พัพ".split())   # common slips, not words
def tsv(n):
    out = {}
    for l in (Path(__file__).parent / "data" / n).read_text(encoding="utf-8").splitlines():
        p = l.split("\t")
        if p[0] and p[0] not in out: out[p[0]] = int(p[1])
    return out
MODERN = (Path(__file__).parent / "data/th_modern.txt").read_text(encoding="utf-8").split()
def start_ok(c): return "\u0e01" <= c <= "\u0e2e" or c in "\u0e40\u0e41\u0e42\u0e43\u0e44"
def cluster_ok(run, i): return i >= len(run) or start_ok(run[i])
th = tsv("th.tsv"); T = sum(th.values())
for w in MODERN: th[w] = max(th.get(w, 0), T // 150000)   # modern and loan words the national corpus predates
runs = []
for l in open(chat_file, encoding="utf-8"):
    for r in re.findall(r"[\u0e01-\u0e4e]+", re.sub(r"(.)\1\1+", r"\1", l)): runs.append(r)
def segment(run, lp, unk=9.0):
    n = len(run); best = [1e9] * (n + 1); back = [None] * (n + 1); best[0] = 0
    for b in range(n):
        if best[b] >= 1e9: continue
        for e in range(b + 1, min(n, b + 20) + 1):
            w = run[b:e]; s = lp.get(w)
            if s is None:
                if not (cluster_ok(run, e) and start_ok(run[b])) or e - b > 8: 
                    if e - b != 1: continue
                s = unk + 3.2 * (e - b); k = 0
            else: k = 1
            if best[b] + s < best[e]: best[e] = best[b] + s; back[e] = (b, k)
    out = []; e = n
    while e: b, k = back[e]; out.append((run[b:e], k)); e = b
    return out[::-1]
lp = {w: -math.log((c + .3) / T) for w, c in th.items()}
chat = Counter()
for it in range(2):
    chat = Counter(); unk = Counter(); segs = []
    for r in runs:
        s = segment(r, lp); segs.append(s)
        for w, k in s: (chat if k else unk)[w] += 1
    N = sum(chat.values())
    if it == 0:   # everyday words the dictionary lacks (chat spellings, brands): seen often, whole syllables
        new = [w for w, c in unk.most_common() if c >= 12 and len(w) >= 3 and start_ok(w[0]) and w[1] != "\u0e4c" and w[2] != "\u0e4c"
               and not re.search("เเ|ๆๆ|[\u0e40-\u0e44]$", w) and w not in TYPOS]
        print("new chat words", len(new), new[:80])
        for w in new: lp[w] = -math.log(unk[w] / N); th.setdefault(w, 0)
p = {w: .5 * (th[w] + .3) / T + .5 * chat[w] / N for w in th}
def write_lm(name, p):
    words = sorted(p, key=lambda w: -p[w])
    (D / name).write_text("".join(f"{w}\t{round(-100 * math.log(p[w]))}\n" for w in words), encoding="utf-8")
    return {w: i for i, w in enumerate(words)}
def write_pairs(name, ids, cond):
    rec = sorted((ids[a], ids[b], min(65535, max(0, round(-1000 * math.log(q))))) for (a, b), q in cond.items())
    (D / name).write_bytes(struct.pack(">i", len(rec)) + b"".join(struct.pack(">iiH", *r) for r in rec)); print(name, len(rec))
ids = write_lm("th_lm.tsv", p)
A = Counter(); Al = Counter()
for l in open(tnc_file, encoding="utf-8"):
    q = l.rstrip("\n").split("\t")
    if len(q) >= 3 and q[0] in ids and q[1] in ids and int(q[2]) >= 6: A[q[0], q[1]] += int(q[2])
for (a, b), c in A.items(): Al[a] += c
B = Counter(); Bl = Counter()
for s in segs:
    for (a, k), (b, m) in zip(s, s[1:]):
        if k and m: B[a, b] += 1; Bl[a] += 1
cond = {}
for ab in set(A) | {x for x, c in B.items() if c >= 2}:
    a = ab[0]; wa = Al[a] / (Al[a] + 40 * Bl[a] + 1e-9)
    q = wa * A[ab] / max(Al[a], th[a], 1) + (1 - wa) * max(B[ab] - .6, 0) / (Bl[a] + 5)
    if q > 0: cond[ab] = min(q, .95)
write_pairs("th_pairs.bin", ids, cond)
# English
en = tsv("en.tsv"); 
zipf = {w: 10 ** (z / 100 - 9) for w, z in en.items()}
ids = write_lm("en_lm.tsv", zipf); NW = 1.0e12; cond = {}
sums = Counter(); raw = {}
for l in open(sym_file, encoding="utf-8-sig"):
    a, b, c = l.split(); 
    if a in ids and b in ids: raw[a, b] = int(c); sums[a] += int(c)
for (a, b), c in raw.items(): cond[a, b] = min(.95, c / max(sums[a], zipf[a] * NW))
write_pairs("en_pairs.bin", ids, cond)
