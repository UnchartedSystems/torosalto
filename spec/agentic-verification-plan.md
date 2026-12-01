# Agentic Strategy

Right now this spec is oriented towards the clojure components of ToroSalto.

## Architecture
1. A broad monorepo, with each component representing a bundle of functionality providing a thin, composable, well specified interface within a succinct public namespace. The public interface coordinate private internal implementation logic that exists on separate implementation namespaces that clj-kondo ensures aren't being directly accessed by any other components.
 - Takes inspiration from polylith.
 - Custom ~40 lines of clj can enable clj-kondo to ensure this private internal impl.clj -> interface structure cannot be violated through a ns graph.
 - Full Malli Specs for every interface function.
 - Great token & context efficiency for agents scanning succinct interface namespaces!
 
2. The space for code design is purposefully constrained to limit strategies that require constant nuance and complex judgement.
 - Linting that warns on mutable state, with a whitelist?
   - Testing needs to be whitelisted by default
 - Linting that warns on macros, with a whitelist?
 - Linting on keys that aren't namespace qualified?
   - Useful in a few limited context, but very noisy. Not a priority.

3. Rethink exceptions from first principles. Design a unified approach to errors and logging that complies with points 1. & 2.

## AGENTS.md
1. Inform of Jujutsu usage.

2. Inform of elements of architecture that are invariant, such as the role of /spec & /tasks.

3. Suggest useful entrypoints for autonomous exploration of codebase. specific specs, specific tools via the repl.

4. Avoid codifying architectural information that might change. Consider storing that in /specs?

5. Inform of verification function, verification layers & tools, expectation of verification function passing for finished work.

6. Inform of elements of code architecture that are constrained by default, such as mutable state. Agents should discuss with human worthwhile exception proposals for mutable state, that can be added to the state whitelist.

## Verification Principles
1. All verification errors should provide clear actionable remediation messages that explain the what & why behind the failure and when possible suggest the how on how to remedy it.

2. A single `bb verify` or `clj ... verify` should be able to run every passing layer of verification and directly provide feedback to the agent.

3. Over the long term, verification configuration should be protected from reward hacking tampering in a way that informs the human of changes.
 - Maybe this can be practically done with the verification function itself, by checking a jj diff and providing a human readable error on changes to verification oriented files?

## Deterministic Code Formatting

Investigate cljfmt!

## Deterministic Static Analysis
1. Clj-Kondo will perform advanced static analysis of the codebase that can integrate with other forms of verification like Malli to act as first line of standards assurance, verification, and architectural enforcement.
 - Malli offers `malli.clj-kondo` to export schemas into .clj-kondo type definitions for static type checks on function calls and return values.
   - Note: Malli + clj-kondo is shallow. It mostly handles simple, explicit types.
   - It also requires separate configuration that can drift from the repo.
   - It might be a lower value first line of feedback.
  
2. Splint linter can assist with code standards enforcement. Check utility and check against clj-kondo recipes.

## Deterministic Runtime Analysis
1. Runtime Malli
 - Dynamic runtime schema checks
 - Fuzzing & Property Testing

2. Tests
 - Focus on behavioural tests & end-to-end tests.
 - Fuzzing & Property testing using Malli & custom outlier game state property test code
 
3. Behavioural performance logging.
 - Evaluate libraries and strategies here, runtime tests like tufte often have overhead even without active evaluations. I could also use criterium. Consider if REPL access changes trade-offs.
  
4. *warn-on-reflection*, *warn-on-boxed-math*.
 - boxed-math is only useful in certain performance critical contexts.
 
 Maybe:
 - Consider Eastwood down the line. It provides heavy duty static analysis of macros.

## Probabilistic Agent-level verification
1. Extend the agent's capabilities to enable autonomous introspection and verification the agent can immediately act on.
 - The REPL! Take another look over this, see if this can be improved.

2. Ensure every agent can access the same context regarding the vision, requirements, and task details of a given work initiative. This vital context is stored persistently externally to the ephemeral prompt provided to the agent.
 - A /Spec folder has a spec.md with a high level description, vision/intent, & requirements for a given feature or major work.
 - A /tasks folder has a task.md with a concrete description and referenced spec for a given task.
 - A bb command takes a specific task name and feeds the filename and text into a template prompt to perform an action within the lifecycle of a work initiative, such as planning, implementing, or reviewing.
 
3. Consider building prompt templates and skills for different roles that agents inhabit. Consider having these prompts can be used programmatically with given task files.

4. Test adversarial review between different model families. Reviewers will be given identical task & spec context with fresh context windows & the code diff.

## Human Verification
1. Build towards limiting full reviews of final artifacts of code initiatives, such as the completion of features and work initiatives.
 - These artifacts include the application, the final code diff, proof of verification provided by deterministic systems, qualitative evidence provided by the agent (such as screenshots).
 - This is a long term goal as the reliability of intermediate PRs improve, not an immediate goal.
