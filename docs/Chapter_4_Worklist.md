# Chapter 4 worklist — A level exists

Items deferred to Chapter 4 from the day-to-day lists. Each was moved here from
`ThingsNotToDrop_UPTO_20261016.md`, with the wording of the original precis; "today" and line numbers
refer to the date given.

- [x] `Square.lightSpot` is deferred to Chapter 4; it is recorded in the Javadoc of everything that waits on it. (From 2026-08-16, precis 260816.md.) [<span style="color:#006400">**CLOSED**</span> 26-12-01: the stub on `Square` has been removed. `PlayerKnowledge.flavourAware` now redraws through `Chunk.squareLightSpot(Loc)`, which is the full port of C's `square_light_spot` and is pinned in `ChunkTrapsAndStubsTest`.]
- [ ] `Chunk.resetNoise` is a stub waiting on Chapter 4, and its disabled spec in `ChunkGeometryTest` expects C's behaviour of zeroing the interior and leaving the border ring alone. (From 2026-09-30, precis 260930.md.)
