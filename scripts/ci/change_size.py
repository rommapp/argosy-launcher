#!/usr/bin/env python3
"""Pull request size check. Counts added and deleted lines, leaving out tests, translations and
generated files.

Usage: change_size.py --range origin/main...HEAD [--large-change-approved]

Exits 1 when the count is over LIMIT and the change is not approved."""

import argparse
import re
import subprocess
import sys

AIM = 500
LIMIT = 1000

NOT_COUNTED = [
    re.compile(pattern)
    for pattern in (
        r"^app/src/(test|androidTest)/",
        r"^app/src/main/res/values-[^/]+/",
        r"^app/schemas/",
        r"/generated/",
        r"^[^/]+/src/(test|androidTest)/",
    )
]


def is_counted(path):
    return not any(pattern.search(path) for pattern in NOT_COUNTED)


def parse_numstat(text):
    """Yields (path, changed lines) for each text file in `git diff --numstat -z --no-renames`."""
    for entry in text.split("\0"):
        parts = entry.split("\t", 2)
        if len(parts) != 3 or parts[0] == "-":
            continue
        yield parts[2], int(parts[0]) + int(parts[1])


def report(files, approved):
    counted = [(path, lines) for path, lines in files if is_counted(path)]
    total = sum(lines for _, lines in counted)
    text = ["CHANGE SIZE: {} lines in {} files, not counting tests, translations and generated files".format(
        total, len(counted))]
    if total <= AIM:
        return text, 0
    text += ["    {:>6}  {}".format(lines, path) for path, lines in sorted(counted, key=lambda f: -f[1])[:10]]
    if total <= LIMIT:
        text.append("That's over the {} we aim for. Split it if you can.".format(AIM))
        return text, 0
    if approved:
        text.append("Over {}, and the maintainer approved it.".format(LIMIT))
        return text, 0
    text.append("Over {}. Split it, or ask the maintainer about it first. See CONTRIBUTING.md.".format(LIMIT))
    return text, 1


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--range", required=True)
    parser.add_argument("--large-change-approved", action="store_true")
    args = parser.parse_args()
    result = subprocess.run(
        ["git", "diff", "--numstat", "-z", "--no-renames", args.range],
        capture_output=True, text=True,
    )
    if result.returncode != 0:
        print("change size: git diff failed: {}".format(result.stderr.strip()))
        sys.exit(2)
    text, code = report(list(parse_numstat(result.stdout)), args.large_change_approved)
    print("\n".join(text))
    sys.exit(code)


if __name__ == "__main__":
    main()
