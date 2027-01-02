# OhanContacts

**Your phone's contacts, fast and calm.** It works on the contacts already on your phone, in every account, so there's nothing to import. No internet.

<p align="center">
  <a href="https://github.com/Nyakito/ohancontacts/releases/latest/download/OhanContacts.apk"><b>Download OhanContacts (APK)</b></a> · <a href="https://github.com/Nyakito/ohancontacts/releases/latest">What's new</a>
</p>

<p align="center">
  <img src="docs/screenshots/list.png" width="30%" alt="Favourites and the A to Z list" />
  <img src="docs/screenshots/contact.png" width="30%" alt="A contact's page with a photo and labelled numbers" />
  <img src="docs/screenshots/edit.png" width="30%" alt="Editing a contact: photo and a label for each number" />
</p>
<p align="center">
  <img src="docs/screenshots/swipe.png" width="30%" alt="Swiping a contact right to call" />
  <img src="docs/screenshots/birthdays.png" width="30%" alt="Upcoming birthdays" />
  <img src="docs/screenshots/duplicates.png" width="30%" alt="Duplicates ready to merge" />
</p>

<sub>Screenshots use made-up people.</sub>

## What it does

- **Search** any part of a name, initials, a number with or without the country code, or an email.
- **Call, message, email or WhatsApp** in one tap. Swipe a contact right to call, left to message. Calls open your dialer, so nothing dials by itself.
- **Photos:** add, change or remove a contact's photo in the edit panel. It's saved with the contact, so your dialer shows it too.
- **A label for every number:** Mobile, WhatsApp, Work, Office, Home, Other, or your own words. WhatsApp opens the number labelled WhatsApp.
- **Keep it tidy:** merge duplicates (nothing is deleted), sort people into groups, and see upcoming birthdays with an optional reminder on the day.
- **Back up and share:** save everyone to one `.vcf` file and restore it later, or share one contact as a QR code.
- **Contacts to show** (⋯ → Settings) hides a whole account, such as WhatsApp, from the list without deleting anyone.

- **Choose where new contacts go:** any of your Google accounts, or the phone only. Pick one in Settings → Save new contacts to, or per contact in the new-contact panel. Android's own sync backs up a Google contact and puts it on your other devices; each contact's page says which accounts hold it.

Android refuses contacts kept only on the phone while the phone's default account is a cloud one; the app says so and links to the setting.

## Install

Android 10 or newer. Tap **[Download OhanContacts.apk](https://github.com/Nyakito/ohancontacts/releases/latest/download/OhanContacts.apk)** on your phone, install it, open it and tap **Allow access**.

## Privacy

No internet permission. OhanContacts reads and writes only your phone's contacts, after you allow it. Files leave the app only when you back up or share them. Photos come from the system photo picker, which shares only the photo you choose.

## Build

JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # search, labels, birthdays, vCard and duplicate tests
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release.apk
```

A debug build shows made-up people for screenshots: `adb shell am start -n com.ohansoftwares.ohancontacts/.MainActivity --ez demo true`.

## License

[GNU General Public License v3.0](LICENSE).
