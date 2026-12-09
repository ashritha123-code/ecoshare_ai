"""Firebase ID token Bearer authentication dependency."""

from __future__ import annotations

from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from firebase_admin import auth as firebase_auth
from pydantic import BaseModel

from app.firebase_client import ensure_firebase_initialized, get_firestore_client

bearer_scheme = HTTPBearer(auto_error=False)


class AuthenticatedUser(BaseModel):
    """Verified Firebase user extracted from the Bearer ID token."""

    uid: str
    email: str = ""
    name: str = "EcoShare User"
    role: str = "receiver"


def verify_firebase_token(token: str) -> dict:
    """Verify a Firebase ID token and return decoded claims."""
    ensure_firebase_initialized()
    return firebase_auth.verify_id_token(token)


async def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> AuthenticatedUser:
    """Validate Authorization: Bearer <id_token> and load user profile info."""
    if credentials is None or credentials.scheme.lower() != "bearer" or not credentials.credentials:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid Authorization Bearer token.",
            headers={"WWW-Authenticate": "Bearer"},
        )

    token = credentials.credentials.strip()
    try:
        decoded = verify_firebase_token(token)
    except HTTPException:
        raise
    except firebase_auth.ExpiredIdTokenError as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Firebase ID token has expired. Please sign in again.",
            headers={"WWW-Authenticate": "Bearer"},
        ) from exc
    except Exception as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Invalid Firebase ID token: {exc}",
            headers={"WWW-Authenticate": "Bearer"},
        ) from exc

    uid = str(decoded.get("uid") or decoded.get("sub") or "")
    if not uid:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Token missing user UID.",
            headers={"WWW-Authenticate": "Bearer"},
        )

    email = str(decoded.get("email") or "")
    name = str(decoded.get("name") or (email.split("@")[0] if email else "EcoShare User"))
    role = "receiver"

    try:
        db = get_firestore_client()
        user_snap = db.collection("users").document(uid).get()
        if user_snap.exists:
            data = user_snap.to_dict() or {}
            name = str(data.get("name") or name)
            email = str(data.get("email") or email)
            role = str(data.get("role") or role)
    except HTTPException:
        raise
    except Exception:
        # Fall back to token claims if Firestore profile lookup fails transiently.
        pass

    return AuthenticatedUser(uid=uid, email=email, name=name, role=role)
