# Content authoring guide

All course content lives in `shared/src/commonMain/composeResources/files/content/` as JSON. The app generates every
exercise from this data, so the data has to be exact. Run `python3 tools/validate_content.py`
after every change; CI fails if it reports an error.

The learner is a Persian speaker who also reads English, starts from zero and is heading for
TEF Canada (target NCLC 7+, i.e. CEFR B2). Sessions are five minutes long, so every piece must
be short, concrete and immediately usable.

## Files

| File | What |
|---|---|
| `course.json` | Levels and the ordered list of units (id, emoji, title). |
| `units/<id>.json` | One unit (`a1-01` … `b2-12`). Reference example: `units/a1-01.json`. |
| `tef/guide.json` | Exam facts, strategy per épreuve, score table. |
| `tef/ce.json`, `tef/co.json` | Exam-style reading / listening items. |
| `tef/ee.json`, `tef/eo.json` | Writing and speaking prompts with model answers. |
| `resources.json` | External links (official material, podcasts, books). |

## Languages

- `fr`: French. Correct spelling, accents and capitalisation. Standard French, with Canadian /
  Québec context wherever natural (Montréal, Québec, Ottawa, the RAMQ, a "dépanneur", winter …).
- `fa`: Persian, natural and conversational-but-correct, the way a good teacher explains.
  Use Persian punctuation (، ؛ ؟ «») and the zero-width non-joiner where it belongs (می‌کنم).
  Never transliterate when a translation exists.
- `en`: short English gloss (vocabulary and phrases only). English cognates help this learner.
- All explanations (`explain`, `why`, `note`, `goals`, `context`, `tefTip`, prompts) are in Persian.
  French words inside Persian text are written in Latin script.

## Typography rules (the grader depends on them)

- Apostrophe: always the straight one `'` (`j'ai`, `s'il vous plaît`). Never `’`.
- A normal space before `? ! : ;` in French (`Ça va ?`). Never a non-breaking space.
- No double spaces, no leading/trailing spaces, no tabs.
- Guillemets `« »` are fine inside reading texts; avoid them in `phrases`, `drills` and `vocab.fr`.
- The blank in a cloze is exactly three underscores `___`, once per sentence, surrounded by spaces
  unless it touches punctuation.
- Line breaks inside a string are `\n`. Bold is `**like this**` (only in `explain`).

## Unit schema

```jsonc
{
  "id": "a1-01", "level": "A1", "order": 1, "emoji": "👋",
  "title": {"fr": "...", "fa": "...", "en": "..."},
  "goals": ["۲ تا ۳ هدف «بتوانم ...» به فارسی"],

  "vocab": [            // 24 items at A1/A2, 30 at B1/B2
    {"fr": "le prénom", "fa": "اسم کوچک", "en": "first name",
     "pos": "n",        // n | v | adj | adv | prep | pron | conj | expr | num | det
     "g": "m",          // nouns only: m | f | mf  (omit otherwise)
     "ex": {"fr": "Mon prénom, c'est Ali.", "fa": "اسم کوچک من علی است."},
     "note": "optional Persian tip: pronunciation trap, false friend, usage"}
  ],
  "phrases": [          // 10 to 12 ready-to-use sentences, 3 to 9 words each
    {"fr": "...", "fa": "...", "en": "..."}
  ],
  "grammar": [          // 1 or 2 points
    {"title": {"fr": "...", "fa": "..."},
     "explain": "Persian, 150 to 450 words, at least 3 sections separated by \\n\\n (one card each)",
     "table": [["je", "suis", "من هستم"]],     // full paradigm, rows of 2 or 3 cells
     "examples": [{"fr": "...", "fa": "..."}],  // 4 to 14
     "mistakes": [{"wrong": "...", "right": "...", "why": "Persian"}],  // 2 to 4
     "drills": [                                 // 8 to 10 per point, mix of the three types
       {"type": "cloze", "fr": "Je ___ étudiant.", "answer": "suis",
        "options": ["suis", "es", "est", "êtes"], "fa": "من دانشجو هستم.", "why": "..."},
       {"type": "choice", "q": "کدام درست است؟", "options": ["...", "..."], "answer": 0, "why": "..."},
       {"type": "order", "fr": "Je ne suis pas français.", "fa": "من فرانسوی نیستم."}
     ]}
  ],
  "dialogue": {         // the listening document; read aloud by text-to-speech
    "title": {"fr": "...", "fa": "..."},
    "context": "Persian, one or two sentences setting the scene",
    "lines": [{"s": "A", "name": "Sara", "fr": "...", "fa": "..."}],
    "questions": [{"q": "...", "options": ["...", "...", "..."], "answer": 0, "why": "..."}]
  },
  "reading": {
    "title": {"fr": "...", "fa": "..."},
    "kind": "message | annonce | courriel | affiche | article | lettre | forum | menu | horaire ...",
    "fr": "the text", "fa": "Persian translation",
    "questions": [{"q": "...", "options": ["..."], "answer": 0, "why": "..."}]
  },
  "pron": {"title": "...", "explain": "Persian", "examples": [{"fr": "...", "fa": "..."}]},
  "writing": {"prompt": "Persian task", "minWords": 30, "model": "French model answer",
              "checklist": ["Persian self-check items"]},
  "speaking": {"prompt": "Persian task", "model": "French model answer", "hints": ["French starters"]},
  "tefTip": "Persian, one concrete exam-related tip tied to this unit"
}
```

## Rules per field

**vocab**
- `fr` for nouns includes the article: `le`, `la`, `l'` (then give `g`), or `les` for plural-only words.
  Verbs are infinitives. Adjectives are masculine singular; put an irregular feminine in `note`.
- One entry per `fr` inside a unit. Do not repeat a word already taught in an earlier unit of
  the same level unless it has a new meaning.
- `fa` is the meaning a learner would type: short. Separate alternatives with `؛`.
- `ex.fr` must contain the word (any inflected form) and only use grammar already seen up to
  this unit. 4 to 10 words.
- Pick high-frequency, useful words for the unit theme. No rare words at A1/A2.

**phrases**
- Whole sentences the learner will actually say or hear. They are used for sentence building,
  dictation and speaking, so keep them unambiguous and 3 to 9 words long. No proper-noun clutter.

**grammar**

The learner reads the whole grammar lesson of a unit **before** any other exercise or example of
that unit: the app opens every unit with it, card by card. So the lesson must be complete on its own
and must teach everything the drills ask for. Nothing may be tested that the lesson did not show.

- `explain`: Persian, 150 to 450 words, split into **at least 3 sections separated by a blank line**
  (`\n\n`). Each section becomes one card, so each must stand on its own (60 to 120 words). Start a
  section with a bold heading when useful (`**منفی کردن جمله**\n...`). Cover, in this order: what the
  form is for (with a Persian or English comparison where it helps), how it is built (step by step),
  every special case the drills use (elision, irregular forms, spelling changes, agreement,
  exceptions), and how to avoid the classic Persian-speaker mistake. Explain like a teacher talking
  to an adult; no linguistic jargon without a Persian explanation.
- `table`: the full paradigm or pattern (rows of 2 or 3 cells), including the forms the drills use.
- `examples`: 4 to 14 (usually 6 to 8), `{fr, fa}`, natural sentences that show each rule and each special case; they are shown four per page.
- `mistakes`: 2 to 4 classic errors, `{"wrong": "Je suis 25 ans.", "right": "J'ai 25 ans.", "why": "Persian: why"}`.
- **Coverage rule (checked by the validator):** the answer of every `cloze` drill must appear,
  word for word, somewhere in the lesson (explain, table, examples or mistakes.right). If a drill
  needs `n'avez`, the lesson shows `n'avez` (or the drill changes).
- Every drill tests a rule stated in `explain`, and its `why` names that rule in one Persian sentence.
- `cloze`: `answer` must be one of `options`; 3 or 4 options; exactly one option yields a correct
  sentence; options differ meaningfully (no two that could both be right).
- `choice`: 2 to 4 options, `answer` is the zero-based index. Vary the position of the right answer.
- `order`: 4 to 9 words; the word order must be the only natural one.
- `why`: one Persian sentence explaining the rule behind the right answer. Required for cloze and choice.

**dialogue** (listening)
- A1: 6 to 8 short lines. A2: 8 to 10. B1: 10 to 12 lines or a monologue split into lines
  (voicemail, announcement, radio item). B2: 10 to 14 lines; interviews, debates, radio chronicles.
- `s` is the speaker key (A, B, C); each speaker gets a different voice. `name` is displayed.
- 4 questions (5 at B1/B2). A1/A2: questions and options in Persian. B1/B2: questions and options
  in French, as in the exam. `why` always in Persian and quotes the relevant French words.
- Questions must require listening: answerable only from the audio, one clearly right answer,
  plausible distractors. Vary the position of the right answer.

**reading**
- Length: A1 40–70 words, A2 80–120, B1 130–180, B2 200–260.
- Use real-life document types that appear in TEF Canada: ads, e-mails, notices, forum posts,
  short press articles, faits divers, opinion pieces, administrative letters.
- `fa`: full translation at A1 and A2; at B1/B2 a full translation is still required.
- 4 questions (5 at B1/B2), same language rule as the dialogue. At B1/B2 include at least one
  inference question and one question about the author's intention or opinion.

**pron**: one pronunciation point per unit, with 3 or 4 examples. Persian speakers struggle with
u/ou, the nasal vowels, eu/œ, r, silent final letters, liaison, the e muet.

**writing / speaking**: a small production task using the unit's material. From B1 on, model the
TEF formats (continuing a news story, a letter arguing a point of view, asking for information
about an ad, persuading a friend). `minWords`: A1 8–25, A2 30–60, B1 60–120, B2 120–200.

**tefTip**: one or two Persian sentences linking the unit to the exam.

## Answer positions

The app shuffles options at run time, so position bias is harmless for the learner, but keep
`answer` indices varied anyway so the raw data stays reviewable.

## Quality bar

- Every French sentence must be something a native speaker would say. Check agreement, elision,
  prepositions with cities/countries, and past participle agreement.
- Every question has exactly one defensible answer.
- No fact about the exam, Canadian immigration or prices unless it is in `tef/guide.json`.
- Nothing copied from textbooks or past exam papers: all texts are original.

## TEF bank (`tef/*.json`)

Everything is original and mirrors the format in force since 11 December 2023 (40 reading
questions in 60 minutes, 40 listening questions in 40 minutes, every audio played once, four
options per question, no penalty for wrong answers). Questions and options are in French, `why`
is in Persian. `level` is the CEFR level of the item: `A2`, `B1` or `B2`.

### `tef/ce.json` — reading

```jsonc
{"items": [
  {"id": "ce-q-01", "level": "A2", "kind": "quotidien", "title": "Affiche",
   "text": "the document",
   "questions": [{"q": "...", "options": ["...", "...", "...", "..."], "answer": 2, "why": "..."}]}
]}
```

| kind | Exam block | Shape |
|---|---|---|
| `quotidien` | Q1–7 everyday documents | ad, notice, short message, sign; 1 question (nature, purpose or key information) |
| `lacunaire` | Q8–17 gap-fill | a sentence or short text with one `___`; 1 question "Quel mot complète le texte ?"; tests collocations, connectors, prepositions, tenses |
| `rapide` | Q18–22 skimming | four short texts labelled `A.` `B.` `C.` `D.` in `text`; the question gives a need, options are exactly `["A", "B", "C", "D"]` |
| `administratif` | Q23–32 administrative and professional documents | e-mail, letter, notice; 2 questions (a detail, the writer's intent) |
| `presse` | Q33–40 press articles | 150–260 words; 2 questions (detail, inference or opinion) |

### `tef/co.json` — listening

```jsonc
{"items": [
  {"id": "co-a-01", "level": "A2", "kind": "annonce", "title": "À la gare",
   "script": [{"s": "A", "name": "Annonce", "fr": "...", "fa": "..."}],
   "questions": [{"q": "...", "options": ["...", "...", "...", "..."], "answer": 0, "why": "..."}]}
]}
```

| kind | Exam block | Shape |
|---|---|---|
| `conversation` | Q1–4 short dialogues (drawings in the exam) | 2 speakers, 4–6 lines; 1 question whose options describe four possible scenes |
| `annonce` | Q5–20 public announcements | station, shop, airport, school, city; 1 question (why it is broadcast, what it announces) |
| `repondeur` | Q5–20 voicemail | 1 speaker; 1 question (why the person is calling) |
| `micro-trottoir` | Q5–20 street interviews | one person answers a stated question; the options are always exactly `["Totalement pour", "Pour, à certaines conditions", "Totalement contre", "Ne se prononce pas"]` |
| `chronique` | Q21–30 radio chronicle | one speaker, 80–130 words; 1 question |
| `interview` | Q21–30 radio interview | journalist + guest, 8–12 lines; 2 questions in the order of the audio |
| `reportage` | Q21–30 radio report | 2 questions |
| `divers` | Q31–40 varied documents | news intro, statement, opinion; 1 question, B2 |

Scripts are read by text-to-speech: write numbers the way they are spoken when ambiguity matters,
no abbreviations (`M.` → `monsieur`), no stage directions. Every script line has `fa`.

### `tef/ee.json` — writing

```jsonc
{"prompts": [
  {"id": "ee-a-01", "section": "A", "title": "headline of the article",
   "prompt": "the opening of the fait divers (2–3 sentences) the candidate must continue",
   "fa": "Persian: what happened so far + what is expected",
   "minWords": 80, "minutes": 25,
   "model": "a model continuation, 100–130 words, several paragraphs, press register",
   "plan": ["Persian: 3–4 steps of a good answer"],
   "useful": [{"fr": "selon un témoin", "fa": "به گفته‌ی یک شاهد"}]},
  {"id": "ee-b-01", "section": "B", "title": "short label",
   "prompt": "the statement read in a newspaper (one sentence, no quotes)",
   "fa": "...", "minWords": 200, "minutes": 35,
   "model": "a model letter, 220–270 words: brief greeting, position, three developed arguments with examples, short conclusion",
   "plan": ["..."], "useful": [{"fr": "...", "fa": "..."}]}
]}
```

### `tef/eo.json` — speaking

```jsonc
{"prompts": [
  {"id": "eo-a-01", "section": "A", "title": "short label",
   "document": "the ad as the candidate sees it (several lines)",
   "prompt": "Vous avez lu cette annonce et vous êtes intéressé(e). Vous téléphonez pour avoir plus d'informations. Posez une dizaine de questions.",
   "fa": "Persian explanation of the situation and of who the examiner plays",
   "minutes": 5,
   "model": ["12 well-formed, varied questions with vous, covering different angles"],
   "useful": [{"fr": "...", "fa": "..."}]},
  {"id": "eo-b-01", "section": "B", "title": "short label",
   "document": "the ad",
   "prompt": "Vous avez lu cette annonce. Vous en parlez à un(e) ami(e) qui ... Présentez-lui ce document et essayez de le (la) convaincre de ...",
   "fa": "...", "minutes": 10,
   "model": ["8 arguments as full sentences with tu"],
   "objections": ["6 objections the friend will raise, as full sentences with tu/je"],
   "useful": [{"fr": "...", "fa": "..."}]}
]}
```
