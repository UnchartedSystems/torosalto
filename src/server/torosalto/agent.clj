(ns torosalto.agent)

(def instructions (slurp "instructions.md"))
(def rules (slurp "rules.md"))
(def notation (slurp "notation.md"))
(def prompt (str instructions "\n \n" rules "\n \n" notation))

(defn player
  "Build a match player from an API's session constructor and model options.
   Each match opens a fresh session with the game rules and notation.
   :view defaults to :notation; additional :instructions augment the game prompt."
  [make-session {:keys [view instructions] :or {view :notation} :as options}]
  {:view view
   :open-session
   (fn []
     (make-session
      (assoc (dissoc options :view) :instructions
             (str prompt "\n\nReturn exactly one legal move in ToroSalto notation, with no commentary."
                  (when instructions (str "\n\n" instructions))))))})
