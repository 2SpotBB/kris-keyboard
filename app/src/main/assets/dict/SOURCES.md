# Word list sources (personal use)

- `en.tsv`: top 50,000 English words and Zipf frequencies from the `wordfreq` Python package (data CC BY-SA 4.0).
- `th.tsv`: Thai words from PyThaiNLP `thai_words()` ranked by Thai National Corpus counts from PyThaiNLP (`pythainlp.corpus.tnc.word_freqs`).
- `th_misspell.tsv`: hand-written list of common Thai misspellings → correct spelling (Royal Institute dictionary forms). Loanwords are deliberately left out.

Regenerate with `python3 tools/build_dicts.py`.

## th_pairs.bin
Thai word-pair counts from the **Thai National Corpus** bigram list (Chulalongkorn University,
distributed by PyThaiNLP as `tnc_bigram_word_freqs`, CC0-1.0). Built by `tools/build_pairs.py`:
pairs of words in `th.tsv` seen at least 10 times.
