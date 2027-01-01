# Veil

A tiny FOSS Android wrapper for Facebook + Messenger with no analytics, no ad SDKs and no Google services. Works on Android 8.0+ (minSdk 26).

## Features

- **Facebook tab**: `m.facebook.com` with a mobile user agent.
- **Messenger tab**: `facebook.com/messages`, so one login covers both tabs, with a *desktop* user agent and wide viewport (the mobile site pushes the app instead). Video/audio calls open in an in-app popup that closes when the call ends.
- **Tracker blocking**: third-party analytics/ad hosts, Facebook's `/tr` pixel and impression beacons are dropped. `l.facebook.com` click-tracking redirects are unwrapped, and `fbclid` and similar params are stripped.
- **Ad blocking** (Settings): hides Sponsored / Paid partnership posts.
- **"Open in app" prompts** are always hidden (banners, "Get Facebook for Android", app-store links).
- **System notifications** (Settings → Notifications, off by default): there is no Google/FCM push, so a periodic background job (every 15 min to 4 h) loads facebook.com's desktop notifications page and Messenger in a hidden WebView with your login and posts a native notification for anything new. The first check records what is already there and only tells you the unread count. Needs the notification permission; scraping is best-effort and **not yet verified against a live account**.
- **Dark mode** (Settings): follow system, dark, or light.
- **Crash recovery**: if the web renderer dies, Veil restarts the page instead of closing.
- External links open in your default browser.
- "⋮ → Settings" for the toggles above and desktop zoom; "⋮ → Log out & clear all data" wipes cookies, cache and storage.

## Privacy hardening

- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE` (so the notification check waits for a connection), `POST_NOTIFICATIONS` and `RECEIVE_BOOT_COMPLETED` (only used if you enable notifications), plus `CAMERA` / `RECORD_AUDIO` / `MODIFY_AUDIO_SETTINGS` only used when a Facebook/Messenger page asks (calls, voice notes).
- No JavaScript bridge, no native libraries, no file or content access from pages.
- No third-party cookies, no Safe Browsing pings, no location, no backups, HTTPS only, mixed content blocked.

**Limit:** Facebook can still see everything you do *on Facebook* while logged in. Veil stops tracking *around* it, not by it.

**Tip:** to avoid separate camera and mic prompts at the start of a call, set both to "Allow only while using the app" in Android Settings → Apps → Veil → Permissions.

## Build

Requires JDK 17+ and the Android SDK.

```
./gradlew assembleDebug      # debug APK, no signing needed
./gradlew testDebugUnitTest  # unit tests
```

For a signed release build, create a keystore and an untracked `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), then run `./gradlew assembleRelease`. The APK is written to `app/build/outputs/apk/release/`.

## License

Veil is licensed under the [GNU General Public License v3.0](LICENSE).

## Releases

Signed APKs are published under [Releases](https://github.com/latentsorceress/Veil/releases).

## Support

If this is useful, you can [buy me a coffee on Ko-fi](https://ko-fi.com/latentsorceress).
