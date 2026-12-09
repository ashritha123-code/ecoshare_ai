# EcoShare AI — Locust Baseline Load Test

Baseline load test targeting `http://127.0.0.1:8000` with **100 concurrent virtual users**, ramp-up rate **20 users/sec**, and **1-minute** continuous duration (`-u 100 -r 20 -t 1m`).

## Setup & Run (Windows PowerShell)

1. Ensure the EcoShare AI FastAPI backend is running on `http://127.0.0.1:8000`.
2. Run the headless baseline load test:

```powershell
cd D:\ecoshare-ai\load-tests
python -m venv venv
.\venv\Scripts\activate
pip install -r requirements.txt
New-Item -ItemType Directory -Force reports | Out-Null
locust -f locustfile.py --headless -u 100 -r 20 -t 1m --host http://127.0.0.1:8000 --csv reports/ecoshare_load --html reports/ecoshare_load_report.html
```

## Outputs in `load-tests/reports/`
- `ecoshare_load_report.html`: Interactive Locust HTML report (RPS, Min/Avg/Max ms, percentiles)
- `ecoshare_load_stats.csv` & `ecoshare_load_stats_history.csv`: Raw RPS & latency metrics
- `ecoshare_load_summary.txt`: Printed baseline summary (RPS, Min, Avg, Max response times in ms)

### Optional Authenticated Run
To benchmark authenticated Firestore reads on `GET /api/items`, set a valid Firebase ID token before running Locust:
```powershell
$env:LOCUST_AUTH_TOKEN = "<FIREBASE_ID_TOKEN>"
```
