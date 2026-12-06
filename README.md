# Lutus Play

A local-first media hub for Android phones and tablets, with NewTube's lean, fast
UI language: a two-column poster home, a hero shelf, a watch page with episodes and
sources, and a player that starts in one tap.

Lutus Play has no catalog of its own. It plays what **Stremio/Nuvio addons** and
**CloudStream extensions** return, and tracks what you watch with **Simkl**.

> Private-use project. Nothing is hosted, bundled or proxied by this repository.

## What it does

| Area | Status |
| --- | --- |
| Stremio addon protocol (`catalog`, `meta`, `stream`, `subtitles`) | Implemented, including manifest query passthrough, path encoding, paging `skip`, per-addon grouping |
| Nuvio addons | Same protocol; `pageSize`, `showInHome`, `landscapePoster`, episode `videos` are honoured |
| Nuvio JavaScript scrapers | **Not supported.** Nuvio runs its providers in a JS engine; Lutus Play does not embed one |
| Simkl tracking | PIN (device) login, scrobble start/pause/stop with progress, history, watchlist |
| CloudStream `.cs3` | Experimental host + compatibility layer (see below) |
| Tablet UI | Navigation rail, two-pane details, adaptive grids |
| Player | Media3/ExoPlayer, HLS + DASH + MP4/MKV, external subtitles, speed, double-tap seek, PiP |
| Offline downloads, casting, background playback | Not implemented |

## Build

Requires JDK 17 and the Android SDK (platform 35). The project does not commit a
Gradle wrapper jar; use Gradle 8.11 or newer, or let CI supply it:

```bash
gradle installDebug                 # or: gradle wrapper --gradle-version 8.11.1 && ./gradlew installDebug
gradle testDebugUnitTest
```

Simkl needs an application `client_id` from <https://simkl.com/developers>:

```bash
gradle assembleDebug -Plutusplay.simklClientId=YOUR_CLIENT_ID
# or
SIMKL_CLIENT_ID=YOUR_CLIENT_ID gradle assembleDebug
```

Without it the app builds and runs; the Simkl screen explains what is missing.

## CI

`.github/workflows/android.yml` runs on push, pull request, tag and manual dispatch:

1. installs JDK 17, the Android SDK and Gradle,
2. runs unit tests,
3. builds the debug APK,
4. builds the release APK (R8, resource shrinking),
5. uploads both APKs, and attaches them to a GitHub Release for `v*` tags.

Optional repository secrets:

| Secret | Purpose |
| --- | --- |
| `SIMKL_CLIENT_ID` | Baked into `BuildConfig` at build time |
| `KEYSTORE_BASE64` | Base64 of a keystore; signs the release APK |
| `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | Keystore credentials |

Without the keystore secrets the release APK is signed with the debug key so the
artifact stays installable.

## Using it

1. **Addons** → paste a manifest URL (`https://…/manifest.json`), or open a
   `stremio://host/manifest.json` / `nuvio://host/manifest.json` link.
   Addons that supply catalogs fill Home; ones that only supply streams show up on
   the details page.
2. **Extensions** → pick a `.cs3` file. Enabled extensions are searched and
   resolved alongside addons.
3. **Simkl** → Connect, enter the code shown at `simkl.com/pin`.

## CloudStream compatibility (experimental)

`.cs3` files are loaded with `DexClassLoader` against a shim that provides the
`com.lagradost.cloudstream3` names extensions compile against. See
[`docs/cloudstream-compat.md`](docs/cloudstream-compat.md) for the exact surface and
known gaps. Extensions that need APIs outside the shim fail to load and say so on
their row; they never crash the app.

## Architecture

```
app/src/main/java/
├── app/lutusplay/
│   ├── AppGraph.kt          manual, lazy dependency graph
│   ├── core/HttpClient.kt   one OkHttp client + shared HTTP cache
│   ├── data/addon/          protocol models, URL builder, client, store
│   ├── data/catalog/        fan-out over addons, merge rules
│   ├── data/simkl/          auth, scrobble, token session
│   ├── data/extensions/     .cs3 loader, provider adapter, store
│   ├── data/playback/       player handoff, continue watching
│   └── ui/                  theme, components, screens, navigation
└── com/lagradost/cloudstream3/   compatibility API for extensions
```

Design choices that keep it quick:

- one shared OkHttp client with a 64 MB disk cache (catalogs and artwork share
  connections), Coil for artwork with its own memory/disk caches,
- no annotation processing, no DI framework, no database: DataStore + JSON,
- per-addon concurrency with `async`, one failing addon never blocks a row,
- stable Compose keys everywhere and immutable list models,
- R8 with resource shrinking in release builds.

## Licence

MIT. Not affiliated with NewTube, SmartTube, Stremio, Nuvio or CloudStream.
