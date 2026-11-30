# Futebol Dudu — 0.1.3

Native Android MVP (Java, Android 8.0+). Portuguese UI, black/red editorial style. No advertising SDK, account or server. Internet access is needed to update the feeds.

## Build

Open this directory in Android Studio with JDK 17, Android SDK platform 35 and Gradle 8.9 (AGP 8.7.3). A Gradle wrapper is not included; use Android Studio's Gradle configuration or an installed Gradle 8.9:

```
gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. The included `.github/workflows/build.yml` builds, tests and uploads a debug APK artifact on GitHub Actions if the project is committed to a repository. The workflow has run successfully on the v0.1.1 baseline; check the current commit's CI status before installation. Debug builds are for personal testing; a release needs signing and a separate distribution review.

## Widget

Open the app, allow it to load the feeds, then tap **Widget** or long-press a blank Android home-screen page > Widgets > Futebol Dudu. Drag the widget handles to fill the available launcher grid. It is a real native scrollable collection widget, not a shortcut; tapping a headline opens the cached article preview. The widget follows the currently selected club filter; tapping the header opens the app. The refresh button requests a refresh when Android permits it. Automatic refresh requests are scheduled every 30 minutes while a widget exists; Android's battery/network restrictions can delay them. The launcher controls the exact available space (status/navigation bars, dock and margins cannot be removed by an ordinary widget).

## Sources

- A Bola: https://www.abola.pt/rss-articles.xml
- Record: https://www.record.pt/rss/
- Maisfutebol: https://maisfutebol.iol.pt/rss.xml
- zerozero: https://www.zerozero.pt/rss/noticias.php
- Dia de Jogo: https://diadejogo.pt/rss.xml
- O Jogo: experimental Google News RSS site search. Its historical direct feed appears stale; fallback links may open Google News before the original site. No claim of a verified direct O Jogo feed.

The first four URLs were checked against publicly indexed feed directories; Dia de Jogo publishes its feed on its own website. CI records actual endpoint probes as Live-feed-diagnostics; a probe is not proof of on-device retrieval. Feed failures are shown in the app and the last cached stories are kept. General sports feed filtering is heuristic and may include some non-football/international stories. Exact duplicate normalized headlines are removed, but semantic clustering and cross-source summaries are not implemented.

## Reading and photos

Publisher-provided feed headline, excerpt and one feed-provided image only (media tags, image enclosure or description image); no web page rendering, ad SDK or paywall bypass. Full articles open externally and may contain ads/paywalls. The reader requests only the opened article from supported public publishers, extracts visible article paragraphs and falls back to the feed excerpt on restricted or unsupported pages. No scripts, authentication or paywall bypass. Feed images and dedicated widget thumbnails are cached in batches of up to 12 new photos per refresh, with a 20 MiB on-disk photo budget; missing images fall back to text. Source attribution is shown, but individual photo credits are not guaranteed by feeds. Public distribution requires source-by-source terms and image-rights review. Saved articles retain their cached feed text; cached images can be removed by Android.

## Verification

The v0.1.1 baseline passed real Gradle compilation, JVM tests and Android lint. New commits must pass CI independently. The emulator smoke suite seeds fictional local fixtures and checks app and widget row rendering; it does not exercise a physical Samsung launcher, publisher rights or real-device battery usage. Performance measurements are recorded, not assumed.

## First device QA

1. Install debug APK on Android, open app, verify latest headlines from each source and inspect source failures.
2. Add the widget on a blank home page, resize to fill it, scroll and open individual stories; test refresh.
3. Turn on airplane mode, ensure cached stories remain readable; restore connectivity and refresh.
4. Switch club filters; verify matching widget results. Disable a source and disable images; confirm both views reflect settings.
5. Save a story, refresh, verify it remains under Guardados; remove it. Test sharing and external original links.
6. Exercise feed failures, malformed feeds, stale timestamps, duplicate titles, large images and Android battery restrictions.

## Persistent test signing

Debug signing is ephemeral unless the repository owner supplies four GitHub Actions secrets: DUDU_KEYSTORE_B64 (base64 of a private test keystore), DUDU_STORE_PASSWORD, DUDU_KEY_ALIAS and DUDU_KEY_PASSWORD. Keep the keystore offline as a backup; never commit it. Use the same key for each personal test build. APKs signed with a different earlier debug key cannot be upgraded in place. The CI summary and signature output identify the resulting build. The keystore is removed after the job. Do not use a production signing key for this workflow.

## Automated gates

The pipeline builds both APKs, runs JVM unit tests and lint, gates the app APK at 5 MiB, records live RSS diagnostics, and runs an Android 15 emulator smoke suite. Startup timings, memory, frame statistics, and screenshot are artifacts; targets are not asserted on shared runners. A physical Samsung widget pin/resize/tap and battery test remains required.

## Regional editions
Portugal, UK and International are outlet-based sections. UK includes BBC Sport, Sky Sports and The Guardian; International includes ESPN FC, Football Italia and a Portuguese players abroad Google News query. Only the selected region refreshes; each retains up to 180 headlines. Sources and extraction need live validation. The widget follows the selected region. English/Italian articles retain their original language.

## v0.1.3 follow-up
Public-text extraction is opt-in; recognized subscription markers cause a fallback, not extraction. Extraction completeness and publisher-specific layouts remain unverified. ESPN removed; RTP Desporto and Le Monde Football are candidate feeds subject to CI probes. Google News sources default off on fresh installs. Backoff and body hashing avoid repeated failure requests and unchanged-body parsing. DNS rebinding remains a residual risk; this is a personal test build, not approved for public distribution. Persistent signing requires private repository secrets.

Reader cache: extracted text only, 5 MiB maximum, seven-day expiry; cache-first and optional unmetered-network-only loading. Saved headlines use an atomic separate bookmarks file (existing preference migrated on successful bookmark write); saved article text is not guaranteed permanent. PortuGOAL candidates are tested but not enabled without live verification.

## Additional v0.1.3 changes
PortuGOAL direct feed was verified in CI (9 items); it replaces the international Google News search. Maisfutebol is off by default on new installs due to repeated 403s; it can be enabled manually. Background refresh is hourly with a widget, source status is in settings. Adaptive icon and static widget preview added. Automated API 26/30/35 smoke tests include synthetic photos, regional switching, offline text and bookmark persistence, and record scrolling diagnostics. The per-source public reader layouts remain unverified; no claim of complete extraction or universal paywall detection. Saved photos and extracted text remain bounded, evictable cache rather than permanent archive.

## Build reproducibility and validation
Official Gradle 8.9 wrapper with published distribution checksum and CI wrapper JAR hash check. Actions pinned to commits. CI runs the actual app parser against temporary live-feed payloads, uploading diagnostics only. Windows owners can run scripts/setup-signing.ps1 locally to create/reuse the private test keystore and configure four GitHub repository secrets. Back up the key and password securely. Never send signing material through chat or commit it.

Run 13 built successfully (21 tests, zero lint errors). Actual app parser accepted 11/12 downloaded feeds; PortuGOAL's general RSS endpoint had no recent accepted stories, so its Portuguese Abroad category endpoint is now being tested instead. Record's feed produced zero recognized timestamps; expanded date tag/format handling and diagnostic output added. Live reader probes record only extraction length or fallback, not publisher text. API 26 smoke previously installed both APKs but logcat clear failed before instrumentation; log collection now tolerates that legacy emulator limitation while instrumentation and app-crash gates remain mandatory.

## v0.1.4
Release APK is non-debuggable and profileable; without owner signing secrets it uses an ephemeral debug certificate and is still a test install. Reader conservatively permits a smaller set of hosts; subscription publishers open in the browser. New cache namespace invalidates earlier extraction. Fixes missing-photo slots, RFC dates, bookmark corruption protection and WordPress images. Matrix uses release builds and in-process scroll; emulator frame statistics remain diagnostic, not proof of device performance. Live diagnostics isolated from signing. Expected certificate SHA-256 repository variable is optional until configured. Existing corrupt bookmark file is preserved in place and writes refused rather than automatically moving it.

Bookmark export/import uses Android document picker; imports merge, deduplicate and refuse corrupt existing data. Old debug installations can be backed up via scripts/export-old-bookmarks.ps1 before uninstalling. The signing helper also sets and checks EXPECTED_CERT_SHA256. The release smoke records same-process app/control FrameMetrics, not a hard emulator performance pass threshold; scripts/measure-phone.ps1 captures local real-device startup and scrolling results. Device measurements remain outstanding.

## v0.1.5 region-switch hotfix
Real-device report: UK and International tabs close/crash the app. Defensive adapter IDs and fresh ListView binding when switching datasets prevent stale positions from indexing shorter/empty lists. Widget rows use a single immutable snapshot per callback, widget errors no longer propagate to activity navigation, and refresh scheduling errors are surfaced. Regression tests click actual tabs after scrolling, including empty first-visit regions. Root cause remains a hypothesis until a real-device crash trace or retest confirms it.
