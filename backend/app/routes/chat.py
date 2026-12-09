"""REST endpoints for per-request chat messages and live pickup location sharing."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, HTTPException, Query, status

from app.auth import AuthenticatedUser, get_current_user
from app.firebase_client import get_firestore_client, normalize_timestamp, utc_now_iso
from app.models import (
    ChatMessageCreate,
    ChatMessageOut,
    ChatRoomOut,
    LiveLocationOut,
    LiveLocationUpdate,
)

router = APIRouter(prefix="/api/chat", tags=["chat"])


def _get_authorized_request(db: Any, request_id: str, user: AuthenticatedUser) -> dict[str, Any]:
    req_snap = db.collection("requests").document(request_id).get()
    if not req_snap.exists:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Request not found.")
    req_data = req_snap.to_dict() or {}
    donor_id = str(req_data.get("donorId") or "")
    receiver_id = str(req_data.get("receiverId") or "")
    if user.uid not in (donor_id, receiver_id) and user.role not in ("admin", "ngo"):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="You are not a participant in this request.",
        )
    return req_data


def _get_or_create_chat_for_request(
    db: Any, request_id: str, req_data: dict[str, Any], create_if_missing: bool
) -> tuple[str, dict[str, Any]] | tuple[None, None]:
    existing = list(db.collection("chats").where("requestId", "==", request_id).stream())
    if existing:
        snap = existing[0]
        return snap.id, (snap.to_dict() or {})

    if not create_if_missing:
        return None, None

    if req_data.get("status") not in ("accepted", "completed", "pending"):
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Chat is unavailable for rejected requests.",
        )

    now = utc_now_iso()
    chat_data = {
        "requestId": request_id,
        "donationId": str(req_data.get("donationId") or ""),
        "donationTitle": str(req_data.get("donationTitle") or ""),
        "donorId": str(req_data.get("donorId") or ""),
        "donorName": str(req_data.get("donorName") or "Community Donor"),
        "receiverId": str(req_data.get("receiverId") or ""),
        "receiverName": str(req_data.get("receiverName") or "Community Member"),
        "lastMessage": "Chat started.",
        "lastMessageTimestamp": now,
    }
    chat_ref = db.collection("chats").document()
    chat_ref.set(chat_data)
    return chat_ref.id, chat_data


def _serialize_message(doc_id: str, data: dict[str, Any]) -> ChatMessageOut:
    msg_type = "image" if data.get("type") == "image" else "text"
    return ChatMessageOut(
        id=doc_id,
        chatId=str(data.get("chatId") or ""),
        senderId=str(data.get("senderId") or ""),
        content=str(data.get("content") or ""),
        type=msg_type,  # type: ignore[arg-type]
        timestamp=normalize_timestamp(data.get("timestamp")),
        read=bool(data.get("read", False)),
    )


def _serialize_room(doc_id: str, data: dict[str, Any]) -> ChatRoomOut:
    return ChatRoomOut(
        id=doc_id,
        requestId=str(data.get("requestId") or ""),
        donationId=str(data.get("donationId") or ""),
        donationTitle=str(data.get("donationTitle") or ""),
        donorId=str(data.get("donorId") or ""),
        donorName=str(data.get("donorName") or "Community Donor"),
        receiverId=str(data.get("receiverId") or ""),
        receiverName=str(data.get("receiverName") or "Community Member"),
        lastMessage=str(data["lastMessage"]) if data.get("lastMessage") else None,
        lastMessageTimestamp=(
            normalize_timestamp(data["lastMessageTimestamp"])
            if data.get("lastMessageTimestamp")
            else None
        ),
    )


@router.get("/rooms", response_model=list[ChatRoomOut])
async def list_chat_rooms(
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> list[ChatRoomOut]:
    """List all chat rooms where the current user is donor or receiver."""
    db = get_firestore_client()
    rooms: dict[str, ChatRoomOut] = {}

    for snap in db.collection("chats").where("donorId", "==", current_user.uid).stream():
        rooms[snap.id] = _serialize_room(snap.id, snap.to_dict() or {})
    for snap in db.collection("chats").where("receiverId", "==", current_user.uid).stream():
        rooms[snap.id] = _serialize_room(snap.id, snap.to_dict() or {})

    result = list(rooms.values())
    result.sort(key=lambda r: r.lastMessageTimestamp or "", reverse=True)
    return result


@router.get("/{request_id}/messages", response_model=list[ChatMessageOut])
async def fetch_messages(
    request_id: str,
    since: str | None = Query(default=None),
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> list[ChatMessageOut]:
    """Fetch chat messages for a given donation request, ordered oldest-first."""
    db = get_firestore_client()
    req_data = _get_authorized_request(db, request_id, current_user)
    chat_id, _ = _get_or_create_chat_for_request(
        db,
        request_id,
        req_data,
        create_if_missing=(req_data.get("status") in ("accepted", "completed")),
    )
    if not chat_id:
        return []

    messages: list[ChatMessageOut] = []
    for snap in db.collection("messages").where("chatId", "==", chat_id).stream():
        msg = _serialize_message(snap.id, snap.to_dict() or {})
        if since and msg.timestamp <= since:
            continue
        messages.append(msg)

    messages.sort(key=lambda m: m.timestamp)
    return messages


@router.post("/{request_id}/messages", response_model=ChatMessageOut, status_code=status.HTTP_201_CREATED)
async def send_message(
    request_id: str,
    payload: ChatMessageCreate,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> ChatMessageOut:
    """Send a chat message on a request thread and update room metadata."""
    db = get_firestore_client()
    req_data = _get_authorized_request(db, request_id, current_user)
    chat_id, chat_data = _get_or_create_chat_for_request(
        db, request_id, req_data, create_if_missing=True
    )
    assert chat_id is not None and chat_data is not None

    now = utc_now_iso()
    content = payload.content.strip()
    msg_data = {
        "chatId": chat_id,
        "senderId": current_user.uid,
        "content": content,
        "type": payload.type,
        "timestamp": now,
        "read": False,
    }
    msg_ref = db.collection("messages").document()
    msg_ref.set(msg_data)

    db.collection("chats").document(chat_id).update(
        {
            "lastMessage": "Sent an image" if payload.type == "image" else content,
            "lastMessageTimestamp": now,
        }
    )

    recipient_id = (
        str(chat_data.get("receiverId") or "")
        if str(chat_data.get("donorId") or "") == current_user.uid
        else str(chat_data.get("donorId") or "")
    )
    if recipient_id:
        try:
            db.collection("notifications").document().set(
                {
                    "userId": recipient_id,
                    "title": f"New Message from {current_user.name}",
                    "body": "Shared a photo" if payload.type == "image" else content[:60],
                    "type": "new_message",
                    "read": False,
                    "createdAt": now,
                }
            )
        except Exception:
            pass

    return _serialize_message(msg_ref.id, msg_data)


@router.get("/{request_id}/location", response_model=list[LiveLocationOut])
async def get_live_locations(
    request_id: str,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> list[LiveLocationOut]:
    """Fetch live shared coordinates for all participants on a request."""
    db = get_firestore_client()
    _get_authorized_request(db, request_id, current_user)

    locations: list[LiveLocationOut] = []
    for snap in db.collection("live_locations").where("requestId", "==", request_id).stream():
        data = snap.to_dict() or {}
        if "lat" not in data or "lng" not in data:
            continue
        locations.append(
            LiveLocationOut(
                userId=str(data.get("userId") or ""),
                userName=str(data.get("userName") or "Participant"),
                requestId=str(data.get("requestId") or request_id),
                role=str(data.get("role") or "receiver"),
                lat=float(data["lat"]),
                lng=float(data["lng"]),
                updatedAt=normalize_timestamp(data.get("updatedAt")),
            )
        )
    return locations


@router.put("/{request_id}/location", response_model=LiveLocationOut)
@router.post("/{request_id}/location", response_model=LiveLocationOut)
async def update_live_location(
    request_id: str,
    payload: LiveLocationUpdate,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> LiveLocationOut:
    """Publish the authenticated user's live GPS coordinates for a request."""
    db = get_firestore_client()
    _get_authorized_request(db, request_id, current_user)

    now = utc_now_iso()
    loc_data = {
        "userId": current_user.uid,
        "userName": current_user.name,
        "requestId": request_id,
        "role": current_user.role,
        "lat": payload.lat,
        "lng": payload.lng,
        "updatedAt": now,
    }
    doc_id = f"{request_id}_{current_user.uid}"
    db.collection("live_locations").document(doc_id).set(loc_data)
    return LiveLocationOut(**loc_data)
