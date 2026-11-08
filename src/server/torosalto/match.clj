(ns torosalto.match
  "Run text players without knowing their API or conversation representation."
  (:require [clojure.string :as str]
            [torosalto.rules :as rules]
            [torosalto.schema :as schema]
            [torosalto.notation :as notation]
            [torosalto.agent :refer [agents]]
            [torosalto.display :as display]))

(def instructions (slurp "instructions.md"))
(def rule-guide (slurp "rules.md"))
(def notation-guide (slurp "notation.md"))
(def start-prompt (str instructions "\n \n" rule-guide "\n \n" notation-guide "\n"))

(defn play-turn [states turns metadata active-player inactive-player]
  (let [{:keys [agent session skip-prompt? format]} active-player
        prompt (str (when (and (> 2 (count turns)) (not skip-prompt?)) start-prompt) (format states turns))
        action (agent prompt session)
        turn (notation/parse-turn action)
        {:keys [result] :as state} (rules/process-turn* (peek states) turn)]
    (if result
      {:result result
       :states (conj states state)
       :turns (conj turns turn)
       :metadata metadata}
      (recur (conj states state) (conj turns turn) metadata inactive-player active-player))))

(def formats
  {:color-board
   (fn [states turns]
     (str (display/show-game (peek states)) "\n"
          (when (peek turns)  (notation/format-turn (peek turns)))))
   :simple-board
   (fn [states turns]
     (str (display/llm-show-game (peek states)) "\n"
          (when (peek turns) (notation/format-turn (peek turns)))))})

(defn prep-player [{:keys [agent format skip-prompt?]}]
  {:agent (get agents agent)
   :skip-prompt? skip-prompt?
   :session {}
   :format (get formats format)})

(defn start
  ([initial-state p1 p2]
   (start initial-state p1 p2 {}))
  
  ([initial-state p1 p2 options]
   (println p1)
   (let [metadata {:red p1 :blue p2 :options options}
         p1 (prep-player p1)
         p2 (prep-player p2)]
     (println p1)
     (play-turn [initial-state] [] metadata p1 p2))))
