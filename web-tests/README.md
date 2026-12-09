# EcoShare AI — Web Selenium E2E & 330-Case Excel QA Suite

Runs headless Chrome Selenium E2E tests against `http://localhost:3000` (Next.js web) and HTTP checks against `http://127.0.0.1:8000` (FastAPI backend), then exports a 6-sheet Excel report (`330` test cases across **Functional Testing**, **UI/UX Testing**, **Unit Testing**, **Validation Testing**, **E2E Flows**, plus **Executive Summary & Deployable Status**) into `web-tests/reports/`.

## Setup & Execution

```powershell
cd D:\ecoshare-ai\web-tests
npm install
node run_web_e2e.js
```

### Optional Environment Variables
- `WEB_URL` (default `http://localhost:3000`)
- `API_URL` (default `http://127.0.0.1:8000`)
- `STRICT_SERVERS=true` (exits non-zero if localhost:3000 or localhost:8000 is unreachable, used in CI/CD)
