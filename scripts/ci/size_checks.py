#!/usr/bin/env python3
"""File and argument size check for the Kotlin a change touches. A new file or function has to be
within the limits, and one that is already over them must not grow. See AGENTS.md (Size).

Usage: size_checks.py --range origin/main...HEAD

Exits 1 when something breaks a limit."""

import argparse
import collections
import re
import subprocess
import sys

FILE_LIMIT = 500
ARGUMENT_LIMIT = 7
INJECTED_LIMIT = 10

SOURCE_RE = re.compile(r"^app/src/main/.*\.kt$")
GENERATED_RE = re.compile(r"/generated/")

LONG_FILES_ALLOWED = [
    re.compile(pattern)
    for pattern in (
        r"/ui/screens/home/",
        r"/ui/screens/settings/",
        r"/data/sync/",
        r"/data/local/migrations/Migrations\.kt$",
    )
]

FUNCTION_RE = re.compile(r"\bfun\s+(?:<[^>{}()]*>\s*)?((?:[\w.<>?, *]+\.)?\w+|`[^`]+`)\s*\(")
INJECTED_RE = re.compile(r"\bclass\s+(\w+)[^({;]*?@Inject\s+(?:internal\s+)?constructor\s*\(")

OPENING = "([{"
CLOSING = ")]}"


def blank_text(source):
    """Replaces the contents of comments and strings with spaces, keeping every line break."""
    out, i, n = [], 0, len(source)
    while i < n:
        for start, end in (('"""', '"""'), ("/*", "*/"), ("//", "\n"), ('"', '"'), ("'", "'")):
            if not source.startswith(start, i):
                continue
            stop = i + len(start)
            while stop < n and not source.startswith(end, stop):
                stop += 2 if source[stop] == "\\" and len(end) == 1 and end != "\n" else 1
            stop = min(n, stop if end == "\n" else stop + len(end))
            out.append(re.sub(r"[^\n]", " ", source[i:stop]))
            i = stop
            break
        else:
            out.append(source[i])
            i += 1
    return "".join(out)


def count_arguments(source, start):
    """Counts the parameters in the list that opens just before start, or None when it never closes."""
    depth, angle, count, has_text = 0, 0, 0, False
    for i in range(start, len(source)):
        c = source[i]
        if c in CLOSING:
            if depth == 0:
                return count + (1 if has_text else 0)
            depth -= 1
        elif c in OPENING:
            depth += 1
        elif c == "<" and depth == 0:
            angle += 1
        elif c == ">" and depth == 0 and source[i - 1] != "-":
            angle = max(0, angle - 1)
        elif c == "," and depth == 0 and angle == 0:
            count += 1 if has_text else 0
            has_text = False
            continue
        if not c.isspace():
            has_text = True
    return None


def argument_counts(source, pattern):
    """Maps each name to its argument counts, largest first, with the line each one starts on."""
    found = collections.defaultdict(list)
    for match in pattern.finditer(source):
        count = count_arguments(source, match.end())
        if count is not None:
            found[match.group(1).split(".")[-1]].append((count, source.count("\n", 0, match.start()) + 1))
    return {name: sorted(counts, reverse=True) for name, counts in found.items()}


def line_count(source):
    return sum(1 for line in source.splitlines() if not line.startswith("import "))


def grown(before, after, limit):
    """Yields (name, line, old count or None, new count) for each entry over limit that is new or larger."""
    for name, counts in after.items():
        old = before.get(name, [])
        for index, (count, line) in enumerate(counts):
            previous = old[index][0] if index < len(old) else None
            if count > limit and (previous is None or count > previous):
                yield name, line, previous, count


def describe(previous, count):
    return "{} (was {})".format(count, previous) if previous is not None else str(count)


def check_file(path, before, after):
    findings = []
    old_lines, new_lines = line_count(before) if before is not None else None, line_count(after)
    if new_lines > FILE_LIMIT and (old_lines is None or new_lines > max(old_lines, FILE_LIMIT)):
        if not any(pattern.search(path) for pattern in LONG_FILES_ALLOWED):
            findings.append("{}: {} lines without imports, the limit is {}".format(
                path, describe(old_lines, new_lines), FILE_LIMIT))
    old_source, new_source = blank_text(before or ""), blank_text(after)
    for pattern, limit, what in (
        (FUNCTION_RE, ARGUMENT_LIMIT, "arguments"),
        (INJECTED_RE, INJECTED_LIMIT, "things injected"),
    ):
        changes = grown(argument_counts(old_source, pattern), argument_counts(new_source, pattern), limit)
        for name, line, previous, count in changes:
            findings.append("{}:{}: {} has {} {}, the limit is {}".format(
                path, line, name, describe(previous, count), what, limit))
    return findings


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout


def changed_files(diff_range):
    """Yields (old path or None, new path) for each Kotlin source file the range adds or changes."""
    fields = git("diff", "--name-status", "-z", "-M", "--diff-filter=AMR", diff_range).split("\0")
    i = 0
    while i < len(fields) and fields[i]:
        status = fields[i][0]
        if status == "R":
            old, new, i = fields[i + 1], fields[i + 2], i + 3
        else:
            old, new, i = (None if status == "A" else fields[i + 1]), fields[i + 1], i + 2
        if SOURCE_RE.match(new) and not GENERATED_RE.search(new):
            yield old, new


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--range", required=True)
    args = parser.parse_args()
    base, head = (args.range.split("...") + ["HEAD"])[:2]
    try:
        merge_base = git("merge-base", base, head or "HEAD").strip()
        findings = []
        for old, new in changed_files(args.range):
            before = git("show", "{}:{}".format(merge_base, old)) if old else None
            findings += check_file(new, before, git("show", "{}:{}".format(head or "HEAD", new)))
    except subprocess.CalledProcessError as error:
        print("size check: git failed: {}".format(error.stderr.strip()))
        sys.exit(2)
    if not findings:
        print("size check: clean")
        sys.exit(0)
    print("SIZE CHECK: {} finding(s). See AGENTS.md (Size).".format(len(findings)))
    print("\n".join("    " + finding for finding in findings))
    sys.exit(1)


if __name__ == "__main__":
    main()
