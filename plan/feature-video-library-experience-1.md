---
goal: Make the local video library polished and easier to use
version: 1.0
date_created: 2026-11-02
last_updated: 2026-11-02
owner: Project maintainers
status: 'In progress'
tags: [feature, android, ui, video]
---

# Introduction

![Status: In progress](https://img.shields.io/badge/status-In%20progress-yellow)

Improve the local-video viewer with a professional library interface, useful browsing options, saved favorites, video thumbnails, and a more complete playback screen. The implementation uses the existing Android app and local MediaStore content.

## 1. Requirements & Constraints

- **REQ-001**: Show a searchable local-video library with thumbnail, title, duration, and file size.
- **REQ-002**: Allow sorting by name, newest first, and longest duration first.
- **REQ-003**: Allow switching between grid and list layouts.
- **REQ-004**: Allow marking videos as favorites and retain favorites between app launches.
- **REQ-005**: Allow filtering the library to all videos or favorites and refresh the MediaStore listing.
- **REQ-006**: Show the selected video's title and file size during playback and allow sharing its content URI.
- **SEC-001**: Keep video access limited to `READ_MEDIA_VIDEO` and `READ_MEDIA_VISUAL_USER_SELECTED`; share content using a read-only URI grant.
- **CON-001**: Preserve application ID, SDK configuration, and existing MediaStore-based local playback.
- **CON-002**: Do not add third-party libraries or copy media files to app storage.
- **PAT-001**: Keep user-visible text in Android string resources and use asynchronous MediaStore thumbnail loading.

## 2. Implementation Steps

### Implementation Phase 1

- GOAL-001: Replace the basic list with a polished, searchable library and browsing controls.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-001 | Update `app/src/main/res/layout/activity_main.xml` with a branded header, library count, search field, all/favorites filters, grid/list toggle, options menu trigger, and explicit loading/empty/error states. | ✅ | 2026-11-02 |
| TASK-002 | Update `app/src/main/java/com/carlos/videos/MainActivity.java` to query MediaStore title, duration, size, and date; asynchronously load/caches thumbnails; filter by title; sort by name/date/duration; toggle layout; and refresh results. | ✅ | 2026-11-02 |
| TASK-003 | Add `app/src/main/res/layout/item_video.xml` and `app/src/main/res/layout/item_video_list.xml` with thumbnail placeholders, duration badges, metadata, and accessible favorite actions. | ✅ | 2026-11-02 |
| TASK-004 | Add persistent favorites using `SharedPreferences` in `MainActivity.java`, including stateful all/favorites filters and an empty-favorites state. | ✅ | 2026-11-02 |

### Implementation Phase 2

- GOAL-002: Establish a consistent visual system and improve playback-screen actions.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-005 | Update `app/src/main/res/values/colors.xml` and `app/src/main/res/values/themes.xml` with the library palette, light no-action-bar theme, and matching system bars. | ✅ | 2026-11-02 |
| TASK-006 | Add `app/src/main/res/drawable/bg_search.xml`, `bg_filter.xml`, `bg_duration.xml`, `ic_more_vert.xml`, `ic_search.xml`, `ic_view_toggle.xml`, and `ic_arrow_back.xml`, plus `app/src/main/res/color/filter_text.xml`. | ✅ | 2026-11-02 |
| TASK-007 | Update `app/src/main/res/values/strings.xml` with Spanish labels for filters, search, sort, refresh, metadata, favorite actions, and sharing. | ✅ | 2026-11-02 |
| TASK-008 | Update `app/src/main/java/com/carlos/videos/VideoActivity.java` and `app/src/main/res/layout/activity_video.xml` with a playback header, file-size metadata, back control, share action, and read-granted share intent. | ✅ | 2026-11-02 |

### Implementation Phase 3

- GOAL-003: Validate compilation, resource integration, and existing unit behavior.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-009 | Run `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon --no-configuration-cache`; resolve compile/resource errors and confirm the debug APK builds with unit tests passing. | ✅ | 2026-11-02 |
| TASK-010 | Run instrumented UI tests for permission flow, filters, sorting, layout switching, favorite persistence, playback, and sharing on an Android device or emulator. | | |

## 3. Alternatives

- **ALT-001**: Add a third-party image-loading and video-player library. Not selected because Android's `ContentResolver.loadThumbnail`, `VideoView`, and `MediaController` are sufficient for this version.
- **ALT-002**: Implement persistent favorites in a database. Not selected because a small set of MediaStore content URI strings is adequately stored in `SharedPreferences`.
- **ALT-003**: Add remote streaming and cloud accounts. Not selected because the app's scope is a private local video library.

## 4. Dependencies

- **DEP-001**: Existing AndroidX AppCompat and Material Components dependencies.
- **DEP-002**: Android `MediaStore`, `ContentResolver.loadThumbnail`, and `SharedPreferences` platform APIs.
- **DEP-003**: Existing Android `VideoView` and `MediaController` playback components.

## 5. Files

- **FILE-001**: `app/src/main/java/com/carlos/videos/MainActivity.java` — library query, browsing controls, favorites, and thumbnail loading.
- **FILE-002**: `app/src/main/java/com/carlos/videos/VideoActivity.java` — player metadata, navigation, and video sharing.
- **FILE-003**: `app/src/main/res/layout/activity_main.xml` — library screen.
- **FILE-004**: `app/src/main/res/layout/item_video.xml` — grid card.
- **FILE-005**: `app/src/main/res/layout/item_video_list.xml` — list row.
- **FILE-006**: `app/src/main/res/layout/activity_video.xml` — player header and playback surface.
- **FILE-007**: `app/src/main/res/values/strings.xml` — localized UI text.
- **FILE-008**: `app/src/main/res/values/colors.xml` and `app/src/main/res/values/themes.xml` — visual palette and app theme.
- **FILE-009**: `app/src/main/res/drawable/` and `app/src/main/res/color/filter_text.xml` — reusable shapes, icons, and selected-state text color.
- **FILE-010**: `app/src/androidTest/java/com/carlos/videos/` — on-device UI behavior tests.

## 6. Testing

- **TEST-001**: Confirm the debug build compiles Java and all Android resources.
- **TEST-002**: Confirm unit tests pass with `.\gradlew.bat :app:testDebugUnitTest`.
- **TEST-003**: On device, verify search, sort choices, grid/list toggle, refresh, favorite persistence, and empty states.
- **TEST-004**: On device, verify thumbnail placeholders and asynchronous loading with local videos.
- **TEST-005**: On device, verify video playback, file metadata, back navigation, and URI sharing.

## 7. Risks & Assumptions

- **RISK-001**: Device-specific MediaStore providers may not generate thumbnails for every codec; the UI retains a play-icon placeholder if thumbnail creation fails.
- **RISK-002**: Very large libraries may increase thumbnail work; a bounded in-memory cache and two-thread thumbnail executor limit memory and parallel load.
- **ASSUMPTION-001**: Favorites are specific to this app installation and may be cleared when app data is removed.
- **ASSUMPTION-002**: The application is intended to present a consistent light library theme while the player uses a dark surface.
- **ASSUMPTION-003**: Instrumented testing requires an Android device or emulator containing video media and has not been run as part of the current desktop build.

## 8. Related Specifications / Further Reading

- [Android shared media storage](https://developer.android.com/training/data-storage/shared/media)
- [ContentResolver.loadThumbnail](https://developer.android.com/reference/android/content/ContentResolver#loadThumbnail(android.net.Uri,android.util.Size,android.os.CancellationSignal))
- [Android sharing simple data](https://developer.android.com/training/sharing/send)
