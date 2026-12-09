"""Firebase Admin SDK initialization and Firestore helpers."""

from __future__ import annotations

import json
import os
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import firebase_admin
from dotenv import load_dotenv
from firebase_admin import credentials, firestore
from fastapi import HTTPException, status

BACKEND_DIR = Path(__file__).resolve().parent.parent
load_dotenv(BACKEND_DIR / ".env")

DEFAULT_PROJECT_ID = "ecoshare-app-353a0"


def _resolve_service_account_path() -> Path | None:
    raw_path = os.getenv("FIREBASE_SERVICE_ACCOUNT_PATH", "").strip()
    if not raw_path:
        default_candidate = BACKEND_DIR / "serviceAccountKey.json"
        return default_candidate if default_candidate.exists() else None

    candidate = Path(raw_path)
    if not candidate.is_absolute():
        candidate = (BACKEND_DIR / candidate).resolve()
    return candidate


def init_firebase() -> firebase_admin.App:
    """Initialize and return the singleton Firebase Admin app."""
    if firebase_admin._apps:
        return firebase_admin.get_app()

    project_id = os.getenv("FIREBASE_PROJECT_ID", DEFAULT_PROJECT_ID).strip() or DEFAULT_PROJECT_ID
    sa_json = os.getenv("FIREBASE_SERVICE_ACCOUNT_JSON", "").strip()
    if sa_json:
        cred = credentials.Certificate(json.loads(sa_json))
        return firebase_admin.initialize_app(cred, {"projectId": project_id})

    sa_path = _resolve_service_account_path()

    if sa_path is not None and sa_path.exists():
        cred = credentials.Certificate(str(sa_path))
        return firebase_admin.initialize_app(cred, {"projectId": project_id})

    raise RuntimeError(
        "Firebase service account key not found. Set FIREBASE_SERVICE_ACCOUNT_PATH in "
        "backend/.env or place serviceAccountKey.json in D:\\ecoshare-ai\\backend."
    )


def ensure_firebase_initialized() -> firebase_admin.App:
    """Ensure Firebase Admin is initialized or raise a clear HTTP 503 error."""
    try:
        return init_firebase()
    except RuntimeError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail=str(exc),
        ) from exc


def get_firestore_client() -> Any:
    """Return an initialized Firestore client."""
    ensure_firebase_initialized()
    return firestore.client()


def is_firebase_ready() -> bool:
    """Return True if Firebase Admin can be initialized without raising."""
    try:
        init_firebase()
        return True
    except RuntimeError:
        return False


def utc_now_iso() -> str:
    """Return current UTC timestamp as an ISO 8601 string."""
    return datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")


def normalize_timestamp(value: Any) -> str:
    """Convert Firestore timestamps, datetimes, or strings into ISO 8601 strings."""
    if isinstance(value, str) and value.strip():
        return value
    if hasattr(value, "isoformat"):
        dt = value
        if getattr(dt, "tzinfo", None) is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.astimezone(timezone.utc).isoformat().replace("+00:00", "Z")
    return utc_now_iso()
