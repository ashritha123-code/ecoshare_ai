"""Pydantic request and response schemas aligned with EcoShare AI Firestore models."""

from __future__ import annotations

from typing import Literal
from pydantic import BaseModel, Field


class Coordinates(BaseModel):
    """Geographic coordinates for pickup or live tracking."""

    lat: float
    lng: float


class ItemCreate(BaseModel):
    """Payload to publish a new shared/donated item."""

    title: str = Field(..., min_length=2, max_length=140)
    description: str = Field(default="", max_length=2000)
    category: str = Field(default="Food", min_length=1, max_length=60)
    condition: str = Field(default="Good", max_length=60)
    quantity: str | None = Field(default=None, max_length=100)
    expiryDate: str | None = Field(default=None, max_length=120)
    availabilityTime: str | None = Field(default=None, max_length=120)
    location: str = Field(..., min_length=1, max_length=300)
    pickupAddress: str | None = Field(default=None, max_length=300)
    imageUrl: str = Field(default="")
    contactInfo: str | None = Field(default=None, max_length=120)
    coordinates: Coordinates | None = None


class ItemOut(BaseModel):
    """Serialized donation listing."""

    id: str
    donorId: str
    donorName: str
    title: str
    description: str = ""
    category: str
    condition: str = "Good"
    location: str
    pickupAddress: str | None = None
    imageUrl: str = ""
    images: list[str] = Field(default_factory=list)
    quantity: str | None = None
    availabilityTime: str | None = None
    expiryDate: str | None = None
    contactInfo: str | None = None
    coordinates: Coordinates | None = None
    status: Literal["available", "requested", "completed", "expired"] = "available"
    createdAt: str
    verified: bool = False


class RequestCreate(BaseModel):
    """Payload to request an available donation item."""

    donationId: str = Field(..., min_length=1)
    note: str | None = Field(default=None, max_length=500)


class RequestStatusUpdate(BaseModel):
    """Payload to transition a donation request status."""

    status: Literal["pending", "accepted", "rejected", "completed"]
    pickupInstructions: str | None = Field(default=None, max_length=500)
    note: str | None = Field(default=None, max_length=500)


class RequestOut(BaseModel):
    """Serialized donation request."""

    id: str
    donationId: str
    donationTitle: str
    donorId: str
    donorName: str
    receiverId: str
    receiverName: str
    status: Literal["pending", "accepted", "rejected", "completed"]
    createdAt: str
    updatedAt: str
    pickupInstructions: str | None = None
    note: str | None = None


class ChatMessageCreate(BaseModel):
    """Payload to send a chat message inside a request thread."""

    content: str = Field(..., min_length=1, max_length=4000)
    type: Literal["text", "image"] = "text"


class ChatMessageOut(BaseModel):
    """Serialized chat message."""

    id: str
    chatId: str
    senderId: str
    content: str
    type: Literal["text", "image"] = "text"
    timestamp: str
    read: bool = False


class ChatRoomOut(BaseModel):
    """Serialized chat conversation metadata."""

    id: str
    requestId: str
    donationId: str
    donationTitle: str
    donorId: str
    donorName: str
    receiverId: str
    receiverName: str
    lastMessage: str | None = None
    lastMessageTimestamp: str | None = None


class LiveLocationUpdate(BaseModel):
    """Payload to publish a participant's live GPS coordinates for a request."""

    lat: float
    lng: float


class LiveLocationOut(BaseModel):
    """Serialized live GPS location entry."""

    userId: str
    userName: str
    requestId: str
    role: str = "receiver"
    lat: float
    lng: float
    updatedAt: str
