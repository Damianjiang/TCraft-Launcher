#!/usr/bin/env python3
# Strip SVG whitespace in the build copy only; repository icons stay untouched.
import re
import sys
from pathlib import Path


def compact(svg):
    out = re.sub(r"<!--.*?-->", "", svg, flags=re.S)
    return re.sub(r">\s+<", "><", out).strip()


def main():
    root = Path(sys.argv[1])
    changed = 0
    for f in sorted(root.rglob("*.svg")):
        old = f.read_text(encoding="utf-8")
        new = compact(old)
        if new != old:
            f.write_bytes(new.encode("utf-8"))
            changed += 1
    print("compacted SVG: %d" % changed)


if __name__ == "__main__":
    main()
