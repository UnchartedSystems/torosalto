# `torosalto.rules` — Bugs & Concerns to Fix

## Bugs & Validation Gaps

- **`process-turn*` skips `schema/Turn` validation:** `notation/sim-game` and `match/play-turn` call `process-turn*` directly (avoiding `process-turn`'s `println` side effect and untagged `Game | ErrorMap` return type), so malformed turns crash in `case` instead of raising a structured `ex-info`.
- **Error-check order in `hop-action`:** `open-place-error` runs before `(<= 2 (count directions))`, so a single hop with a bonus placement on an occupied/non-open square reports `:place/full-place` or `:open-place/not-open` instead of `:hop-action/invalid-place`.
- **Unsafe `legal-position?`:** Calls `(count coords)` without guarding `(vector? coords)`, crashing on non-counted inputs.
- **Unvalidated `make-game`:** Accepts invalid board sizes, out-of-bounds/invalid cells, and duplicate coordinates (e.g., `test-game` currently lists `[7 8]` twice).
- **`evaluate-hops` mid-hop win quirks:** Checks `win?` on iteration 0 before the first hop runs; also has asymmetric validation when an intermediate hop wins (`schema/Directions` rejects mixed-direction suffixes upfront, while illegal-board suffixes or trailing `place-coords` are silently ignored and kept verbatim in match `:turns`).
- **`hop-error` contract consistency:** Upstream callers already ensure `direction` is in `adjacencies`, but `hop-error` is public and defensively checks `position-error` without guarding `(adjacencies direction)`. Also mixes `(= hopped-cell :empty)` and `(stones dest-cell)` instead of consistent predicates.

## Performance & Clarity

- **`win?` / `scan-line`:** Uses wrapped `get-adj-stones` for a non-wrapping win condition, redundantly scans opposite directions (up to 8 passes instead of 4 axes), allocates multiple intermediate vectors per pass, and doesn't short-circuit on the first win.
- **`hop?`:** Uses eager `mapv` across all 8 directions even on empty/opponent cells instead of checking piece ownership first and short-circuiting with `some`.

## Architecture & Cleanup

- **Split error API:** Unify `process-turn` / `process-turn*` (validate both `Game` and `Turn`, remove `println`), and expose a pure tagged-result wrapper (`try-turn` -> `{:ok ...}` / `{:error ...}`) plus `turn-error`.
- **Transient `:next-blocked` in `Game`:** Always `nil` between turns; thread it intra-turn into `next-turn` instead of storing it in `Game`, `schema/Game`, and `notation/parse-game`.
- **Mixed responsibilities in `rules.clj`:** Remove persistence/RPC stubs (`process-message`, `process-message*`, `get-game`, `save-game`, `message-error`), non-portable JVM `hash`, and REPL fixtures (`test-game`, `won-game`). Decouple `cell-mask` from display colors (`[:blue :empty]`).
- **Shared/CLJS readiness:** `src/shared/` uses `.clj` with JVM-only `clojure.lang.ExceptionInfo` in `rules.clj` (and an unused `torosalto.display` server require in `notation.clj`).
- **Encapsulation & duplication:** Deduplicate `cell-states`, `stones`, and `adjacencies` against `schema.clj`; make raw mutators (`place`, `free`) and math helpers private; replace `def`-bound lambdas/partials with documented `defn`s.
- **Missing tests & queries:** Add `torosalto.rules-test` to `test_runner.clj`, and consider pure query helpers (`legal-places`, `legal-open-places`, `legal-hop-starts`, `legal-hop-directions`, `can-free?`).

## Open Rule Conventions to Decide

- **Draw terminal state:** Keep `(assoc game :result :draw)` (consistent with `:winner`/`:resigned` turn/player; since hops always vacate their origin square, draws only happen on a full board after `place`) vs. `(assoc next-game :result :draw)`.
- **Mid-hop win with trailing moves:** Reject trailing hops/placement (`:hop/moves-after-win`) vs. explicitly keep immediate short-circuiting.
- **Multi-hop bonus placement:** Always optional (*"may place"* in `rules.md`) vs. required whenever an open square exists.
