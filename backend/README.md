# EcoShare AI — FastAPI Backend

Python FastAPI + Firebase Admin SDK REST API for **EcoShare AI** (`ecoshare-app-353a0`), sharing the same Cloud Firestore collections (`donations`, `requests`, `request_status`, `approvals`, `chats`, `messages`, `live_locations`, `notifications`) as the Next.js web app.

## 1. Firebase Service Account Setup

1. Open [Firebase Console](https://console.firebase.google.com/) and select project **`ecoshare-app-353a0`**.
2. Go to **Project Settings** (gear icon) -> **Service accounts**.
3. Click **Generate new private key** and download the JSON file.
4. Save it as `D:\ecoshare-ai\backend\serviceAccountKey.json` (gitignored).
5. Create `D:\ecoshare-ai\backend\.env` from `.env.example`:

```powershell
Copy-Item .env.example .env
```

Default `.env` values:

```env
FIREBASE_SERVICE_ACCOUNT_PATH=./serviceAccountKey.json
FIREBASE_PROJECT_ID=ecoshare-app-353a0
CORS_ORIGINS=*
```

## 2. Virtual Environment & Run Commands (Windows PowerShell)

From `D:\ecoshare-ai\backend`:

```powershell
python -m venv venv
.\venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

Once running:
- Swagger UI: `http://localhost:8000/docs`
- Health check: `http://localhost:8000/health`
- Local network URL for Android device demo: `http://<LAPTOP_IP>:8000` (run `ipconfig` to find your Wi-Fi IPv4 address).

## 3. API Endpoints

All `/api/*` endpoints require a Firebase Auth ID token in the header:

`Authorization: Bearer <FIREBASE_ID_TOKEN>`

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/health` | Server & Firebase Admin readiness check |
| `GET` | `/api/items` | List available items (optional `?status=all&category=Food&search=...`) |
| `GET` | `/api/items/{item_id}` | Fetch single item details |
| `POST` | `/api/items` | Post a new donation item (title, category, quantity, expiry/pickup, base64/URL image, donor location & GPS coordinates) |
| `GET` | `/api/requests` | List requests involving the authenticated user (as donor or receiver) |
| `POST` | `/api/requests` | Create a pickup request for an item |
| `PATCH` | `/api/requests/{request_id}` | Update request status (`pending`, `accepted`, `rejected`, `completed`) with optional `pickupInstructions` |
| `GET` | `/api/chat/rooms` | List chat rooms for the authenticated user |
| `GET` | `/api/chat/{request_id}/messages` | Fetch chat messages for a request (supports `?since=<ISO_TIMESTAMP>`) |
| `POST` | `/api/chat/{request_id}/messages` | Send a chat message (`text` or `image`) for a request |
| `GET` | `/api/chat/{request_id}/location` | Fetch live GPS coordinates shared for a request |
| `PUT` | `/api/chat/{request_id}/location` | Publish live GPS coordinates (`lat`, `lng`) for a request |

## 4. Run Tests

```powershell
.\venv\Scripts\activate
pytest -v
```
