#!/usr/bin/env python3
"""Writes the game-test template src/main/resources/data/succession/structure/plot.nbt.

The plot is 15 x 6 x 15 blocks: a floor of grass blocks on the bottom layer and open
air above, which each test then shapes with GameTestHelper.setBlock. Run from the mod
directory: python3 tools/make_plot_structure.py
"""
import gzip
import struct
from pathlib import Path

SIZE = (15, 6, 15)
DATA_VERSION = 3955  # Minecraft 1.21.1
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/succession/structure/plot.nbt"

END, INT, STRING, LIST, COMPOUND = 0, 3, 8, 9, 10


def name(s):
    data = s.encode("utf-8")
    return struct.pack(">H", len(data)) + data


def payload(kind, value):
    if kind == INT:
        return struct.pack(">i", value)
    if kind == STRING:
        return name(value)
    if kind == LIST:
        item_kind, items = value
        return struct.pack(">bi", item_kind, len(items)) + b"".join(payload(item_kind, v) for v in items)
    if kind == COMPOUND:
        return b"".join(struct.pack(">b", k) + name(n) + payload(k, v) for n, (k, v) in value.items()) + bytes([END])
    raise ValueError(kind)


def main():
    palette = [{"Name": (STRING, "minecraft:grass_block"),
                "Properties": (COMPOUND, {"snowy": (STRING, "false")})}]
    blocks = [{"pos": (LIST, (INT, [x, 0, z])), "state": (INT, 0)}
              for x in range(SIZE[0]) for z in range(SIZE[2])]
    root = {
        "DataVersion": (INT, DATA_VERSION),
        "size": (LIST, (INT, list(SIZE))),
        "palette": (LIST, (COMPOUND, palette)),
        "blocks": (LIST, (COMPOUND, blocks)),
        "entities": (LIST, (END, [])),
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    # mtime=0 keeps the file byte-for-byte reproducible.
    with open(OUT, "wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", mtime=0) as f:
        f.write(struct.pack(">b", COMPOUND) + name("") + payload(COMPOUND, root))
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
