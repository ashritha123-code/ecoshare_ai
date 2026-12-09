"""REST endpoints for creating and managing donation pickup requests."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, HTTPException, status
from firebase_admin import firestore as fb_firestore

from app.auth import AuthenticatedUser, get_current_user
from app.firebase_client import get_firestore_client, normalize_timestamp, utc_now_iso
from app.models import RequestCreate, RequestOut, RequestStatusUpdate

router = APIRouter(prefix="/api/requests", tags=["requests"])


def _serialize_request(doc_id: str, data: dict[str, Any]) -> RequestOut:
    raw_status = str(data.get("status") or "pending")
    if raw_status not in ("pending", "accepted", "rejected", "completed"):
        raw_status = "pending"

    return RequestOut(
        id=doc_id,
        donationId=str(data.get("donationId") or ""),
        donationTitle=str(data.get("donationTitle") or ""),
        donorId=str(data.get("donorId") or ""),
        donorName=str(data.get("donorName") or "Community Donor"),
        receiverId=str(data.get("receiverId") or ""),
        receiverName=str(data.get("receiverName") or "Community Member"),
        status=raw_status,  # type: ignore[arg-type]
        createdAt=normalize_timestamp(data.get("createdAt")),
        updatedAt=normalize_timestamp(data.get("updatedAt") or data.get("createdAt")),
        pickupInstructions=str(data["pickupInstructions"]) if data.get("pickupInstructions") else None,
        note=str(data["note"]) if data.get("note") else None,
    )


def _push_notification(db: Any, user_id: str, title: str, body: str, notif_type: str, now: str) -> None:
    try:
        db.collection("notifications").document().set(
            {
                "userId": user_id,
                "title": title,
                "body": body,
                "type": notif_type,
                "read": False,
                "createdAt": now,
            }
        )
    except Exception:
        pass


def _ensure_chat_room(db: Any, req_id: str, req_data: dict[str, Any], now: str) -> str:
    existing = list(db.collection("chats").where("requestId", "==", req_id).stream())
    if existing:
        return existing[0].id

    chat_ref = db.collection("chats").document()
    chat_ref.set(
        {
            "requestId": req_id,
            "donationId": req_data["donationId"],
            "donationTitle": req_data["donationTitle"],
            "donorId": req_data["donorId"],
            "donorName": req_data["donorName"],
            "receiverId": req_data["receiverId"],
            "receiverName": req_data["receiverName"],
            "lastMessage": "Chat unlocked. Coordinate pickup here!",
            "lastMessageTimestamp": now,
        }
    )
    db.collection("messages").document().set(
        {
            "chatId": chat_ref.id,
            "senderId": "system",
            "content": (
                "Your request has been approved! Chat is now unlocked. "
                "You can now view live location and coordinate pickup."
            ),
            "type": "text",
            "timestamp": now,
            "read": False,
        }
    )
    return chat_ref.id


@router.get("", response_model=list[RequestOut])
async def list_requests(
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> list[RequestOut]:
    """List requests involving the authenticated user (or all for admin/ngo)."""
    db = get_firestore_client()
    results_by_id: dict[str, RequestOut] = {}

    if current_user.role in ("admin", "ngo"):
        for snap in db.collection("requests").stream():
            results_by_id[snap.id] = _serialize_request(snap.id, snap.to_dict() or {})
    else:
        for snap in db.collection("requests").where("donorId", "==", current_user.uid).stream():
            results_by_id[snap.id] = _serialize_request(snap.id, snap.to_dict() or {})
        for snap in db.collection("requests").where("receiverId", "==", current_user.uid).stream():
            results_by_id[snap.id] = _serialize_request(snap.id, snap.to_dict() or {})

    items = list(results_by_id.values())
    items.sort(key=lambda r: r.createdAt, reverse=True)
    return items


@router.post("", response_model=RequestOut, status_code=status.HTTP_201_CREATED)
async def create_request(
    payload: RequestCreate,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> RequestOut:
    """Create a pickup request for an available donation item."""
    db = get_firestore_client()
    don_ref = db.collection("donations").document(payload.donationId)
    don_snap = don_ref.get()
    if not don_snap.exists:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Donation item not found.")

    donation = don_snap.to_dict() or {}
    donor_id = str(donation.get("donorId") or "")
    if donor_id == current_user.uid:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="You cannot request your own listing.",
        )

    existing_reqs = (
        db.collection("requests")
        .where("donationId", "==", payload.donationId)
        .where("receiverId", "==", current_user.uid)
        .stream()
    )
    for snap in existing_reqs:
        if (snap.to_dict() or {}).get("status") != "rejected":
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="You have already requested this item.",
            )

    now = utc_now_iso()
    req_data: dict[str, Any] = {
        "donationId": payload.donationId,
        "donationTitle": str(donation.get("title") or "Shared Resource"),
        "donorId": donor_id,
        "donorName": str(donation.get("donorName") or "Community Donor"),
        "receiverId": current_user.uid,
        "receiverName": current_user.name,
        "status": "pending",
        "createdAt": now,
        "updatedAt": now,
    }
    if payload.note:
        req_data["note"] = payload.note.strip()

    req_ref = db.collection("requests").document()
    req_ref.set(req_data)

    db.collection("request_status").document().set(
        {
            "requestId": req_ref.id,
            "status": "pending",
            "changedBy": current_user.uid,
            "note": (payload.note or "Request created").strip(),
            "timestamp": now,
        }
    )

    don_ref.update({"status": "requested"})

    try:
        db.collection("analytics").document("global").set(
            {"totalRequests": fb_firestore.Increment(1)},
            merge=True,
        )
    except Exception:
        pass

    _push_notification(
        db,
        donor_id,
        "New Resource Request",
        f'"{current_user.name}" requested your "{req_data["donationTitle"]}".',
        "request_sent",
        now,
    )

    return _serialize_request(req_ref.id, req_data)


@router.patch("/{request_id}", response_model=RequestOut)
@router.put("/{request_id}", response_model=RequestOut)
async def update_request_status(
    request_id: str,
    payload: RequestStatusUpdate,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> RequestOut:
    """Update a request's status (pending, accepted, rejected, completed)."""
    db = get_firestore_client()
    req_ref = db.collection("requests").document(request_id)
    req_snap = req_ref.get()
    if not req_snap.exists:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Request not found.")

    current = req_snap.to_dict() or {}
    donor_id = str(current.get("donorId") or "")
    receiver_id = str(current.get("receiverId") or "")
    is_staff = current_user.role in ("admin", "ngo")

    if current_user.uid not in (donor_id, receiver_id) and not is_staff:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="You are not authorized to modify this request.",
        )

    if payload.status in ("accepted", "rejected") and current_user.uid != donor_id and not is_staff:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Only the donor can accept or reject a request.",
        )

    now = utc_now_iso()
    updates: dict[str, Any] = {
        "status": payload.status,
        "updatedAt": now,
    }
    if payload.pickupInstructions is not None:
        updates["pickupInstructions"] = payload.pickupInstructions.strip()
    if payload.note is not None:
        updates["note"] = payload.note.strip()

    req_ref.update(updates)

    db.collection("request_status").document().set(
        {
            "requestId": request_id,
            "status": payload.status,
            "changedBy": current_user.uid,
            "note": payload.pickupInstructions or payload.note or f"Status updated to {payload.status}",
            "timestamp": now,
        }
    )

    donation_id = str(current.get("donationId") or "")
    donation_title = str(current.get("donationTitle") or "Shared Resource")

    if payload.status in ("accepted", "rejected"):
        db.collection("approvals").document().set(
            {
                "requestId": request_id,
                "donationId": donation_id,
                "donorId": donor_id,
                "receiverId": receiver_id,
                "decision": payload.status,
                "pickupInstructions": (payload.pickupInstructions or "").strip(),
                "decidedAt": now,
            }
        )

    if payload.status == "accepted":
        if donation_id:
            db.collection("donations").document(donation_id).update({"status": "requested"})
        _ensure_chat_room(db, request_id, current, now)
        _push_notification(
            db,
            receiver_id,
            "Request Accepted!",
            f'Your request for "{donation_title}" was approved! Chat & live location are unlocked.',
            "request_accepted",
            now,
        )
    elif payload.status == "rejected":
        if donation_id:
            db.collection("donations").document(donation_id).update({"status": "available"})
        _push_notification(
            db,
            receiver_id,
            "Request Declined",
            f'Your request for "{donation_title}" was declined.',
            "request_rejected",
            now,
        )
    elif payload.status == "completed":
        if donation_id:
            db.collection("donations").document(donation_id).update({"status": "completed"})
        try:
            db.collection("analytics").document("global").set(
                {
                    "mealsSaved": fb_firestore.Increment(4),
                    "co2Offset": fb_firestore.Increment(7.5),
                },
                merge=True,
            )
        except Exception:
            pass
        _push_notification(
            db,
            donor_id,
            "Donation Completed",
            f'You successfully redistributed "{donation_title}" to {current.get("receiverName", "receiver")}!',
            "pickup_update",
            now,
        )
        _push_notification(
            db,
            receiver_id,
            "Donation Completed",
            f'You successfully collected "{donation_title}".',
            "pickup_update",
            now,
        )

    merged = {**current, **updates}
    return _serialize_request(request_id, merged)
