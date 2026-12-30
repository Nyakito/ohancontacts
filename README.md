# OhanContacts

**Your phone's contacts, fast and calm.** Search by any name, number or email, jump through the alphabet on a dot-matrix scroller, and call, text or mail in one tap. It works on the contacts already on your phone, so nothing has to be imported. No internet.

<p align="center">
  <img src="docs/screenshots/list.png" width="23%" alt="Favourites and the A to Z list" />
  <img src="docs/screenshots/search.png" width="23%" alt="Search matching inside names and emails" />
  <img src="docs/screenshots/contact.png" width="23%" alt="A contact's page" />
  <img src="docs/screenshots/edit.png" width="23%" alt="Editing a contact" />
</p>

<sub>Screenshots use made-up people.</sub>

**Status: Phase 1 is out.** [Download the latest release](https://github.com/Nyakito/ohancontacts/releases/latest).

## How to use it

- **Search** finds any part of a name, the start of each word ("ot am" finds Amani Otieno), initials, numbers with or without the country code ("0733" finds +254 733…), and emails.
- **Drag the letters** on the right to jump through the list.
- On a contact's page, **star** adds them to Favourites, **hold a number** to copy it.
- If someone has several numbers, Call and Message ask which one.
- New contacts are saved where your phone saves new contacts (Settings → Contacts → default account).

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

- [ ] Find duplicates and merge them.
- [ ] Groups and labels.
- [ ] Import and export vCard (`.vcf`) files.
- [ ] Share a contact as a vCard or a QR code.
- [ ] Birthdays: a list of upcoming ones.

### Phase 3: closer to hand

- [ ] Home-screen widget with your favourites.
- [ ] App shortcuts: hold the icon to call a favourite.
- [ ] Birthday reminders on the day.
- [ ] Swipe a contact right to call, left to message.
- [ ] Back up all contacts to one file and restore them.

## Install

You need an Android phone running **Android 10 or newer**.

1. Download `OhanContacts-<version>.apk` from the [latest release](https://github.com/Nyakito/ohancontacts/releases/latest) on your phone.
2. Open it, allow installs from your browser or file manager when Android asks, and tap **Install**.
3. Open OhanContacts and tap **Allow access**.

## Privacy

OhanContacts has no internet permission. It reads and writes only your phone's own contacts database, and only after you allow it.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # search, sorting, number matching and vCard tests
./gradlew :app:installDebug     # to a phone connected by USB
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release.apk
```

Search, sorting, number matching and the edit form's checks live in `core/` as plain Kotlin with tests. `Repo.kt` talks to Android's contacts database; it follows a contact by its lookup key, because sync can change a contact's id right after you save it.

For screenshots, a debug build can show made-up people instead of yours:

```bash
adb shell am start -n com.ohansoftwares.ohancontacts/.MainActivity --ez demo true
```

## License

[GNU General Public License v3.0](LICENSE).
