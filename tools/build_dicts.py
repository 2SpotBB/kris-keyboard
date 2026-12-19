"""Builds the bundled word lists. Run once: python3 tools/build_dicts.py (needs wordfreq, pythainlp)."""
from pathlib import Path
from wordfreq import top_n_list, zipf_frequency
from pythainlp.corpus import thai_words
from pythainlp.corpus.tnc import word_freqs

out = Path(__file__).resolve().parents[1] / "app/src/main/assets/dict"
out.mkdir(parents=True, exist_ok=True)

en = [w for w in top_n_list("en", 60000) if w.isalpha() or "'" in w][:50000]
with open(out / "en.tsv", "w", encoding="utf-8") as f:
    for w in en:
        f.write(f"{w}\t{int(zipf_frequency(w, 'en') * 100)}\n")

counts = dict(word_freqs())
misspelt = {l.split("\t")[0] for l in (out / "th_misspell.tsv").read_text(encoding="utf-8").splitlines() if "\t" in l}
words = [w for w in thai_words() if w not in misspelt]
words = [w for w in words if w and " " not in w and all('\u0e00' <= c <= '\u0e7f' for c in w)]
words.sort(key=lambda w: (-counts.get(w, 0), w))
with open(out / "th.tsv", "w", encoding="utf-8") as f:
    for w in words:
        f.write(f"{w}\t{counts.get(w, 0)}\n")
print(len(en), len(words))
