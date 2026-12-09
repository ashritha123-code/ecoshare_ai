# EcoShare AI – Smart Resource Sharing & Food Redistribution Platform

EcoShare AI is a production-ready, AI-powered community resource sharing and food redistribution platform designed to reduce waste, encourage sustainability, and safely connect donors, receivers, NGOs, and administrators.

---

## Key Features

- **Full Authentication & Onboarding:** Splash, Onboarding, Login, Register, Role Selection, Google Sign-In, and Forgot Password (`sendPasswordResetEmail`) backed by Firebase Auth.
- **Role-Based Dashboards:** Dedicated workflows for **Donors**, **Receivers**, **NGOs**, and **Admins**.
- **Approval-Based Privacy Lock:** Donor contact info, exact pickup address, chat messaging, and live GPS tracking stay locked until the donor approves a request.
- **Real-Time Communication & Tracking:** Cloud Firestore `onSnapshot` listeners for donations, requests, status timelines, chats, read receipts, typing indicators, notifications, and live GPS coordinates (`live_locations`).
- **Spark-Plan Friendly Media Uploads:** Client-side Canvas compression stores donation photos directly in Firestore without requiring Firebase Storage (Blaze plan).
- **Google Maps + Interactive Map Fallback:** Uses Google Maps JavaScript API when `NEXT_PUBLIC_GOOGLE_MAPS_API_KEY` is provided, falling back cleanly to an interactive SVG route map.
- **AI Modules:** Smart Category Predictor, Personalized Recommendation Engine, Resource Matching Engine, and AI Insights Analytics Dashboard.
- **Favorites & Wishlists:** Bookmark donations and organize community wishlists.

---

## Technology Stack

- **Frontend:** Next.js 14 (App Router), React 18, TypeScript, Tailwind CSS, Framer Motion, Lucide Icons
- **Backend:** Firebase Authentication (Email/Password & Google Sign-In), Cloud Firestore, Firebase Cloud Messaging (optional Web Push), Google Maps JS API (with built-in SVG map fallback)

---

## Firestore Collections

- `users`
- `donations`
- `requests`
- `request_status`
- `approvals`
- `chats`
- `messages`
- `notifications`
- `saved_resources`
- `wishlists`
- `live_locations`
- `reports`
- `analytics`

---

## Deployment Handoff & Setup Guide

### 1. Required Environment Variables
Create `.env.local` (for local runs) or configure these variables in your hosting provider (never commit `.env.local` to Git):

- `NEXT_PUBLIC_FIREBASE_API_KEY`
- `NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN`
- `NEXT_PUBLIC_FIREBASE_PROJECT_ID`
- `NEXT_PUBLIC_FIREBASE_STORAGE_BUCKET`
- `NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID`
- `NEXT_PUBLIC_FIREBASE_APP_ID`
- `NEXT_PUBLIC_FIREBASE_MEASUREMENT_ID`

Optional keys (safe to leave blank):
- `NEXT_PUBLIC_FIREBASE_VAPID_KEY` (for Web Push notifications)
- `NEXT_PUBLIC_GOOGLE_MAPS_API_KEY` (app falls back to the built-in interactive SVG map if omitted)

### 2. Build & Run Commands
```bash
npm install
npm run build
npm start
```

For local development (accessible on laptop & LAN/mobile over Wi-Fi):
```bash
npx next dev -H 0.0.0.0 -p 3000
```

### 3. Firebase Authorized Domains (Important!)
Once deployed to a live domain, **please share the live domain URL with the project owner** so it can be added under:

**Firebase Console -> Authentication -> Settings -> Authorized domains -> Add domain**

Without adding the deployed hostname there, Google Sign-In popups will be blocked (`auth/unauthorized-domain`).

---

## Documentation

- [setup.md](setup.md) – Local installation and step-by-step Firebase connection guide
- [deployment.md](deployment.md) – Production deployment to Vercel & Firebase
- [testing.md](testing.md) – Verification and end-to-end testing guide
- [firestore.rules](firestore.rules) & [firestore.indexes.json](firestore.indexes.json) – Deployable Firestore security rules and composite indexes
