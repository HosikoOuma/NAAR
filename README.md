# NAAR

NAAR is a small Android photo and video gallery built with Jetpack Compose and Material 3 Expressive.

- Application ID: `cum.nkds.naar`
- Minimum Android version: Android 12 (API 31)
- UI: Jetpack Compose with dynamic colors on Android 12 and newer
- Architecture: MVVM, StateFlow, and Compose Navigation
- Language: English

The gallery shows on-device photos and videos together, including video thumbnails and durations, and groups them into albums. The scrollbar appears over the grid while scrolling and fades out after a short pause, without reserving space or intercepting touches when hidden. Drag the scrollbar or tap its track while it is visible to move quickly through the gallery and albums.

The swipeable viewer shows the media name at the top and supports pinch and double-tap zoom, panning, and sharing. Tap a photo or video once to hide the viewer controls and system bars; tap again to bring them back. Videos play with Media3, a wavy seek indicator, and grouped play/pause, repeat, and mute controls. Playback pauses when the app leaves the foreground or the viewer changes pages.

Use **Tags** to create or delete tags, assign them in the viewer, and filter the gallery. Deleting a tag removes its assignments after confirmation. **Trash** shows deleted media in the gallery grid; open an item to restore it or permanently delete it. Android asks for confirmation before changing media. **Database backups** saves all tags, media references and assignments to a versioned JSON document through the system file picker. The same screen analyzes and imports these backups or older tag JSON files, merging them with current data. Photo and video files are not included. See [tags and backups](docs/tags-and-backups.md) for details.

Open this folder in Android Studio to build and run the app.

## Layout and system bars

Keep the root `NavHost` at the full window size. `BrowseScaffold` owns system insets and the bottom navigation for gallery and album destinations, reserving system bar space even while the bars are hidden. Browsing screens must not add their own system bar padding. The viewer draws across the full window and manages system bar visibility only while it is the current destination, restoring the bars as soon as navigation leaves it. Keep these responsibilities in place when adding screens so transitions do not resize the outgoing or incoming content.
