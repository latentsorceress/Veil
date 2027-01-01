# Changelog

## 1.6.6

- Settings shows the app version under the title.

## 1.6.3

- One login: the Messenger tab now opens facebook.com/messages, which uses the same login as the Facebook tab. messenger.com had a separate one, and Meta is retiring it. Facebook may ask for your chat PIN once to restore encrypted chats.
- Notifications: the Messenger check uses that same login instead of finding itself signed out.
- Notifications: pages asked for in desktop form no longer give themselves away as a phone, which could get the mobile page that has nothing to read.
- Notifications: "Check now" always posts a notification with the result, and says so if Android's own settings block Veil's notifications. Settings > Diagnostics shows what the last check found on each page.
- Notifications: an item no longer counts as new again when its age changes from "59m" to "1h".
- After "Log out & clear all data", the Messenger tab no longer stays blank.

## 1.6.2

- Notifications: turning them on crashed the app, because Android needs one more permission (network state) to schedule the background check. Fixed.
- Notifications: Facebook is now read from its desktop notifications page; the mobile page has no links to read. The first check tells you how many unread items are waiting, and an item is no longer announced again once it has been read.
- Light mode: removed the colour inversion and the script that forced the page's theme class; they gave a grey page and wrong emoji colours. Facebook and Messenger are asked for the app's light or dark scheme by the browser itself. If your Facebook account has its own Dark mode setting switched on, that wins.
- Settings > Diagnostics shows the scheme each site was asked for and what it returned.

## 1.6.0

- Redesigned bottom bar: an icon above each label, a tinted pill behind the current tab (blue for Facebook, purple for Messenger), a divider line and a press ripple. It grows with the system font size so nothing is cut off.
- The Appearance setting now works when it differs from the phone's own light or dark mode, and the Settings screen updates as soon as you pick an option.
- Facebook and Messenger are now told which colour scheme to use, in every Appearance mode including "Follow system". Reload the page after changing it.
- If the site still comes up dark when the app is light, the page's colours are inverted as a fallback, with pictures and videos kept as they were. This stops by itself if the site goes light.

## 1.5.2

- Long-pressing a button (such as the reaction button for a different reaction) is left to the page; the save prompt only appears on pictures.

## 1.5.1

- Tap a picture to see only the picture, full width with pinch zoom, instead of the viewer with the post on top (Settings → Pictures; on by default). Reels, videos and links to other sites behave as before.
- Long-press a picture to be asked whether to save it to Pictures/Veil. The picture is found even when an overlay covers it.

## 1.4.0

- Notifications settings are back: on/off, check interval, include Messenger, last-check status and a "Check now" button.
- Internal cleanup: shared WebView setup, scripts moved to assets, typed settings, unit tests for the link and tracker rules.
