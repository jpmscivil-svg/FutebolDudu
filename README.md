# Futebol Dudu — 0.1.0

Native Android MVP (Java, Android 8.0+). Portuguese UI, dark navy/lime editorial style. No advertising SDK, account or server. Internet access is needed to update the feeds.

## Build

Open this directory in Android Studio with JDK 17, Android SDK platform 35 and Gradle 8.9 (AGP 8.7.3). A Gradle wrapper is not included; use Android Studio's Gradle configuration or an installed Gradle 8.9:

```
gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. The included `.github/workflows/build.yml` builds, tests and uploads a debug APK artifact on GitHub Actions if the project is committed to a repository. The workflow is included, not yet run. Debug builds are for personal testing; a release needs signing and a separate distribution review.

## Widget

Open the app, allow it to load the feeds, then tap **Widget** or long-press a blank Android home-screen page > Widgets > Futebol Dudu. Drag the widget handles to fill the available launcher grid. It is a real native scrollable collection widget, not a shortcut; tapping a headline opens the cached article preview. The widget follows the currently selected club filter; tapping the header opens the app. The refresh button requests a refresh when Android permits it. Automatic refresh requests are scheduled every 30 minutes; Android's battery/network restrictions can delay them. The launcher controls the exact available space (status/navigation bars, dock and margins cannot be removed by an ordinary widget).

## Sources

- A Bola: https://www.abola.pt/rss-articles.xml
- Record: https://www.record.pt/rss/
- Maisfutebol: https://maisfutebol.iol.pt/rss.xml
- zerozero: https://www.zerozero.pt/rss/noticias.php
- Dia de Jogo: https://diadejogo.pt/rss.xml
- O Jogo: experimental Google News RSS site search. Its historical direct feed appears stale; fallback links may open Google News before the original site. No claim of a verified direct O Jogo feed.

The first four URLs were checked against publicly indexed feed directories; Dia de Jogo publishes its feed on its own website. Live network requests from this build environment were unavailable. Feed failures are shown in the app and the last cached stories are kept. General sports feed filtering is heuristic and may include some non-football/international stories. Exact duplicate normalized headlines are removed, but semantic clustering and cross-source summaries are not implemented.

## Reading and photos

Publisher-provided feed headline, excerpt and one feed-provided image only (media tags, image enclosure or description image); no web page rendering, ad SDK or paywall bypass. Full articles open externally and may contain ads/paywalls. Photo extraction from the original webpage and AI summaries are not included in this first build. Feed images are cached in batches of up to 12 new photos per refresh; missing images fall back to text. Source attribution is shown, but individual photo credits are not guaranteed by feeds. Public distribution requires source-by-source terms and image-rights review. Saved articles retain their cached feed text; cached images can be removed by Android.

## Verification

Completed here: Java syntax parsing (7 files including unit tests), well-formed XML (8 files), source and manifest consistency inspection. Not completed: actual Gradle compilation, unit-test execution, lint, emulator/device tests, live fetch tests, widget resizing/scroll/click verification, launcher compatibility. The container has Java but no Android SDK/Gradle and cannot reach Google download servers. No APK is included; the workflow is intended to produce one.

## First device QA

1. Install debug APK on Android, open app, verify latest headlines from each source and inspect source failures.
2. Add the widget on a blank home page, resize to fill it, scroll and open individual stories; test refresh.
3. Turn on airplane mode, ensure cached stories remain readable; restore connectivity and refresh.
4. Switch club filters; verify matching widget results. Disable a source and disable images; confirm both views reflect settings.
5. Save a story, refresh, verify it remains under Guardados; remove it. Test sharing and external original links.
6. Exercise feed failures, malformed feeds, stale timestamps, duplicate titles, large images and Android battery restrictions.
