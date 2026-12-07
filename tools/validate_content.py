#!/usr/bin/env python3
"""Validates the course content. Exit code 1 if any error is found.

Usage: python3 tools/validate_content.py [--strict] [unit-id ... | tef/ce.json ...]
  --strict  treat warnings as errors
"""
import json
import re
import sys
from pathlib import Path

# --lang en / --lang zh validates the course written for English / Chinese speakers
# (content-en/, content-zh/). Their "fa" fields hold the learner's own language.
LANG = sys.argv[sys.argv.index("--lang") + 1] if "--lang" in sys.argv else "fa"
_BASE = Path(__file__).resolve().parent.parent / "shared/src/commonMain/composeResources/files"
ROOT = _BASE / ("content" if LANG == "fa" else f"content-{LANG}")
PERSIAN = re.compile(r"[؀-ۿ]")
# The learner's own language: what explanations, glosses and A1/A2 questions are written in.
NATIVE = {"fa": PERSIAN, "en": re.compile(r"[A-Za-z]"), "zh": re.compile(r"[一-鿿]")}[LANG]
LATIN = re.compile(r"[A-Za-zÀ-ÿœŒ]")
BAD_CHARS = {"’": "typographic apostrophe", " ": "non-breaking space",
             " ": "narrow no-break space", "\t": "tab", "‘": "typographic quote"}
POS = {"n", "v", "adj", "adv", "prep", "pron", "conj", "expr", "num", "det"}
LEVELS = {"A1", "A2", "B1", "B2"}
READING_WORDS = {"A1": (25, 95), "A2": (60, 150), "B1": (110, 230), "B2": (170, 330)}

errors, warnings = [], []


def err(where, msg):
    errors.append(f"{where}: {msg}")


def warn(where, msg):
    warnings.append(f"{where}: {msg}")


# Grammar-lesson completeness rules: warnings while the lessons are being rewritten,
# errors once every unit follows them (GRAMMAR_STRICT = True).
GRAMMAR_STRICT = True


def grammar_issue(where, msg):
    (err if GRAMMAR_STRICT else warn)(where, msg)


def check_fr(where, s, allow_newline=False):
    if not isinstance(s, str) or not s.strip():
        err(where, "empty French string")
        return
    for ch, name in BAD_CHARS.items():
        if ch in s:
            err(where, f"contains {name}: {s!r}")
    if PERSIAN.search(s):
        err(where, f"Persian characters in French field: {s!r}")
    if s != s.strip():
        err(where, f"leading/trailing whitespace: {s!r}")
    if "  " in s:
        err(where, f"double space: {s!r}")
    if not allow_newline and "\n" in s:
        err(where, f"newline not allowed here: {s!r}")
    if re.search(r"\S[?!;]", re.sub(r"[?!]{2,}", "", s)) and not re.search(r"\.\.\.|https?:", s):
        # French typography: space before ? ! ;
        bad = re.findall(r"\S[?!;]", s)
        bad = [b for b in bad if b[0] not in "?!"]
        if bad:
            warn(where, f"missing space before punctuation {bad}: {s!r}")


def check_fa(where, s, required=True):
    if not isinstance(s, str) or not s.strip():
        if required:
            err(where, "empty Persian string")
        return
    if not NATIVE.search(s):
        err(where, f"no {LANG} text: {s!r}")
    if LANG != "fa" and PERSIAN.search(s):
        err(where, f"Persian characters left in {LANG} text: {s!r}")
    if "’" in s or " " in s:
        err(where, f"bad apostrophe/nbsp inside Persian text (French fragments must use '): {s!r}")


def check_question(where, q, level, lang_free=False):
    if not q.get("q", "").strip():
        err(where, "empty question")
    opts = q.get("options", [])
    if not (2 <= len(opts) <= 4):
        err(where, f"needs 2-4 options, has {len(opts)}")
    if len(set(opts)) != len(opts):
        err(where, f"duplicate options {opts}")
    for o in opts:
        if not isinstance(o, str) or not o.strip():
            err(where, "empty option")
        for ch, name in BAD_CHARS.items():
            if isinstance(o, str) and ch in o:
                err(where, f"option contains {name}: {o!r}")
    a = q.get("answer")
    if not isinstance(a, int) or isinstance(a, bool) or not (0 <= a < len(opts)):
        err(where, f"answer index {a!r} out of range")
    if not lang_free:
        check_fa(where + ".why", q.get("why", ""))
        if LANG == "fa" and level in ("B1", "B2") and PERSIAN.search(q.get("q", "")):
            warn(where, "B1/B2 comprehension questions should be in French")
        if LANG == "fa" and level in ("A1", "A2") and not PERSIAN.search(q.get("q", "")):
            warn(where, "A1/A2 comprehension questions should be in Persian")


CJK = re.compile(r"[\u3400-\u9fff]")


def words(s):
    """Words of s. Chinese has no spaces: about 1.7 Han characters make one word."""
    latin = [w for w in re.split(r"\s+", CJK.sub(" ", s).strip()) if re.search(r"\w", w)]
    n_cjk = round(len(CJK.findall(s)) / 1.7)
    return latin + ["\u4e00"] * n_cjk


def check_unit(path, seen_vocab):
    name = path.name
    try:
        u = json.loads(path.read_text(encoding="utf-8"))
    except Exception as e:  # noqa: BLE001
        err(name, f"invalid JSON: {e}")
        return None
    uid = u.get("id", "")
    if uid != path.stem:
        err(name, f"id {uid!r} does not match file name")
    level = u.get("level")
    if level not in LEVELS:
        err(name, f"bad level {level!r}")
        level = "A1"
    if not uid.startswith(level.lower() + "-"):
        err(name, f"id {uid!r} does not match level {level}")
    t = u.get("title", {})
    check_fr(f"{name} title.fr", t.get("fr", ""))
    check_fa(f"{name} title.fa", t.get("fa", ""))
    if not t.get("en"):
        err(name, "title.en missing")
    goals = u.get("goals", [])
    if not (2 <= len(goals) <= 4):
        err(name, f"needs 2-4 goals, has {len(goals)}")
    for g in goals:
        check_fa(f"{name} goal", g)

    # vocab
    vocab = u.get("vocab", [])
    if not (24 <= len(vocab) <= 32):
        err(name, f"vocab must have 24-32 items, has {len(vocab)}")
    local = set()
    for i, v in enumerate(vocab):
        w = f"{name} vocab[{i}] {v.get('fr', '')!r}"
        fr = v.get("fr", "")
        check_fr(w, fr)
        check_fa(w + ".fa", v.get("fa", ""))
        if not v.get("en", "").strip():
            err(w, "en missing")
        if v.get("pos") not in POS:
            err(w, f"bad pos {v.get('pos')!r}")
        key = fr.lower()
        if key in local:
            err(w, "duplicate inside unit")
        local.add(key)
        if key in seen_vocab and seen_vocab[key] != uid:
            warn(w, f"already taught in {seen_vocab[key]}")
        seen_vocab.setdefault(key, uid)
        if v.get("pos") == "n":
            if v.get("g") not in ("m", "f", "mf"):
                err(w, f"noun needs g = m|f|mf, got {v.get('g')!r}")
            if not re.match(r"^(le |la |l'|les |un |une |des )", fr):
                warn(w, "noun without article")
        ex = v.get("ex")
        if not ex:
            err(w, "example missing")
        else:
            check_fr(w + ".ex.fr", ex.get("fr", ""))
            check_fa(w + ".ex.fa", ex.get("fa", ""))
        if "note" in v and v["note"] is not None:
            check_fa(w + ".note", v["note"])
        if "«" in fr or "»" in fr or "___" in fr:
            err(w, "forbidden characters in vocab.fr")

    # phrases
    phrases = u.get("phrases", [])
    if not (10 <= len(phrases) <= 12):
        err(name, f"needs 10-12 phrases, has {len(phrases)}")
    seen_p = set()
    for i, p in enumerate(phrases):
        w = f"{name} phrases[{i}]"
        check_fr(w, p.get("fr", ""))
        check_fa(w + ".fa", p.get("fa", ""))
        if not p.get("en", "").strip():
            err(w, "en missing")
        n = len(words(p.get("fr", "")))
        if not (2 <= n <= 12):
            warn(w, f"phrase has {n} words: {p.get('fr')!r}")
        if p.get("fr") in seen_p:
            err(w, "duplicate phrase")
        seen_p.add(p.get("fr"))
        if "«" in p.get("fr", ""):
            err(w, "guillemets not allowed in phrases")

    # grammar
    grammar = u.get("grammar", [])
    if not (1 <= len(grammar) <= 2):
        err(name, f"needs 1-2 grammar points, has {len(grammar)}")
    for gi, g in enumerate(grammar):
        w = f"{name} grammar[{gi}]"
        check_fr(w + ".title.fr", g.get("title", {}).get("fr", ""))
        check_fa(w + ".title.fa", g.get("title", {}).get("fa", ""))
        check_fa(w + ".explain", g.get("explain", ""))
        for row in g.get("table", []):
            if not (2 <= len(row) <= 3) or not all(isinstance(c, str) and c.strip() for c in row):
                err(w, f"bad table row {row}")
        # The grammar lesson is read in full before any exercise of the unit, so it must teach
        # everything the drills ask for (rules in GRAMMAR_RULES below).
        explain = g.get("explain", "")
        sections = [x for x in explain.split("\n\n") if x.strip()]
        n_words = len(words(explain))
        if len(sections) < 3:
            grammar_issue(w, f"explain needs at least 3 sections separated by a blank line, has {len(sections)}")
        if not (150 <= n_words <= 450):
            grammar_issue(w, f"explain has {n_words} words, expected 150-450")
        ex = g.get("examples", [])
        if not (4 <= len(ex) <= 14):
            grammar_issue(w, f"needs 4-14 examples, has {len(ex)}")
        mistakes = g.get("mistakes", [])
        if not (2 <= len(mistakes) <= 4):
            grammar_issue(w, f"needs 2-4 common mistakes, has {len(mistakes)}")
        for m in mistakes:
            check_fr(w + ".mistake.wrong", m.get("wrong", ""))
            check_fr(w + ".mistake.right", m.get("right", ""))
            check_fa(w + ".mistake.why", m.get("why", ""))
        taught = " ".join([explain] + [" ".join(r) for r in g.get("table", [])]
                          + [e.get("fr", "") for e in ex] + [m.get("right", "") for m in mistakes]).lower()
        for e in ex:
            check_fr(w + ".example", e.get("fr", ""))
            check_fa(w + ".example.fa", e.get("fa", ""))
        drills = g.get("drills", [])
        if not (7 <= len(drills) <= 12):
            err(w, f"needs 7-12 drills, has {len(drills)}")
        types = {d.get("type") for d in drills}
        if len(types) < 2:
            warn(w, "use at least two drill types")
        seen_d = set()
        for di, d in enumerate(drills):
            dw = f"{w}.drills[{di}]"
            ty = d.get("type")
            sig = (ty, d.get("fr"), d.get("q"), tuple(d.get("options", [])))
            if sig in seen_d:
                err(dw, "duplicate drill")
            seen_d.add(sig)
            if ty == "cloze":
                fr = d.get("fr", "")
                check_fr(dw, fr)
                if fr.count("___") != 1:
                    err(dw, f"cloze needs exactly one ___: {fr!r}")
                if "____" in fr:
                    err(dw, "blank must be exactly three underscores")
                opts = d.get("options", [])
                if not (3 <= len(opts) <= 4):
                    err(dw, f"cloze needs 3-4 options, has {len(opts)}")
                if len(set(opts)) != len(opts):
                    err(dw, f"duplicate options {opts}")
                if d.get("answer") not in opts:
                    err(dw, f"answer {d.get('answer')!r} not in options {opts}")
                elif str(d.get("answer")).lower() not in taught:
                    grammar_issue(dw, f"answer {d.get('answer')!r} never appears in the lesson (explain, table, examples or mistakes)")
                for o in opts:
                    check_fr(dw + ".option", o)
                check_fa(dw + ".fa", d.get("fa", ""))
                check_fa(dw + ".why", d.get("why", ""))
            elif ty == "choice":
                check_question(dw, d, level, lang_free=True)
                check_fa(dw + ".why", d.get("why", ""))
            elif ty == "order":
                fr = d.get("fr", "")
                check_fr(dw, fr)
                check_fa(dw + ".fa", d.get("fa", ""))
                n = len(words(fr))
                if not (3 <= n <= 12):
                    warn(dw, f"order drill has {n} words")
            else:
                err(dw, f"unknown drill type {ty!r}")

    # dialogue
    dlg = u.get("dialogue")
    if not dlg:
        err(name, "dialogue missing")
    else:
        w = f"{name} dialogue"
        check_fr(w + ".title.fr", dlg.get("title", {}).get("fr", ""))
        check_fa(w + ".title.fa", dlg.get("title", {}).get("fa", ""))
        check_fa(w + ".context", dlg.get("context", ""))
        lines = dlg.get("lines", [])
        if not (5 <= len(lines) <= 16):
            err(w, f"needs 5-16 lines, has {len(lines)}")
        for li, ln in enumerate(lines):
            check_fr(f"{w}.lines[{li}]", ln.get("fr", ""))
            check_fa(f"{w}.lines[{li}].fa", ln.get("fa", ""))
            if not ln.get("s") or not ln.get("name"):
                err(f"{w}.lines[{li}]", "speaker key/name missing")
        qs = dlg.get("questions", [])
        if not (4 <= len(qs) <= 6):
            err(w, f"needs 4-6 questions, has {len(qs)}")
        for qi, q in enumerate(qs):
            check_question(f"{w}.questions[{qi}]", q, level)

    # reading
    rd = u.get("reading")
    if not rd:
        err(name, "reading missing")
    else:
        w = f"{name} reading"
        check_fr(w + ".title.fr", rd.get("title", {}).get("fr", ""))
        check_fa(w + ".title.fa", rd.get("title", {}).get("fa", ""))
        check_fr(w + ".fr", rd.get("fr", ""), allow_newline=True)
        check_fa(w + ".fa", rd.get("fa", ""))
        n = len(words(rd.get("fr", "")))
        lo, hi = READING_WORDS[level]
        if not (lo <= n <= hi):
            warn(w, f"{n} words, expected {lo}-{hi} for {level}")
        qs = rd.get("questions", [])
        if not (4 <= len(qs) <= 6):
            err(w, f"needs 4-6 questions, has {len(qs)}")
        for qi, q in enumerate(qs):
            check_question(f"{w}.questions[{qi}]", q, level)

    # pron / writing / speaking / tip
    pr = u.get("pron")
    if not pr:
        err(name, "pron missing")
    else:
        check_fa(f"{name} pron.title", pr.get("title", ""))
        check_fa(f"{name} pron.explain", pr.get("explain", ""))
        if not (2 <= len(pr.get("examples", [])) <= 6):
            err(f"{name} pron", "needs 2-6 examples")
        for e in pr.get("examples", []):
            check_fr(f"{name} pron.example", e.get("fr", ""))
            check_fa(f"{name} pron.example.fa", e.get("fa", ""))
    wr = u.get("writing")
    if not wr:
        err(name, "writing missing")
    else:
        check_fa(f"{name} writing.prompt", wr.get("prompt", ""))
        check_fr(f"{name} writing.model", wr.get("model", ""), allow_newline=True)
        if not isinstance(wr.get("minWords"), int) or wr["minWords"] < 5:
            err(f"{name} writing", "minWords missing")
        elif len(words(wr.get("model", ""))) < wr["minWords"]:
            err(f"{name} writing", f"model answer shorter than minWords ({wr['minWords']})")
        if not (2 <= len(wr.get("checklist", [])) <= 6):
            err(f"{name} writing", "needs 2-6 checklist items")
    sp = u.get("speaking")
    if not sp:
        err(name, "speaking missing")
    else:
        check_fa(f"{name} speaking.prompt", sp.get("prompt", ""))
        check_fr(f"{name} speaking.model", sp.get("model", ""), allow_newline=True)
        if not (2 <= len(sp.get("hints", [])) <= 6):
            err(f"{name} speaking", "needs 2-6 hints")
        for h in sp.get("hints", []):
            check_fr(f"{name} speaking.hint", h)
    check_fa(f"{name} tefTip", u.get("tefTip", ""))
    return u


def check_tef():
    tef = ROOT / "tef"
    for fname in ("ce.json", "co.json"):
        p = tef / fname
        if not p.exists():
            warn(fname, "missing")
            continue
        bank = json.loads(p.read_text(encoding="utf-8"))
        ids = set()
        for it in bank.get("items", []):
            w = f"tef/{fname} {it.get('id')}"
            if it.get("id") in ids:
                err(w, "duplicate id")
            ids.add(it.get("id"))
            if it.get("level") not in LEVELS:
                err(w, f"bad level {it.get('level')!r}")
            if fname == "ce.json":
                check_fr(w + ".text", it.get("text", ""), allow_newline=True)
            else:
                if not it.get("script"):
                    err(w, "script missing")
                for ln in it.get("script", []):
                    check_fr(w + ".script", ln.get("fr", ""))
            if not it.get("questions"):
                err(w, "no questions")
            for qi, q in enumerate(it.get("questions", [])):
                check_question(f"{w}.q[{qi}]", q, "B1", lang_free=True)
                check_fa(f"{w}.q[{qi}].why", q.get("why", ""))
    p = tef / "ee.json"
    if p.exists():
        ids = set()
        for it in json.loads(p.read_text(encoding="utf-8")).get("prompts", []):
            w = f"tef/ee.json {it.get('id')}"
            if it.get("id") in ids:
                err(w, "duplicate id")
            ids.add(it.get("id"))
            if it.get("section") not in ("A", "B"):
                err(w, "section must be A or B")
            check_fr(w + ".prompt", it.get("prompt", ""), allow_newline=True)
            check_fa(w + ".fa", it.get("fa", ""))
            check_fr(w + ".model", it.get("model", ""), allow_newline=True)
            if len(words(it.get("model", ""))) < it.get("minWords", 0):
                err(w, "model shorter than minWords")
    else:
        warn("tef/ee.json", "missing")
    p = tef / "eo.json"
    if p.exists():
        ids = set()
        for it in json.loads(p.read_text(encoding="utf-8")).get("prompts", []):
            w = f"tef/eo.json {it.get('id')}"
            if it.get("id") in ids:
                err(w, "duplicate id")
            ids.add(it.get("id"))
            if it.get("section") not in ("A", "B"):
                err(w, "section must be A or B")
            check_fr(w + ".document", it.get("document", ""), allow_newline=True)
            check_fr(w + ".prompt", it.get("prompt", ""), allow_newline=True)
            check_fa(w + ".fa", it.get("fa", ""))
            if len(it.get("model", [])) < 5:
                err(w, "needs at least 5 model questions/arguments")
            for m in it.get("model", []) + it.get("objections", []):
                check_fr(w + ".model", m)
    else:
        warn("tef/eo.json", "missing")


def main():
    strict = "--strict" in sys.argv
    course_path = ROOT / "course.json"
    course = json.loads(course_path.read_text(encoding="utf-8"))
    seen_vocab = {}
    listed = []
    for lvl in course.get("levels", []):
        if lvl.get("id") not in LEVELS:
            err("course.json", f"bad level id {lvl.get('id')!r}")
        for ref in lvl.get("units", []):
            listed.append(ref["id"])
            p = ROOT / "units" / f"{ref['id']}.json"
            if not p.exists():
                # The app skips units that are not written yet, so this is not fatal.
                warn("course.json", f"unit file missing: {ref['id']}")
                continue
            u = check_unit(p, seen_vocab)
            if u and u.get("level") != lvl.get("id"):
                err(p.name, f"level {u.get('level')} but listed under {lvl.get('id')}")
            if u and u.get("title", {}).get("fr") != ref.get("title", {}).get("fr"):
                warn(p.name, "title.fr differs from course.json")
    if len(set(listed)) != len(listed):
        err("course.json", "duplicate unit ids")
    for p in sorted((ROOT / "units").glob("*.json")):
        if p.stem not in listed:
            warn(p.name, "unit file not listed in course.json")
    check_tef()

    only = [a for a in sys.argv[1:] if not a.startswith("--") and a != LANG]
    if only:
        # Restrict the report to the given unit ids / tef files (e.g. a1-02 a1-03 tef/ce.json).
        def keep(m):
            return any(m.startswith(o + ".json") or m.startswith(o) for o in only)
        warnings[:] = [w for w in warnings if keep(w)]
        errors[:] = [e for e in errors if keep(e)]
    for w in warnings:
        print("WARN ", w)
    for e in errors:
        print("ERROR", e)
    print(f"\n{len(listed)} units, {len(seen_vocab)} distinct vocabulary entries, "
          f"{len(errors)} errors, {len(warnings)} warnings")
    sys.exit(1 if errors or (strict and warnings) else 0)


if __name__ == "__main__":
    main()
