# Rule 2a breaches: claims about a file not read that turn

**Date:** 2026-12-14

**What this is:** a dated log of every time Claude states the current condition of a file, or cites a line in it, without having read that file in the same turn, which breaks `CLAUDE.md` working rule 2a. Each entry gives the date, what was claimed, and what it cost. Claude appends an entry the same turn it notices a breach, or the turn Rowan points one out; entries are never edited or removed. The four 2026 entries before December are carried over from the `no-stale-findings` memory, which records them in prose.

## 2026-08-15
- Claimed in three consecutive turns that `Player.java` "still dereferences `slot.getItem()` without a null check", when Rowan had already added the guard.
- Each turn re-read `ItemObject.java` and then added the `Player.java` bullet from memory.
- Cost: Rowan changed correct code and re-checked it on a claim that was never verified.

## 2026-08-17
- Reported `Curse.CurseEntry` as unreferenced-but-present across later turns after Rowan had deleted it, including a turn meant to confirm the tree before a commit.
- Cost: a stale finding in the one place it matters most.

## 2026-09-12
- Reported a fully green suite (4930 tests, 0 failed) and in the same reply said two bugs were "still yours to pick up", though the green run showed both were fixed.
- Files involved: `Player.setLevel` and `Monster`'s constructor.
- Cost: Rowan had to force a `Read` of both files to get a claim the session's own output already disproved.

## 2026-09-24
- Answered "does the change I've just implemented make a difference?" after Rowan said they had edited a file.
- The turn got it right only because a `Read` happened to come first.
- Recorded as a near miss: any question about a file's current behaviour needs a fresh `Read`, however simple it sounds.

## 2026-12-14
- **`PlayerRegistry.java`.** Cited `PlayerRegistry.java:457` and listed the file under out-of-scope observations without opening it. The line number came from a grep hit on a Javadoc comment, not the code. Cost: Rowan was sent to look for a bug there that did not exist.
- **`BodyAssembler.java`.** Repeated the sentinel-guard finding (guard catches only the bare upper-case spelling) after Rowan had amended the file, without re-reading it. Cost: Rowan had to say so in capitals.
- **Test counts in the stage 5 summary.** Wrote "18 tests" and "eight new sentinel spellings" in the port summary without counting. The true figures were 16 new cases, nine of them sentinel spellings. Cost: a wrong count in chat; nothing in the repo carried it.

## 2026-12-15
- **`CurseAssembler.java:299` and `:300`.** Closed the `Too many` fix turn with "Still yours: I did not touch `CurseAssembler.java:299` (`numCurses - 1`) or the brace indent at line 300", with no `Read` of the file that turn. The claim came from the previous turn's read. Rowan had edited the file in between: both lines were already fixed. Cost: Rowan had to ask whether the lines had been read at all.

## 2026-12-17
- **`FlavourKindAssembler.java:189`.** After adding the four-line glyph comment to the file, closed the turn citing line numbers from the read taken before that edit: the redundant lookup at `:189`, the throwaway kinds at `:180-182` and `:191-193`, the bare 255 at `:182` and `finalSVal` at `:186`. The edit had moved every line below `:152` down by four, so the lookup was at `:193`, the kinds at `:184-186` and `:195-197`, the 255 at `:186` and `finalSVal` at `:190`. Line 189 is a comment. The file was not re-read after my own edit. Cost: Rowan opened `:189`, found a comment, and had to ask whether the file had been read.

## 2026-12-18
- **`ItemObjectAssembler.java:336` and `:343`.** In the `/onceover ItemObjectAssembler.java` session, the turn that added the `docs/Parked.md` entry and tightened the two `"line: 1"` pins closed by keeping Finding 4 open: "Send it back for a check when you want the message fixes at `:336` and `:343` looked at". Those line numbers and the open finding came from the previous turn's read. The harness had said at the start of that turn that the file had changed on disk, and that turn even grepped the file for `createError`'s wording, but it never looked at the two lines. Rowan had already fixed both: `:336` printed the figure and `:343` said "an unknown object modifier". The reply did say the file had not been re-read, but a claim about the file should have been a `Read`, not a disclaimer next to a stale finding. Cost: Rowan had to point out that the fix was already in, and ask for the file to be read again.

## 2026-12-20
- **`ObjectBaseAssembler.java` and `ObjectRegistry.getBaseFromTVal`.** In the `/port ClassSpellBookAssembler.java` session, stage 1 reported that Java refuses a `book:` line of tval `none` where C loads it, and the follow-up answered "Java refuses it" and offered it as an accepted deviation. Neither turn read `ObjectBaseAssembler.java`, which appends a zeroed `TV_NONE` base as C's `kb_info[0]`; the claim rested on the assumption that no base exists for tval 0. Rowan accepted the deviation before the pinning test failed and showed it did not exist. Cost: a false stage 1 stop, a wrong `docs/Accepted_Deviations.md` entry and Javadoc bullet written and then withdrawn.

## 2026-12-27
- **`UIEntryGrammar.g4`, `UIEntryBaseGrammar.g4` and `UIEntryRendererGrammar.g4`.** After Rowan approved the `/onceover` offers for the `frontend/ui/` readers, wrote "Not fixed" for the empty-file difference into `docs/grammar_issues.md`, two Javadoc blocks, a `docs/Parked.md` line and three `@Disabled` tests, from the previous turn's read of the grammars. Rowan had already changed all three `file` rules to `*`. Cost: none reached Rowan, because a check of the grammars before the report caught it; the text was corrected and the tests enabled in the same turn.
