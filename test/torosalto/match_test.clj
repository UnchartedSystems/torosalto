(ns torosalto.match-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [torosalto.agent :as agent]
            [torosalto.cli :as cli]
            [torosalto.display :as display]
            [torosalto.match :as match]
            [torosalto.notation :as notation]
            [torosalto.rules :as rules]))

(defn- scripted-player [replies calls]
  {:view :notation
   :open-session
   (fn []
     (let [remaining (atom (seq replies))]
       (fn [prompt]
         (swap! calls conj prompt)
         (when-not (seq @remaining) (throw (ex-info "Script exhausted" {})))
         (let [reply (first @remaining)]
           (swap! remaining next)
           (if (instance? Exception reply)
             (throw reply)
             (if (string? reply) {:text reply} reply))))))})

(deftest views-return-text-with-correct-coordinates
  (let [game (rules/make-game {:size 8 :cells [[[0 0] :red] [[7 0] :blue]]})
        turns [(notation/parse-turn "H1")]
        texts (atom [])]
    (is (= "" (with-out-str
                (doseq [view (vals match/formats)]
                  (swap! texts conj (view [game] turns))))))
    (is (every? #(and (string? %) (str/includes? % "Previous move: H1")) @texts))
    (is (= " R · · · · · · B  1"
           (last (butlast (str/split-lines (display/llm-show-game game))))))))

(deftest completed-match-retains-terminal-move-and-ignores-logger-return
  (let [red-calls (atom []) blue-calls (atom []) logged (atom nil)
        red (scripted-player ["A1" "!"] red-calls)
        blue (scripted-player ["B1"] blue-calls)
        game (match/start (rules/make-game) red blue
                          {:log (fn [record p1 p2]
                                  (reset! logged record)
                                  (is (fn? (:ask! p1)))
                                  (is (fn? (:ask! p2)))
                                  :ignored)})]
    (is (= game @logged))
    (is (= {:status :completed :result {:resigned :red}} (:outcome game)))
    (is (= {:resigned :red} (:result (peek (:states game)))))
    (is (= "A1/B1/!" (notation/format-turns (:turns game))))
    (is (= 4 (count (:states game))))
    (is (= [:red :blue :red] (mapv :player (:attempts game))))
    (is (= [:accepted :accepted :accepted] (mapv :status (:attempts game))))
    (is (str/starts-with? (first @red-calls) "You are red."))
    (is (str/starts-with? (first @blue-calls) "You are blue."))
    ;; Reusing configuration creates fresh sessions, not exhausted scripts.
    (is (= game (match/start (rules/make-game) red blue)))))

(deftest active-seat-and-already-finished-games
  (let [red-calls (atom []) blue-calls (atom [])
        red (scripted-player ["!"] red-calls)
        blue (scripted-player ["!"] blue-calls)
        game (match/start (rules/make-game {:player :blue}) red blue)]
    (is (empty? @red-calls))
    (is (= 1 (count @blue-calls)))
    (is (= {:resigned :blue} (get-in game [:outcome :result])))
    (let [finished (peek (:states game))
          result (match/start finished red blue)]
      (is (= [finished] (:states result)))
      (is (empty? (:turns result)))
      (is (empty? (:attempts result)))
      (is (= 1 (count @blue-calls))))))

(deftest corrections-preserve-the-position-and-the-active-player
  (let [red-calls (atom []) blue-calls (atom []) initial (rules/make-game)
        game (match/start initial
                          (scripted-player ["nonsense" "Z26" "A1"] red-calls)
                          (scripted-player ["!"] blue-calls))]
    (is (= [:red :red :red :blue] (mapv :player (:attempts game))))
    (is (= [1 2 3 1] (mapv :number (:attempts game))))
    (is (= [:invalid :invalid :accepted :accepted] (mapv :status (:attempts game))))
    (is (= 3 (count (:states game))))
    (is (= initial (first (:states game))))
    (is (= :red (get-in game [:states 1 :board 0 0])))
    (is (str/includes? (second @red-calls) ":notation/invalid"))
    (is (str/includes? (nth @red-calls 2) "The position has not changed."))
    (is (every? #(str/includes? % (notation/format-game initial)) @red-calls))))

(deftest attempt-limit-is-a-forfeit-not-a-rules-result
  (let [initial (rules/make-game) blue-calls (atom [])
        game (match/start initial
                          (scripted-player [{:text "" :refusal "No"} "bad" "Z26"] (atom []))
                          (scripted-player ["!"] blue-calls))]
    (is (= {:status :forfeit :loser :red :winner :blue :reason :attempt-limit} (:outcome game)))
    (is (= [initial] (:states game)))
    (is (empty? (:turns game)))
    (is (= 3 (count (:attempts game))))
    (is (= :player/refusal (get-in game [:attempts 0 :error :error])))
    (is (empty? @blue-calls)))
  (let [p (scripted-player ["bad"] (atom []))]
    (is (= 1 (count (:attempts (match/start (rules/make-game) p p {:max-attempts 1})))))))

(deftest provider-failures-abort-with-partial-results
  (doseq [reply [(ex-info "Transport failed" {:status 503}) nil {:text 42}]]
    (let [game (match/start (rules/make-game)
                            (scripted-player ["A1"] (atom []))
                            (scripted-player [reply] (atom [])))]
      (is (= :aborted (get-in game [:outcome :status])))
      (is (= :blue (get-in game [:outcome :player])))
      (is (nil? (get-in game [:outcome :winner])))
      (is (= 2 (count (:states game))))
      (is (= "A1" (notation/format-turns (:turns game))))
      (is (= [:accepted :error] (mapv :status (:attempts game)))))))

(deftest adapters-can-own-different-continuation-representations
  (let [histories (atom []) tokens (atom []) opened (atom 0)
        red {:open-session
             (fn []
               (swap! opened inc)
               (let [history (atom [])]
                 (fn [prompt]
                   (swap! histories conj @history)
                   (let [reply (case (count @history) 0 "A1" 2 "A2" "!")]
                     (swap! history into [prompt reply])
                     {:text reply :meta {:usage {:output_tokens 1}}}))))}
        blue {:open-session
              (fn []
                (swap! opened inc)
                (let [token (atom nil)]
                  (fn [_]
                    (swap! tokens conj @token)
                    (let [reply (if @token "B2" "B1")]
                      (reset! token "session-token")
                      {:text reply}))))}
        game (match/start (rules/make-game) red blue)]
    (is (= 2 @opened))
    (is (= [nil "session-token"] @tokens))
    (is (= [] (first @histories)))
    (is (= 2 (count (second @histories))))
    (is (= 4 (count (nth @histories 2))))
    (is (= {:usage {:output_tokens 1}} (get-in game [:attempts 0 :reply :meta])))
    (is (= :completed (get-in game [:outcome :status])))))

(deftest player-construction-supplies-instructions-to-each-fresh-session
  (let [options (atom [])
        player (agent/player (fn [config]
                               (swap! options conj config)
                               (fn [_] {:text "!"}))
                             {:model "test" :view :raw :instructions "Prefer short moves."})]
    (is (empty? @options))
    (is (= :raw (:view player)))
    (match/start (rules/make-game) player player)
    (is (= 2 (count @options)))
    (is (= "test" (:model (first @options))))
    (is (not (contains? (first @options) :view)))
    (doseq [text [agent/rules agent/notation "Prefer short moves." "exactly one legal move"]]
      (is (str/includes? (:instructions (first @options)) text)))))

(deftest human-session-and-cli-entrypoint
  (let [result (atom nil)
        output (with-out-str
                 (with-in-str "!\n"
                   (reset! result (cli/start!))))]
    (is (str/includes? output "You are red."))
    (is (= {:resigned :red} (get-in @result [:outcome :result]))))
  (with-out-str
    (with-in-str ""
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"input closed"
                            ((cli/human-session) "Move"))))))

(deftest configuration-errors-fail-before-play
  (let [p (scripted-player ["!"] (atom []))]
    (doseq [limit [0 -1 nil 1.5]]
      (is (thrown? clojure.lang.ExceptionInfo
                   (match/start (rules/make-game) p p {:max-attempts limit}))))
    (is (thrown? clojure.lang.ExceptionInfo (match/prep-player (assoc p :view :unknown))))
    (is (thrown? clojure.lang.ExceptionInfo (match/prep-player {:view :show})))
    (is (thrown? clojure.lang.ExceptionInfo (match/prep-player {:open-session (constantly nil)})))))
