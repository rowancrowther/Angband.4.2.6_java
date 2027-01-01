# Primer: the embryonic UI entry

*Covers `src/ui-entry.c` in the original C (`parse_entry_name`, `hatch_embryo`, and the
`name_parameters`/`priority_schemes` tables). The port's form of it is `UIEntryAssembler`
(`uk.co.jackoftradesltd.frontend.ui.entry.assembler`). Updated 2027-01-01, now that the lookup-and-edit step is ported.*

A `ui_entry.txt` record is not written to the real entries table line by line as it's read. Each record is built up in a
scratch struct first — the *embryo* — and only turned into one or more real entries once the parser knows the record is
finished. That single design choice is what lets a later "specialization" block edit an entry an earlier "generator"
block already created, instead of colliding with it.

## The embryo in one paragraph

The parser holds exactly one embryo at a time, in its private state. Every field directive (`parameter:`, `renderer:`,
`combine:`, `priority:`, `category:`, `label:`, `template:`, `flags:`,
`desc:`) just mutates whichever embryo is currently in flight. Nothing is finalized, and nothing is visible to the rest
of the table, until the embryo is *hatched*.

```
   name: A          field lines mutate        name: B (different)         hatch
  ──────────▶  [ embryo for A in flight ] ───────────────────────▶  [ hatch A ] ──▶ [ embryo for B ]
                                                                          │
                                            one or more real entries ◀───┘
                                              land in the table here
```

## What a `name:` line does

Firing a new `name:` line is the trigger that closes off whatever embryo came before it (see *Hatching*, below) and
opens the next one. Opening the next one means:

- **Look the name up in the already-committed entries table.**
    - *Found* → pull that real entry back into embryo form and mark it `exists`. This is the specialization path — a
      block further down the file that's about to edit something a generator already produced.
    - *Not found* → allocate a blank entry and mark it not-`exists`.
- **Reset the embryo-only scratch** — its working category list, the parameter index, the priority-scheme index. None of
  that bookkeeping survives past one record; it's rebuilt from nothing every time a name line is seen.

Two odd cases sit either side of this: the *very first* `name:` line has no prior embryo to close, and a `name:` line
repeating the *same* name as the embryo already in flight is treated as a no-op continuation rather than a new record.

## Hatching

Hatching runs once per record, triggered by the next differently-named `name:` line or by end of file. What it does
branches three ways on state the embryo has been carrying all along:

- **Already `exists`.** The fields just parsed were mutating the same struct that's already sitting in the entries
  table — there is nothing left to insert. The category list is finalized in place and hatching is done. This is the
  merge step: it's *why* a specialization block can add a label and a category to an entry a generator already made,
  instead of producing a second, competing entry with the same name.
- **Not `exists`, unparameterized.** The single new entry is finalized as itself and inserted once.
- **Not `exists`, parameterized** (`parameter:stat` / `parameter:element`). The record expands:
    - Loop over every name the parameter kind supplies (the stat names, or the element names).
    - For all but the last: clone the embryo's fields into a *brand-new* entry named `base<TAG>`, give it its own
      priority (from the priority scheme) and its own category list, and insert it immediately.
    - For the last one: reuse the embryo struct itself — rename it to `base<LAST_TAG>` rather than allocating one more
      copy — and insert that.

Either way, the embryo's scratch category list is freed once hatching finishes.

## Category name lookup: two structs, never `entry.name`

Categories get their own name-lookup, separate from the entry-name lookup in *What a `name:` line does* above, and it's
easy to conflate the two. There is no struct called `embryonic_ui_category` in the C source — the one in play is
`struct embryonic_category_reference` (`ui-entry.c`):

```c
struct embryonic_category_reference {
    const char *name;
    int psource_index;
    int priority;
    bool priority_set;
};
```

It does carry a `name` field — one per *category*, not the entry's own name. The already-hatched side has a
second, distinct struct for the same purpose, `struct category_reference`
(`ui-entry.c`), also with its own `name` field.

`search_embryo_categories` (`ui-entry.c`) is where a category name gets matched, and it branches on the same
`embryo->exists` flag hatching does:

- **Not `exists`** (a fresh, unhatched embryo — the generator path): binary-searches directly over
  `embryo->categories[imid].name` — the `embryonic_category_reference` array's own `name` field.
- **Already `exists`** (editing an already-committed entry — the specialization path): delegates to
  `ui_entry_search_categories(embryo->entry, name, ind)`, which binary-searches
  `entry->categories[imid].name` — the *real*, hatched entry's
  `category_reference` array.

Either branch compares one category name against another category name. Neither ever touches the entry's own `name`
field — that field belongs to a completely different lookup,
`ui_entry_lookup(name)` in `parse_entry_name`, which is what finds the *entry*
itself (the mechanism in the previous section), not one of its categories.

The port has both halves. `UIEntryCategory` is the hatched category and `EmbryonicCategoryReference` the embryo's.
`UIEntryAssembler.parseEachEntry` matches by category name on both paths: against the existing entry's list when it is
editing one, and against the embryo's list when it is making one.

## Why this matters for the port

This lookup-and-merge step is the piece that makes generator + specialization records resolve to *one* entry apiece in
C. A generator (`parameter:element`, no tag) expands into one entry per element; a specialization further down the file
(`name:base<TAG>`, no `parameter:` line) finds the entry the generator already made for that tag and layers its own
label/category on top. It never creates a second entry under the same name.

The tag is not read separately in C. `parse_entry_name` looks up the whole name, `<TAG>` included, and the entry it finds
already knows its element or stat number in `param_index`.

The port does the same, with the whole record in hand instead of one line at a time:

- **Expanding.** For a `parameter:` record, `UIEntryAssembler.assemble` makes one entry per stat or element, named
  `base<TAG>`, and gives it that stat or element.
- **Looking up.** `parseEachEntry` searches the entries made so far for the new entry's full name. This is C's `exists`.
- **Editing.** If it finds one, it applies the record's template, renderer, combiner, labels, flags, categories and
  priority to that entry. An `index` or `negative_index` priority uses the existing entry's stat or element number.
- **Creating.** If it finds none, it builds a `UIEntryEmbryo`, fills it in and adds its entry to the list, unless the
  entry has no combiner, which ends the load.

In the real `lib/gamedata/ui_entry.txt`, the thirteen `resist_ui_compact_0<TAG>` records take the editing path, so each
of those elements ends up with one entry.

One case differs from C. A record that repeats the name of the record straight before it is resolved on its own, where C
carries on with the same embryo. That is an accepted deviation, under "UI entry" in `docs/Accepted_Deviations.md`.

## Where to look

- **The embryo and its lifetime**
  - C: `struct embryonic_ui_entry`, `parse_entry_name`
  - Java: `UIEntryEmbryo`
- **Lookup-and-edit-existing (`exists`)**
  - C: `parse_entry_name`, the `ui_entry_lookup(name)` branch
  - Java: `UIEntryAssembler.parseEachEntry`, the override path
- **Hatching and its three branches**
  - C: `hatch_embryo`
  - Java: `UIEntryAssembler.assemble` for the expansion, `parseEachEntry` for the rest
- **The `""`/`"stat"`/`"element"` parameter table**
  - C: `name_parameters[]`
  - Java: `StatElemType`
- **The `""`/`"index"`/`"negative_index"` priority table**
  - C: `priority_schemes[]`
  - Java: `UIEntryPriorityScheme`, though `UIEntryAssembler` works the numbers out itself
- **Pre-hatch category name + priority**
  - C: `struct embryonic_category_reference`
  - Java: `EmbryonicCategoryReference`
- **Post-hatch category name + priority**
  - C: `struct category_reference`
  - Java: `UIEntryCategory`
- **Category name lookup**
  - C: `search_embryo_categories`, `ui_entry_search_categories`
  - Java: the name matching in `parseEachEntry`, and `UIEntry.uiEntrySearchCategories` for a finished entry

The C functions and structs are all in `src/ui-entry.c`.
