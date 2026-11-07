# Toro Salto
*Torus Hop* ◦ An abstract strategy game for two players.

## This Repository

The purpose of this project is to create a correspondence web app, a cli app, an AI harness, and an AI benchmark for ToroSalto.

## OpenAI

Sign in with your ChatGPT account from a local REPL:

```clojure
(require '[torosalto.api.openai :as openai])
(openai/login!)
(openai/models!)
(openai/ask! {:model "<an ID returned by models!>"
              :question "What is the capital of Algeria?"})
```

`login!` returns nonsecret account information. Calls use the saved account and
automatically renew credentials near access-token expiry, including after restart.
Existing access-only credentials need one more browser sign-in to enable renewal.
Use `(openai/login! {:force? true})` to explicitly sign in again.

Credentials live under `:openai` in `secrets.edn` in the working directory. Access
and rotating refresh tokens are saved atomically with owner-only permissions;
other entries are preserved. Processes sharing this file coordinate renewal using
`secrets.edn.lock`. Keep that sidecar in place while processes are running.
Inference requests can run concurrently within one JVM or across processes.

API calls report when browser sign-in is needed; they never launch a browser.
Temporary refresh failures preserve credentials so you can retry later. Each
credential file holds one OpenAI account registration.

## Matches

Run a two-human game with `clojure -M:play`, or build API players in the REPL:

```clojure
(require '[torosalto.agent :as agent]
         '[torosalto.api.openai :as openai]
         '[torosalto.match :as match]
         '[torosalto.rules :as rules])

(def player (agent/player openai/session
                          {:model "<a model supporting all_turns reasoning>"
                           :view :notation}))
(def game (match/start (rules/make-game) player player))
(:outcome game)
```

Player one is Red and player two is Blue; the position determines who moves
first. Each match opens a separate conversation for each player, even when both
use the same configuration. `agent/player` supplies the rules, notation, and
move-only instructions. Views can be `:notation`, `:llm-show`, `:show`, `:raw`, or
a function of `(states, turns)` returning text.

The adapter interface is a session constructor returning a callable:

```clojure
(def ask! (openai/session {:model "<model ID>"
                           :instructions "Your instructions"
                           :reasoning nil})) ; omit reasoning for unsupported models
(ask! "Prompt text")
;; => {:text "Final answer" :meta {:model "..." :response-id "..." :usage {...}}}
```

The callable accepts one string and returns a map with string `:text`, optional
string `:refusal`, and optional diagnostic `:meta`. It returns only when the
response completes. The adapter owns history or session tokens, authentication,
timeouts, and sanitized exception diagnostics. A completed refusal still advances
its conversation. OpenAI sessions serialize their own calls and retain complete
response history, while returning only final-answer text. Requests that fail do
not update their local history. Different sessions can run concurrently.

To add another API, implement that callable and pass its constructor to
`agent/player`. For direct players, supply
`{:open-session #(my-api/session options) :view :notation}`. The factory must
create a **fresh** callable for each player. `match` never inspects continuation state.
Human players use `torosalto.cli/human-session` as their factory.

`match/start` returns `{:states [...] :turns [...] :attempts [...] :outcome {...}}`.
States include the initial and terminal positions; turns include the terminal
move. Attempts contain prompts, replies (including metadata), and validation
errors. Malformed or illegal moves and refusals receive correction feedback on
the same position, in the same session. After three total attempts on a turn,
the player forfeits. Override this with `{:max-attempts n}` as the fourth argument.

Outcomes have `:status :completed` with the rules engine's `:result`,
`:status :forfeit` with `:winner`, `:loser`, and `:reason :attempt-limit`, or
`:status :aborted` with `:player` and `:error` for provider failures. Forfeits and
aborts leave the rules-engine position unchanged. No automatic transport retry
is performed. To log a result, pass `{:log match/log-game}` or a callback accepting
`(record, prepared-red-player, prepared-blue-player)`; its return value is ignored.

Run the test suite with `clojure -M:test`. API tests use fake credentials and
mock responses or local HTTP servers, without making live model requests.
