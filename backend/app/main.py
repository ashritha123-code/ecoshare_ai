"""FastAPI application entrypoint for the EcoShare AI backend."""

from __future__ import annotations

import os
from pathlib import Path

from dotenv import load_dotenv
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.firebase_client import is_firebase_ready
from app.routes import chat, items, requests

load_dotenv(Path(__file__).resolve().parent.parent / ".env")

raw_origins = os.getenv("CORS_ORIGINS", "*").strip()
allowed_origins = (
    ["*"]
    if raw_origins == "*" or not raw_origins
    else [origin.strip() for origin in raw_origins.split(",") if origin.strip()]
)

app = FastAPI(
    title="EcoShare AI Backend API",
    description=(
        "FastAPI + Firebase Admin REST API for EcoShare AI (items, pickup requests, "
        "donor approvals, real-time chat, and live location sharing)."
    ),
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=allowed_origins,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(items.router)
app.include_router(requests.router)
app.include_router(chat.router)


@app.get("/", tags=["health"])
async def root() -> dict[str, str]:
    """Service banner endpoint."""
    return {
        "service": "EcoShare AI Backend API",
        "project": os.getenv("FIREBASE_PROJECT_ID", "ecoshare-app-353a0"),
        "docs": "/docs",
    }


@app.get("/health", tags=["health"])
async def health_check() -> dict[str, object]:
    """Health check reporting server availability and Firebase Admin initialization."""
    return {
        "status": "ok",
        "firebaseProject": os.getenv("FIREBASE_PROJECT_ID", "ecoshare-app-353a0"),
        "firebaseReady": is_firebase_ready(),
    }
