# EcoShare AI — Android Appium Mobile E2E Suite

Runs UiAutomator2 end-to-end checks against `com.ecoshare.ai` (`.MainActivity`) and exports a styled Excel report (`Mobile Executive Summary` + `Android E2E Flows`) into `mobile-tests/reports/`.

## Prerequisites

1. Android phone or emulator connected via USB/ADB (`adb devices`), with `app-debug.apk` installed.
2. Forward FastAPI port `8000` to the device:
   ```powershell
   adb reverse tcp:8000 tcp:8000
   ```
3. Start Appium 2 with the UiAutomator2 driver:
   ```powershell
   appium
   ```

## Run Mobile E2E Suite

```powershell
cd D:\ecoshare-ai\mobile-tests
python -m venv venv
.\venv\Scripts\activate
pip install -r requirements.txt
python run_appium_e2e.py
```

### Optional Environment Variables
- `TEST_EMAIL` & `TEST_PASSWORD`: Sign in automatically during `ECO-MOB-003` to traverse Feed, Post Item, Requests, and Settings.
- `APPIUM_URL` (default `http://127.0.0.1:4723`)
- `API_URL` (default `http://127.0.0.1:8000`)
- `ANDROID_UDID`: Specific device serial from `adb devices`
