# EcoShare AI — Native Android App (Kotlin + Jetpack Compose)

Native Android Studio project (`com.ecoshare.ai`) built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Firebase Auth SDK**, **Fused Location Provider (GPS)**, and **Retrofit**.

## 1. Connect to Existing Firebase Project (`ecoshare-app-353a0`)

1. Open [Firebase Console](https://console.firebase.google.com/) and select project **`ecoshare-app-353a0`**.
2. Go to **Project Settings** (gear icon) -> **Your apps** -> **Add app** -> choose **Android**.
3. Enter Android package name: **`com.ecoshare.ai`** (must match `applicationId` in `app/build.gradle.kts`).
4. Download **`google-services.json`** and place it at:
   `D:\ecoshare-ai\android-app\app\google-services.json`
5. Ensure **Email/Password** sign-in is enabled under **Authentication -> Sign-in method**.

## 2. Configure Local FastAPI URL for Demo

Cleartext HTTP is already permitted via `app/src/main/res/xml/network_security_config.xml` and `android:usesCleartextTraffic="true"` in `AndroidManifest.xml`.

- **Android Emulator**: Default `API_BASE_URL` in `app/build.gradle.kts` is `http://10.0.2.2:8000/`.
- **Physical Android Phone (Wi-Fi Demo)**:
  1. Ensure your laptop and phone are on the same Wi-Fi network (and Windows Firewall allows TCP port `8000`).
  2. Find your laptop's IPv4 address using `ipconfig` (e.g., `192.168.1.42`).
  3. Either update `buildConfigField("String", "API_BASE_URL", "\"http://<LAPTOP_IP>:8000/\"")` in `app/build.gradle.kts`, **or** tap the **API URL / Settings** button directly inside the app's Login or Top Bar and enter `http://<LAPTOP_IP>:8000/`.

## 3. Open & Build `app-debug.apk` in Android Studio

1. Open Android Studio -> **File -> Open** -> select `D:\ecoshare-ai\android-app`.
2. Let Gradle sync finish (JDK 17, Android SDK 34).
3. To build the debug APK:
   - In the menu bar click **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.
   - Once built, Android Studio displays a notification with **locate** — the APK is generated at:
     `D:\ecoshare-ai\android-app\app\build\outputs\apk\debug\app-debug.apk`
4. Install `app-debug.apk` onto your Android phone via USB (`adb install app\build\outputs\apk\debug\app-debug.apk`) or transfer the APK directly to the phone.

## 4. Included Screens

- **Login / Register (`LoginScreen.kt`)**: Firebase Email/Password sign-in & registration + live `/health` API URL configuration dialog.
- **Home Feed (`HomeFeedScreen.kt`)**: Category filters, search, available donation cards (supports URL and Base64 photos), and one-tap pickup request dialog.
- **Post Item (`PostItemScreen.kt`)**: Camera capture (`FileProvider`), Gallery image picker (auto-compressed Base64 JPEG), GPS coordinate + reverse-geocoded address capture, and `POST /api/items`.
- **My Requests & Donor Approvals (`RequestsScreen.kt`)**: Switch between **My Requests** and **Donor Approvals** (Accept with pickup instructions, Reject, Mark Completed, or open Chat & Map).
- **Chat & Live Location (`ChatLocationScreen.kt`)**: Auto-polling real-time messages, live GPS sharing (`PUT /api/chat/{requestId}/location`), and one-tap Google Maps directions.
