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
| `export/` | the backup format                                                       |

`model/` and `graph/` know nothing about Android or Room, which is why every
interesting rule is covered by ordinary JVM tests — 133 of them, run with
`./gradlew :app:testDebugUnitTest`.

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
picture happened to be.

A rectangle under two per cent of the picture each way is refused, because a stray
tap on a photograph should not silently become a tag. Deleting a file, or a
person, takes their tags with it.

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
that cannot be read is skipped rather than failing the whole restore.

Version 2 added `documents` and `documentTags`, version 3 `facts`, version 4
`events`, `eventAttendees` and `eventPhotos`, and version 5 a person's
`gender` (`"MAN"`, `"WOMAN"` or empty) and an event's `kind` (`"WEDDING"`,
`"TRIP"`, … or empty). A version 1 file simply has
neither and still restores, which is why every reader is written to find nothing
rather than to fail.
