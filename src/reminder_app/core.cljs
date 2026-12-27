(ns reminder-app.core
  (:require [reagent.core :as r]
            [re-frame.core :as rf]))

;; --- App State ---
(rf/reg-event-db
  :initialize
  (fn [_ _]
    {:notifications []
     :scheduled-tasks [{:id :rice-seeds
                        :title "2月：百姓米"
                        :message "https://hyakusyoumai.com/?pid=153150726 で種を注文"
                        :month 2
                        :day 1
                        :hour 9
                        :minute 0
                        :status :pending}
                       {:id :clover-seeds
                        :title "10月：クローバー"
                        :message "カネコ種苗でクローバーの種を買い、播種計画を立てる"
                        :month 10
                        :day 1
                        :hour 9
                        :minute 0
                        :status :pending}]}))

;; --- Notifications Scheduling Logic ---
(defn schedule-notification [title message time-ms]
  (.scheduleNotification js/Notifications
                          #js {:title title
                               :body message
                               :time time-ms}))

(defn future-time-ms [month day hour minute]
  (let [now (js/Date.)
        year (.getFullYear now)
        target (js/Date. year (dec month) day hour minute 0)]
    (if (< (.getTime now) (.getTime target))
      (.getTime target)
      (.getTime (js/Date. (inc year) (dec month) day hour minute 0)))))

(rf/reg-event-fx
  :schedule-all
  (fn [{:keys [db]} _]
    (let [tasks (:scheduled-tasks db)
          notifications (map (fn [task]
                               (let [time-ms (future-time-ms (:month task) (:day task) (:hour task) (:minute task))]
                                 {:ms (- time-ms (.now js/Date))
                                  :dispatch [:notify (:title task) (:message task)]}))
                             tasks)]
      {:dispatch-later notifications
       :db (assoc db :scheduled-tasks
                  (map #(assoc % :status :scheduled) tasks))})))

(rf/reg-event-fx
  :notify
  (fn [_ [_ title message]]
    ;; High-priority notification
    (when (and js/window.Notification
               (= (.-permission js/window.Notification) "granted"))
      (js/Notification. title #js {:body message
                                   :icon "/icon-192x192.png"
                                   :tag "farming-reminder"
                                   :requireInteraction true}))
    ;; Fallback to alert
    (js/alert (str title "\n" message))
    nil))

(rf/reg-event-fx
  :request-notification-permission
  (fn [_ _]
    (when js/window.Notification
      (.then (.requestPermission js/window.Notification)
             (fn [permission]
               (when (= permission "granted")
                 (js/console.log "通知許可が得られました")))))
    nil))

;; --- Subscriptions ---
(rf/reg-sub
  :scheduled-tasks
  (fn [db _]
    (:scheduled-tasks db)))

;; --- View Components ---
(defn task-card [task]
  [:div {:style {:border "1px solid #ddd"
                 :border-radius "8px"
                 :padding "16px"
                 :margin "8px 0"
                 :background-color (case (:status task)
                                    :pending "#f9f9f9"
                                    :scheduled "#e8f5e8"
                                    "#f9f9f9")}}
   [:h3 {:style {:margin "0 0 8px 0"
                 :color "#2c5c2c"}} (:title task)]
   [:p {:style {:margin "0 0 8px 0"
                :color "#666"}} (:message task)]
   [:div {:style {:display "flex"
                  :justify-content "space-between"
                  :align-items "center"}}
    [:span {:style {:font-size "0.9em"
                    :color "#888"}}
     (str (:month task) "月" (:day task) "日 " (:hour task) ":" 
          (if (< (:minute task) 10) (str "0" (:minute task)) (:minute task)))]
    [:span {:style {:padding "4px 8px"
                    :border-radius "4px"
                    :font-size "0.8em"
                    :background-color (case (:status task)
                                       :pending "#ffd700"
                                       :scheduled "#90ee90"
                                       "#ddd")}}
     (case (:status task)
       :pending "待機中"
       :scheduled "スケジュール済み"
       "不明")]]])

(defn main-panel []
  (let [tasks @(rf/subscribe [:scheduled-tasks])]
    [:div {:style {:max-width "600px"
                   :margin "0 auto"
                   :padding "20px"
                   :font-family "Arial, sans-serif"}}
     [:header {:style {:text-align "center"
                       :margin-bottom "30px"}}
      [:h1 {:style {:color "#2c5c2c"
                    :margin "0 0 10px 0"}} "🌾 農作業リマインダー"]
      [:p {:style {:color "#666"
                   :margin "0"}} "種まきシーズンを逃さないために"]]
     
     [:section {:style {:margin-bottom "30px"}}
      [:h2 {:style {:color "#2c5c2c"
                    :margin "0 0 15px 0"}} "📅 スケジュール済みタスク"]
      (for [task tasks]
        ^{:key (:id task)} [task-card task])]
     
     [:section {:style {:text-align "center"}}
      [:button {:style {:background-color "#4CAF50"
                        :color "white"
                        :border "none"
                        :padding "12px 24px"
                        :font-size "16px"
                        :border-radius "6px"
                        :cursor "pointer"
                        :margin "0 10px 10px 0"}
                :on-click #(rf/dispatch [:request-notification-permission])}
       "🔔 通知を許可"]
      [:button {:style {:background-color "#2196F3"
                        :color "white"
                        :border "none"
                        :padding "12px 24px"
                        :font-size "16px"
                        :border-radius "6px"
                        :cursor "pointer"
                        :margin "0 10px 10px 0"}
                :on-click #(rf/dispatch [:schedule-all])}
       "⏰ 全てをスケジュール"]]]))

(defn ^:export init []
  (rf/dispatch-sync [:initialize])
  (r/render [main-panel] (.getElementById js/document "app")))