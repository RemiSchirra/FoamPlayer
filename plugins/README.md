# FoamPlayer look plugins

A **look plugin** is a small, downloadable package that changes how FoamPlayer
looks. It is pure data — JSON + assets. **No code runs, ever.**

A plugin = `id / name / version / author / description / icon` + **assets** +
**parameters** (user settings). Installing one only makes it *available*: it
appears as an option in the matching settings screen, and nothing changes until
the user picks it there.

This module (`:plugins`) contains the whole plugin engine: package parsing,
validation, storage, install/removal, update checks and the built-in plugins.
It is an Android library with almost no dependencies (kotlinx-serialization for
JSON parsing, coroutines, Compose UI graphics for icon vectors). The app wires
it up in `app/src/main/kotlin/com/foamplayer/app/di/PluginModule.kt`, which
provides a singleton `PluginManager`.

---

## 1. Kinds

| kind         | status      | where it shows up as a choice                        |
|--------------|-------------|------------------------------------------------------|
| `icons`      | **shipped** | Settings > Appearance > Icons > Icon pack             |
| `font`       | **shipped** | Settings > Appearance > Font > App font               |
| `navbar`     | **shipped** | Settings > User interface > Navigation bar > Navbar shader |
| `player`     | reserved    | Settings > Appearance > Player > Style                |
| `background` | reserved    | Settings > Appearance > Background > Style            |

Reserved kinds are valid `kind` values in the format so manifests stay
forward-compatible, but the app refuses to install or activate them until the
matching renderer ships (`PluginKind.shipped`). They must not be advertised yet.

A plugin declares exactly one kind. All installed icon packs sit next to each
other in the icons settings screen, all installed fonts in the font screen; the
user selects one there, like picking between the built-in styles. A pack and a
font can of course be selected together.

---

## 2. Package

A plugin is a folder, zipped, or served over HTTPS next to its `manifest.json`.

```
neon-icons/
  manifest.json
  icon.png              square, 512x512
  banner.webp           optional, ~2:1
  gallery/              optional showcase images
    1.png
    2.png
  icons/
    play.svg
    pause.svg
    ...

sora/
  manifest.json
  icon.png
  fonts/
    Sora-Regular.ttf
    Sora-Bold.ttf
```

Zip rules (enforced by `PluginZip`):

- `manifest.json` at the archive root or inside exactly one folder.
- Only `svg xml png jpg jpeg webp ttf otf` files are unpacked.
- Limits: 200 files, 8 MB per file, 30 MB total once unpacked.
- Paths are relative, case-sensitive; `../` segments are dropped
  (`PluginPaths.normalize`).
- Anything that looks like a PWA manifest (`start_url`, `display`,
  `short_name`) is refused by `PluginParser`.

A plugin with no assets at all also works as a link to its `manifest.json`.

---

## 3. manifest.json

```json
{
  "apiVersion": 1,
  "id": "neon-icons",
  "name": "Neon Icons",
  "version": "1.0.0",
  "author": "you",
  "description": "Sharp, glowing, made for dark mode",
  "icon": "icon.png",
  "banner": "banner.webp",
  "gallery": ["gallery/1.png", "gallery/2.png"],

  "kind": "icons",

  "settings": [ ... ]
}
```

Rules:

- `id` matches `[a-z0-9][a-z0-9._-]{0,63}` and is **stable forever**.
  Reinstalling the same `id` updates in place.
- Namespaced internally: `remote.neon-icons` for GitHub/link installs,
  `local.neon-icons` for local zips, `builtin.font-sora` for APK assets —
  a plugin can never shadow a built-in or another source's plugin.
- Unknown fields are ignored, so a newer plugin still opens on an older app.
- `icon` is the plugin's image, shown on the left of the card in Settings >
  Plugins; `banner` is the wide image on the plugin page's hero card. A missing
  banner falls back to `icon`, and a missing image to the plugin's first
  letter. `gallery` is an optional list of showcase images, displayed under
  the description on the plugin page.
- Numbers written as `"12"` or `12` both work (`PluginJson.primitiveString`).
  Out-of-range values are clamped.
- A plugin has no `look` block for its primary setting. Which pack or font is
  *in use* is the user's choice, stored as a normal app setting (`iconPackId`,
  `appFont`) — not something a plugin can write.

---

## 4. Parameters

`settings` are the options the user sees on the plugin page, and the secondary
knobs shown next to the pack in its settings row.

| field         | meaning                                       |
|---------------|-----------------------------------------------|
| `key`         | stable name                                   |
| `label`       | shown in the UI                               |
| `type`        | `toggle`, `select`, `range`, `text`, `color`  |
| `default`     | initial value                                 |
| `options`     | for `select`: `{value, label, description?}`  |
| `description` | one line under the control                    |
| `min/max/step`| for `range`                                   |

Parameters belong to the plugin, not to the app: each pack keeps its own values
(stored in the plugin's `meta.json`), so switching back to a pack restores the
tuning you left it at. They apply only while that plugin is the selected one.
Unknown setting types and duplicate keys are ignored by `PluginParser`.

---

## 5. Secondary values a plugin may write

A plugin can adjust these **while it's selected** (applied through
`SettingsRepository.selectIconPlugin` / `selectFontPlugin`). Nothing else —
never accounts, network, playback, library or files.

**icons:**

| key           | values                                    |
|---------------|-------------------------------------------|
| `iconVariant` | `solid \| outline \| flat`                |

**font:**

| key          | values                       |
|--------------|------------------------------|
| `fontScale`  | 0.85–1.15                    |
| `fontWeight` | `regular \| medium \| bold`  |

Never writable by a plugin: `iconPack`, `appFont`, `themeAccent`,
`dynamicTheme`, and the rest of the app's own settings. Those are the user's.

Every key has one parse + clamp function (`PluginValues` / `PluginSecondaryValues`).
A typo can only produce a valid value or be ignored — never a crash. A hand
edit in the settings screen wins over a plugin's value and stays after another
pack is selected (the normal settings are the source of truth; selecting a
plugin only writes them once).

---

## 6. Icon packs

Icons are declared **by name, one field each** — never inferred from filenames.
Variant names map to the app's icon styles; role names map to the app's
`FoamIconRole` entries (normalized: `heartFilled` → `HEART_FILLED`).

```json
"icons": {
  "solid": {
    "play":          "icons/solid/play.svg",
    "pause":         "icons/solid/pause.svg",
    "heartFilled":   "icons/solid/heart.svg"
  },
  "outline": {
    "play":          "icons/outline/play.svg",
    "pause":         "icons/outline/pause.svg"
  },
  "flat": {
    "play":          "icons/flat/play.svg",
    "pause":         "icons/flat/pause.svg"
  }
}
```

- An icon plugin must declare at least one variant.
- Packs may be partial: roles the pack does not draw keep the default icon for
  that role and render semi-transparent in the settings preview grid.
- SVG files are parsed by `PluginIconLoader` (path, circle, rect, line,
  polygon/polyline elements + viewBox). Colors are discarded — the app tints
  icons itself. Android vector XML files (`<vector>` / `pathData`) are also
  supported. Raster assets fall back to the default pack; they still work as
  banners/previews.
- `iconVariant` is the only knob a pack gets for free: the user (or the pack's
  own parameters) picks which declared variant is rendered.

---

## 7. Font

```json
"kind": "font",
"assets": {
  "regular":    "fonts/Sora-Regular.ttf",
  "bold":       "fonts/Sora-Bold.ttf",
  "italic":     "fonts/Sora-Italic.ttf",
  "boldItalic": "fonts/Sora-BoldItalic.ttf"
},
"weights": { "300": "fonts/Sora-Light.ttf", "600": "fonts/Sora-SemiBold.ttf" },
"license": "OFL-1.1",
"licenseUrl": "https://openfontlicense.org"
```

- `regular` is the only required file (`PluginParser` rejects a font plugin
  without one). Missing weights are synthesised by the platform (bold drawn
  thicker, italic slanted) — never a crash.
- `.ttf` and `.otf`.
- Loaded off the main thread and verified with `Typeface.createFromFile`
  (`PluginFonts.resolve`); a broken file is skipped, the app keeps its own
  font, and the plugin page shows the warning.
- The whole app follows the selected font; there is no per-surface scoping.
- `fontScale` nudges global text size 0.85–1.15 for fonts with unusual metrics.
- Glyph fallback goes to the system font, so missing CJK/emoji glyphs still
  render.
- `license` is required by the format and shown on the plugin page. A plugin
  without it is installable but flagged; the app is GPLv3 and fonts must be
  redistributable.

---

## 8. Navigation bar shaders

```json
"kind": "navbar",
"shader": "frosted.agsl",
"bubbleShader": "frosted-bubble.agsl",
"settings": [
  { "key": "blur", "label": "Blur", "type": "range", "min": 0, "max": 30, "step": 1, "default": 14 }
]
```

- A navbar plugin **must** declare `shader`: a relative path to an AGSL file
  (Android Graphics Shading Language, `half4 main(float2 coord)`), compiled at
  runtime by `android.graphics.RuntimeShader`. Shaders need Android 13+; on
  older devices every navbar plugin renders the default solid look.
- The shader replaces the bar's solid background entirely. With bubble mode
  on, a second shader instance renders the selection pill. A plugin may
  declare an optional `bubbleShader` asset (an AGSL file with the same
  contract) drawn instead of the main shader for the pill; without one the
  main shader is reused.
- The shader also renders the mini player card's container (its solid
  `surfaceVariant` background) in the docked and floating navbar modes: same
  contract, the element rect is the card's, which expands to the window and
  fades out behind the full player. In the attached mode the card's container
  is the bar's surface extension, already covered by the bar shader.
- The selection lives in Settings > User interface > Navigation bar, in an
  enum listing **Default** plus every installed navbar plugin.

**Uniform contract** — every navbar shader can rely on:

| uniform                        | meaning                                                     |
|--------------------------------|--------------------------------------------------------------|
| `uniform shader chrome;`       | the pixels behind the element: the app's backdrop layers plus the screen content, cropped to the element's rect (the navbar itself is excluded, so a shader never samples itself) |
| `uniform float2 size;`         | the element's size in px (the bar surface — including its extension — or the mini player card container) |
| `uniform float radius;`        | corner radius in px (0 for the docked bar, the surface's rounding otherwise) |
| `uniform float4 accentColor;`  | the app's current accent color (straight alpha, 0–1)        |
| `uniform float4 surfaceColor;` | the app's surface color, not tinted                         |

The `chrome` sampler is only valid in `0..size`; clamp sample coordinates
(`clamp(p, 0, size - 1)`). The element's shape is **not** pre-masked: the
shader must return transparent outside the silhouette it wants, using
`radius` to match the bar's corners — see
`builtin/navbar-glass/glass.agsl`.

**Custom uniforms** — every `settings` entry becomes a uniform named by its
`key`, fed live from the plugin page's controls:

| setting type | uniform                                        |
|--------------|------------------------------------------------|
| `range`      | `uniform float <key>`                          |
| `color`      | `uniform float4 <key>` (straight alpha, 0–1)   |
| `toggle`     | `uniform float <key>` (0 or 1)                 |
| `select`     | `uniform float <key>` (option index)           |

Names the shader does not declare — or that the compiler strips as unused —
are skipped silently, so a shader can use any subset of the contract. The
values of `range` settings the shader does **not** declare as uniforms are
consumed by the app instead: a `blur` setting on a shader that has no `blur`
uniform drives the platform's hardware backdrop blur, chained ahead of the
shader (a true blur, far cheaper than sampling taps inside the shader). A
shader that declares `uniform float blur;` keeps doing its own sampling blur.

---

## 9. Install, select, remove, update

1. **Add** — a link, a zip, or a GitHub repo. The app reads `manifest.json`
   and shows a preview sheet: name, kind, version, author, description, file
   count and warnings. Nothing is installed until the user confirms.
2. **Available, not applied.** After install the plugin shows up in the
   matching settings list, next to `System`. The app looks exactly the same
   as before.
3. **Select** — in the settings screen, or with "Use this pack"/"Use this
   font" on the plugin page. That writes the normal setting
   (`iconPackId = remote.neon-icons`, `appFont = …`) and applies the plugin's
   secondary values.
4. **Several installed, one selected.** Nothing is disabled. Installing a
   second pack leaves the first one selected; removing a pack that isn't
   selected changes nothing at all.
5. **User wins.** Values set by hand in the settings screen override the
   plugin's and stay when another pack is selected.
6. **Remove** — if the removed plugin is the selected one, the app falls back
   to `System` (default pack / system font) and says so first. Its assets,
   parameters and variant choice are deleted. Removing a non-selected plugin
   needs no confirmation. Built-in plugins cannot be removed.
7. **Enable/disable** — the plugin page's hero card has a switch.
   Turning a plugin off makes it unavailable in its settings screen (a selected
   one falls back to the default look first); its files, parameters and add
   date are kept, and turning it back on makes it available again without
   re-selecting it.
8. **Update** — GitHub/link plugins are checked at most every 6 h
   (`PluginInstaller.UPDATE_CHECK_INTERVAL_MS`). An "update" pill appears in
   Settings > Plugins; updating keeps parameters, selection and add date.
   For direct links the manifest fingerprint (SHA-256 of `manifest.json`) is
   compared, so any edit produces an update even when `version` wasn't bumped.
   For GitHub, the latest release's asset id is compared, so a re-uploaded zip
   still reaches users.

---

## 10. Built-in plugins

Plugins can ship inside the APK under `src/main/assets/builtin/<folder>/`,
each with a `manifest.json`. They are parsed by `BuiltinPlugins`, listed first
in every picker, cannot be removed, and their `id`s are reserved — a
downloaded plugin with a built-in `id` is refused so it can never replace the
shipped one.

The built-in font pack **Sora** (`builtin/font-sora`) demonstrates the format:
a single `Sora.ttf` declared as `regular`, with the platform synthesising the
other weights.

To ship another built-in plugin, add a folder under `assets/builtin/` and list
it in `BuiltinPlugins.BuiltinFolders`.

---

## 11. Screens (app side)

- **Settings > Plugins** (`PluginsSettingsScreen`): every installed plugin
  grouped by kind, with version, in-use state and an update pill; each card
  shows the plugin's `icon` image (or its first letter) on the left.
  "+ Add a plugin" opens the link / GitHub / zip flow.
- **Plugin page** (`PluginDetailScreen`): hero card with the `banner` image
  (falling back to `icon`, then the kind's own mark, then the first letter)
  and the `gallery` images under the description, identity,
  "Use this pack"/"In use", live preview (icons: real control rows; font:
  sample text at three sizes), the author's parameters, coverage
  ("38 of 40 icon roles"), plugin info (kind, version, source, assets,
  license), update check and removal.
- **Settings > Appearance > Icons** (`IconSettingsScreen`): one card per pack
  with variant pills and a full role grid, then the global icon controls.
- **Settings > Appearance > Font** (`FontSettingsScreen`): `System` plus every
  installed font with a checkmark on the active one, then text size, weight
  and scope, then font licenses.

Selection is a normal radio choice in the settings screens, so installed packs
behave exactly like the built-in styles do today.

---

## 12. Distribution

```
github.com/you/neon-icons
  plugin/manifest.json
  plugin/icons/...
  releases/v1.0/neon-icons.foamplugin.zip   ← filename must contain "foamplugin"
```

Paste the repo link → FoamPlayer resolves the newest release via the GitHub
API → downloads the `.zip` asset whose name contains `foamplugin`. Only HTTPS
downloads are allowed. `gh release upload v1.0 x.zip --clobber` is the whole
release process.

---

## 13. Module map

| file                | responsibility                                                       |
|---------------------|----------------------------------------------------------------------|
| `PluginKind`        | kinds, shipped vs reserved                                            |
| `PluginManifest`    | parsed manifest + parameters model                                    |
| `PluginParser`      | strict on invariants, forgiving on unknowns; PWA detection            |
| `PluginPaths`       | relative path normalization + allowed extensions                      |
| `PluginJson`        | tolerant JSON accessors ("12" and 12 both work)                       |
| `PluginValues`      | parse + clamp for every writable key; never throws                    |
| `PluginZip`         | unpacking with the format limits + manifest fingerprint               |
| `PluginHttp`        | minimal HTTPS client with response caps                               |
| `PluginSource`      | where a plugin came from (built-in / local / link / GitHub)           |
| `PluginPreview`     | a validated, not-yet-installed package                                |
| `PluginStore`       | persistence under `filesDir/plugins` + per-plugin `meta.json`         |
| `PluginInstaller`   | add flows (zip / link / GitHub) + update discovery                    |
| `PluginManager`     | app-facing API: plugins flow, install, remove, parameters, updates    |
| `PluginAssets`      | asset reads for installed and built-in plugins                        |
| `PluginIconLoader`  | SVG / vector-XML → Compose `ImageVector`                              |
| `PluginImageLoader` | raster / vector plugin images → `PluginImage`                         |
| `PluginFonts`       | font face resolution + `Typeface.createFromFile` verification         |
| `BuiltinPlugins`    | APK-shipped plugins (`assets/builtin/`)                               |
| `PluginException` / `PluginNetworkException` | user-facing errors                     |

App-side integration lives in the `:app` module:
`di/PluginModule.kt` (Hilt), `ui/iconpacks/InstalledIconPack.kt`,
`ui/theme/PluginTypography.kt`, the settings screens under
`ui/screens/settings/`, and the selection/applies logic in
`data/repository/SettingsRepository.kt`.
