# DepotFlow Android

Open this folder as a separate project in Android Studio. It requires Android SDK 35, Build Tools 35.0.1, and Gradle JDK 21. Use `.\gradlew.bat assembleDebug` on Windows to build the APK.

Start DepotFlow on the computer and run the debug app on the Android Emulator. Use `http://10.0.2.2:18080` to reach the host. Sign in with a DepotFlow account and use a stock position ID from the dashboard or API. The app can read a position and receive a positive quantity; it keeps tokens in memory and refreshes an expired access token once.

Cleartext HTTP is allowed only for local emulator addresses in debug builds. A release build must use an HTTPS server.
