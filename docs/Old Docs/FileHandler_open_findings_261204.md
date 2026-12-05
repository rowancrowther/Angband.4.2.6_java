# FileHandler.java — open onceover findings

2026-12-04

These are the eight findings from the `FileHandler.java` onceover of 2026-12-04 that are still open after the
comment, Javadoc, test and `Accepted_Deviations.md` changes made the same day. The numbers are the onceover's, so
they skip the ones already closed (1, 2, 3, 11, 12, 13, 14 and 16). Finding 4 was closed later the same day and is
marked below, and so was finding 5, so six are open. Line numbers are for
`../../src/main/java/uk/co/jackoftradesltd/backend/io/FileHandler.java` as it read after finding 2 was closed on 2026-12-04, and they will move as the
file changes.

## Finding 4 — the NUL byte that `getLine` keeps has no ruling [<span style="color:#006400">**CLOSED**</span> 26-12-04]

**Closed:** accepted as a deviation on 2026-12-04. The entry is "`getLine` keeps a NUL byte and the rest of the line
after it" in the FileHandler section of `../Accepted_Deviations.md`, and the `getLine` Javadoc now points at it. The
pin stays as it is. The text below is kept as it was found.

**What C does.** `file_getl` copies bytes into `buf`, which is a C string. A NUL byte goes into the buffer, but
every caller reads `buf` as a string, so to them the line ends at the NUL.

**What Java does.** `getLine` keeps the NUL in the `String` it returns, and so does everything after it on that
line. The Javadoc says so, and adds "The third is not recorded there" (`FileHandler.java:870`). There is no entry in
`../Accepted_Deviations.md`, so it is a known difference that nobody has ruled on yet.

**Worked example.** The bytes `a`, NUL, `b`, newline come back from C's caller as `"a"`. Java returns `"a\0b"`.

**Reach.** None from shipped data: no `.txt` or `.prf` file under `../../lib` has a NUL in it. Hand-edited or damaged
files only.

**Pin.** `getLineKeepsAnEmbeddedNul` in `FileHandlerPathAndModeTest` (green; it pins the Java behaviour).

**Call to action.** Yours to rule on: accept it, or cut the line at the NUL as C's callers see it. If you accept it,
I can add the entry to `../Accepted_Deviations.md` and change the Javadoc line at `FileHandler.java:870` to point
at it. If you cut it instead, the pin needs flipping, and I can do that too.

## Finding 5 — the lazy-open block is written three times and its result is ignored [<span style="color:#006400">**CLOSED**</span> 26-12-04]

**Closed:** on 2026-12-04 the three writers were changed to call one private helper, `openOutputStreamToWrite`
(`FileHandler.java:762`). It returns false if the read side is open and true if a write side is already open, and
otherwise it returns the result of the lazy `openOutputStream`. Each writer returns false straight away if the helper
fails. All 165 FileHandler tests pass, including the three pins below. Rowan ruled that the `FTYPE_RAW` in `write`
(`FileHandler.java:825`) stays, as the label for the byte writer. It has no effect on behaviour, because only
`FTYPE_SAVE` changes an open, and a savefile already gets `FTYPE_SAVE` through `isSave`. The text below is kept as it
was found.

The same five lines open the write side lazily in three places:

- `writeCharacter`: `FileHandler.java:748-753`
- `write`: `FileHandler.java:823-828`
- `putLine`: `FileHandler.java:1021-1026`

**What is hard to read.**

- `openOutputStream` returns false when it fails, but none of the three looks at that result. A failed lazy open is
  only caught because `outputStream` is still `null`, so the next line throws a `NullPointerException` that the
  `catch (Exception e)` turns into false. The log then shows two errors, the real one and a misleading NPE.
- `write` passes `FTYPE_RAW` where the other two pass `FTYPE_TEXT`. Only `FTYPE_SAVE` changes anything in
  `openOutputStream`, so the difference does nothing, but it reads as if it matters.

**Worked example.** A handler on `nodir/a.txt` (the directory does not exist) calling `writeCharacter('X')` returns
false. It gets there by way of an NPE, not by checking the open.

**Pins.** `writeCharacterIsFalseWhenTheLazyOpenFails`, `writeIsFalseWhenTheLazyOpenFails` and
`putLineIsFalseWhenTheLazyOpenFails` in `FileHandlerLazyOpenTest` (green today, and they should stay green after the
change).

**Call to action.** Yours: one private helper that does the lazy open and returns whether it worked, called from all
three writers, each returning false straight away if it did not.

## Finding 6 — the `option` field is dead, and a blanket warning switch hides it

**What is hard to read.** `option` is declared at `FileHandler.java:185` and set at `FileHandler.java:206`, and
nothing ever reads it. Its own Javadoc says so. The IDE would normally flag that, but `@SuppressWarnings("ALL")` at
`FileHandler.java:92` turns off every warning in the class, so this one and any future one stay hidden.

**Call to action.** Yours: remove the field and its assignment, then drop `@SuppressWarnings("ALL")` or narrow it to
the specific warning it was added for. Removing the field also removes its Javadoc block, so the inventory loses an
entry (finding 15).

## Finding 7 — the try/catch in `delete` can never fire

**What is hard to read.** `delete` wraps `close()` in a `try` that returns false on any exception
(`FileHandler.java:235-239`). But `close()` catches its own `IOException` and returns false; it never throws. So the
catch cannot run.

Worse, it reads as "if the close fails, don't delete", which is the opposite of what the Javadoc says: the close
result is ignored and the delete is always tried.

**Call to action.** Yours: call `close()` on its own line and drop the `try`. The behaviour does not change, and the
code then says what the Javadoc says.

## Finding 8 — `path != null` in `fileMove` is always true

**What is hard to read.** `Files.move` either returns the target path or throws; it never returns `null`. So the test
at `FileHandler.java:277` is always true, and the `return false` after its block cannot be reached.

**Call to action.** Yours: drop the `if` and the unreachable `return false`. The success path (close, take the new
path, return true) runs straight after the move.

## Finding 9 — an `if` with no braces and a body that isn't indented

**What is hard to read.** At `FileHandler.java:1029-1030`:

```java
if (bufferedWriter == null)
bufferedWriter = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
```

The second line sits at the same depth as the `if`, so it reads as if a new writer is made on every call. It is
not: only the first call makes one.

**Call to action.** Yours: add braces, or at least indent the body.

## Finding 10 — two spelling slips

- **`firstFiLeName`** has a stray capital L. It is the parameter of `fileNewer` (`FileHandler.java:382`), used at
  `FileHandler.java:383` and named in the `@param` at `FileHandler.java:372`.
- **"occured"** in the log messages at `FileHandler.java:399`, `639`, `720`, `758`, `797`, `833`, `985`, `1039` and
  `1045`. The other log lines in the class say "occurred".

**Call to action.** Yours: rename the parameter to `firstFileName` (IntelliJ's rename also fixes the `@param`), and
replace "occured" with "occurred" throughout.

## Finding 15 — the inventory page is out of date

**What differs.** In `../Code_Inventory/backend_io.md`, as read on 2026-12-04:

- `fileMove` has no "Later edits: 261016", though its stamp records an update on 261016.
- `putLine` shows only 261015, though its stamp also records 261016.
- `getLine`, `fileGetSavefile` and `close` gained stamp clauses on 261204, and the page has none of them.
- `fileGetSavefile` and `close` have new summary sentences, so their **Outline** lines are out of date.
- `open`, `appendFile` and `isSave` gained stamp clauses on 261204 (closing finding 1), and the page has none of
  them.
- `appendFile` and `isSave` have new summary sentences from the same change, so their **Outline** lines are out of
  date.

The inventory is generated, so these entries are stale, not wrong.

**Call to action.** Yours: run `../../scratch/regen_code_inventory.sh`, which rebuilds the page and keeps the ticks. Best
done after findings 6 and 10, because removing `option` and renaming the parameter change the page again.
