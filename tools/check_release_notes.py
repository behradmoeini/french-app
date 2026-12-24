#!/usr/bin/env python3
"""Stops a release whose app code changed while release-notes.md did not.

Usage: check_release_notes.py [--warn]       before a GitHub release: compares with the last v* tag
       check_release_notes.py --play CODE    before a Google Play bundle: compares with the last bundle built on this
                                             computer (see --built), or else with the last v* tag
       check_release_notes.py --built CODE   after a Play bundle: remembers its commit in the local git ref
                                             refs/play-builds/CODE (never pushed)
--warn reports a problem without failing (branches that do not publish).
"""
import os
import pathlib
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
NOTES = "release-notes.md"
APP_CODE = ["app/src", "shared/src", "iosApp/iosApp", ":(exclude)app/src/test"]
MAX_LINES, MAX_CHARS = 5, 120


def git(*args):
    r = subprocess.run(["git", "-C", str(ROOT), *args], capture_output=True, text=True)
    return r.stdout.strip() if r.returncode == 0 else None


def lines(text):
    return [l.strip() for l in text.splitlines() if l.strip()]


def problem(play_code):
    now = lines((ROOT / NOTES).read_text(encoding="utf-8"))
    if not 1 <= len(now) <= MAX_LINES:
        return f"{NOTES} has {len(now)} lines; write 1 to {MAX_LINES}."
    for l in now:
        if not l.startswith("- ") or len(l) > MAX_CHARS:
            return f'{NOTES}: every line starts with "- " and has at most {MAX_CHARS} characters: {l}'
    base = None
    if play_code is not None:
        built = [int(r.rsplit("/", 1)[1]) for r in (git("for-each-ref", "--format=%(refname)", "refs/play-builds") or "").split()]
        earlier = [c for c in built if c < play_code]
        if earlier:
            base = f"refs/play-builds/{max(earlier)}"
    base = base or git("describe", "--tags", "--abbrev=0", "--match", "v[0-9]*")
    if not base:
        print("No earlier release to compare with.")
        return None
    # Compared with the files on disk, so changes that are not committed yet count too.
    changed = (git("diff", "--name-only", base, "--", *APP_CODE) or "").split("\n")
    changed += (git("ls-files", "--others", "--exclude-standard", "--", *APP_CODE) or "").split("\n")
    changed = [c for c in changed if c]
    before = git("show", f"{base}:{NOTES}")
    if changed and before is not None and lines(before) == now:
        return (f"the app changed since {base} ({len(changed)} files, e.g. {changed[0]}) but {NOTES} did not. "
                f"Rewrite {NOTES}: 1 to {MAX_LINES} short plain lines saying what is new for the user. "
                'For something tiny say where, e.g. "- Small bug fixes in listening."')
    print(f"{NOTES} is fine (compared with {base}).")
    return None


def main():
    args = sys.argv[1:]
    if args[:1] == ["--built"]:
        git("update-ref", f"refs/play-builds/{int(args[1])}", "HEAD")
        return 0
    p = problem(int(args[1]) if args[:1] == ["--play"] else None)
    if not p:
        return 0
    warn = "--warn" in args
    print(f"::{'warning' if warn else 'error'} file={NOTES}::What's new: {p}" if "GITHUB_ACTIONS" in os.environ
          else f"What's new: {p}", file=sys.stdout if warn else sys.stderr)
    return 0 if warn else 1


if __name__ == "__main__":
    sys.exit(main())
