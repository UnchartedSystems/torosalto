(ns torosalto.agent)

(def agents
  {:human
   (fn [prompt session]
     (println prompt)
     (flush)
     (read-line))})
