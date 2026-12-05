# ChatWave Messenger (Android)

**ChatWave Messenger** is a native Kotlin + Jetpack Compose real-time messaging application powered by **Cloud Firestore** and **Firebase Authentication (Google Sign-In)**.

---

## Implemented Features

- **Google Sign-In & Profile Onboarding**
  - Passwordless Google Sign-In via Jetpack `CredentialManager` and Firebase Authentication.
  - Unique `@username` reservation transaction, display name, bio, optional private phone number, and profile photo selection via Android Photo Picker (`PickVisualMedia`).
- **Real-Time Private & Group Messaging**
  - Instant 1-to-1 and group chats synchronized over Cloud Firestore snapshots.
  - Text, emoji picker, compressed image attachments, camera capture, file/video metadata sharing, voice notes, reply, forward, edit, delete for everyone, reactions, typing indicators, unread badges, and delivery/read checkmarks.
- **Voice Messaging**
  - Microphone AAC (`.m4a`) recording via `MediaRecorder`, live amplitude waveform, cancel/preview-before-send, playback scrubber, duration readout, and local audio export.
- **Friends & Groups**
  - Discoverable `@username` directory, friend request send/accept/reject/cancel, mutual friend management, blocking/unblocking, and group creation with admin roles, mute toggles, and send/add-member permissions.
- **Profile, Privacy & Notifications**
  - Light / Dark / System theme persistence, online & last-seen visibility toggles, photo visibility toggle, discoverability toggle, blocked users manager, local Android notifications with deep-link tap navigation, and account deletion.
- **Role-Protected Admin & Moderation Console**
  - Accessible inside Settings only to the verified Super-Admin (`y4331577@gmail.com`) or moderators authorized in Firestore `/adminUsers`.
  - Overview metrics & 7-day registration chart, user search with Suspend / Ban / Restore actions, user-submitted report moderation queue, moderator role management (Super-Admin only), and immutable `/adminLogs`. Private chat contents remain inaccessible even to administrators.

---

## Architecture & Firestore Data Model

- `/publicProfiles/{uid}` — Non-PII user profiles, presence, visibility flags, and moderation status.
- `/users/{uid}` — Private PII (`email`, `phoneNumber`, `blockedUids`, theme & notification settings).
- `/usernames/{usernameLower}` — Atomic uniqueness lock for `@username`.
- `/friendRequests/{requestId}` & `/friends/{friendshipId}` — Pending/accepted requests and mutual connections enforced atomically in `firestore.rules`.
- `/chats/{chatId}` & `/chats/{chatId}/messages/{messageId}` — Strictly participant-private threads and messages.
- `/groups/{groupId}` — Group metadata, admin lists, mute lists, and permissions.
- `/notifications/{notificationId}` — Recipient-scoped alerts.
- `/reports/{reportId}`, `/adminUsers/{uid}`, `/adminLogs/{logId}`, `/stats/global` — Role-protected moderation, audit logs, and aggregate counters.

---

## Direct Mobile APK Download (GitHub Actions + Releases)

This repository includes an automated GitHub Actions workflow (`.github/workflows/android-apk.yml`) that compiles a ready-to-install Debug APK signed with the registered Firebase debug keystore (`debug.keystore.base64`) so Google Sign-In works immediately on every Android phone:

1. In Google AI Studio, click **Push to GitHub** (from the top-right settings/export menu).
2. GitHub Actions automatically runs **Build & Release Android APK** (you can also trigger it manually under **Actions -> Run workflow**).
3. Open your GitHub repository on your phone and tap **Releases -> Latest -> `ChatWave-Messenger-debug.apk`** to download the direct APK file and install it on Android. Share that same Releases link with anyone you want to message you.

---

## Running Locally & Testing

### 1. Run Firestore Security Rules Unit Tests
Start the local Firestore emulator (port `8085`) and run the Node test suite:

```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### 2. Build Debug APK
```bash
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### 3. Build Release APK / Play Store AAB
Configure your signing keystore environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) or Android Studio Generate Signed Bundle / APK wizard, then run:

```bash
gradle :app:assembleRelease
gradle :app:bundleRelease
```

---

## Optional Firebase Console Configuration

This project was provisioned with Firebase Authentication (Google Sign-In) and Cloud Firestore (`ai-studio-android-chatwave-9eb58b55-081c-45d3-ab6d-ec325967466c`). To expand beyond inline media or add additional providers in your own Firebase project:

1. **Firebase Storage (Large Video/File Uploads):** Enable Cloud Storage in Firebase Console, add `firebase-storage` to `app/build.gradle.kts`, and upload raw video/document streams to `chats/{chatId}/...`.
2. **Firebase Cloud Messaging (Background Push):** Enable Cloud Messaging in Firebase Console and deploy Cloud Functions (`onDocumentCreated` triggers on `/chats/{chatId}/messages/{messageId}` and `/friendRequests/{requestId}`) to dispatch FCM device tokens when the app is terminated.
3. **Additional Auth Providers (Email/Password, Phone OTP):** Enable Email/Password and Phone providers under Firebase Console -> Authentication -> Sign-in method if desired.
4. **Admin Bootstrap:** Sign in with `y4331577@gmail.com` via Google Sign-In to access the Super-Admin console and grant moderator permissions to additional team UIDs.
