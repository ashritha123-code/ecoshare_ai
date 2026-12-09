"""Integration tests for EcoShare AI FastAPI routes using an in-memory Firestore fake."""

from __future__ import annotations

import asyncio
import uuid
from dataclasses import dataclass
from typing import Any

import httpx
import pytest

from app import auth as auth_module
from app.main import app
from app.routes import chat as chat_routes
from app.routes import items as items_routes
from app.routes import requests as requests_routes


@dataclass
class FakeDocSnapshot:
    id: str
    _data: dict[str, Any] | None

    @property
    def exists(self) -> bool:
        return self._data is not None

    def to_dict(self) -> dict[str, Any] | None:
        return dict(self._data) if self._data is not None else None


class FakeDocRef:
    def __init__(self, store: dict[str, dict[str, Any]], doc_id: str) -> None:
        self._store = store
        self.id = doc_id

    def get(self) -> FakeDocSnapshot:
        data = self._store.get(self.id)
        return FakeDocSnapshot(self.id, dict(data) if data is not None else None)

    def set(self, data: dict[str, Any], merge: bool = False) -> None:
        if merge and self.id in self._store:
            self._store[self.id].update(data)
        else:
            self._store[self.id] = dict(data)

    def update(self, data: dict[str, Any]) -> None:
        if self.id not in self._store:
            raise KeyError(self.id)
        self._store[self.id].update(data)


class FakeQuery:
    def __init__(self, store: dict[str, dict[str, Any]], filters: list[tuple[str, str, Any]] | None = None) -> None:
        self._store = store
        self._filters = filters or []

    def where(self, field: str, op: str, value: Any) -> FakeQuery:
        return FakeQuery(self._store, [*self._filters, (field, op, value)])

    def stream(self) -> list[FakeDocSnapshot]:
        results: list[FakeDocSnapshot] = []
        for doc_id, data in self._store.items():
            matched = True
            for field, op, value in self._filters:
                if op == "==" and data.get(field) != value:
                    matched = False
                    break
            if matched:
                results.append(FakeDocSnapshot(doc_id, dict(data)))
        return results


class FakeCollection(FakeQuery):
    def document(self, doc_id: str | None = None) -> FakeDocRef:
        resolved_id = doc_id or uuid.uuid4().hex[:12]
        return FakeDocRef(self._store, resolved_id)


class FakeFirestore:
    def __init__(self) -> None:
        self.collections: dict[str, dict[str, dict[str, Any]]] = {}

    def collection(self, name: str) -> FakeCollection:
        store = self.collections.setdefault(name, {})
        return FakeCollection(store)


USERS = {
    "token-donor": {"uid": "donor-1", "email": "donor@ecoshare.ai", "name": "Asha Donor", "role": "donor"},
    "token-receiver": {"uid": "receiver-1", "email": "receiver@ecoshare.ai", "name": "Ravi Receiver", "role": "receiver"},
}


@pytest.fixture()
def fake_db(monkeypatch: pytest.MonkeyPatch) -> FakeFirestore:
    db = FakeFirestore()
    for user in USERS.values():
        db.collection("users").document(user["uid"]).set(user)

    def fake_verify(token: str) -> dict[str, Any]:
        if token not in USERS:
            raise ValueError("Invalid test token")
        return USERS[token]

    monkeypatch.setattr(auth_module, "verify_firebase_token", fake_verify)
    monkeypatch.setattr(auth_module, "get_firestore_client", lambda: db)
    monkeypatch.setattr(items_routes, "get_firestore_client", lambda: db)
    monkeypatch.setattr(requests_routes, "get_firestore_client", lambda: db)
    monkeypatch.setattr(chat_routes, "get_firestore_client", lambda: db)
    return db


def test_health_endpoint() -> None:
    async def _run() -> None:
        async with httpx.AsyncClient(
            transport=httpx.ASGITransport(app=app), base_url="http://test"
        ) as client:
            resp = await client.get("/health")
            assert resp.status_code == 200
            body = resp.json()
            assert body["status"] == "ok"
            assert body["firebaseProject"] == "ecoshare-app-353a0"

    asyncio.run(_run())


def test_requires_bearer_token(fake_db: FakeFirestore) -> None:
    async def _run() -> None:
        async with httpx.AsyncClient(
            transport=httpx.ASGITransport(app=app), base_url="http://test"
        ) as client:
            resp = await client.get("/api/items")
            assert resp.status_code == 401

    asyncio.run(_run())


def test_full_item_request_chat_location_flow(fake_db: FakeFirestore) -> None:
    async def _run() -> None:
        donor_headers = {"Authorization": "Bearer token-donor"}
        receiver_headers = {"Authorization": "Bearer token-receiver"}

        async with httpx.AsyncClient(
            transport=httpx.ASGITransport(app=app), base_url="http://test"
        ) as client:
            # 1. Donor posts a new item
            post_resp = await client.post(
                "/api/items",
                headers=donor_headers,
                json={
                    "title": "Fresh Bakery Loaves",
                    "description": "12 sourdough loaves baked this morning",
                    "category": "Food",
                    "condition": "Fresh",
                    "quantity": "12 loaves",
                    "expiryDate": "Today 9:00 PM",
                    "availabilityTime": "5:00 PM - 8:00 PM",
                    "location": "Indiranagar 100ft Rd, Bengaluru",
                    "imageUrl": "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
                    "coordinates": {"lat": 12.9784, "lng": 77.6408},
                },
            )
            assert post_resp.status_code == 201
            item = post_resp.json()
            assert item["donorId"] == "donor-1"
            assert item["status"] == "available"
            item_id = item["id"]

            # 2. Receiver lists available items
            list_resp = await client.get("/api/items", headers=receiver_headers)
            assert list_resp.status_code == 200
            assert len(list_resp.json()) == 1
            assert list_resp.json()[0]["id"] == item_id

            # 3. Receiver requests the item
            req_resp = await client.post(
                "/api/requests",
                headers=receiver_headers,
                json={"donationId": item_id, "note": "Can pick up at 6 PM"},
            )
            assert req_resp.status_code == 201
            req = req_resp.json()
            assert req["status"] == "pending"
            req_id = req["id"]

            # 4. Donor accepts the request (auto-creates chat room + welcome message)
            accept_resp = await client.patch(
                f"/api/requests/{req_id}",
                headers=donor_headers,
                json={"status": "accepted", "pickupInstructions": "Ring bell #4"},
            )
            assert accept_resp.status_code == 200
            assert accept_resp.json()["status"] == "accepted"
            assert accept_resp.json()["pickupInstructions"] == "Ring bell #4"

            # 5. Receiver fetches messages (includes system welcome) and sends reply
            msgs_resp = await client.get(f"/api/chat/{req_id}/messages", headers=receiver_headers)
            assert msgs_resp.status_code == 200
            assert len(msgs_resp.json()) == 1
            assert msgs_resp.json()[0]["senderId"] == "system"

            send_resp = await client.post(
                f"/api/chat/{req_id}/messages",
                headers=receiver_headers,
                json={"content": "On my way now!", "type": "text"},
            )
            assert send_resp.status_code == 201
            assert send_resp.json()["content"] == "On my way now!"

            # 6. Receiver shares live location and donor fetches it
            loc_put = await client.put(
                f"/api/chat/{req_id}/location",
                headers=receiver_headers,
                json={"lat": 12.9716, "lng": 77.5946},
            )
            assert loc_put.status_code == 200
            loc_get = await client.get(f"/api/chat/{req_id}/location", headers=donor_headers)
            assert loc_get.status_code == 200
            assert len(loc_get.json()) == 1
            assert loc_get.json()[0]["userId"] == "receiver-1"

            # 7. Donor marks request completed
            complete_resp = await client.patch(
                f"/api/requests/{req_id}",
                headers=donor_headers,
                json={"status": "completed"},
            )
            assert complete_resp.status_code == 200
            assert complete_resp.json()["status"] == "completed"

    asyncio.run(_run())
