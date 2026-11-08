(ns torosalto.cli
  (:require [torosalto.rules :as rules]
            [torosalto.match :as match]))

(defn human-session
  "Create a human text player. End-of-input aborts the match."
  []
  (fn [prompt]
    (println prompt)
    (flush)
    (if-let [text (read-line)]
      {:text text}
      (throw (ex-info "Player input closed." {:type :input-closed})))))

(defn start! []
  (match/start (rules/make-game)
               ))

(defn -main [& _] (start!))

(comment
  (match/start (rules/make-game)
               {:agent :human
                :skip-prompt? true
                :format :color-board}
               {:agent :human
                :format :simple-board}))
