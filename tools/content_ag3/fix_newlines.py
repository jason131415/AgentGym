"""One-off repair: escape raw newlines inside JSON string values."""
import json
import sys

BS = chr(92)  # backslash


def fix(path):
    s = open(path, encoding="utf-8").read()
    out = []
    in_str = False
    fixed = 0
    i = 0
    while i < len(s):
        c = s[i]
        if not in_str:
            if c == '"':
                in_str = True
            out.append(c)
        else:
            if c == BS and i + 1 < len(s):
                out.append(c)
                out.append(s[i + 1])
                i += 2
                continue
            if c == '"':
                in_str = False
                out.append(c)
            elif c == "\n":
                out.append(BS + "n")
                fixed += 1
            elif c == "\r":
                pass
            else:
                out.append(c)
        i += 1
    open(path, "w", encoding="utf-8", newline="\n").write("".join(out))
    return fixed


if __name__ == "__main__":
    for p in sys.argv[1:]:
        n = fix(p)
        try:
            json.load(open(p, encoding="utf-8"))
            print(p, "->", n, "newlines escaped, JSON OK")
        except Exception as e:
            print(p, "-> BROKEN:", e)
