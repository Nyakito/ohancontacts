# OhanContacts

**Your phone's contacts, fast and calm.** Search by any name, number or email, jump through the alphabet on a dot-matrix scroller, and call, text or mail in one tap. Keep the list tidy with duplicate merging, groups, birthdays and vCard files, and hand a contact over as a QR code. It works on the contacts already on your phone, so nothing has to be imported. No internet.

<p align="center">
  <a href="https://github.com/Nyakito/ohancontacts/releases/latest/download/OhanContacts.apk"><b>Download OhanContacts (APK)</b></a> · <a href="https://github.com/Nyakito/ohancontacts/releases/latest">What's new</a>
</p>

<p align="center">
  <img src="docs/screenshots/list.png" width="23%" alt="Favourites and the A to Z list" />
  <img src="docs/screenshots/search.png" width="23%" alt="Search matching inside names and emails" />
  <img src="docs/screenshots/contact.png" width="23%" alt="A contact's page" />
  <img src="docs/screenshots/edit.png" width="23%" alt="Editing a contact" />
</p>
<p align="center">
  <img src="docs/screenshots/birthdays.png" width="23%" alt="Upcoming birthdays" />
  <img src="docs/screenshots/duplicates.png" width="23%" alt="Duplicates ready to merge" />
  <img src="docs/screenshots/share.png" width="23%" alt="A contact as a QR code" />
  <img src="docs/screenshots/swipe.png" width="23%" alt="Swiping a contact right to call" />
</p>
<p align="center">
  <img src="docs/screenshots/widget.png" width="23%" alt="The favourites widget" />
  <img src="docs/screenshots/reminders.png" width="23%" alt="Birthday reminders, backup and restore" />
  <img src="docs/screenshots/sources.png" width="23%" alt="Choosing which accounts' contacts to show" />
</p>

<sub>Screenshots use made-up people.</sub>

**Status: all three phases are out.** [Download the latest release](https://github.com/Nyakito/ohancontacts/releases/latest).

## How to use it

- **Search** finds any part of a name, the start of each word ("ot am" finds Amani Otieno), initials, numbers with or without the country code ("0733" finds +254 733…), and emails.
- **Drag the letters** on the right to jump through the list.
- On a contact's page, **star** adds them to Favourites, **hold a number** to copy it.
- **Photos:** in the edit panel, tap the circle or **Add a photo** to pick one from your gallery. It's cropped to a square and saved with the contact, so your dialer and other apps show it too. **Remove photo** takes it away.
- **What each number is:** under every number in the edit panel, pick Mobile, WhatsApp, Work, Office, Home or Other, or **Custom** to write your own (like "Safaricom"). A second number starts as Work, so two numbers are told apart from the start.
- If someone has several numbers, Call and Message ask which one. WhatsApp goes straight to the number labelled WhatsApp, and that number gets a WhatsApp button on their page.
- New contacts are saved where your phone saves new contacts (Settings → Contacts → default account).
- **Groups:** tap a chip under the search bar to show one group. On a contact's page, **Groups** adds or removes them. Make a new group from the **⋯** menu.
- **Swipe a contact right to call, left to message.** The icon behind fills in when you've gone far enough; let go short of it and nothing happens. Calls open your dialer, so nothing dials by itself.
- **Hold the app icon** to call one of your first four favourites.
- **Widget:** long-press your home screen and add OhanContacts' Favourites. Tap a face to dial them.
- **⋯ menu:** upcoming birthdays, duplicates, a new group, backup and restore, and **Settings**: pick the app's name (OhanContacts, Contacts, People or Phonebook), choose whose contacts to show, and turn birthday reminders on or off.
- **Contacts to show** (in Settings) lists every account your contacts come from, such as Google, WhatsApp, Telegram or the phone itself, with how many people each holds. Turn one off to leave its people out of the list, favourites and search. Someone saved in two accounts stays while either is on, and nothing is deleted.
- **Birthday reminders** put a note on your phone at 9:00 on the day, with Call and Message buttons. On HyperOS, turn on **Autostart** for OhanContacts so the note can arrive; Settings shows a card with a shortcut when it's off. If GeminiDate reminds you of birthdays too, keep only one of them on.
- **Duplicates** are people with the same number (with or without the country code), email or name. **Merge** links them into one contact, the way Android does, and nothing is deleted. **Not the same** hides a pair for good.
- **Back up** saves everyone, or the group you're looking at, as one dated `.vcf` file any phone can read. It keeps favourites and groups too, which other apps ignore and OhanContacts puts back. Phones without a file picker get it in Downloads.
- **Restore or import** a `.vcf` from the ⋯ menu, or open one from your files app, a chat or an email. OhanContacts asks first, skips people who are already on the phone, and puts favourites and groups back. Google Contacts exports work too.
- **Share** on a contact's page shows a QR code any phone camera can scan, or sends a `.vcf` through any app.

## Roadmap

Each phase ships as its own release, and each item is ticked off as it lands.

### Phase 1: find and reach people

- [x] All contacts from every account on the phone, sorted A to Z.
- [x] Instant search across names, numbers (with or without the country code) and emails.
- [x] Dot-matrix alphabet scroller: drag to jump to a letter.
- [x] Contact page: call, message, email and WhatsApp (when it's installed) in one tap. Calls open your dialer, so OhanContacts never dials by itself.
- [x] Favourites at the top.
- [x] Add, edit and delete contacts in in-app panels.
- [x] Monogram avatars when a contact has no photo.

### Phase 2: keep them tidy

- [x] Find duplicates and merge them.
- [x] Groups and labels.
- [x] Import and export vCard (`.vcf`) files.
- [x] Share a contact as a vCard or a QR code.
- [x] Birthdays: a list of upcoming ones.

### Phase 3: closer to hand

- [x] Home-screen widget with your favourites.
- [x] App shortcuts: hold the icon to call a favourite.
- [x] Birthday reminders on the day.
- [x] Swipe a contact right to call, left to message.
- [x] Back up all contacts to one file and restore them.

### Since then

- [x] Contact photos: add, change or remove one in the edit panel.
- [x] A label for every number: Mobile, WhatsApp, Work, Office, Home, Other, or your own words.
- [x] The family's new look: the list in rounded cards a letter at a time, sentence-case headings, and red for what you chose.

## Install

You need an Android phone running **Android 10 or newer**.

1. On your phone, tap **[Download OhanContacts.apk](https://github.com/Nyakito/ohancontacts/releases/latest/download/OhanContacts.apk)**. It's always the newest version.
2. Open it, allow installs from your browser or file manager when Android asks, and tap **Install**.
3. Open OhanContacts and tap **Allow access**.

## Privacy

OhanContacts has no internet permission. It reads and writes only your phone's own contacts database, and only after you allow it. Files leave the app only when you back up or share them. The widget and icon shortcuts show your favourites' names and faces on your home screen; remove them if others use your phone.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # search, birthdays, vCard, duplicates and form tests
./gradlew :app:installDebug     # to a phone connected by USB
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release.apk
```

Search, sorting, number matching, birthdays, vCard reading and writing, duplicate finding and the edit form's checks live in `core/` as plain Kotlin with tests. `Repo.kt` talks to Android's contacts database; it follows a contact by its lookup key, because sync can change a contact's id right after you save it.

For screenshots, a debug build can show made-up people instead of yours:

```bash
adb shell am start -n com.ohansoftwares.ohancontacts/.MainActivity --ez demo true
adb shell am start -n com.ohansoftwares.ohancontacts/.MainActivity --ez widget true                  # the widget
adb shell am start -n com.ohansoftwares.ohancontacts/.MainActivity --ez demo true --ez remind true   # today's birthday notes
```

## License

[GNU General Public License v3.0](LICENSE).
