"""Writes the GameTest arena structure: a 15x6x15 smooth-stone floor.

GameTests need a structure template to stand on. Rather than saving one from a
running client, the template is plain gzipped NBT written by hand here:

    python3 tools/make_test_arena.py
"""
import gzip
import struct
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/gametest/resources/data/cartoonhero/structure/arena.nbt"
DATA_VERSION = 3955  # Minecraft 1.21.1
SIZE = (15, 6, 15)

TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


def _name(name):
    raw = name.encode("utf-8")
    return struct.pack(">H", len(raw)) + raw


def _payload(tag, value):
    if tag == TAG_INT:
        return struct.pack(">i", value)
    if tag == TAG_STRING:
        return _name(value)
    if tag == TAG_LIST:
        item_tag, items = value
        return struct.pack(">bi", item_tag, len(items)) + b"".join(_payload(item_tag, v) for v in items)
    if tag == TAG_COMPOUND:
        return b"".join(struct.pack(">b", t) + _name(k) + _payload(t, v) for k, (t, v) in value.items()) + b"\0"
    raise ValueError(tag)


def compound(**fields):
    return TAG_COMPOUND, fields


def main():
    floor = [
        compound(pos=(TAG_LIST, (TAG_INT, [x, 0, z])), state=(TAG_INT, 0))
        for x in range(SIZE[0]) for z in range(SIZE[2])
    ]
    root = {
        "DataVersion": (TAG_INT, DATA_VERSION),
        "size": (TAG_LIST, (TAG_INT, list(SIZE))),
        "palette": (TAG_LIST, (TAG_COMPOUND, [{"Name": (TAG_STRING, "minecraft:smooth_stone")}])),
        "blocks": (TAG_LIST, (TAG_COMPOUND, [fields for _, fields in floor])),
        "entities": (TAG_LIST, (TAG_END, [])),
    }
    data = struct.pack(">b", TAG_COMPOUND) + _name("") + _payload(TAG_COMPOUND, root)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(gzip.compress(data, mtime=0))
    print(f"wrote {OUT} ({len(floor)} blocks)")


if __name__ == "__main__":
    main()
