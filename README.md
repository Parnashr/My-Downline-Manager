# My Downline Manager – Team Banjarahills

Android Kotlin application.

## Included in the current source
- Import selected phone contacts after permission is granted.
- Duplicate phone number check (last 10 digits).
- Offline member storage on the device.
- Search by member name or phone number.
- Dashboard totals and current-month CNC Done/Pending counts.
- Mark CNC Done / Undo, open the phone dialer, share a reminder, and delete with confirmation.
- Telugu text-to-speech reminder preview (voice depends on the phone's installed TTS engine).
- Monthly reminder notification scheduled for 9:00 AM on dates 2–14.
- Reschedule reminder after device reboot.
- Share/export member list as JSON text backup.
- Consent-based SMS batch sender for selected pending members (user selects recipients and confirms before sending; maximum 25 per batch; Android SEND_SMS permission and SIM charges apply).
- Schedule a call reminder for an individual member; the notification opens the phone dialer when tapped.

## Build a signed release APK
1. Open the repository's **Actions** tab.
2. Select **Build Android APK** and run it, or push a commit to `main`.
3. The workflow builds `app/build/outputs/apk/release/app-release.apk`.
4. Download the artifact named **My-Downline-Manager-release-apk** from the completed workflow run, or download the APK from the GitHub Release.

## Required GitHub Actions secrets
The signed release build requires these repository secrets:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## Important feature limitations in this source version
- Android does not allow this app to silently place unattended phone calls reliably. Call reminders notify the user and open the dialer; the user must tap Call.
- SMS batches are sent only after the app user selects recipients and confirms that they have agreed to receive the reminder. SMS sending is not a recurring unattended schedule; a working SIM, SMS balance, carrier support, and Android permission are required. Each batch is limited to 25 recipients.
- The Telugu TTS feature is a local preview only; it does not speak to a person during a phone call.
- Member data is stored locally on the device. Cloud sync and Firebase backup are not included.
- Reminder delivery can be affected by Android notification permissions and battery restrictions.

## Updating the app
Installing a newer APK signed with the same release keystore and using the same application ID should update the existing installation while retaining app-private local data. Keep the release keystore safe; losing it prevents normal in-place updates signed with the original key.
