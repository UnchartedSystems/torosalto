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
               {:open-session human-session :view :show}
               {:open-session human-session :view :llm-show}
               {:log match/log-game}))

(defn -main [& _] (start!))

(comment
  (start!))
