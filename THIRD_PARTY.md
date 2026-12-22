# Third-party material

The MIT License in `LICENSE` covers this project's own code and files. The items below keep their own terms.

| Item | Source | Terms |
|---|---|---|
| `tools/data/en.tsv` and `app/src/main/assets/dict/en_lm.tsv` | [wordfreq](https://github.com/rspeer/wordfreq) by Robyn Speer; changed: cut to 50,000 words, frequencies stored as whole numbers | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/): credit the source and share changed versions under the same terms |
| `tools/data/th.tsv` and `app/src/main/assets/dict/th_lm.tsv` | Word list and Thai National Corpus counts from [PyThaiNLP](https://github.com/PyThaiNLP/pythainlp) | [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) |
| `app/src/main/assets/dict/th_pairs.bin` | Thai National Corpus word pairs, distributed by PyThaiNLP | [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) |
| `app/src/main/assets/emoji/emoji.tsv` | [emojibase-data](https://github.com/milesj/emojibase) 18.0.0, with names from Unicode CLDR | MIT (notice below); CLDR data: [Unicode License](https://www.unicode.org/license.txt) |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/` | [Gradle](https://github.com/gradle/gradle) | Apache License 2.0 |

wordfreq includes data from Google Books Ngrams (http://books.google.com/ngrams), the Leeds Internet Corpus,
Wikipedia, ParaCrawl, OpenSubtitles (http://www.opensubtitles.org/) and the SUBTLEX word lists by Marc Brysbaert
et al., which are freely available data. The full list and citations are in the
[wordfreq README](https://github.com/rspeer/wordfreq#license).

## Not licensed for reuse

The Bloody Bunny character and its picture, `app/src/main/res/drawable-nodpi/bb_key.png`, are not covered by the
MIT License. Replace the picture in your own version.

## emojibase notice

```
MIT License

Copyright (c) 2017-2019 Miles Johnson

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Autocorrect word pairs and chat text
- English word pairs: SymSpell `frequency_bigramdictionary_en_243_342.txt`, MIT License, Copyright (c) Wolf Garbe; Python port Copyright (c) 2025 mmb L.
- Thai chat frequencies: PyThaiNLP `wisesight-sentiment`, CC0 1.0.
