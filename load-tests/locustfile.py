"""Locust baseline load test for EcoShare AI FastAPI backend (/health & /api/items)."""

from __future__ import annotations

import os
from pathlib import Path
from locust import HttpUser, between, events, task

AUTH_TOKEN = os.getenv("LOCUST_AUTH_TOKEN", "").strip()


class EcoShareApiUser(HttpUser):
    """Simulates concurrent web & mobile clients hitting EcoShare FastAPI endpoints."""

    wait_time = between(0.3, 1.0)

    @task(3)
    def check_health(self) -> None:
        with self.client.get("/health", name="GET /health", catch_response=True) as resp:
            if resp.status_code == 200 and '"status":"ok"' in resp.text.replace(" ", ""):
                resp.success()
            else:
                resp.failure(f"Unexpected /health status={resp.status_code}")

    @task(2)
    def list_items(self) -> None:
        headers = {"Authorization": f"Bearer {AUTH_TOKEN}"} if AUTH_TOKEN else {}
        with self.client.get(
            "/api/items",
            headers=headers,
            name="GET /api/items",
            catch_response=True,
        ) as resp:
            if AUTH_TOKEN:
                if resp.status_code == 200:
                    resp.success()
                else:
                    resp.failure(f"Authenticated /api/items failed with {resp.status_code}")
            else:
                # Without a Firebase ID token, FastAPI's Bearer guard must reject cleanly with 401
                if resp.status_code == 401:
                    resp.success()
                else:
                    resp.failure(f"Expected 401 auth guard, got {resp.status_code}")

    @task(1)
    def check_root(self) -> None:
        with self.client.get("/", name="GET /", catch_response=True) as resp:
            if resp.status_code == 200:
                resp.success()
            else:
                resp.failure(f"Unexpected / status={resp.status_code}")


@events.quitting.add_listener
def print_baseline_summary(environment, **kwargs) -> None:
    """Print concise RPS and Min/Avg/Max ms metrics when headless load run finishes."""
    stats = environment.stats.total
    summary = (
        "\n=== EcoShare AI Baseline Load Test Summary ===\n"
        f"Total Requests : {stats.num_requests}\n"
        f"Total Failures : {stats.num_failures}\n"
        f"Requests/Sec   : {stats.total_rps:.2f} RPS\n"
        f"Min Response   : {stats.min_response_time or 0:.2f} ms\n"
        f"Avg Response   : {stats.avg_response_time or 0:.2f} ms\n"
        f"Max Response   : {stats.max_response_time or 0:.2f} ms\n"
        "=============================================\n"
    )
    print(summary)
    reports_dir = Path(__file__).resolve().parent / "reports"
    reports_dir.mkdir(parents=True, exist_ok=True)
    (reports_dir / "ecoshare_load_summary.txt").write_text(summary, encoding="utf-8")
