# NAAR

NAAR is a small Android photo and video gallery built with Jetpack Compose and Material 3 Expressive.

- Application ID: `cum.nkds.naar`
- Minimum Android version: Android 12 (API 31)
- UI: Jetpack Compose with dynamic colors on Android 12 and newer
- Architecture: MVVM, StateFlow, and Compose Navigation
- Language: English

The gallery shows on-device photos and videos together, including video thumbnails and durations, and groups them into albums. Media in the gallery and inside albums uses a masonry grid: adaptive columns with thumbnail heights based on each file's aspect ratio, capped for very tall or wide images. The scrollbar appears over the grid while scrolling and fades out after a short pause, without reserving space or intercepting touches when hidden. Drag the scrollbar or tap its track while it is visible to move quickly through the gallery and albums.

The swipeable viewer shows the media name at the top and supports pinch and double-tap zoom, panning, and sharing. Tap a photo or video once to hide the viewer controls and system bars; tap again to bring them back. Videos play with Media3, a wavy seek indicator, and grouped play/pause, repeat, and mute controls. Playback pauses when the app leaves the foreground or the viewer changes pages.

The viewer's **Media information** (ⓘ) button opens selectable file details: name, MIME type, size, original resolution, dates, folder and storage, plus available camera/EXIF or video metadata. Details are read on demand without changing the file. Missing metadata is omitted; inaccessible files retain their catalogue information.

GIFs animate in the current viewer page and pause while the app is in the background or the information dialog is open. The grid marks GIFs and uses still posters, as do adjacent viewer pages. Animated WebP and HEIF use the same Android image decoder.

On Android 14 and newer, the image viewer preserves Ultra HDR gain maps and enables the window's HDR mode only for a decoded HDR image. Wide color images use wide color mode. The previous window mode is restored when leaving the viewer. Videos use Media3 with a `SurfaceView` for HDR output. Actual HDR brightness and supported video profiles depend on the display, Android version and hardware decoder; older devices display the SDR base of Ultra HDR photos. No SDR files are converted to HDR.

The current photo is redrawn when the window's color mode or the display's HDR headroom changes, including on its first uncached load. Entering HDR does not wait for the viewer's navigation transition to finish, and never requires paging away and back.

Use **Tags** to create or delete tags, assign them in the viewer, and filter the gallery. Deleting a tag removes its assignments after confirmation. **Trash** shows deleted media in the gallery grid; open an item to restore it or permanently delete it. Android asks for confirmation before changing media. **Database backups** saves all tags, media references and assignments to a versioned JSON document through the system file picker. The same screen analyzes and imports these backups or older tag JSON files, merging them with current data. Photo and video files are not included. See [tags and backups](docs/tags-and-backups.md) for details.

Open this folder in Android Studio to build and run the app.

## Layout and system bars

Keep the root `NavHost` at the full window size. `BrowseScaffold` owns system insets and the bottom navigation for gallery and album destinations, reserving system bar space even while the bars are hidden. Browsing screens must not add their own system bar padding. The viewer draws across the full window and manages system bar visibility only while it is the current destination, restoring the bars as soon as navigation leaves it. Keep these responsibilities in place when adding screens so transitions do not resize the outgoing or incoming content.
