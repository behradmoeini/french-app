# Writing the Chinese-speaker edition of the course

Cap TEF teaches French (target: TEF Canada, NCLC 7 / B2). The original course in
`shared/src/commonMain/composeResources/files/content/` is written for **Persian** speakers.
The app also offers the course to **Chinese** speakers (Simplified Chinese, mainland learners);
it loads it from `shared/src/commonMain/composeResources/files/content-zh/`, same file names,
same JSON schema (see `docs/CONTENT_GUIDE.md`, read it first).

## What to produce

For each source file `content/<path>` write `content-zh/<path>`:

1. **Every field written in Persian becomes natural Simplified Chinese** written for a Chinese
   learner, the way a good teacher would explain it: `fa`, `title.fa`, `explain`, `why`, `note`,
   `goals`, `context`, `tefTip`, `q` (A1/A2 questions), `prompt`, `checklist`, `hints`, `plan`,
   `facts`, `body`, `tips`, `desc`, group titles, Persian-language drill options, etc. The field
   names stay the same (`fa` simply holds the learner's own language now). Keep `**bold**` and
   `\n\n` section breaks. Use Chinese full-width punctuation in Chinese text (，。？！：；「」 or “”).
   French words inside Chinese text stay in Latin script.
   Not a word-for-word translation: **rewrite for a Chinese speaker.**
   - What is hard for Chinese speakers: grammatical gender and articles (Chinese has none),
     verb conjugation and agreement, tenses (Chinese marks time with words like 了/过/在, not
     verb forms), singular/plural, word order of adjectives and pronouns, prepositions.
   - Pronunciation: r vs l, final consonants (many silent, some pronounced), nasal vowels,
     u vs ou, é/è/e muet, liaison and enchaînement, French has no tones: intonation, not
     pitch per syllable; voiced vs voiceless b/p, d/t, g/k (Chinese b/d/g are unaspirated, not
     voiced).
   - "Common mistakes" should be the mistakes Chinese speakers really make (dropping articles,
     *je suis 20 ans*, no agreement, using the present for everything, *il y a* misuse, word
     order calqued from Chinese, *très* + verb, …). Compare with Chinese structures where it helps.
   - Many Chinese learners know some English: an occasional note on an English false friend
     is fine, but Chinese is the reference language.
   - The `en` gloss field stays a short **English** gloss. For vocab, `fa` is the Chinese meaning.
2. **Cultural adaptation of the French itself.** The Persian edition uses Iranian names, places
   and culture in its French sentences, dialogues, readings and prompts. Replace them with the
   Chinese-speaking world, written the way French writes them:
   - **Recurring main character:** "Sara" → **Lina**, "Sara Karimi" → **Lina Wang** (female;
     keep feminine agreement). Use exactly these everywhere.
   - Other names in pinyin, gender-matched: Wei, Hao, Jun, Ming, Lei, Yang (m); Mei, Jing, Xiu,
     Yan, Ying, Na (f); surnames Wang, Li, Zhang, Liu, Chen, Zhao, Huang.
     Change a name only as a whole word (never inside another word).
   - Places: la Chine, Pékin, Shanghai, Canton, Chengdu, Hangzhou, Xi'an, Shenzhen.
     Nationality/language: chinois(e), le chinois / le mandarin.
   - Culture: le Nouvel An chinois (la fête du Printemps), la fête de la Mi-Automne, les
     raviolis chinois, le thé, le riz, le WeChat, le train à grande vitesse.
   - Keep Canadian / Québec context (Montréal, Québec, la RAMQ, le dépanneur, l'hiver) exactly
     as it is: it is the exam's world. Non-Iranian names already in the source (Hugo, Léa, Marc,
     Nadia, Gagnon, …) stay.
   - After a change, keep the French **correct**: agreement and gender (iranienne → chinoise),
     prepositions (en Iran → en Chine, à Téhéran → à Pékin), elision.
   - Keep every dependent piece consistent: options, answers, dialogue lines, reading questions,
     model answers that mention the name or place.
3. **Same structure.** Same number and order of vocab, phrases, grammar points, drills,
   examples, mistakes, dialogue lines, questions and items, with valid `answer` indices.
   Keep `id`, `level`, `order`, `emoji`, table shapes, `minWords`, `minutes`, URLs.
   Change the French only where the adaptation above needs it (and when a vocab `fr` must
   change, keep it unique across the course). If the source repeats some example sentences,
   keep them as they are (they are fixed separately).
4. No Persian characters anywhere in `content-zh/`. French typography rules from
   `CONTENT_GUIDE.md` still apply to French fields (straight apostrophe `'`, space before
   `? ! : ;`, cloze `___`).

## How to work

- Recommended: a script that loads the source JSON and replaces only the Persian strings (and
  the name/place changes) with your Chinese text, so structure and answers cannot drift.
- Validate: `python3 tools/validate_content.py --lang zh <unit-id ...>` (or `tef/ce.json` etc.)
  must report 0 errors for your files. Warnings about other files are not yours.
- Only create your assigned files. Do not edit `content/`, `content-en/`, code, or other agents'
  files. Do not commit.
