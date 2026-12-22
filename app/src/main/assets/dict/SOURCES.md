# Autocorrect language data

Built by `python3 tools/build_lm.py` (see its header) from the lists in `tools/data/`:

- `th_lm.tsv`, `th_pairs.bin`: Thai words and word pairs. Thai National Corpus counts (CC0-1.0) over the PyThaiNLP word list, blended with public social posts from PyThaiNLP `wisesight-sentiment` (CC0-1.0), plus `tools/data/th_modern.txt` (hand-written modern words).
- `en_lm.tsv`: top 50,000 English words from `wordfreq` (data CC BY-SA 4.0).
- `en_pairs.bin`: English word pairs from the SymSpell bigram list (MIT, (c) Wolf Garbe / mammothb).
- `th_misspell.tsv`, `en_misspell.tsv`: hand-written common misspellings.
- `never_suggest.txt`: words the keyboard leaves alone when typed but never corrects to.
