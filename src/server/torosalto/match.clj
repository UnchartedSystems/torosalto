(ns torosalto.match
  "Run text players without knowing their API or conversation representation."
  (:require [clojure.string :as str]
            [torosalto.rules :as rules]
            [torosalto.schema :as schema]
            [torosalto.notation :as notation]
            [torosalto.display :as display]))

(defn- position-text [render states turns]
  (str (when-let [turn (peek turns)]
         (str "Previous move: " (notation/format-turn turn) "\n"))
       (render (peek states))))

(def formats
  {:show (partial position-text display/show-game)
   :notation (partial position-text notation/format-game)
   :raw (partial position-text pr-str)
   :llm-show (partial position-text display/llm-show-game)})

(defn log-game
  "Optional :log callback for start."
  [game & _]
  (println (:outcome game)))

(defn prep-player
  "Open a fresh session and resolve its (states, turns) -> text view."
  [{:keys [open-session view] :or {view :notation}}]
  (let [format (if (keyword? view) (get formats view) view)]
    (when-not (and (fn? open-session) (fn? format))
      (throw (ex-info "Provide an :open-session function and a valid :view." {:view view})))
    (let [ask! (open-session)]
      (when-not (fn? ask!)
        (throw (ex-info "The session factory must return a function." {})))
      {:ask! ask! :format format})))

(defn- request-reply [ask! prompt]
  (try
    (let [reply (ask! prompt)]
      (when-not (and (map? reply) (string? (:text reply))
                     (or (nil? (:refusal reply)) (string? (:refusal reply))))
        (throw (ex-info "Player returned an invalid reply." {:type :invalid-reply})))
      {:reply reply})
    (catch Exception error
      {:status :error :error {:message (.getMessage error) :data (ex-data error)}})))

(defn- validate-move [game {:keys [text refusal]}]
  (if (not (str/blank? refusal))
    {:status :invalid :error {:error :player/refusal :details refusal}}
    (try
      (let [turn (notation/parse-turn text)]
        {:status :accepted :turn turn :next-state (rules/process-turn* game turn)})
      (catch clojure.lang.ExceptionInfo error
        (if-let [validation (or (::notation/error (ex-data error))
                                (::rules/error (ex-data error))
                                (::schema/error (ex-data error)))]
          {:status :invalid :error validation}
          (throw error))))))

(defn- turn-prompt [player position feedback]
  (str "You are " (name player) ".\n" position
       (when feedback
         (str "\nYour previous response was rejected: " (pr-str feedback)
              "\nThe position has not changed. Try again."))
       "\nReturn exactly one legal move in ToroSalto notation, with no commentary."))

(defn- attempt [game ask! prompt number]
  (let [{:keys [reply] :as response} (request-reply ask! prompt)]
    (merge {:player (:player game) :turn-number (:turn-number game)
            :number number :prompt prompt}
           response
           (when reply (validate-move game reply)))))

(defn play-turn
  "Play one turn, retrying invalid moves and recording every attempt."
  [{:keys [states turns] :as record} {:keys [ask! format]} max-attempts]
  (let [{:keys [player] :as game} (peek states)
        position (format states turns)]
    (when-not (string? position)
      (throw (ex-info "Player view must return a string." {})))
    (loop [record record number 1 feedback nil]
      (let [prompt (turn-prompt player position feedback)
            {:keys [status turn next-state error] :as move} (attempt game ask! prompt number)
            record (update record :attempts conj (dissoc move :turn :next-state))]
        (case status
          :accepted (-> record (update :states conj next-state) (update :turns conj turn))
          :error (assoc record :outcome {:status :aborted :player player :error error})
          :invalid (if (< number max-attempts)
                     (recur record (inc number) error)
                     (assoc record :outcome {:status :forfeit :loser player
                                             :winner (rules/next-player player)
                                             :reason :attempt-limit})))))))

(defn start
  "Run a match with p1 as Red and p2 as Blue, selecting the active seat from
   the game state. Return {:states :turns :attempts :outcome}, including the
   terminal move. :max-attempts defaults to 3 per turn. Optional :log receives
   (record, prepared-red-player, prepared-blue-player); its return is ignored."
  ([initial-state p1 p2]
   (start initial-state p1 p2 {}))

  ([initial-state p1 p2 {:keys [log max-attempts] :or {max-attempts 3}}]
   (schema/throw-violation! schema/Game initial-state)
   (when-not (pos-int? max-attempts)
     (throw (ex-info ":max-attempts must be a positive integer." {})))
   (when-not (or (nil? log) (fn? log))
     (throw (ex-info ":log must be a function." {})))
   (let [p1 (prep-player p1)
         p2 (prep-player p2)
         players {:red p1 :blue p2}
         game (loop [record {:states [initial-state] :turns [] :attempts []}]
                (let [{:keys [player result]} (peek (:states record))]
                  (cond
                    result (assoc record :outcome {:status :completed :result result})
                    (:outcome record) record
                    :else (recur (play-turn record (get players player) max-attempts)))))]
     (when log (log game p1 p2))
     game)))
