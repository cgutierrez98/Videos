---
goal: Build an Android app that browses and plays videos stored on the device
version: 1.0
date_created: 2026-11-02
last_updated: 2026-11-02
owner: Project maintainers
status: 'In progress'
tags: [feature, android, video]
---

# Introduction

![Status: In progress](https://img.shields.io/badge/status-In%20progress-yellow)

Implement a native Android MVP in the existing `Videos` application. The app will request access to the device's video library, show available videos, and play a selected video with standard playback controls.

## 1. Requirements & Constraints

- **REQ-001**: Show videos stored in the device's shared media library, ordered by display name.
- **REQ-002**: Show each video's title and duration in the library list.
- **REQ-003**: Open the selected video in an in-app player and provide play, pause, and seek controls.
- **REQ-004**: Show distinct loading, empty-library, permission-denied, and query-error states.
- **SEC-001**: Request `READ_MEDIA_VIDEO` and `READ_MEDIA_VISUAL_USER_SELECTED` only when library access is needed; do not request audio, image, or broad file-management permissions.
- **CON-001**: Preserve the existing Android application ID `com.carlos.videos`, namespace, and SDK configuration.
- **CON-002**: Target the existing Android app module and use Java with the existing AppCompat dependency; avoid adding third-party playback libraries.
- **PAT-001**: Query videos through `MediaStore` and pass their content URIs to the player. Do not copy media files into app storage.

## 2. Implementation Steps

### Implementation Phase 1

- GOAL-001: Add the permission-aware device video library and its list screen.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-001 | Add `READ_MEDIA_VIDEO` and `READ_MEDIA_VISUAL_USER_SELECTED` to `app/src/main/AndroidManifest.xml`. Add a launcher `MainActivity` declaration with `android:exported="true"` and an `ACTION_MAIN`/`CATEGORY_LAUNCHER` intent filter. | ✅ | 2026-11-02 |
| TASK-002 | Create `app/src/main/java/com/carlos/videos/MainActivity.java`. Request `READ_MEDIA_VIDEO` and `READ_MEDIA_VISUAL_USER_SELECTED` through the Activity Result API; query `MediaStore.Video.Media.EXTERNAL_CONTENT_URI` for `_ID`, `DISPLAY_NAME`, and `DURATION`; sort by `DISPLAY_NAME ASC`; build each item's content URI with `ContentUris.withAppendedId`; and update the UI for loading, permission denial, empty results, and query failures. | ✅ | 2026-11-02 |
| TASK-003 | Create `app/src/main/res/layout/activity_main.xml` and `app/src/main/res/layout/item_video.xml`. Render a scrollable video list showing the title and formatted duration, plus explicit loading, empty, and permission-denied messages. | ✅ | 2026-11-02 |
| TASK-004 | Add all user-visible labels and permission rationale text to `app/src/main/res/values/strings.xml`; avoid hard-coded user-visible strings in Java or layouts. | ✅ | 2026-11-02 |

### Implementation Phase 2

- GOAL-002: Add in-app playback and connect list selection to the player.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-005 | Create `app/src/main/java/com/carlos/videos/VideoActivity.java` and `app/src/main/res/layout/activity_video.xml`. Read the selected content URI and title from intent extras, set the URI on an Android `VideoView`, attach a `MediaController`, and show a useful error message if playback cannot start. | ✅ | 2026-11-02 |
| TASK-006 | In `MainActivity.java`, launch `VideoActivity` when a list item is tapped, passing the content URI string and display title as intent extras. | ✅ | 2026-11-02 |
| TASK-007 | Handle activity recreation and player lifecycle: save and restore the playback position, pause playback when the activity stops, and prevent stale permission/query callbacks from updating a finished activity. | ✅ | 2026-11-02 |

### Implementation Phase 3

- GOAL-003: Verify library access, list behavior, and video playback.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-008 | Add unit tests under `app/src/test/java/com/carlos/videos/` for duration formatting, keeping the formatting logic testable without an Android device. | ✅ | 2026-11-02 |
| TASK-009 | Add instrumented tests under `app/src/androidTest/java/com/carlos/videos/` for initial permission handling, empty-library messaging, and navigation to playback when a video item is selected. | | |
| TASK-010 | Build the `:app` debug variant and run the unit tests; resolve all compile and test failures introduced by the feature. | ✅ | 2026-11-02 |

## 3. Alternatives

- **ALT-001**: Use the Android system Photo Picker. Not selected because it only exposes user-selected videos and does not provide the requested browse-all-local-videos library.
- **ALT-002**: Use a third-party player such as Media3 ExoPlayer. Not selected for the initial MVP because the platform `VideoView` and `MediaController` provide basic playback without new dependencies.
- **ALT-003**: Copy selected files into app-private storage. Not selected because MediaStore content URIs provide access without duplicating potentially large video files.

## 4. Dependencies

- **DEP-001**: Android `MediaStore` and `READ_MEDIA_VIDEO` platform APIs available at the configured minimum SDK 36.
- **DEP-002**: Existing AndroidX AppCompat dependency for activities and theme compatibility.
- **DEP-003**: Android platform `VideoView` and `MediaController`; no additional playback library is required.

## 5. Files

- **FILE-001**: `app/src/main/AndroidManifest.xml` — declare the video media permission and launcher activity.
- **FILE-002**: `app/src/main/java/com/carlos/videos/MainActivity.java` — permission flow, MediaStore query, list, and navigation.
- **FILE-003**: `app/src/main/java/com/carlos/videos/VideoActivity.java` — in-app video playback and lifecycle handling.
- **FILE-004**: `app/src/main/res/layout/activity_main.xml` — video library and status states.
- **FILE-005**: `app/src/main/res/layout/item_video.xml` — individual video row.
- **FILE-006**: `app/src/main/res/layout/activity_video.xml` — playback screen.
- **FILE-007**: `app/src/main/res/values/strings.xml` — localized user-visible labels and messages.
- **FILE-008**: `app/src/test/java/com/carlos/videos/` — unit tests for duration and media-row mapping.
- **FILE-009**: `app/src/androidTest/java/com/carlos/videos/` — instrumented UI tests.

## 6. Testing

- **TEST-001**: Confirm permission is requested only when the library screen needs access and that denial is shown without a crash.
- **TEST-002**: Confirm an empty MediaStore result displays the empty-library state.
- **TEST-003**: Confirm MediaStore videos appear ordered by display name with correctly formatted durations.
- **TEST-004**: Confirm selecting a video opens playback with the matching content URI and title.
- **TEST-005**: Confirm play, pause, seek, playback error, and activity recreation behavior on an Android device or emulator containing a test video.
- **TEST-006**: Run the app-module debug build and the relevant unit and instrumented tests.

## 7. Risks & Assumptions

- **RISK-001**: Android platform decoding support varies by device and video codec; unsupported media must result in a visible playback error.
- **RISK-002**: Permission behavior can differ across Android releases; validate the runtime flow on the app's supported Android version and the current target SDK.
- **ASSUMPTION-001**: The requested mobile app is the existing native Android project, not an iOS or cross-platform app.
- **ASSUMPTION-002**: “Videos locales” means browsing all videos available through the device's shared MediaStore library, rather than choosing one file through a system picker.
- **ASSUMPTION-003**: The first version needs basic playback controls and does not require streaming, playlists, subtitles, background playback, or network access.

## 8. Related Specifications / Further Reading

- [Android media storage and shared media](https://developer.android.com/training/data-storage/shared/media)
- [Request runtime permissions](https://developer.android.com/training/permissions/requesting)
- [VideoView](https://developer.android.com/reference/android/widget/VideoView)
