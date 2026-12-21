# Aether AI — Standalone Admin Panel (Web)

This is a **separate, standalone Admin Panel** linked in real time to the exact same Firebase Firestore database as the **Aether AI** Android app:

- **Project ID:** `gen-lang-client-0392064509`
- **Firestore Database ID:** `ai-studio-android-aetherai-82f1711e-4ced-4423-8882-738ff25fe41e`
- **Owner Lock:** Strictly `luckykumar222637@gmail.com` (verified Google Sign-In enforced both in UI and server-side in `firestore.rules`)
- **Merchant UPI ID:** `anurag.k008@ptyes`

## Quick Setup (2 Minutes)

1. Open [Firebase Console](https://console.firebase.google.com/project/gen-lang-client-0392064509/settings/general).
2. Under **Your apps**, add a **Web app** (if you don't already have one) and copy its `apiKey` and `appId`.
3. Under **Authentication → Settings → Authorized domains**, add the domain where you host this folder (e.g., `localhost`, your Vercel/Netlify domain, or Firebase Hosting domain).
4. Serve `/admin-panel/` locally or deploy it to **Firebase Hosting / Netlify / Vercel / GitHub Pages**:
   - Local test: `npx serve admin-panel`
   - Firebase Hosting: `firebase deploy --only hosting` (with `public: "admin-panel"`)
5. Open the URL, paste your Web `apiKey` and `appId` once (saved locally in your browser's `localStorage`), and sign in with `luckykumar222637@gmail.com`.

## Capabilities Included

- Live KPI overview (Total Users, Paid, Gifted, Pending UPI, Verified Revenue)
- **Users:** Search users, Gift Free Plan, add +100 Coins, change plans
- **Free Gifts:** Gift STARTER / PRO / ULTRA by Gmail (instant if user exists, auto-claimed on sign-in otherwise), revoke pending gifts
- **UPI Approvals:** Transactional approve/reject for `anurag.k008@ptyes` payments (prevents double approval, sets 30-day expiry, resets monthly quotas)
- **Coupons:** Create, pause/resume, delete promo codes (`usedCount / maxUses`)
- **Announcements:** Publish/delete live banners shown immediately inside the Android app
