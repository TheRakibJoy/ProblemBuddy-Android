# ProblemBuddy Android 2.0

Choose Codeforces users you admire and build a daily practice plan from the problems they’ve solved. ProblemBuddy ranks problems locally and uses your public submission history to track progress.

## Getting started

1. Enter your Codeforces handle. A password is never required.
2. Open **Mentors** and choose a suggestion or enter a handle. Each sync imports distinct, rated, accepted problems. Sync again to refresh the library.
3. On **Home**, choose a target rank, open your first problem and solve it on Codeforces. Return to the app to sync. Tap Refresh if judging was still in progress.
4. Use **Practice** to explore recommendations, catch up after contests and save problems. Tap the eye to hide topic hints. The filter button lets you change the rating window and include or exclude topics.
5. In **Profile**, check your rank, topic coverage, contest history, activity and comparisons. Open Settings to change theme, difficulty offset, weekly goal or daily notifications.

## Practice

- **Daily plan** can include a warm-up, two focus problems, a challenge and a retry. A slot stays empty when no suitable problem is available. Selections persist for the local day at the same handle, target and difficulty. Completed picks stay checked. Home and the daily notification skip picks awaiting a verdict. The original slot stays in the plan while Codeforces judges the submission.
- **Picks** default to 100 below through 200 above your current rating plus the difficulty offset. Unrated users start at 800. Explicit bounds can cross rank boundaries. The focus filter limits picks to highly ranked topics with library coverage. Ranking considers recent failures, wrong attempts before acceptance, time since practice, mentor overlap and proximity to the target difficulty. This is a heuristic and does not predict rating gains.
- **Upsolve** includes unfinished attempts, plus missed problems within 300 rating points from up to five recent contests with contestant submissions. The Codeforces problem set supplements the mentor library when available. Newly published problems may lack ratings.
- **Saved** keeps bookmarks, lists, notes, revision dates and locally marked solves. Use the three-dot menu to edit them. The check button affects local recommendations only. Weekly progress counts first Codeforces acceptances over the last seven local dates.
- **Skipped** lets you restore a problem later. Swipe left to skip and right to open. A reminder remains visible in the app if notification permission is declined. Background notification times are approximate.

## Installation and upgrades

The [downloads branch](../../tree/downloads) contains the most recently published APK. Check the commit and version there before installing. Android 8.0 (API 26) or later is required.

Version 1.0 releases used debug certificates. A 2.0 APK signed with a different certificate cannot replace them in place. **Keep your previous installation if you need its local data.** A side-by-side build uses the separate package `com.rakibjoy.problembuddy.v2` with its own local storage. Enter the same handle and sync your mentors again. Notes and preferences do not transfer between packages.

For compatible, same-key upgrades, Room migrates the v4 database through v5 to v6 and combines rows for problems whose ratings crossed tier boundaries. Previous skips, bookmarks and local solves are preserved. Re-sync all existing mentors to fill in titles and mentor attribution, which v1 did not store.

## Development

Use JDK 17, Android SDK 35, and the included Gradle wrapper. Configure the SDK through Android Studio or `ANDROID_HOME`.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew assembleDebugAndroidTest
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
./gradlew -PsideBySide assembleRelease
```

The connected tests require an emulator or test device. Both release commands write under `app/build/outputs/apk/release/`. Copy the first APK before running the second command.

### Signing

Release builds are unsigned unless a PKCS12 signing key is available. Set `PB_KEYSTORE` to its absolute path and `PB_KEY_PASSWORD` to the store password. The default key alias is `problembuddy`. Use `PB_KEY_ALIAS` and `PB_ALIAS_PASSWORD` for a different alias or key password. A local build also recognizes `~/.android/problembuddy/release.p12` and a private `password` file in that directory. Keep an encrypted backup of your key and its password. Never commit signing material.

### Architecture

Kotlin, Jetpack Compose, Hilt, Room, DataStore, WorkManager, Retrofit and coroutines. The source lives under [com.rakibjoy.problembuddy](app/src/main/java/com/rakibjoy/problembuddy/).

| Area | Entry points |
| --- | --- |
| Submission sync | `CodeforcesRepositoryImpl` merges overlapping pages by ID, refreshing pending verdicts. A full refresh repairs legacy caches. Later syncs check the newest persisted row and any older pending verdicts. Room stores the snapshot atomically in chunks. |
| Library | `LibraryRepositoryImpl` stores one problem per contest and index with separate mentor links. Re-syncing and deleting mentors rebuilds counts transactionally. |
| Coaching | `PracticeCoach` calculates coverage and practice signals. `GetRecommendationsUseCase` builds the plan and ranks candidates. |
| Practice data | `PracticeDao` stores personal entries separately from the imported library. Library reset preserves these entries. |
| UI | `feature/home`, `feature/recommend`, `feature/train`, `feature/profile`, `feature/settings`, and `feature/onboarding` each use their own ViewModel. |

The [original implementation plan](app/Implementation%20Plan.md) documents the 1.0 design. Use the code and exported Room schemas for current behavior.

### Reviews and CI

Open a feature branch and PR against `dev`. Promote reviewed changes from `dev` to `main` in a separate PR. Android CI builds debug, runs JVM tests and lint, compiles Android tests and runs them on API 34. Check both jobs before merging.

After successful CI on a push to `main`, the publish workflow checks the GitHub Actions secrets `PB_KEYSTORE_BASE64` and `PB_KEY_PASSWORD`. With both absent it skips publication and keeps the last download. A partial configuration fails the check. Only the latest main revision can publish. The optional alias variables above can also be supplied as secrets. The workflow publishes the signed APK on the orphan `downloads` branch. PR workflows do not receive the release signing key.

## Privacy and credits

The app reads public profiles, submissions, rating history, contest listings, problem sets and avatars from Codeforces. It has no ProblemBuddy server, telemetry or account. Local data uses Android app storage and is subject to the device’s backup settings. Delete all data clears the local library, saved entries, cached responses, settings and scheduled reminders.

Original concept and [web app](https://github.com/TheRakibJoy/ProblemBuddy) by [RakibJoy](https://codeforces.com/profile/RakibJoy).

[PolyForm Noncommercial 1.0.0](LICENSE)
