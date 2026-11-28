# Social Graph

A private map of the people in your life: who they are, how you know them, and
how they are connected to each other.

Everything lives on the phone. The app has **no `INTERNET` permission**, so it
cannot send your notes anywhere — that is checked by looking at the merged
manifest, not just promised here.

Licensed GPL-3.0-or-later; see `LICENSE` at the root of the repository.

## Building

```sh
git clone https://github.com/hamzatadlaoui/social-graph.git
cd social-graph
./gradlew :app:assembleDebug        # the app
./gradlew :app:testDebugUnitTest    # the rules, off-device
```

Kotlin, Jetpack Compose, Room and Material 3. AGP 9 brings its own Kotlin
(2.2.10), so the Compose compiler and KSP in `gradle/libs.versions.toml` are
pinned to match it — that is the one version relationship worth knowing about
before upgrading anything.

## How it is put together

| Package   | What lives there                                                        |
|-----------|-------------------------------------------------------------------------|
| `model/`  | `FuzzyDate`, `RelationshipType` — plain Kotlin, no Android               |
| `graph/`  | ego networks, family trees, kinship, shortest paths — also plain Kotlin  |
| `data/`   | Room entities, DAOs, the repository, the photo store                    |
| `ui/`     | Compose screens: people, dossier, graph, family, files, settings         |
| `ui/theme/` | the palette, the type scale and the shapes — the whole look           |
| `export/` | the backup format, and sealing a backup with a password                 |
| `lock/`   | the optional app lock: when to lock, and asking the phone to unlock     |

`model/` and `graph/` know nothing about Android or Room, which is why every
interesting rule is covered by ordinary JVM tests — 183 of them, run with
`./gradlew :app:testDebugUnitTest`.

### Seven kinds of tie over sixteen stored ones

Adding a tie asks one of seven things - parent, child, sibling, partner,
friend, work, other - and, where it has more than one, a second choice under
it: married, together, engaged, ended or widowed for a partner; twins for a
sibling; friend, neighbour or acquaintance; colleague, employer or employee.
`TieCategory` in `model/` maps those onto the sixteen `RelationshipType`s the
database has always stored, so nothing stored changed. With genders known the
words come out as "father" or "wife" by themselves; picking Father or Mother
for someone whose gender is unset records it, and a gender already recorded is
never overwritten from that screen. Settings → Men and women lists everyone
still unset, one tap each.

### Relationships are stored both ways round

Recording "David is the parent of Alex" writes **two** rows sharing a `pairId`:
`PARENT_OF` from David, and `CHILD_OF` from Alex. Every question the app asks is
then a flat `WHERE fromId = ?`, and removing a tie is one delete by `pairId`.
`RelationshipEntity.inverse()` is the only place that knows this.

### Dates may be half known

`FuzzyDate` holds a year, optionally a month, optionally a day, and a flag for
"about". It is stored as one string: `1974-03-12`, `1974-03`, `1974`, `c.1974`,
or empty for unknown. The UI never asks for precision the user does not have.

### Ties nobody typed in

Recording that Firdaws is Hamza's parent and that Abi is Firdaws' parent says,
without anyone saying it twice, that Abi is Hamza's grandparent. `impliedKin`
in `graph/` works those out — siblings, grandparents, aunts and uncles, cousins,
nieces and nephews, in-laws — and a person's page lists them under **Follows
from what you have recorded**, saying which person each one runs through.

They are derived on the way to the screen rather than stored, so they cannot go
stale, and anything already recorded directly is never offered back as an
inference. The reasoning is deliberately narrow: only descent, siblinghood and
partnership carry weight, a friend of a friend is not a relation, and a parent's
partner is called exactly that rather than a step-parent, which is a thing for
people to call themselves rather than for a database to decide. Half-siblings
are only named as such when both parents of both children are known; with one
parent recorded there is no way to tell, so the gentler answer wins.

### Fathers, family names, and ibn

A person can be marked a man or a woman, or left unsaid, which is the
default; anyone left unsaid is read from their pronouns field if it says
"he", "she", "il", "elle", "هو" or "هي". The app only ever calls someone a
father when exactly one of their child's recorded parents is a man - it does
not conclude it from the other parent being a woman.

That is enough for three things. The family-name field offers the names
already used, most used first, with spellings that differ only by case or
accent counted as one; and the father's family name - or failing that each
parent's - as a chip to take in one tap. A child created from a father's
page starts out with his family name. And in Arabic, a name is followed by
its nasab read up the father's line: «حمزة بن أحمد بن محمد», `bint` for a
daughter. `paternalLine` and `formatNasab` in `graph/` are plain Kotlin and
stop at a loop as well as at the end of what is known.

A name can also be given in Arabic script - «حمزة», «التادلي» - and wherever
the app speaks Arabic that is what is shown, the nasab included; search finds
either spelling. Only what is shown changes: nothing saved goes through it, so
an Arabic page cannot write an Arabic name over a Latin one. A child created
from a father's page takes his Arabic family name along with his Latin one.

### Three languages

English, French and Arabic, Arabic right to left. French and Arabic agree
almost every word with someone's gender, so the tie picker and the worked-out
relations each have a man's, a woman's and a neutral form, the last used
whenever the gender is not known. Arabic also names which side a relation is
on - an uncle is عم on the father's side and خال on the mother's, a cousin
ابن العم or بنت الخالة - so an implied relation carries the gender of the parent
it comes down through (`parentLineOf`). In English and French those names
simply point back at the plain word.

Settings → Language picks one; from Android 13 that is the same setting as
the system's own per-app language. Counts are formatted with `%1$s`, not
`%1$d`, so Arabic does not switch to Arabic-Indic digits next to dates that
are always in Western ones.

### Laying out a family

Two rules, in order: a couple is one block, so partners are never split up by
someone else's family; and a set of children hangs under the middle of its
parents, both of them when both are known. The tree then frames itself to the
screen, because a family is drawn to be seen whole rather than dropped in at
full size with the grandparents off the right-hand edge.

## Files, and who is in them

A fourth tab holds documents: photographs, scanned letters, certificates,
recordings - any file at all. Each one is copied into the app's own storage
rather than pointed at, for the same reason photos are: a content URI's
permission can be withdrawn, and a document that vanishes from a dossier is
worse than the copy costing space.

Anyone can be tagged in a file. On a photograph you drag a box round a face and
give it a name, as many times as there are people in it; the region is stored as
fractions of the image rather than pixels, so it still means the same thing after
the picture is re-encoded at another size. Anything that is not an image is
tagged as a whole, which is the only sensible thing to say about a PDF. Either
way the tag reads from both ends: the file lists who is in it, and a person's
page grows an **Appears in** section.

No box is final. Tap one to open it again: drag inside it to move it, drag a
corner to resize it, and the change is written back as soon as you let go.
`CropBox` in `model/` holds that arithmetic - flipping a box dragged past its own
corner, stopping it at the edges of the picture, working out where a fitted image
actually landed inside the view - and being plain Kotlin, all of it is covered by
ordinary JVM tests rather than by poking at a phone.

Phone cameras usually store a portrait sideways with an EXIF tag saying which
way up it goes. Every decode in `data/Images.kt` honours that tag. Tags stay
stored against the file's own pixels, as they always were, and are turned to
match the upright picture in the view models (`CropBox.upright`/`stored`), so
nothing tagged before had to move. Cutting a face out reads only that region
of the file. A person's or an event's photo is copied in upright, at most
2048 pixels a side, without the camera's EXIF, and a person's is then framed:
a square dragged onto the face, rather than whatever the middle of the
picture happened to be. The square starts on the face before anyone touches
it: round the tag, when the photo is a tagged one from Files, or else wherever
Android's own `FaceDetector` finds the biggest face (`data/FaceFinder.kt`, on
the phone, no library).

Photos can also be taken on the spot, for a person or an event
(`ui/Camera.kt`). The phone's own camera app writes the shot into one file in
the app's cache, handed to it through the FileProvider; the app itself never
asks for the camera permission. The shot then goes through exactly what a
gallery pick does.

No picture is drawn taller than a share of the window (`ui/FittedPicture.kt`):
a tall one - a portrait, a phone screenshot - is drawn narrower instead, so the
framing dialog's buttons and a file's tags underneath always stay in reach.

A rectangle under two per cent of the picture each way is refused, because a stray
tap on a photograph should not silently become a tag. Deleting a file, or a
person, takes their tags with it.

An event's photos are files like any other: adding one to an event files it
on the shelf, tapping it opens it for tagging, and tagging someone in it
marks them present at the event - never the reverse, since being in the room
does not depend on being in the picture. Taking a photo off an event leaves it
in Files. Event photos from before this were moved across by
`EventPhotoFiling`, which copies each file in, points the event at the copy,
and only then deletes the original, so a crash part-way leaves a spare copy
rather than a missing photo.

## Suggestions from the phone's contacts

The contacts button on People lists who in the phone's contacts is not in the
app yet, to add in a tap or set aside for good. Access to the contacts
(`READ_CONTACTS`) is asked for on that screen only, after saying what is read:
names, nickname, birthday, address, job, note and photo. Phone numbers and
emails are never read, and nothing is written back to the contacts.

Someone counts as already here when their name, their Arabic-script name or
their nickname has the same words as the contact's, case, accents and word
order aside (`model/ContactSuggestions.kt`). Contacts set aside or already
added are remembered by the contacts app's lookup key, which survives a
contact being renamed. A birthday saved with no year cannot be kept, since a
day and month alone are not a date this app holds.

## The Calendar, and the timeline

The Calendar tab holds the year ahead, a month at a time, and every event
under it. A date goes on it once its day and month are known:

- a birthday, with the age turned, and for someone who has died the day they
  died instead;
- the day a tie began - a wedding, an engagement, a friendship - set from the
  menu at the end of the tie on a person's page, unless the tie has ended;
- an event marked "Every year", and an event still to come;
- a person's own dates ("First met", "Graduated"), added under Personal info,
  each either yearly or once.

The count of years is left out when the year was only "about": "turns 40" on a
guessed year is a guess presented as a fact. Someone born on 29 February has
the 28th in other years. `Occasions` works all of this out, in plain Kotlin;
`OccasionText` puts it into words for the Calendar and the notification alike.
The timeline (from the Calendar, or from a person's page for their life alone)
is built from what is already dated - births, deaths, events, the start and end
of a tie - so there is nothing extra to keep in step. The day arithmetic is
checked against `java.time` for every day from 1600 to 2400.

Settings → Reminders, off unless turned on, posts a notification on the
morning of each date on the Calendar (`reminders/`). There is no library behind it: one
alarm a day, set with a half-hour window from nine so it needs no exact-alarm
permission, and set again each time it goes off - on the calendar, so it is
still nine on the clock the morning the clocks change. A restart or an update
forgets every alarm, so `BirthdayReceiver` sets it again then, and posts the
day's reminder if nine has already passed; it is never posted twice in a day.
On the lock screen the notification only says how many dates there are,
not whose. It asks for two permissions, both used only once reminders are on:
`POST_NOTIFICATIONS`, which Android 13 and later ask the user about at that
moment, and `RECEIVE_BOOT_COMPLETED`. `ReminderSchedule` holds the timing and
is tested on its own.

## Locking the app

Settings → App lock, off unless turned on, asks for the phone's own
fingerprint, face or screen lock to open the app: BiometricPrompt from
Android 10, the system's "confirm your screen lock" screen before it, and no
library either way. There is no PIN of the app's own to forget or to store.
The lock comes back after the app has been away for a chosen time (at once,
1, 5 or 15 minutes), and turning it on or off asks first. While it is on, the
app's pages are kept out of the recent-apps preview - before Android 13 the
only way to do that is `FLAG_SECURE`, which blocks screenshots of the app too.

The lock is drawn over the app rather than in its place, so a photo being
picked in another app still arrives and the page is as it was once it opens;
underneath, the app is hidden from TalkBack too. `LockRule` holds the timing
and only counts an absence that began after the last unlock, so coming back
from the phone's own PIN screen can never lock the app again on the spot.

The lock keeps out someone holding an unlocked phone; it does not encrypt the
database, which already lives in the app's private storage, encrypted by
Android and closed to other apps. What does leave that storage is a backup,
which is why a backup can be sealed with a password.

## The look

The network is drawn as a board of faces: each node is the person's photograph,
framed in cyan, amber for whoever the view is centred on, with their initials
standing in where there is no photograph yet. `rememberPortraits` decodes each
file once at the size a node is actually drawn, so a large network does not pull
camera-resolution bitmaps into memory to fill a screen of small squares.

Cold and clinical, after *Orwell: Keeping an Eye On You* — a blue-slate ground,
one cyan that carries everything selectable, amber held back for things wanting
attention, square corners, and condensed headings over a monospace body. Names
and half-known dates read as records rather than prose, which is the point.

`ui/theme/Color.kt` is the entire palette; no screen names a colour of its own.
Dynamic colour (Material You) is off by default in `SocialGraphTheme` — it would
replace the scheme wholesale on Android 12 and up — but remains available as a
parameter.

The two bundled font families are the only third-party assets in the repository;
see `THIRD-PARTY.md` for their provenance and licence.

## Family trees (GEDCOM)

Settings can also write the family as a GEDCOM 5.5.1 file (`.ged`), the format
Gramps, Geneanet, MyHeritage, FamilySearch and every other family-tree program
read and write, and read one of theirs in (`GedcomWriter`, `GedcomReader` and
`GedcomImporter` in `export/`).

GEDCOM has families rather than ties: a couple and their children. Parents who
share children become one family, a couple without children a family of two, and
a parent alone a family of one. Marriage, engagement and divorce become the
family's `MARR`, `ENGA` and `DIV`, with their dates. Siblings are siblings by
sharing a family; two whose parents nobody has recorded get a family of their
own with no parents in it. Twins, and any other tie between two people who are
both in the tree, go in as associations (`ASSO`, with words such as `Friend`
or `Coworker`).

Only people with at least one family tie are written: friends and coworkers do
not belong on a genealogy site. Each person carries the app's id
(`REFN … TYPE SocialGraph`), and a name in Arabic script goes in as a second
`NAME`.

Reading a file in only adds:

- **The people.** Someone already here is matched and left exactly as they are:
  by that id, by a `_UID` another program gave them, or by the same name *and*
  birth date (a name alone is not enough, since families repeat names). So
  reading the same file twice adds nobody twice.
- **The ties not recorded yet.** These include ties between two people who were
  both here already.

The reader takes the files other programs write:
- **Character sets:** UTF-8, UTF-16, the Windows code page and ANSEL.
- **Dates:** `ABT`, `BEF`, `BET … AND …` and Julian dates, kept approximate.
- **Notes:** pointers to notes, and long text split over `CONC`/`CONT` lines.
- **Fallbacks:** a christening date stands in, approximately, for a missing birth.

## The backup format

`Settings → Export a backup` writes a zip:

```
social-graph-2026-09-01.zip
├── backup.json
├── photos/
│   ├── 2b1e….jpg
│   └── …
└── documents/
    ├── a73f….png
    └── …
```

Documents are included rather than merely listed: a backup that restores to a set
of entries with no files behind them is not a backup. `backup.json` is plain,
documented JSON so it outlives any one build of the app:

```json
{
  "version": 2,
  "people": [
    {
      "id": "…", "displayName": "Claire", "lastName": "Martin",
      "nickname": "Clo", "photo": "2b1e….jpg", "notes": "Met at university.",
      "birth": "c.1982", "death": "", "pronouns": "she/her",
      "isMe": false, "isFavourite": true,
      "createdAt": 1700000000000, "updatedAt": 1700000001000
    }
  ],
  "relationships": [
    {
      "id": "…", "pairId": "…", "fromId": "…", "toId": "…",
      "type": "PARTNER_OF", "customLabel": "",
      "start": "2004-06", "end": "", "notes": "", "certainty": "SURE"
    }
  ]
}
```

Both directions of each tie appear, sharing their `pairId`. Restoring matches on
`id`, so restoring the same file twice leaves one copy rather than two, and a row
that cannot be read is skipped rather than failing the whole restore. Each photo
and document is streamed from the zip straight to disk, never read into memory
whole, so a backup holding a video restores on a phone with less memory free than
the video is big. A file cut off part-way leaves the copy already there untouched
(`streamToFile`).

Version 2 added `documents` and `documentTags`, version 3 `facts`, version 4
`events`, `eventAttendees` and `eventPhotos`, and version 5 a person's
`gender` (`"MAN"`, `"WOMAN"` or empty) and an event's `kind` (`"WEDDING"`,
`"TRIP"`, … or empty), and version 6 a person's `arabicName` and
`arabicLastName` and an event photo's `documentId`, which replaces its
`fileName`, and version 7 `personDates` (`personId`, `label`, `date`,
`yearly`) and an event's `yearly`. A version 1 file simply has
neither and still restores, which is why every reader is written to find nothing
rather than to fail.

### Sealed backups

Given a password, the export is written as `social-graph-….sgbackup` instead:
the same zip, sealed by `SealedBackup` in `export/`.

```
"SGSEALED" · version 1 · PBKDF2 iterations · salt (16) · nonce prefix (7) · check (16)
segment 0 · segment 1 · … · last segment        each: AES-256-GCM, 64 KiB + 16-byte tag
```

The zip is cut into 64 KiB segments, each sealed with AES-256-GCM, so a backup
of any size is written and read in a fixed amount of memory and nothing is
used before the segment it came from has been checked. Each nonce carries the
segment's number and whether it is the last (the STREAM construction, as in
Tink and age), so segments cannot be reordered, dropped or cut short without
the file refusing to open, and every segment is authenticated together with
the header. The key is PBKDF2-HMAC-SHA256 of the NFC-normalised UTF-8
password at 600,000 iterations, written out rather than taken from
`SecretKeyFactory`, whose Android implementations have differed over how a
non-ASCII password becomes bytes - an Arabic password has to open the file on
any phone. A check value drawn from the same key tells a wrong password from
a damaged file before anything is read. Nothing can recover a forgotten
password; that is what it is for.
