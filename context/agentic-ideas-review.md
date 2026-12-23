# Agentic Ideas Review

[Plan under review](agentic-verification-plan.md) · 23 December 2026 · JVM Clojure · working tree at review time, jj parent `4abd065c`

**Build a trustworthy test command first.** A fresh agent following the README cannot run a single test. Meanwhile, about two seconds of local testing exercised a complete match, and one boundary example exposed an invalid game state. That is a much better first investment than reorganizing eight namespaces or building an agent orchestrator.

Estimates assume one developer familiar with this code, a working JVM and cached dependencies. They cover the first useful increment and its checks. They overlap and exclude hosting setup, external approvals and settling ambiguous rules. Timings are individual local observations.

| Plan section | A · Feasibility | B · Fit with agent practice | C · Simplicity, composition and effort |
|---|---|---|---|
| [Architecture](#architecture) | Narrow boundaries work today. Universal enforcement is overstated. | Enforce observable invariants where violations occur. | One dependency rule is easy and reuses lint, 1–2 h. A component migration couples many callers, several days. |
| [AGENTS.md](#agentsmd) | Ready after command repair. | Strong if short and verified. | Simple links and commands, 30–60 min. |
| [Verification principles](#verification-principles) | One command is feasible. Independent enforcement needs an external control. | Highest priority. Make success falsifiable. | Direct commands compose well. Allow 1–2 h for a wrapper after they work. |
| [Formatting](#deterministic-code-formatting) | Tested, five files need changes. | Good mechanical check. | Independent, 30–90 min including baseline review. JVM startup costs more than lint. |
| [Static analysis](#deterministic-static-analysis) | Stock lint works. Schema export loses key information. | High value for defects, less for overlapping style advice. | Easy standalone lint, 1–2 h to configure and triage. Generated config adds ordering and maintenance. |
| [Runtime analysis](#deterministic-runtime-analysis) | Examples and generators run. One output contract already fails. | Strongest correctness evidence. | Runner and examples compose in one JVM, 2–4 h. Stateful generation and shrinking take days. |
| [Agent-level verification](#probabilistic-agent-level-verification) | Manual trial is feasible. Added value is unproven. | Useful for ambiguity and missed cases. | A task file and fresh review take under an hour to set up. Model automation adds credentials, cost and failure modes. |
| [Human verification](#human-verification) | Feasible now as a checklist. Too early to reduce oversight broadly. | Calibrate against actual misses. | Reuse existing output, 15–30 min to define. Confidence takes repeated work. |

## Architecture

[Plan lines 5–19](agentic-verification-plan.md#architecture) · **Adopt the boundary idea selectively.**

1. **Interfaces.** [OpenAI’s harness engineering report](https://openai.com/index/harness-engineering/) describes dependency checks and actionable lint at much larger scale. Here the first violation is concrete. [Shared notation](../src/shared/torosalto/notation.clj#L5) requires server display for examples in a `comment` block. Both roots are on the [JVM classpath](../deps.edn#L1), so a normal load hides it. Move the examples to a development namespace, drop that require and enforce the direction. Keep `defn-` for same-namespace helpers. An interface in another namespace cannot ordinarily call a private implementation Var. Cross-namespace internals need a convention plus lint. Splitting eight namespaces now adds file hops for agents following a call. The token savings are speculative. Pilot one interface only when callers need a stable subset and compare files opened and tokens used for the same task.
2. **Constraints.** Prefer [scoped clj-kondo rules](https://github.com/clj-kondo/clj-kondo/blob/master/doc/linters.md#discouraged-namespace) before a graph program. I tested this configuration with `clj-kondo --repro --cache false --lint src test --config '<EDN below>'`. It caught `notation.clj:5` and a synthetic rules → match dependency, and allowed match → rules.

   ```edn
   {:ns-groups [{:name shared :pattern "^torosalto[.](rules|schema|notation)$"}
                {:name server :pattern "^torosalto[.](agent|cli|display|match|server)$"}]
    :config-in-ns
    {shared {:linters {:discouraged-namespace
                       {server {:level :error :message "Keep server code out of shared namespaces."}}}}}}
   ```

   This covers today's eight namespace names. Update the groups when adding one, or derive ownership from source paths if maintenance becomes error-prone. Forty lines could detect simple edges. Dynamic resolution, macro expansion and suppression make an absolute guarantee unrealistic. Warn on specific operations such as `atom`, `swap!` or `defmacro` in the pure core only if misuse recurs. Banning macro *use* would catch normal Clojure. Exempt individual fixtures where needed. Requiring qualified keys everywhere would churn the existing game and turn formats. Keep that low priority.

3. **Contracts and errors.** Allow 1–2 h for a regression and missing turn validation. Reserve half a day for changing the public error contract and testing its callers. [`process-turn`](../src/shared/torosalto/rules.clj#L338) prints and returns either a game or an error map. [`process-turn*`](../src/shared/torosalto/rules.clj#L316) expects a valid turn and throws. Passing `{:action :bogus}` through [`sim-game`](../src/shared/torosalto/notation.clj#L261) produced a raw `IllegalArgumentException`. Text parsing already validates turns. The only external namespaces calling the starred version are notation and match. No source caller uses the unstarred wrapper. Move turn validation into the common path and avoid repeating it in the wrapper. Choose one checked, silent entry point that validates both inputs and throws structured `ex-info` for expected failures. Preserve current callers with a thin result adapter where needed. Log once at the I/O boundary, omit raw prompts and credentials, and propagate unexpected faults. Test this before adding Malli signatures to every helper. A new error framework would slow that migration.

## AGENTS.md

[Plan lines 21–32](agentic-verification-plan.md#agentsmd) · **Write the minimum needed to avoid a wrong first move.**

The root has an empty `agent.md`, no `AGENTS.md`, a populated `context/`, and an empty `tasks/`. The plan mixes `/spec`, `/specs` and `/Spec`. The [README](../readme.md#L82) describes absent APIs, retries, outcomes and tests. Reconcile those first. The [todo list](todo.md) still mentions adding draw checks even though [`draw?`](../src/shared/torosalto/rules.clj#L200) already exists. Distinguish unfinished behavior from missing code. [`match/start`](../src/server/torosalto/match.clj#L44) currently returns the result of `play-turn`. [`instructions.md`](../instructions.md) addresses a game player. Keep that separate from developer instructions. Treat [bug notes](../bugs%20to%20fix.md) as hypotheses. For example, after `J1/A1`, `J1>E+B1` already gives `:hop-action/invalid-place` before checking occupancy, as [the code](../src/shared/torosalto/rules.clj#L294) shows.

Cover all six proposals in a few lines. Explain `jj status` and scope the review diff. Link [rules](../rules.md), [notation](../notation.md), the relevant task and the actual public entry points. Put changing rationale beside the task. Include a tested REPL example, the exact completion command, and how to report a blocked check. Describe only enforced restrictions and ask for rationale on exceptions that change a boundary. Avoid making routine edits wait for permission.

This follows the [short repository map approach](https://openai.com/index/harness-engineering/). [Gloaguen et al.](https://arxiv.org/abs/2602.11988) found extra context can increase cost without consistently improving success. Test the document by asking a fresh session to find and reproduce a failing turn. Delete guidance it did not need.

## Verification principles

[Plan lines 34–40](agentic-verification-plan.md#verification-principles) · **Define what a green result guarantees.**

- **Actionable failures.** Preserve native file, line, expected and actual output. Add the stage, rerun command and a short domain reason where the tool lacks one. For example, “After J1/A1/J1>E, Blue placed on A1. A single hop blocks A1 for one turn. Replay the blocked-square test.” Include a seed and minimized input for generated failures. Avoid building a second reporting system.
- **One command.** Make formatting, lint and tests callable separately first. Then wrap them in one command. A small [Babashka task](https://book.babashka.org/#tasks) is reasonable if the project adopts `bb` as a prerequisite. It is installed here but there is no `bb.edn`. Otherwise use a short script or a `clojure -M:verify` alias. Avoid maintaining two wrappers. Run the JVM tests via `clojure -M:test` from the root. [Match loads Markdown at require time](../src/server/torosalto/match.clj#L10). Defer reads until a prompt is needed and inject text in tests. For portable launches, package the files as resources first. Lazy `slurp` alone still depends on the working directory. Keep verification read-only on source and free of live providers. Report each required stage as passed, failed or skipped. Missing tools, skipped required stages, load failures, zero tests, assertion failures and errors must all exit nonzero. Check the wrapper once with a deliberately failing assertion and once with no tests discovered. Allow focused reruns, then run the complete command before handoff.
- **Check the exit status yourself.** In a fresh JVM, a bare `clojure.test/run-tests` with an intentionally failing assertion printed a failure and the process exited 0. [`successful?`](https://clojure.github.io/clojure/clojure.test-api.html#clojure.test/successful?) also returned true for zero tests. For a custom runner, require `(and (pos? (:test summary)) (pos? (:pass summary)) (clojure.test/successful? summary))` and explicitly exit nonzero on failure at the CLI boundary. Keep process exit out of REPL-callable test functions.
- **Integrity.** A local [jj diff](https://docs.jj-vcs.dev/latest/cli-reference/#jj-diff) can identify policy edits for review. Its default covers the working-copy commit relative to its parents and can omit earlier work in a stack. Compare the intended base and candidate explicitly with `jj diff --from <base> --to @ --summary`. Flag runner, test removals, fixtures, exclusions, dependencies and CI changes for review. A candidate can change its own checker. If automated merging arrives, require an independently controlled check on the actual candidate and human review of policy changes, for example [protected review rules](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches). Keep local verification usable without jj metadata.

**CI.** No CI workflow is visible. Once the local command passes, run that same command on a clean checkout for every proposed change. Record the supported JDK, Clojure CLI and tool versions. This run used Temurin 25.0.5, Clojure CLI 1.12.6.1673 and the project’s Clojure 1.12.0. Allow a few hours if a CI host and permissions already exist. Keep the policy-change notice in the review summary. Give the ordinary checks a single pass/fail result.

[Anthropic’s evaluation guidance](https://www.anthropic.com/research/demystifying-evals-for-ai-agents) favors grading observable outcomes with code when possible. Checking only layers that already pass would make regressions disappear. Keep experimental checks visibly separate from required ones.

## Deterministic code formatting

[Plan lines 42–44](agentic-verification-plan.md#deterministic-code-formatting) · **Adopt cljfmt in a separate formatting change.**

I ran [cljfmt](https://github.com/weavejester/cljfmt) in check mode with a cached version. It exited 1 for five of eight source files, including rules and notation. The second fresh JVM invocation took about 2.5 s. No formatting was applied.

```sh
clojure -Srepro -Sdeps '{:deps {dev.weavejester/cljfmt {:mvn/version "0.16.4"}}}' \
  -M -m cljfmt.main check src test
```

Pin the version in a tooling alias, keep defaults initially and expose an explicit fix task. Review the first diff for readability of board literals and comments. Confirm a second fix produces no changes. An automatic fix inside verification could hide agent edits. Mechanical formatting saves review time, but paying a JVM startup on every REPL iteration buys little. Run it on handoff or try [cljfmt’s native binary](https://github.com/weavejester/cljfmt#installation) if startup dominates. I measured only the JVM version.

## Deterministic static analysis

[Plan lines 46–53](agentic-verification-plan.md#deterministic-static-analysis) · **Start with stock clj-kondo.**

- `clj-kondo --repro --cache false --lint src test` on v2026.10.26 took tens of milliseconds and exited 3 with **1 error and 23 warnings**. [CLI line 16](../src/server/torosalto/cli.clj#L16) calls `match/start` with one argument. It requires three or four. The unresolved `rules/test` [at server line 5](../src/server/torosalto/server.clj#L5) is only a warning, but requiring the namespace failed. [The server alias](../deps.edn#L21) also says `=m` instead of `-m`. Resolve the warning set before making it mandatory. During rollout, elevate unresolved vars and keep style warnings visible.
- Export requires registered [Malli function schemas](https://github.com/metosin/malli/blob/0.20.2/docs/function-schemas.md). Requiring `torosalto.match` registered none. With the pinned 0.20.2 jar, `(mapv malli.clj-kondo/transform [s/Game s/Turn s/Coords])` returned **`[:any :any :vector]`**. Both main types use [`:multi`](../src/shared/torosalto/schema.clj#L88). The exporter supplies call-site hints including assumed return types. It cannot prove that implementations return valid games. Defer it until a bad call demonstrably slips past stock lint and is caught with export. A pilot takes 2–4 h. Load annotated namespaces explicitly, regenerate in one place and check for drift if committed.
- [Splint](https://github.com/NoahTheDuke/splint) adds style and code-shape suggestions. A second linter also adds conflicting advice and configuration. Spend at most an hour comparing unique actionable findings on representative changes before adopting it. Prefer one owner per rule. I did not run Splint, Eastwood or the profiling libraries.

**Scope.** The [ClojureScript configuration](../deps.edn#L28) parses with `:main-opts` as a sibling of `:cljs` under `:aliases`. The shared sources use `.clj` and JVM-specific `clojure.lang.ExceptionInfo`. This review covers JVM checks. Green checks would say nothing about browser compatibility. Defer a separate build until the client is in scope.

## Deterministic runtime analysis

[Plan lines 55–71](agentic-verification-plan.md#deterministic-runtime-analysis) · **Prioritize examples, then seeded properties. Separate profiling from correctness.**

**Runner and examples.** [The test alias](../deps.edn#L17) names `torosalto.test-runner`. `clojure -M:test` failed to locate it. There are no Clojure test files. Supply a minimal `clojure.test` runner at the configured path or configure a maintained discovery runner. Check discovery with a new namespace and an empty selection. Verify the exit contract even with a third-party runner. Three temporary tests with **11 assertions passed** in about 2 s including JVM startup. These were probes, not a repository suite.

| First cases to keep | Independent expectation |
|---|---|
| From an empty 10×10 game, replay `J1/A1/J1>E` | Red lands on B1, Blue has one prisoner, A1 is blocked. Playing A1 gives `:place/blocked-place`. Playing D4 instead clears the block. |
| On both sizes, place C1 with Red at A1, B1, D1 and E1. Separately, place A1 with Red at B1, C1 and the last two columns of row 1. | C1 wins. A1 has friendly neighbors on both sides because adjacency wraps, yet does not win. I verified this stronger edge case after peer review. |
| Give `match/start` two `{:agent :human :format :simple-board}` players under `with-in-str "A1\n!\n"` | Three states, Blue resigned. This exercises the match loop without a provider. It bypasses the broken CLI launcher. |

**Check the launchers separately.** I also ran both aliases in fresh JVMs. A namespace load misses the CLI arity error. Linting source misses the server alias typo.

| Command | Observed | Acceptance after repair |
|---|---|---|
| `printf 'A1\n!\n' \| clojure -Srepro -M:play` | Exit 1, wrong arity at `cli.clj:16` | With a timeout and scripted input, see Blue resign and exit 0. Specify how the CLI reports the result. |
| `clojure -Srepro -M:server` | Exit 1, attempts to open a file named `=m` | Decide whether this stub is supported. If so, fix both layers and verify bounded startup and shutdown. Otherwise remove the advertised alias until it has a real target. |

Allow a few additional hours for the existing raw-text CLI path and a smoke test. A working server is a separate feature. Neither blocks writing the engine tests.

**Player contract.** [`human-session`](../src/server/torosalto/cli.clj#L5) creates a one-argument callable returning a map. [`play-turn`](../src/server/torosalto/match.clj#L15) calls a two-argument player and parses a string. For a small repair, use the existing [human agent](../src/server/torosalto/agent.clj#L3) and the two player maps above. In tests add `:skip-prompt? true` and bind `*out*` to a `java.io.StringWriter` to capture output while retaining the return value. I confirmed both a typo (`?`) and EOF escape as `ExceptionInfo`. Define and test correction and exit behavior. Migrating to the README’s session, retry and forfeit protocol is separate, likely multi-day work.

**Runtime Malli.** Existing data schemas already pay off. Run this from a fresh `clojure -Srepro -M` REPL at the project root.

```clojure
(require '[torosalto.rules :as r] '[torosalto.schema :as s]
         '[torosalto.notation :as n] '[malli.core :as m])
(let [g (r/make-game {:turn-number s/safe-max})
      t (n/parse-turn "A1")
      g2 (r/process-turn* g t)]
  [(m/validate s/Game g) (m/validate s/Turn t)
   (:turn-number g2) (m/validate s/Game g2)])
;; => [true true 10000000001 false]
```

[`next-turn`](../src/shared/torosalto/rules.clj#L309) increments beyond the [schema limit](../src/shared/torosalto/schema.clj#L114). I reproduced the same problem with [prison counts](../src/shared/torosalto/rules.clj#L253) by setting Blue’s count to `s/safe-max` after `J1/A1`, then playing `J1>E`. These are crafted snapshots. Decide whether the boundary rejects the transition or the representation changes. Require every successful transition to return a valid game. Add test-only function instrumentation selectively for normal inputs and outputs. Keep public input handling active for malformed cases so instrumentation cannot mask the error users actually receive.

**Choose the contract deliberately.** [`make-game`](../src/shared/torosalto/rules.clj#L24) accepts `{:size 9}` and returns a value rejected by `s/Game`. Decide whether this is a fixture builder or a public constructor before promising valid output. In contrast, `Z26` passes syntax validation and correctly produces `:position/invalid` on a 10×10 board. Syntax and game legality need separate assertions.

**Generation.** Malli sampling produced both board sizes and all four turn types locally. Generated maps do not establish reachability. Use [test.check](https://github.com/clojure/test.check/blob/master/doc/intro.md) in three steps.

1. Start with fixed examples and canonical notation stability, `format(parse(format(g))) = format(g)`. Raw equality failed even on a new game because parsing adds `:result nil`. After a move, `:next-blocked nil` also disappears from the serialized form. Assert preserved fields separately so dropping a field cannot pass a self-consistent round trip. Allow 2–4 h.
2. Only if example tests keep missing sequence-dependent bugs, generate short legal histories from a fresh board with independently checked outcomes. Cover both sizes, free placement across a seam, mixed hop directions, prison counts, terminal states and malformed inputs separately. Shrink by replaying valid prefixes. Budget 1–3 days for useful stateful generators. Resolve disputed conventions such as trailing hops after a win before locking them into tests.
3. Fix seeds, sample counts and size bounds for the required run. Vary seeds in an extended run and save the minimized sequence as a regression. This follows [outcome-based grading](https://www.anthropic.com/research/demystifying-evals-for-ai-agents) and makes failures replayable.

**Performance and compiler checks.** Use the REPL to locate a candidate such as [`scan-line`](../src/shared/torosalto/rules.clj#L208). Use [Criterium](https://github.com/hugoduncan/criterium) on a fixed position for warmed comparisons or [Tufte](https://github.com/taoensso/tufte) for time distribution across a replay. Measure enabled and disabled overhead before introducing instrumentation. A first benchmark is a few hours. Keep noisy timings advisory.

Both compiler settings act when loading or compiling code. Binding `*warn-on-reflection*` before requiring match produced no project reflection warnings in my probe. There is no `*warn-on-boxed-math*` Var. Binding [`*unchecked-math*` to `:warn-on-boxed`](https://clojure.github.io/clojure/clojure.core-api.html#clojure.core/*unchecked-math*) produced eight diagnostics in rules **and changes arithmetic semantics**. Isolate that diagnostic in a separate JVM. [Eastwood](https://github.com/jonase/eastwood) analyzes expanded forms and can evaluate code while loading namespaces. Revisit only for a recurring missed defect, with isolated fixtures. These checks add little to the first pass.

## Probabilistic agent-level verification

[Plan lines 73–84](agentic-verification-plan.md#probabilistic-agent-level-verification) · **Pilot one review workflow by hand.**

1. **REPL.** Document the boundary reproduction above and how to rerun one test. For repeated work, use a persistent local REPL with test paths. Where an agent already has nREPL access through MCP, reload the changed namespace and its test, then call `clojure.test/test-vars` on the affected Vars. This avoids repeated JVM startup. Stale Vars can conceal missing imports. Run a fresh process for completion. Allow 30–60 min to document and try this with an existing connection. Defer new services until access is a real bottleneck.
2. **Persistent context.** Keep one initiative brief under `context/` with intent, scope, acceptance examples, unresolved decisions and the exact verification command. Split out `tasks/<id>.md` when several tasks share that brief. Link the source once and store the base revision and evidence with the task. [Anthropic’s guidance on long-running agents](https://www.anthropic.com/engineering/effective-harnesses-for-long-running-agents) supports resumable, incremental work. Copying the spec into several prompts creates drift.
3. **Roles and templates.** Start with a review rubric asking for the violated requirement, location, reproduction, impact and uncertainty. Add a `bb` command that prints the task and links only if people repeatedly assemble the same packet. Printing a template is a small, composable task. Launching models adds permissions, model selection, timeouts and retries. Keep that out of the required command.
4. **Cross-model review.** Start with [one fresh reviewer](https://code.claude.com/docs/en/best-practices) on a risky diff. Give them the task, diff against the real base and relevant tests, independently of the author’s explanation. Reproduce findings before acting. Only if reviews regularly miss defects or cost significant time, replay a few past changes with the same inputs across model families. Include clean changes as controls. Compare confirmed unique findings, false alarms, minutes and cost against a fresh same-model reviewer. One peer review cannot establish the value of model diversity.

## Human verification

[Plan lines 86–89](agentic-verification-plan.md#human-verification) · **Keep human decisions early and use evidence to reduce routine review later.**

The wording could mean concentrating full reviews at milestones or reducing review of the final artifact itself. Keep the milestone review. A person should settle ambiguous rules before implementation and review changes to game semantics, external effects, credentials or the checks themselves. A final screenshot cannot resolve whether a winning hop should consume a trailing move.

For each change, attach the scoped diff, requirement, reproduction or replay, command results with test counts and skips, and residual uncertainty. Use screenshots for visual behavior. For rules, a board and move sequence are easier to verify. [Human calibration of automated judgments](https://www.anthropic.com/research/demystifying-evals-for-ai-agents) is especially useful for deciding which classes of changes need full review.

Keep a short log of escaped regressions, flaky failures, review-only catches and time spent. After a run of low-risk changes with stable checks and no material misses, sample those changes instead of inspecting every line. Continue spot checks and restore full review for that class after a material miss. The evidence here supports no immediate reduction.

## Recommended sequence

1. **First half day** — make `clojure -M:test` run the three examples above and fail on a broken assertion or zero tests. Capture the boundary failure separately. Repair the README’s test instructions.
2. **Next focused changes** — repair the playable CLI and smoke-test it. Decide the server stub’s status. Triage lint and settle the turn limit before changing that contract. Give each fix a regression. Land formatting separately.
3. **Once those checks pass** — add the single command, record versions and run it in CI. Document working commands in `AGENTS.md`. Add the dependency rule, canonical notation properties and a small replay corpus. Use observed failures to decide which new contracts or generators justify their cost.

The first milestone is reached when a fresh checkout with documented prerequisites can reproduce a known failure, reject it automatically, and pass after the fix without a model account or an existing REPL.

## Peer review and decisions

I asked Gemini Neon High through Antigravity in Rex after completing the draft. It first reviewed an anonymized summary. With explicit approval it then reviewed the plan, written review and repository context in a 17-file packet. I reproduced findings locally before changing the recommendations.

- **Adopted** — broaden the dependency check to all eight namespaces, exercise adjacency at the seam, account for snapshot normalization and distinguish a CLI wiring fix from a player protocol migration. I tested the dependency rule in both directions and reran the edge and player cases.
- **Resequenced** — demonstrate the launcher failures early, add CI when the command works and defer scored reviewer comparisons and stateful generators until evidence justifies them. Keep one completion command with optional Babashka.
- **Kept** — independent engine tests can start before launcher repair. The passing match probe and failing CLI invocation establish that distinction. I also kept ClojureScript outside the initial gate and avoided assuming a particular third-party test runner’s exit behavior.
