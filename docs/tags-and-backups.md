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

The tag manager and viewer expose a delete action with confirmation. Deleting a
tag removes its assignments first and then the tag in one Room transaction.
Other tags and all media references remain intact. Deleting the selected gallery
tag returns the gallery to **All media** without rescanning MediaStore.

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
future explicit reconciliation; the gallery does not hash every file. A random
installation namespace accompanies stored MediaStore versions and lives in
`noBackupFilesDir`. Exported row IDs therefore cannot be mistaken for IDs on a
different device. A restored backup is matched by its full volume/folder/name;
an ID can only help with moves on the same installation.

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

Tag management and backups are available from Gallery → **Settings**. Import uses the
system document picker; analysis does not write to Room. Press **Import** only
after reviewing the fresh match counts. MediaStore permissions are not expanded
for backup access: without them, analysis reports no accessible media and keeps
all references unmatched.

The exported JSON uses `schemaVersion: 1` and contains ordered tags, every media
reference (including its source path and any known location/MediaStore identity),
and all assignments. Restoring into an empty database preserves those fields;
restoring over existing data merges assignments rather than replacing them.

**Create database backup** opens the system document creation dialog with a dated
JSON filename. The export reads all three tables in one transaction, serializes
into a private temporary file, validates it with the importer, then writes it to
the chosen document. This is a complete logical database backup; it does not
include the photo/video files from MediaStore. Import supports both this format
and the older `allTags`/`tagsMap` JSON. Both formats use the same analysis and
transactional merge. Importing never removes current data. Cancellation or a
failed write leaves Room unchanged; a partial created document is deleted where
the document provider supports deletion. Parsing is limited to 32 MiB of text,
and export checks that limit before writing the destination.

The test suite includes case-sensitive/unused tags, same-name files in different
folders, invalid JSON, repeated import, cancellation rollback, permission loss,
tag deletion and selected-filter reset, full database document export/restore,
failed export and a synthetic 15,809-reference / 61,837-media import. Test
databases and backup documents contain synthetic data only.

# Trash

The **Trash** navigation tab lists the device photos and videos that Android currently marks as trashed, using the same grid as the gallery. Move a photo or video to the trash from its viewer. Open an item in the trash to restore it or request its permanent deletion. Permanent deletion requires in-app confirmation; Android displays its own confirmation before changes to media are applied. Media that is no longer accessible is removed from the list on the next refresh.

After a confirmed move to the trash, restoration, or permanent deletion, the viewer advances to the next item in its original collection. If there is no next item, it shows the previous one; if no items remain, it returns to the list. Cancelling the request keeps the current item open.

The trash is managed by Android's MediaStore, not copied into NAAR's database. Android and the device's gallery may permanently remove trashed items according to the device's retention policy. Grant NAAR access to the relevant photos or videos for them to appear.
