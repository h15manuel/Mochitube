# Mochi Tube — rules for Claude (and any AI working on this repo)

Read all of it before changing anything. If one of your default habits conflicts with this file,
this file wins.

The owner does not write code. Explain everything in plain words. Talk to the owner in the language
they write in (usually Chilean Spanish). The app's UI text is Spanish (neutral Chilean, using «tú»).

## What this is
An Android app (`com.mochi.tube`) for watching YouTube without ads. It runs on the SmartTube engine
(MediaServiceCore, fetched by `nucleo/fuentes.sh`), with a Compose UI based on Mochy Music's design.
This repository is **public**: never commit keys, passwords or personal data.

## Branches (there are only two)
| Branch | Purpose | What GitHub Actions publishes |
|---|---|---|
| `desarrollo` | All day-to-day work. | A **test** release (`prueba-X.Y.Z-bN`, prerelease). |
| `main` | Only finished, approved versions. | The **official** release (`vX.Y.Z-bN`, Latest). |

- **Always** work on `desarrollo` and push **straight to `desarrollo`**.
- **Do not create other branches** (`claude/...`, `feature/...` or anything else). If the session
  put you on a `claude/...` branch, when you finish move the changes onto `desarrollo` (merge or
  cherry-pick), push `desarrollo`, and delete the `claude/...` branch from the remote.
- **Never touch `main`** unless the owner explicitly says to release it ("pásala a main",
  "publícala", "release it").
- Don't open pull requests unless asked: each one builds twice and burns Actions minutes.

## Version numbers
- `versionName` in `app/build.gradle.kts` = the version **being prepared** on `desarrollo`.
- `versionCode` is set by Actions (build number). Don't touch it.
- Format MAJOR.MINOR.PATCH:
  - **PATCH** (1.0.0 → 1.0.1): fixes and small tweaks only, nothing new on screen.
  - **MINOR** (1.0.x → 1.1.0): something new the user can see or use (a screen, an option, a shelf).
  - **MAJOR** (1.x → 2.0.0): a big change (redesign, engine swap, settings get reset).
- The first time something new (MINOR-sized) lands after a release, raise `versionName` to the next
  MINOR. Fixes alone keep the PATCH bump.
- Right after an official release, bump `desarrollo` to the next PATCH (released 1.1.0 →
  `desarrollo` becomes 1.1.1). A test build must never share its number with an official one.
- Log every change in `CHANGELOG.md` under the version in progress, one plain line per change,
  written for the person using the app.

## When you finish a task (on `desarrollo`)
1. Make sure it compiles and the tests pass (`gradle testDebugUnitTest`).
2. Check `versionName` against the rules above and add the change to `CHANGELOG.md`.
3. Commit (author `h15manuel`, see below) and push to `desarrollo`. Actions publishes the test build.
4. Tell the owner in two or three plain lines what changed, and that the test build will show up in
   the app (Tú → Actualizaciones, with «Versiones de prueba» on). It checks every time the app opens.

## "Release it" (publish the official version)
1. Read `CHANGELOG.md` and propose the number (PATCH / MINOR / MAJOR) with a one-line reason.
   If the owner already gave a number, use it.
2. Set that `versionName` on `desarrollo`, mark the version as released in `CHANGELOG.md`
   (with the date), commit and push.
3. Move `desarrollo` into `main` without a PR:
   `git checkout main && git merge --ff-only desarrollo && git push origin main`
   (if fast-forward is impossible, use a plain `git merge desarrollo`; never rewrite history).
4. Confirm Actions published `vX.Y.Z-bN` as Latest.
5. Go back to `desarrollo` and bump to the next PATCH (see "Version numbers"), with `[skip ci]`.

## Commits
- Author, always:
  `git -c user.name=h15manuel -c user.email=h15manuel@users.noreply.github.com commit ...`
- Short message describing what changes for the user. No AI attribution or model names.
- Commits that only touch docs (`*.md`): end the message with `[skip ci]` so nothing gets built.

## Signing (the most important part)
- The APK is signed **only** in Actions, with the `MOCHI_*` repository secrets. The workflow checks
  the certificate fingerprint (key «mochi», SHA-256 `0F:E8:93:72:…:BE:FB:E4:0F`, shared by all Mochi Apps since
  2.0.0) and fails on purpose if it doesn't match. Never change that fingerprint or the `applicationId` (`com.mochi.tube`).
- Never generate another key and never commit a `.keystore` / `.jks`. Without the same signature
  Android won't install over the old version and the user loses the app's data.

## Building
- Normally GitHub Actions builds it (`.github/workflows/apk.yml`) on every push.
- Locally (only if Actions has no minutes left): Gradle 9.9.1, run `./nucleo/fuentes.sh` first to
  fetch the engine, then `gradle assembleRelease`.
- In-app updater: `data/Actualizador.kt`. It reads this repo's GitHub releases; official releases
  always, prereleases only with «Versiones de prueba» on. It compares build numbers (`-bN` in the tag).

## Don't
- Don't commit `LEEME.md`, `NIGHTLY_REPORT.md`, `docs/`, `qa/` or `firma/` (they're in `.gitignore`).
- Don't remove credits (Mochy Music, SmartTube, SponsorBlock, Return YouTube Dislike).
- Don't delete old releases or tags without asking.
