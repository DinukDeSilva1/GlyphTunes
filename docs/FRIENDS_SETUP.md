# Friends setup (one time)
1. Go to https://console.firebase.google.com and create a project (the free Spark plan is enough).
2. Authentication > Get started > Sign-in method > enable **Anonymous**.
3. Realtime Database > Create database (locked mode). Open **Rules**, paste `friends.rules.json`, then Publish.
4. Project settings > General: copy the **Web API Key**. Copy the database URL from the Realtime Database page.
5. Paste both into `FriendsConfig` in `shared/src/commonMain/kotlin/com/metrolist/shared/friends/FriendsClient.kt`, commit, and build.
