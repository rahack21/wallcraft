# WallCraft — Android wallpaper app

Kotlin + Jetpack Compose + Material 3. Users browse a curated cloud gallery, preview
wallpapers full screen, set them on the home or lock screen, organize them into their own
categories, keep favorites, and keep using the app offline.

## Features → where they live

| Feature | Implementation |
|---|---|
| Curated cloud gallery | `data/remote/CatalogSource.kt` fetches a JSON catalog; `WallpaperRepository.refresh()` stores it in Room |
| Preview and set wallpaper | `ui/preview/PreviewScreen.kt`: pinch zoom, home and lock screen mock-ups, Home / Lock / Both via `util/WallpaperSetter.kt` |
| Gallery categories | Category filter chips (they come with the catalog) on every grid |
| User categories | **Categories** tab (`ui/categories`). Create, rename and delete them, and add wallpapers from the preview |
| Favorites | **Favorites** tab. A heart on every card and in the preview |
| Offline mode | Room is the source of truth, saved copies go in `filesDir/offline`, there's an offline banner, and *Settings → Offline mode* turns off network use for images |
| Offline caching | 512 MB Coil disk cache that ignores cache headers, thumbnails pre-cached after each sync, and favorites saved in full quality (optional) |
| Search | M3 `DockedSearchBar` searches title, tags, author and category, with tag and category suggestions. It works in the gallery, Favorites and each user category |
| Sharing to Instagram / WhatsApp | `util/ShareHelper.kt` uses a FileProvider and direct intents (`com.instagram.android`, `com.whatsapp`, `com.whatsapp.w4b`). The share sheet also offers "More apps" and *Save to gallery* (Pictures/WallCraft) |
| Dark mode | System / Light / Dark switch, plus Material You dynamic color on Android 12+ |
| Push notifications | `notifications/SyncWorker.kt` checks every 6 h and alerts you about new wallpapers (with an image). `PushService.kt` handles custom FCM pushes. Tapping either one opens that wallpaper |
| Responsive layout | Adaptive staggered grid (2 columns on phones, 5+ on tablets). A bottom bar on compact screens becomes a navigation rail at 600 dp and wider. Edge-to-edge |

## Build and run

1. Install **Android Studio** (Koala or newer). It comes with the JDK 17 that Gradle needs.
2. *File → Open* the `WallCraft` folder. Let Gradle sync. If Studio asks to create the Gradle wrapper, accept.
3. Run on a device or emulator (Android 8.0+, API 26).

### Build the APK on GitHub (no Android Studio needed)

1. Create a new repository on github.com.
2. Click *uploading an existing file* and drag in **everything inside** the `WallCraft` folder
   (`app`, `gradle`, `.github`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, …),
   not the `WallCraft` folder itself. Commit to `main`.
3. Open the **Actions** tab. The *Build APK* workflow (`.github/workflows/build-apk.yml`) starts
   automatically. You can also start it with *Run workflow*.
4. When it shows a green tick (about 5–10 minutes), open the run and download **WallCraft-debug-apk**
   under *Artifacts*. Unzip it to get `app-debug.apk`.
5. Copy the APK to your phone, allow *Install unknown apps* for your file manager, and install.

Out of the box the app uses the sample catalog in `app/src/main/assets/catalog.json`.
Its images come from picsum.photos. The titles and categories are placeholder data only.

## Use your own cloud gallery

Host a JSON file anywhere (Firebase Hosting, GitHub raw, S3, your own API) and set its URL in
`gradle.properties`:

```properties
wallcraft.catalogUrl=https://example.com/wallcraft/catalog.json
```

The schema is the same as the bundled file:

```json
{
  "categories": [{ "id": "nature", "name": "Nature" }],
  "wallpapers": [{
    "id": "unique-id", "title": "River Valley", "author": "Jane Doe",
    "category": "nature", "tags": ["river", "green"],
    "thumbUrl": "https://…/thumb.jpg", "fullUrl": "https://…/full.jpg",
    "width": 1440, "height": 2560, "addedAt": 1764547200000
  }]
}
```

When you add an entry with a new `id`, the next background sync posts a "New wallpapers" notification.

## Custom push notifications (Firebase Cloud Messaging)

1. Create a Firebase project, add an Android app with package `com.wallcraft.app`, and download
   `google-services.json` into `app/`. The build turns on the Google Services plugin
   only when that file is present.
2. The app subscribes to the topic `wallpaper_updates`. It unsubscribes when the user turns
   alerts off in Settings.
3. Send a **data** message, so the app always handles it and can deep-link:

```json
{
  "message": {
    "topic": "wallpaper_updates",
    "data": { "title": "Winter pack is live", "body": "12 new snowy wallpapers", "wallpaperId": "p1036" }
  }
}
```

The local WorkManager alerts work without Firebase.

## Notes

- **Instagram:** the app sends the image with `ACTION_SEND` straight to Instagram, and Instagram
  lets the user pick Feed, Story, Reels or Direct. Instagram's direct "add to Story" intent
  needs a registered Facebook App ID, so it isn't used.
- **Save to gallery** on Android 9 and below asks for storage permission. Android 10+ needs no permission.
- The database uses `fallbackToDestructiveMigration()`. Add real migrations before you ship a schema change.
- `minifyEnabled` is off. Test the ProGuard rules before you turn it on.
