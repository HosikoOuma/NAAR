# Tags and backups

MediaStore supplies the available gallery. `naar-tags.db` supplies user data. Losing
access to a collection must never delete database records. No operation requests
all-files access. All database work, JSON processing and catalogue indexing run on
worker dispatchers.

## Database versioning

The first Room schema is version 1, exported to `app/schemas` by the Room Gradle
plugin and KSP2. Commit every subsequent schema. A database version increase must
include an explicit Room migration and an instrumentation test using the exported
old schema. There is deliberately no destructive migration fallback.

Tags have independent UUIDs, case-sensitive unique names and a display order.
References have independent UUIDs and retain their original backup path, including
when unavailable. Assignments use `(mediaId, tagId)` as their primary key and
restrict deletion of referenced user data.

## Matching

The legacy primary-storage prefix `/storage/emulated/0/` maps to
`external_primary`. The rest becomes a relative folder (with its trailing slash,
or the empty root folder) and a case-sensitive display name. Only a unique full
location matches. Filename candidates are diagnostic information only.

Each successful catalogue read builds a location/identity index once. We can
follow a rename or move if the volume, media type, MediaStore database version,
row ID, generation of creation and known size still agree. A recycled row ID or
rebuilt MediaStore is insufficient evidence. Such references remain unresolved;
their assignments are retained. File hashes are optional metadata reserved for
future explicit reconciliation; the gallery does not hash every file.

The UI initially supports one selected tag filter. Multi-tag filtering has no
implicit semantics and requires an explicit product decision before adding it.

## Delivery stages

1. Room, exported schema, media identity metadata and matching tests.
2. Create tags, assign/unassign in the viewer and filter photos by one tag.
3. SAF document selection, read-only analysis, atomic additive legacy import.
4. Versioned SAF export, restore and synthetic round-trip checks.

The private backup must stay outside the repository, APK and test resources. Only
synthetic inputs may be used in automated tests. Before importing a real backup,
rerun the analysis against the phone's current accessible MediaStore; previously
reported counts are not acceptance criteria for a later catalogue.
