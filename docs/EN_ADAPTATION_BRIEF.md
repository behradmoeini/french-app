# Writing the English-speaker edition of the course

Cap TEF teaches French (target: TEF Canada, NCLC 7 / B2). The original course in
`shared/src/commonMain/composeResources/files/content/` is written for **Persian** speakers.
The app now also offers the course to **English** speakers; it loads it from
`shared/src/commonMain/composeResources/files/content-en/`, same file names, same JSON schema
(see `docs/CONTENT_GUIDE.md`, read it first).

## What to produce

For each source file `content/<path>` write `content-en/<path>`:

1. **Every field written in Persian becomes natural English** written for an English-speaking
   learner, the way a good teacher would explain it: `fa`, `title.fa`, `explain`, `why`, `note`,
   `goals`, `context`, `tefTip`, `q` (A1/A2 questions), `prompt`, `checklist`, `hints`, `plan`,
   `facts`, `body`, `tips`, `desc`, group titles, etc. The field names stay the same (`fa` simply
   holds the learner's own language now). Keep `**bold**` and `\n\n` section breaks.
   Not a word-for-word translation: **rewrite for an English speaker**.
   - Use what English speakers already know: cognates, and warn about **false friends**
     (actuel, librairie, assister à, sensible, attendre, rester, demander, éventuellement, …).
   - Pronunciation tips aimed at English speakers: u vs ou, nasal vowels, silent final
     consonants, the French r, no diphthongs, even stress / last-syllable stress, liaison.
   - "Common mistakes" should be the mistakes English speakers really make (j'ai 20 ans not
     *je suis 20 ans*, *je suis fini*, visiter vs rendre visite à, il y a for "ago", gender,
     à/en/au with places, word order of adjectives, *pour 3 ans*, …). Replace comparisons with
     Persian by comparisons with English.
   - The `en` gloss field stays (short English gloss). For vocab, `fa` is the full English
     meaning and `en` the short gloss (they may be equal).
2. **Cultural adaptation of the French itself.** The Persian edition uses Iranian names, places
   and culture in its French sentences, dialogues, readings and prompts. Replace them with the
   English-speaking world: names (Emma, James, Olivia, Liam, Sarah, Daniel, Priya, Michael,
   Chloe, Ryan, …), places (Londres, Manchester, New York, Chicago, Sydney, Toronto,
   Vancouver, Dublin, l'Angleterre, les États-Unis, l'Australie, l'Irlande), nationalities
   (anglais, américain, australien, canadien anglophone, …), food and holidays
   (Thanksgiving, Noël, le fish and chips, le brunch, …). Keep Canadian / Québec context
   (Montréal, Québec, la RAMQ, le dépanneur, l'hiver) exactly as it is: it is the exam's world.
   After a change, keep the French **correct**: agreement and gender (iranienne → américaine),
   prepositions with countries (en Iran → aux États-Unis / en Angleterre), elision.
   Keep every dependent piece consistent: options, answers, dialogue lines, reading questions,
   model answers that mention the name or place.
3. **Same structure.** Same number and order of vocab, phrases, grammar points, drills,
   examples, mistakes, dialogue lines, questions and items, with valid `answer` indices.
   Keep `id`, `level`, `order`, `emoji`, table shapes, `minWords`, `minutes`, URLs.
   Change the French only where the adaptation above needs it (and when a vocab `fr` must
   change, keep it unique).
4. No Persian characters anywhere in `content-en/`. French typography rules from
   `CONTENT_GUIDE.md` still apply (straight apostrophe `'`, space before `? ! : ;`, cloze `___`).

## How to work

- One file at a time: read the source fully, then write the whole target file with the Write tool.
- Validate: `python3 tools/validate_content.py --lang en <unit-id ...>` (or `tef/ce.json` etc.)
  must report 0 errors for your files. Warnings about other files are not yours.
- Only create your assigned files. Do not edit `content/` (the Persian course), code, or other
  agents' files. Do not commit.
