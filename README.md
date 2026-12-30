# OhanContacts

**Your phone's contacts, fast and calm.** Search by any name, number or email, jump through the alphabet on a dot-matrix scroller, and call, text or mail in one tap. It works on the contacts already on your phone, so nothing has to be imported. No internet.

> **Status: planning.** The roadmap below is the plan. Screenshots and the first download come with Phase 1.

## Roadmap

Each phase ships as its own release, and each item is ticked off as it lands.

### Phase 1: find and reach people

- [ ] All contacts from every account on the phone, sorted A to Z.
- [ ] Instant search across names, numbers (with or without the country code) and emails.
- [ ] Dot-matrix alphabet scroller: drag to jump to a letter.
- [ ] Contact page: call, message, email and WhatsApp in one tap. Calls open your dialer, so OhanContacts never dials by itself.
- [ ] Favourites at the top.
- [ ] Add, edit and delete contacts in in-app panels.
- [ ] Monogram avatars when a contact has no photo.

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

## Privacy

OhanContacts has no internet permission. It reads and writes only your phone's own contacts database, and only after you allow it.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # search, sorting, number matching and vCard tests
./gradlew :app:installDebug     # to a phone connected by USB
```

## License

[GNU General Public License v3.0](LICENSE).
