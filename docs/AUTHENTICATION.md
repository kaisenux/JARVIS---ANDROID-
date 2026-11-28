# JARVIS Sign-In Setup

JARVIS uses Firebase Authentication as its identity layer. The Android app exposes Google, GitHub and Facebook sign-in through FirebaseUI Auth. Authentication providers are not active until the owner configures a Firebase project and enables all three providers.

## Firebase project

1. Create a Firebase project for JARVIS.
2. Add an Android app with package name `com.kaisen.jarvis`.
3. Download the Firebase Android configuration file and place it at `app/google-services.json`.
4. In Firebase Console, open Authentication > Sign-in method and enable Google, GitHub and Facebook.
5. For Google, register the app's signing certificate SHA-1 fingerprint(s) in the Firebase Android app settings. Download the updated `google-services.json` after enabling Google.
6. For GitHub, create an OAuth application and enter its Client ID and Client Secret in the GitHub provider settings in Firebase. Set the GitHub OAuth callback URL to the Firebase handler URL shown by Firebase.
7. For Facebook, create a Meta app with Facebook Login enabled. Enter its App ID and App Secret in Firebase's Facebook provider settings. Add the Firebase OAuth redirect URL shown by Firebase to the Meta app's valid OAuth redirect URIs.
8. Replace the three Facebook values in `app/src/main/res/values/strings.xml` with the Meta App ID, `fb` plus that App ID, and Meta Client Token.
9. Rebuild the app after the Firebase configuration is added.

The Google Services Gradle plugin is applied only when `app/google-services.json` exists, so CI can still compile the unconfigured development source. Without that file, JARVIS deliberately shows a setup-required screen rather than pretending sign-in is working.

## Credential handling

- Never put the GitHub OAuth Client Secret, Facebook App Secret, Firebase service-account key or other server secret in the Android app, source code, GitHub repository or APK.
- OAuth client secrets are configured in Firebase Console, not embedded in the Android client.
- The Firebase Android configuration contains client configuration values; it does not replace backend authorization.
- Do not use an email address or a locally stored switch as proof of owner status.

## Developer Mode owner authorization

Normal sign-in identifies the account. It does not make every signed-in user the JARVIS owner. A trusted backend must map an authenticated Firebase UID to the owner role, verify Firebase ID tokens on privileged requests, and issue narrowly scoped authorization. The owner enrollment process must be controlled and auditable. Until that backend exists, Developer Mode remains unavailable even when Google, GitHub or Facebook sign-in succeeds.

## Dependencies and status

The current app uses Firebase Authentication and FirebaseUI Auth Compose provider screens. FirebaseUI 10.x is currently beta, so it must be regression-tested before a public release. Provider availability also depends on the Firebase project settings and each identity provider's own review and terms.
