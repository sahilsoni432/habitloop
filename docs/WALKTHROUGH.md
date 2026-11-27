# HabitLoop screenshot walkthrough

The screenshots below are produced by `npm run walkthrough` in `frontend/`. The test uses Chromium at 1280 × 800 with the `Asia/Kolkata` timezone and exercises the running local stack end to end.

1. **Register a workspace and user.** The new account opens the dashboard.

   ![Registration form](walkthrough/01-register.png)

2. **Create Morning run** with a preferred time 12 hours from the test's current local time.

   ![Morning run created](walkthrough/02-create-morning-run.png)

3. **Create Read 20 pages** as a second daily activity.

   ![Reading activity created](walkthrough/03-create-reading.png)

4. **Record activity outcomes:** Read 20 pages is marked MISSED and Morning run is marked DONE. The full-page capture shows the activity cards and analytics chart together.

   ![Activity outcomes recorded](walkthrough/04-log-activity.png)

5. **Link DEMO_WEARABLE** to Morning run.

   ![Wearable linked](walkthrough/05-link-wearable.png)

6. **Send three demo device events** through the integration.

   ![Three demo events sent](walkthrough/06-send-demo-events.png)

7. **Review dashboard analytics.** The full-page capture shows activity cards with their stats and the compact chart with day labels and values. The test verifies SVG bars render.

   ![Dashboard analytics](walkthrough/07-dashboard-analytics.png)

8. **Review the TIMING recommendation** generated from the wearable-backed completion samples.

   ![Timing recommendation](walkthrough/08-timing-recommendation.png)

9. **Accept the recommendation** and verify its status is ACCEPTED.

   ![Recommendation accepted](walkthrough/09-accept-recommendation.png)

10. **Complete Read 20 pages** and verify it appears in the completed activities list without logging controls.

    ![Reading activity completed](walkthrough/10-complete-reading.png)

11. **Delete a habit.** Remove a habit from the dashboard and verify it no longer appears in the active habit list.

    ![Habit deleted](walkthrough/11-delete-habit.png)

12. **Log progress from a challenge.** Create an active habit and a challenge linked to it, then use “✓ Log today”. The challenge card updates to “Done today” from the activity log.

    ![Challenge progress logged today](walkthrough/12-challenge-log-today.png)

13. **Delete the owner’s challenge.** Open the challenge’s ⋯ menu, confirm “Delete challenge”, and verify the card disappears.

    ![Challenge deleted](walkthrough/13-delete-challenge.png)
