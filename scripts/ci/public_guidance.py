#!/usr/bin/env python3
"""Checks that every agent file in the repo is on the public list below, and that links between the
guidance pages point at files in the repo.

Usage: public_guidance.py

Exits 1 when a file is not on the list or a link is broken."""

import os
import re
import subprocess
import sys

AGENT_FOLDERS = (".claude/", ".local-notes/", ".cursor/", ".codex/", ".gemini/", "design-handoff/")
AGENT_FILES = re.compile(r"(^|/)(CLAUDE(\.local)?\.md|GEMINI\.md|\.cursorrules)$")

PUBLIC = {
    ".claude/CLAUDE.md",
    ".claude/commands/romm.md",
    ".claude/commands/romm-login.md",
    ".claude/skills/ra-compliance/SKILL.md",
}

GUIDANCE_PAGES = re.compile(r"^(AGENTS\.md|CONTRIBUTING\.md|\.claude/.*\.md|docs/rules/.*\.md)$")
LINK_RE = re.compile(r"\]\(([^)#\s]+)(?:#[^)]*)?\)")


def tracked_files():
    output = subprocess.run(["git", "ls-files", "-z"], capture_output=True, text=True, check=True).stdout
    return [path for path in output.split("\0") if path]


def unlisted(files):
    return [
        path for path in files
        if (path.startswith(AGENT_FOLDERS) or AGENT_FILES.search(path)) and path not in PUBLIC
    ]


def broken_links(page, text, files):
    for target in LINK_RE.findall(text):
        if re.match(r"[a-z]+:", target):
            continue
        path = os.path.normpath(os.path.join(os.path.dirname(page), target))
        if path not in files:
            yield "{}: {}".format(page, target)


def main():
    files = tracked_files()
    known = set(files)
    not_public = unlisted(files)
    broken = []
    for page in filter(GUIDANCE_PAGES.match, files):
        with open(page) as f:
            broken += broken_links(page, f.read(), known)
    if not_public:
        print("These files are kept out of the public repo:")
        print("\n".join("    " + path for path in not_public))
        print("Remove them from the change with `git rm --cached`.")
    if broken:
        print("These links point at nothing in the repo:")
        print("\n".join("    " + link for link in broken))
    if not_public or broken:
        sys.exit(1)
    print("public guidance: clean")


if __name__ == "__main__":
    main()
