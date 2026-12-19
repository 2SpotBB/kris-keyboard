"""Builds app/src/main/assets/emoji/emoji.tsv from emojibase-data (MIT).

Usage: python3 tools/build_emoji.py <path to unpacked emojibase-data package>
Get the package with: npm pack emojibase-data@18.0.0 && tar xzf emojibase-data-18.0.0.tgz
"""
import json
import sys
from pathlib import Path

src = Path(sys.argv[1])
out = Path(__file__).resolve().parent.parent / "app/src/main/assets/emoji"
en = json.loads((src / "en/data.json").read_text(encoding="utf-8"))
th = {e["hexcode"]: e for e in json.loads((src / "th/data.json").read_text(encoding="utf-8"))}

def words(e):
    if not e:
        return ""
    items = [e.get("label", "")] + e.get("tags", [])
    return "|".join(w.strip().replace("\t", " ").replace("|", " ") for w in items if w.strip())

rows = []
for e in sorted(en, key=lambda e: e.get("order", 1 << 30)):
    g = e.get("group")
    if g is None or g == 2:  # components (skin-tone swatches, hair) and group-less regional letters
        continue
    tones = [s["emoji"] for s in sorted(e.get("skins", []), key=lambda s: s["tone"] if isinstance(s.get("tone"), int) else 99)
             if isinstance(s.get("tone"), int)]
    if len(tones) != 5:
        tones = []
    rows.append("\t".join([str(g), e["emoji"], ",".join(tones), words(e), words(th.get(e["hexcode"]))]))

out.mkdir(parents=True, exist_ok=True)
(out / "emoji.tsv").write_text("\n".join(rows) + "\n", encoding="utf-8")
print(len(rows), "emoji")
