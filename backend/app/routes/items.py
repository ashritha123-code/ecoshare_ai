"""REST endpoints for listing and posting EcoShare donation items."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, HTTPException, Query, status
from firebase_admin import firestore as fb_firestore

from app.auth import AuthenticatedUser, get_current_user
from app.firebase_client import get_firestore_client, normalize_timestamp, utc_now_iso
from app.models import Coordinates, ItemCreate, ItemOut

router = APIRouter(prefix="/api/items", tags=["items"])


def _serialize_item(doc_id: str, data: dict[str, Any]) -> ItemOut:
    raw_images = data.get("images")
    image_url = str(data.get("imageUrl") or "")
    if not image_url and isinstance(raw_images, list) and raw_images:
        image_url = str(raw_images[0] or "")
    images = [str(x) for x in raw_images if x] if isinstance(raw_images, list) else ([image_url] if image_url else [])

    location = str(data.get("location") or data.get("pickupAddress") or "")
    pickup_address = str(data.get("pickupAddress") or location) if (data.get("pickupAddress") or location) else None

    coords_raw = data.get("coordinates")
    coords: Coordinates | None = None
    if isinstance(coords_raw, dict) and "lat" in coords_raw and "lng" in coords_raw:
        try:
            coords = Coordinates(lat=float(coords_raw["lat"]), lng=float(coords_raw["lng"]))
        except (TypeError, ValueError):
            coords = None

    raw_status = str(data.get("status") or "available")
    if raw_status not in ("available", "requested", "completed", "expired"):
        raw_status = "available"

    return ItemOut(
        id=doc_id,
        donorId=str(data.get("donorId") or ""),
        donorName=str(data.get("donorName") or "Community Donor"),
        title=str(data.get("title") or ""),
        description=str(data.get("description") or ""),
        category=str(data.get("category") or "Other"),
        condition=str(data.get("condition") or "Good"),
        location=location,
        pickupAddress=pickup_address,
        imageUrl=image_url,
        images=images,
        quantity=str(data["quantity"]) if data.get("quantity") is not None else None,
        availabilityTime=str(data["availabilityTime"]) if data.get("availabilityTime") is not None else None,
        expiryDate=str(data["expiryDate"]) if data.get("expiryDate") is not None else None,
        contactInfo=str(data["contactInfo"]) if data.get("contactInfo") is not None else None,
        coordinates=coords,
        status=raw_status,  # type: ignore[arg-type]
        createdAt=normalize_timestamp(data.get("createdAt")),
        verified=bool(data.get("verified", False)),
    )


@router.get("", response_model=list[ItemOut])
async def list_items(
    status_filter: str = Query(default="available", alias="status"),
    category: str | None = Query(default=None),
    search: str | None = Query(default=None),
    donor_id: str | None = Query(default=None, alias="donorId"),
    _current_user: AuthenticatedUser = Depends(get_current_user),
) -> list[ItemOut]:
    """List donation items from Firestore, defaulting to available items."""
    db = get_firestore_client()
    docs = db.collection("donations").stream()

    items: list[ItemOut] = []
    search_lower = search.strip().lower() if search else ""
    cat_lower = category.strip().lower() if category else ""
    status_lower = status_filter.strip().lower()

    for snap in docs:
        item = _serialize_item(snap.id, snap.to_dict() or {})
        if status_lower and status_lower != "all" and item.status.lower() != status_lower:
            continue
        if cat_lower and cat_lower != "all" and item.category.lower() != cat_lower:
            continue
        if donor_id and item.donorId != donor_id:
            continue
        if search_lower:
            haystack = f"{item.title} {item.description} {item.category} {item.location}".lower()
            if search_lower not in haystack:
                continue
        items.append(item)

    items.sort(key=lambda x: x.createdAt, reverse=True)
    return items


@router.get("/{item_id}", response_model=ItemOut)
async def get_item(
    item_id: str,
    _current_user: AuthenticatedUser = Depends(get_current_user),
) -> ItemOut:
    """Fetch a single donation item by ID."""
    db = get_firestore_client()
    snap = db.collection("donations").document(item_id).get()
    if not snap.exists:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Donation item not found.")
    return _serialize_item(snap.id, snap.to_dict() or {})


@router.post("", response_model=ItemOut, status_code=status.HTTP_201_CREATED)
async def create_item(
    payload: ItemCreate,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> ItemOut:
    """Publish a new shared/donated item to Firestore."""
    db = get_firestore_client()
    now = utc_now_iso()

    resolved_location = payload.location.strip()
    resolved_pickup = (payload.pickupAddress or resolved_location).strip()
    image_url = payload.imageUrl.strip()

    doc_data: dict[str, Any] = {
        "donorId": current_user.uid,
        "donorName": current_user.name,
        "title": payload.title.strip(),
        "description": payload.description.strip(),
        "category": payload.category.strip(),
        "condition": payload.condition.strip() or "Good",
        "location": resolved_location,
        "pickupAddress": resolved_pickup,
        "imageUrl": image_url,
        "images": [image_url] if image_url else [],
        "status": "available",
        "createdAt": now,
        "verified": False,
    }

    if payload.quantity:
        doc_data["quantity"] = payload.quantity.strip()
    if payload.expiryDate:
        doc_data["expiryDate"] = payload.expiryDate.strip()
    if payload.availabilityTime:
        doc_data["availabilityTime"] = payload.availabilityTime.strip()
    if payload.contactInfo:
        doc_data["contactInfo"] = payload.contactInfo.strip()
    if payload.coordinates is not None:
        doc_data["coordinates"] = {
            "lat": payload.coordinates.lat,
            "lng": payload.coordinates.lng,
        }

    doc_ref = db.collection("donations").document()
    doc_ref.set(doc_data)

    try:
        db.collection("analytics").document("global").set(
            {"totalDonations": fb_firestore.Increment(1)},
            merge=True,
        )
    except Exception:
        pass

    try:
        db.collection("notifications").document().set(
            {
                "userId": "all_receivers",
                "title": "New Donation Available",
                "body": f'"{doc_data["title"]}" was just posted in {doc_data["category"]}!',
                "type": "expiry_alert",
                "read": False,
                "createdAt": now,
            }
        )
    except Exception:
        pass

    return _serialize_item(doc_ref.id, doc_data)
