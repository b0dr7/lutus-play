# CloudStream extension compatibility

Lutus Play can load `.cs3` extension files. It does **not** ship CloudStream's library;
it ships a small source-compatible subset so that simple providers can run.

## How loading works

1. The picked file is copied to `files/extensions/<id>/bundle.cs3`.
2. `classes.dex` (or a nested `classes.jar`) is extracted.
3. A `DexClassLoader` whose parent is the app class loader loads it, so extension
   classes link against `com.lagradost.cloudstream3` from Lutus Play.
4. Every class is inspected: subclasses of `plugins.Plugin` are instantiated and
   `open()` is called (that is where providers call `registerMainAPI`); subclasses
   of `MainAPI` are used directly if no plugin entry point exists.
5. Registered providers become `CloudstreamProvider`s, which the search screen and
   the details screen use exactly like addons.

## Provided API surface

| Symbol | Notes |
| --- | --- |
| `MainAPI` | `name`, `mainUrl`, `lang`, `supportedTypes`; `getMainPage`, `search`, `quickSearch`, `load`, both `loadLinks` overloads; `newMovie/TvSeriesSearchResponse`, `newMovie/TvSeriesLoadResponse`, `newEpisode` |
| `app` / `Requests` | `get(url, headers, referer, params)`, `post(url, data, headers, referer)` returning a `Response` with `url`, `text`, `code`, jsoup `document` |
| `SearchResponse`, `HomeResponse`, `HomePageResponse`, `MainPageRequest`, `LoadResponse`, `Episode` | Mutable properties as used by providers |
| `ExtractorLink`, `Qualities`, `ExtractorLinkType`, `SubtitleFile` | Link and subtitle carriers |
| `fixUrl`, `fixUrlNull` | Relative URL helpers |
| `plugins.Plugin`, `registerMainAPI` | Entry point and registry |

jsoup is a real dependency, so `document.selectFirst(...)`, `Element.attr(...)` and
the rest of the jsoup API behave as providers expect.

## Known gaps

- Extensions compiled against a different `MainAPI` signature than the shim
  (older or newer CloudStream releases) can throw `NoSuchMethodError` /
  `AbstractMethodError`; the loader catches this and reports "No provider loaded".
- No `Injekt`/`APIHolder` graph, no CloudStream extractor registry
  (`loadExtractor`), no `SubtitleHelper`, no TV/casting helpers, no
  `CloudstreamPlugin` manifest metadata parsing.
- Provider `loadLinks` output is the only stream source; per-episode `streams`
  arrays are not read.
- CloudStream's own extension repository format is not consumed: you pick the
  `.cs3` file yourself.

If an extension you need fails, the practical fix is to port it to an addon
manifest URL, which Lutus Play supports fully.
