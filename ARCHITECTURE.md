# Focus Study — Personal Android-Only Architecture (v1)

## Overview
Focus Study v1 is a personal, offline-first, bilingual (English & Persian/RTL) native Android application. There is **no external Node.js backend, no PostgreSQL server, and no required login or developer API key**.

## Storage & Data Layer
- **Room SQLite (`focus_study.db`)**: Authoritative local database storing subjects, question banks, questions, cached evaluation rubrics, imported PDF metadata, study sessions, answers, daily statistics, and non-secret AI provider metadata.
- **DataStore Preferences (`focus_study_prefs`)**: Stores language (`en`/`fa`), onboarding flag, offline evaluation threshold, focus-protection toggles, and active session recovery ID.
- **Android Keystore Vault (`KeystoreVault`)**: Encrypts user-entered BYO AI provider API keys at rest with AES-256-GCM. Keys are never hardcoded, logged, or embedded in the APK.
- **Future Cloud Sync Readiness (`SyncEngine`)**: `FocusStudyRepository` notifies a pluggable `SyncEngine` interface (`LocalOnlySyncEngine` in v1) and tracks `updatedAt` and `syncStatus` on entities so multi-device cloud sync can be attached later without rewriting core study or unlocking logic.

## AI Architecture (Online Preparation Only)
- **Provider-Independent BYO Key**: `AiProviderService` / `MultiProviderAiService` supports Gemini REST, OpenAI-compatible endpoints (OpenAI, Groq, etc.), and custom HTTPS endpoints using the user's own API key.
- **Clear Offline Boundary**: Studying and unlocking never depend on internet access. By default, unlocking uses `LocalDeterministicEvaluator`, clearly distinguished in the UI from optional online AI semantic grading.
- **No Google Sign-In Quota Assumption**: API quotas belong strictly to the user's configured provider and API key.

## Android Focus Protections & Limitations
1. **Immersive Full-Screen Mode**: Transient system bar hiding + keep-screen-on during active focus blocks.
2. **Foreground Service (`specialUse`)**: Keeps active session timing alive with a persistent notification and periodic Room checkpoints.
3. **Optional `SYSTEM_ALERT_WINDOW`**: Branded return-to-study banner with direct Return and Emergency Exit buttons.
4. **Optional `AccessibilityService`**: Explicit consent disclosure, `canRetrieveWindowContent="false"`, and strict allowlist excluding emergency dialers, telecom, System Settings, keyboards, and permission dialogs.
5. **Version Notes**: Android 10+ limits background activity launches; Android 12+ limits silent FGS starts from boot receivers (handled via high-priority recovery notification); Android 13+ may show "Restricted Settings" for sideloaded Accessibility services; Android 14+ requires explicit `foregroundServiceType`. No non-root Android app can create an unbreakable lock.
