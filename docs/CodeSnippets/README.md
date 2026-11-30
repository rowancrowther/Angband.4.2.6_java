# `docs/CodeSnippets`

**Date:** 2026-11-29

**What this is:** Standalone programs that sit beside the port rather than inside it. Each one is a
single Java file that uses no project code, so it can transcribe a piece of the C original and check
a claim about it without sharing any mistake with the Java port. They are run by hand from the
project root with `java docs/CodeSnippets/<File>.java`, they are not part of the Gradle build, and a
test or a doc that leans on one names it, so the numbers it quotes can be re-derived.

## Snippets

### [`KnightsMoveCheck.java`](KnightsMoveCheck.java)

- Transcribes `distance`, `los` and `update_view_one` from `cave-view.c`, and asks whether the two
  knight's-move branches in `update_view_one` ever change which grid line of sight is traced to.

- Three checks: every combination of the three grids the branches read at each of the eight knight
  offsets; 300,000 random maps with all four combinations of the two terrain flags; and the same
  maps against a deliberately broken branch, which must find differences or the first two prove
  nothing.

- Result: the branches never change the outcome. The broken branch is caught 44,381 times.

- It also prints the expected values for a wall at each knight offset. Those 32 rows are held in
  `ChunkUpdateViewOneTest.knightPlacements()`, and the test's Javadoc names this file as their
  source. If the snippet changes, re-run it and compare its output with that table.

- Run: `java docs/CodeSnippets/KnightsMoveCheck.java`. It takes a few seconds and exits with status
  1 if a knight branch ever changed an outcome.
