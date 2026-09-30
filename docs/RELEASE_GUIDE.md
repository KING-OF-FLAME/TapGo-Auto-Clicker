# Release guide

## Versioning
- `versionName` = `tapgo.versionName` in `gradle.properties` (SemVer `MAJOR.MINOR.PATCH`).
- `versionCode` = `MAJOR*10000 + MINOR*100 + PATCH` (1.0.0 → 10000) unless `TAPGO_VERSION_CODE` is set (use for hotfix re-uploads; must always increase).
- Tags: `v0.1.0-alpha`, `v0.5.0-beta`, `v1.0.0`. Fastlane changelog files are named `<versionCode>.txt`.

## Build types
| | debug | release |
|---|---|---|
| applicationId | `io.github.kingofflame.tapgo.debug` | `io.github.kingofflame.tapgo` |
| Minify (R8) + resource shrinking | off | **on** (`proguard-rules.pro`) |
| Ads | Google test IDs, always | Production IDs from secrets (fallback: test IDs + warning) |
| Signing | debug key | upload key from `keystore.properties` / env |

## 1. Create the upload keystore (once, offline, keep 2 backups)
```bash
keytool -genkeypair -v \
  -keystore tapgo-upload.jks -storetype PKCS12 \
  -alias tapgo-upload -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=TapGo, O=<your name>, C=IN"
```
Store it **outside** the repo (e.g. one directory above) and in a password manager. Never commit `*.jks` or passwords (`.gitignore` + CI secret scan enforce this).

## 2. Configure secrets
Copy `keystore.properties.example` → `keystore.properties` (git-ignored) and fill in paths/passwords and production AdMob IDs. In CI, use environment variables listed in `.env.example` from encrypted secrets (e.g. base64-decode the keystore into a temp file).

## 3. Play App Signing
On first upload Play Console enrolls the app in **Play App Signing**: Google holds the app-signing key; you sign uploads with the upload key. If the upload key is lost, request a reset in Play Console → Setup → App signing.

## 4. Build the release bundle
```bash
./gradlew clean :core:test :app:testDebugUnitTest :app:lintRelease
./gradlew :app:bundleRelease -Ptapgo.requireProductionConfig=true
```
Artifact: **`app/build/outputs/bundle/release/app-release.aab`**. Mapping file for deobfuscation: `app/build/outputs/mapping/release/mapping.txt` (upload to Play Console if not auto-included).

`-Ptapgo.requireProductionConfig=true` makes the build fail if the upload key or any production AdMob ID is missing, so a store build cannot ship test ads or be unsigned. CI builds `bundleRelease` without it for sanity only.

Verify:
```bash
bundletool dump manifest --bundle app/build/outputs/bundle/release/app-release.aab | grep -E "package=|versionCode|targetSdk|uses-permission"
jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab | tail -3
```

## 5. Pre-release checklist
- [ ] Version bumped; `CHANGELOG.md` and `fastlane/.../changelogs/<versionCode>.txt` written
- [ ] CI green on the release commit
- [ ] Manual smoke test of the release AAB via internal testing (install from Play)
- [ ] Merged-manifest permissions match `docs/PERMISSIONS.md`
- [ ] Privacy policy URL reachable; Data safety still accurate
- [ ] `app/schemas/` committed if the Room schema changed; migration tested
- [ ] Tag the commit: `git tag v1.0.0 && git push origin v1.0.0`

## 6. Rollout
Internal testing → closed testing (required for new personal developer accounts: see runbook) → production **staged rollout** 10% → 25% → 50% → 100%, watching Android vitals (crash rate < 1.09%, ANR < 0.47% user-perceived thresholds) between steps. Halt rollout from Console if vitals regress.

## 7. Room schema
The first CI/local build writes `app/schemas/io.github.kingofflame.tapgo.data.db.TapGoDatabase/1.json`. Commit it. Before bumping the DB version, add a `Migration` to `TapGoDatabase.MIGRATIONS` and a `MigrationTestHelper` instrumented test.
