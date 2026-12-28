# Fly with SRS — Android project

Package/application ID: `com.flywithsrs.app`

## Connect Firebase (required for online accounts and live chat)
1. Open https://console.firebase.google.com/ and create a Firebase project.
2. Add an Android app with package name exactly `com.flywithsrs.app`.
3. Download `google-services.json` and put it in this project's `app/` directory.
4. In Firebase Authentication > Sign-in method, enable **Email/Password**.
5. Create a Cloud Firestore database.
6. Publish the security rules below (or stricter rules matching your needs).

## Suggested starter Firestore rules
These rules allow authenticated users to read the user directory and allow only members of a chat to read/write that chat's messages. User profile writes are restricted to that user's own document. Review and test before production.

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function signedIn() { return request.auth != null; }
    match /users/{userId} {
      allow read: if signedIn();
      allow create, update: if signedIn() && request.auth.uid == userId;
    }
    match /chats/{chatId} {
      allow read, create, update: if signedIn() && request.auth.uid in resource.data.members;
      allow create: if signedIn() && request.auth.uid in request.resource.data.members;
      match /messages/{messageId} {
        function isMember() {
          return signedIn() &&
            request.auth.uid in get(/databases/$(database)/documents/chats/$(chatId)).data.members;
        }
        allow read, create: if isMember();
      }
    }
  }
}
```
For a production deployment, validate fields, message sizes, membership changes, and user discovery more tightly. Never leave Firestore in test mode.

## Build the APK
1. Extract the ZIP.
2. Open the extracted folder in Android Studio.
3. Add `google-services.json` into `app/`.
4. Wait for Gradle Sync to finish.
5. Select Build > Build Bundle(s) / APK(s) > Build APK(s).
6. Android Studio shows the generated APK location.

## What is implemented in this starter
- Fly with SRS branding and application ID
- Email/password registration and login using Firebase Authentication
- User profile record creation
- User directory and starting one-to-one conversations
- Live private text chat using Firestore snapshot listeners

## Not implemented yet
Group creation/membership UI, photo/video upload, voice recording/playback, push notifications, password reset, account deletion, block/report tools, and hardened production security rules. These should be added before public release.

## App branding
The supplied SRS artwork is included as the in-app logo and Android launcher icon.

## One-click cloud APK build (same GitHub Actions method)
1. Create a Firebase project and add an Android app with package `com.flywithsrs.app`.
2. Download `google-services.json` and place it at `app/google-services.json`.
3. Upload the extracted project contents to a GitHub repository (include the hidden `.github` folder).
4. In the repository, open **Actions** → **Build Fly with SRS APK** → **Run workflow**.
5. When the run finishes successfully, open its summary and download the **Fly-with-SRS-APK** artifact. Extract the downloaded ZIP; it contains `app-debug.apk`.

The workflow uses Java 17 and Gradle 8.9. The Firebase configuration is required for the app's online login and chat features; do not publish that config in a public repository unless you have reviewed your Firebase security rules and API restrictions.
