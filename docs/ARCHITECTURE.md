# Architecture

HDR Studio is deliberately a single-module Android app. Everything that touches
pixels, JPEG bytes or metadata lives in-process and works offline.

```mermaid
flowchart TD
    A[Photo picker URI] --> B[ImageLoader.copyToCache]
    B --> C[ImageFileInspector]
    C --> D[EXIF / XMP / IPTC / ICC / JPEG markers]
    B --> E[ImageDecoder -> upright sRGB bitmap]
    E --> F[HdrProcessor]
    G[HDR params or imported hdrgm tags] --> F
    F --> H[base SDR bitmap]
    F --> I[half-resolution gain map]
    H --> J[HdrPreview.withGainMap]
    J --> K[Real HDR preview on API 34+ HDR displays]
    H --> P[HistogramComputer]
    I --> P
    P --> Q[SDR % + HDR EV scopes in output ICC space]
    H --> L[UltraHdrEncoder]
    I --> L
    D --> M[ExifHelper / XmpWriter / IptcCodec / ICC]
    M --> L
    L --> N[MediaStore Pictures/HDR Studio]
    N --> O[Local structure verification]
```

## 1. Input and color handling

`ImageDecoder` decodes the selected file at a bounded target size. EXIF
orientation is applied by the decoder, so the pipeline always sees upright
pixels. If the decoded bitmap has a wide-gamut color space, it is drawn through
a software Canvas into a default sRGB bitmap; this lets Skia perform the
color-space conversion before the CPU pipeline reads pixels. Input is therefore
sRGB-encoded when it reaches `HdrProcessor`.

The export profile is resolved separately by `IccProfiles`:

| Mode | Pixel handling | ICC written |
| --- | --- | --- |
| sRGB | sRGB transfer encoding | bundled sRGB profile |
| Display P3 | linear matrix sRGB → P3 primaries, sRGB transfer | bundled Display P3 profile |
| Rec.2020 | linear matrix sRGB → BT.2020 primaries, BT.2020 OETF | bundled Rec.2020 profile |
| Custom | no conversion; pixel values remain sRGB-encoded | user `.icc` bytes |

The three bundled profiles come from
[Compact ICC Profiles](https://github.com/saucecontrol/Compact-ICC-Profiles)
(CC0). Custom profiles are validated as RGB `acsp` ICC files and are embedded
as metadata only. Live previews are always shown in sRGB so they remain
comparable while changing the output profile.

## 2. SDR base processing

Each source channel is decoded with the sRGB EOTF, multiplied by
`2^brightnessEv`, then contrast is applied around middle gray in linear light:

```text
b = sRGB_to_linear(s)
b = b * 2^brightnessEv
b = 0.18 * (b / 0.18)^contrast       (b > 0)
b = clamp(b, 0, 1)
```

The base SDR image is written using the chosen output profile. Translucent
input pixels are composited over white before processing.

## 3. Gain map

The highlight mask uses perceptual sRGB luma of the processed base:

```text
luma = 0.2126*R' + 0.7152*G' + 0.0722*B'
t    = clamp((luma - 0.55) / 0.45, 0, 1)
mask = t*t*(3 - 2*t)                (smoothstep)
shape = mask ^ shapeGamma
stored = shape ^ mapGamma
```

- For generated tags, `shapeGamma = mapGamma = HDR Gamma slider`.
- With imported tags, `shapeGamma = mapGamma = imported hdrgm:Gamma`.
- In both cases a compliant decoder computes
  `recovery = stored ^ (1 / mapGamma) = shape`, so the visual curve and the
  metadata are self-consistent.

The gain map stores `stored` in all three channels of a half-resolution
ARGB_8888 bitmap (so it compresses as a gray JPEG). Decoders interpolate or
sample it back to the primary resolution.

The log-domain range and display headroom come from either:

- generated tags: `GainMapMin=0`, `GainMapMax=log2(ratio)`,
  `HDRCapacityMin=0`, `HDRCapacityMax=log2(ratio)`, offsets `1/64`,
  `BaseRenditionIsHDR=False`; or
- imported tags verbatim, after validation (`BaseRenditionIsHDR` must not be
  `true`, `GainMapMax > GainMapMin`, `Gamma > 0`,
  `HDRCapacityMax > HDRCapacityMin`).

The base SDR plus `shape` reconstructs HDR luminance by the Ultra HDR formula:

```text
log_boost = GainMapMin*(1 - recovery) + GainMapMax*recovery
HDR = (SDR + OffsetSDR) * 2^(log_boost * display_weight) - OffsetHDR
```

The generated base image intentionally contains no values above 1.0. The
conversion expands existing highlights; it does not invent detail in clipped
areas.

### Preview

On Android 14+, `HdrPreview` copies the base bitmap and attaches an
`android.graphics.Gainmap` configured with the same ratios, gamma, offsets and
capacity thresholds. The Activity requests
`ActivityInfo.COLOR_MODE_HDR` when `Display.isHdr` is true. Compose then draws
the bitmap normally and the hardware compositor can apply the gain map. On
older systems, or non-HDR displays, the copy simply renders as SDR. The SDR
panel and SDR/export bitmaps never have a gain map attached.

## 4. Ultra HDR (JPEG_R) container

`UltraHdrEncoder` compresses the base and gain map with `Bitmap.compress(JPEG)`
and assembles the final bytes itself. No native library is used.

```text
primary JPEG
  SOI
  APP0 JFIF
  APP1 EXIF            (optional, rebuilt by ExifHelper)
  APP1 XMP             (GContainer + hdrgm:Version + preserved user XMP)
  APP2 ICC_PROFILE      (one or more chunks, optional)
  APP13 Photoshop/IPTC  (optional)
  APP2 ISO 21496-1      (version-only signal, 4 bytes)
  DQT / SOF / DHT ...   (copied from base JPEG)
  APP2 MPF              (indexes primary + gain map)
  SOS ... EOI
gain map JPEG
  SOI
  APP1 XMP             (hdrgm gain metadata)
  APP2 ISO 21496-1      (full metadata)
  (gain JPEG after removing its own SOI)
```

Metadata segments are inserted before the quantization tables and the MPF
segment is inserted immediately before SOS. This keeps all offset arithmetic
self-contained:

- GContainer `Item:Length` = total byte length of the secondary image
  (including its SOI).
- MPF `NumberOfImages = 2`.
- MPF primary entry: attributes `0x00030000`, size = complete primary size,
  offset 0.
- MPF secondary entry: attributes 0, size = secondary size, offset =
  `secondary_start - tiff_header_offset`, where the TIFF header is the `MM` at
  `segment_start + 8`.
- MP Entry array starts at TIFF offset 50 (absolute offset 54 inside the APP2
  payload); the APP2 segment length is 88 and the MPF payload is 86 bytes.
- XMP uses the public hdrgm namespace `http://ns.adobe.com/hdr-gain-map/1.0/`.
  The primary image declares `hdrgm:Version="1.0"` and a GContainer directory;
  the secondary image carries the full gain metadata.
- ISO 21496-1 uses the APP2 namespace
  `urn:iso:std:iso:ts:21496:-1\0`. Values are stored as independent reduced
  rational pairs: base/alternate HDR headroom, then per-channel gain map
  minimum, maximum, gamma, base offset and alternate offset. The single-channel
  flag layout is used.

If a preserved source XMP packet would make the primary APP1 segment exceed
JPEG's 65533-byte payload limit, XMP preservation is skipped for that export
while the regenerated Ultra HDR XMP is still written. The export summary then omits XMP; the Ultra HDR structure check still passes.

Reference: [Ultra HDR Image Format](https://developer.android.com/media/platform/hdr-image-format).

## 5. JPEG inspection and Ultra HDR detection

`JpegScanner` is a small marker walker. It follows APPn segments, records the
first SOF dimensions, and scans entropy-coded data (stuffing, restart markers,
multi-scan progressive files) to find EOI. It then repeats for appended JPEG
images, which is how a primary + gain map pair is represented.

`ImageFileInspector` combines the marker scan with:

- primary and secondary XMP (`hdrgm`) parsing;
- ISO 21496-1 APP2 decoding when XMP is incomplete;
- XMP GContainer `Item:Length` reading;
- MPF version/count reading;
- EXIF, ICC and IPTC presence flags.

A file is classified as Ultra HDR when it has a second gain-map image **and**
at least one of: hdrgm metadata, a GContainer gain-map declaration, or ISO
21496-1 metadata. On Android 14+, `Bitmap.hasGainmap()` provides a second
system-level signal after decoding a 512px-sampled copy. The UI labels the
result Ultra HDR if either signal detects a gain map, and reports both signals
separately so a parser-only or system-only match is visible.

Detection never uploads bytes. The scan operates on a temporary copy under the
app's private cache directory.

## 6. Local HDR scheduling check

`DeviceProbe` reads public Android APIs:

- `Display.HdrCapabilities.getSupportedHdrTypes()` and luminance preferences
- `Display.Mode.getSupportedHdrTypes()` on API 34+
- `Display.isHdr()` / `Display.isWideColorGamut()` (used to derive the color-mode capability row)
- `Display.isHdrSdrRatioAvailable()` / `Display.getHdrSdrRatio()` on API 34+
- `Window.getColorMode()`

The conclusion matrix:

| Screen HDR | Window requests HDR | Live ratio | Result |
| --- | --- | --- | --- |
| No | — | — | 屏幕不支持 HDR |
| Yes | No | — | 应用窗口未请求 HDR |
| Yes | Yes | 可读且 > 1.01× | HDR 调度已生效 |
| Yes | Yes | 可读且 ≤ 1.01× | HDR 尚未生效 |
| Yes | Yes | API < 34 / unavailable | 无法确认调度效果 |

The check page uses the same side-by-side layout popularised by Coolapk's HDR
test: a plain `SDR` panel and an `HDR STUDIO / HDR` panel, both dark cards with
white labels. The right panel is a 4× gain-map bitmap rendered through the
system Gainmap API; on a working HDR pipeline its white label is visibly
brighter than the left one. Below the panels the page shows the live HDR/SDR
ratio, available color modes (derived from public `isHdr` and
`isWideColorGamut` flags) and supported HDR types. A button toggles the window
between `COLOR_MODE_HDR` and `COLOR_MODE_DEFAULT` for comparison. The HDR
window request is restored on leaving the page.

Limitations: third-party apps cannot read HDR tone-mapping or vendor scheduling
state. The live ratio is the authoritative public signal, and it only exists on
Android 14+. Power save, brightness, display mode and OEM policy can all change
the result.

## 7. Metadata

### EXIF

`ExifHelper` creates a fresh ExifInterface on a tiny temporary JPEG, writes
`Orientation=1` and the actual output dimensions, then copies a curated set of
well-known fields. Fields are grouped:

- image description, artist, copyright, user comment, resolution
- capture time fields (DateTime, DateTimeOriginal, offset, subsec)
- GPS fields (coordinates, altitude, timestamp, direction, destination, …)
- camera/lens/exposure fields (make, model, lens, aperture, shutter, ISO, …)

Only enabled groups are copied. Unknown vendor blocks, MakerNotes and
thumbnails are not preserved. The resulting Exif APP1 payload is then placed in
the primary image before XMP.

### XMP

Source primary-image XMP is sanitized: hdrgm/Container/Item namespaces,
Container directories, old orientation/dimension tags and foreign prefixes bound
to HDR namespaces are removed. The remaining RDF descriptions keep creator,
rights, rating and other non-HDR properties. The regenerated GContainer +
hdrgm description is appended. The result is a single APP1 XMP packet.

Because arbitrary XMP can contain extra timestamp, GPS or camera attributes that
do not have an exact counterpart in the curated EXIF lists, source XMP is only
carried over when capture time, location and camera parameter preservation are
all enabled. If any of those groups is disabled, XMP preservation is skipped
entirely. This avoids leaking hidden metadata while still allowing EXIF groups
to be selected independently.

### IPTC

IPTC is stored as a Photoshop 8BIM resource with ID `0x0404` inside JPEG APP13.
The IIM stream begins with Coded Character Set `1:90 = ESC % G` (UTF-8) and
supports Object Name (2:05), Keywords (2:25, repeatable), By-line (2:80), City
(2:90), Province (2:95), Country (2:101), Headline (2:105), Credit (2:110),
Copyright (2:116), Caption (2:120) and Date Created (2:55). The parser follows
the matching 8BIM/IIM layout.

### ICC

JPEG ICC chunks follow the standard `ICC_PROFILE\0` + sequence + count format,
split at 65,519 bytes per APP2 segment. Built-in bytes are bundled assets; CUSTOM
bytes are copied into `filesDir/custom_profile.icc` and referenced by absolute
path in SharedPreferences.

## 8. Live histogram scope

The histogram is computed as part of the same preview job that produces the
SDR/HDR comparison images, so it always describes the parameters currently on
screen. It is not computed from a cached bitmap from a previous edit.

- **Color space** — the histogram target is the currently selected output ICC
  profile. Built-in sRGB, Display P3 and Rec.2020 apply their RGB-to-XYZ luma
  weights and their transfer function (BT.2020 OETF for Rec.2020). A custom ICC
  is metadata-only, so its histogram is computed in sRGB and the UI explicitly
  says so. The color conversion runs on the SDR preview base, which means a P3
  histogram is not simply the sRGB histogram relabeled.
- **SDR scope** — 256 bins over 0–100 % in the target space: R, G, B and
  luminance Y in 8-bit target-encoded units. Axis labels are percentages.
- **HDR scope** — the base is converted to target-linear RGB, the gain-map
  stored values are decoded with the effective `hdrgm` range/gamma, and the
  offsets are applied per the Ultra HDR formula. R, G, B and target-weight
  luminance are converted to EV relative to SDR white and binned on an
  −8 EV … even-positive-stop axis (at least +4 EV, extended from imported gain
  tags when needed). A dashed line marks 0 EV = SDR white. HDR uses full content
  gain, not the current panel headroom.
- **Sampling** — a systematic pixel sample is used (budget 300,000 samples) so
  sliders remain responsive on a phone. Counts are kept raw in 256-bin arrays;
  the chart normalizes to linear or logarithmic heights at draw time. Log
  scaling is the default because it keeps low-frequency shadow detail visible.
- **Readouts** — SDR shows channel shadow/highlight clipping, P50 and P99
  percentages. HDR shows the share above SDR white, peak EV, P50 and P99 EV.
  Clipping uses an any-channel test for SDR; HDR highlight usage uses luminance
  above 0 EV.
- **State** — `HdrUiState` carries both scopes. Switching the SDR/HDR toggle
  swaps the chart and preview instantly from cached data; changing an HDR
  parameter or the ICC profile triggers a new preview job and therefore a new
  histogram.

The JVM suite (20 tests) includes the histogram EV bounds, tick generation and
quantile math; the bitmap sampling pass itself is Android-only and validated
on-device.

## 9. Predictive-back navigation

Back navigation is derived from the single route pair `(tab, subScreen)`: from
any secondary page the target is the same tab's main route, from Settings or
About it is Edit, and from Edit the app leaves back handling to the system.

`PredictiveBackHandler` exposes `Flow<BackEventCompat>`. While the gesture is
active, the target route is composed in a layer below the current route with
its own page background, so the gesture reveals the real destination rather
than a placeholder. The current layer is transformed in a `graphicsLayer` from
the platform progress (scale down to 0.92, translate up to 18 % of width in the
swipe-edge direction, fade with `1 - progress²`, rounded corners and shadow).
The route content itself is not recomposed by progress updates.

On cancellation, the progress springs back to zero before the destination
layer is removed. On completion, any remaining progress is animated to one,
`ViewModel.goBack()` is invoked, and the destination preview stays for 260 ms
while the existing 220 ms route Crossfade settles underneath. A short serial
check prevents an old cleanup coroutine from removing a newer gesture's preview.

The handler is disabled on the Edit main route, which lets the activity's
predictive-back exit run (manifest sets `enableOnBackInvokedCallback="true"`).
Toolbar back buttons keep using the normal route Crossfade. The app currently
has only one secondary level, so the target mapping is intentionally small;
future nested routes would need to extend `backDestinationFor`.

## 10. Memory and failure behavior

- Preview source size: longest side ≤ 1280 px and ≤ 1.6 MP (keeps the histogram
  pass fast enough for live slider feedback).
- Export source size: longest side ≤ 6000 px and ≤ 16 MP.
- Gain map: half-resolution; ARGB_8888 with equal R/G/B so it encodes as JPEG.
- All export work happens on `Dispatchers.IO` / `Dispatchers.Default`; only
  state commits return to the UI.
- `OutOfMemoryError` and codec errors are caught and reported through the
  in-app snackbar; partially written MediaStore rows are deleted.
- Export uses a private copy of the source file, so starting another import
  while an export is running cannot corrupt the export.
- Rotation and color-mode configuration changes are handled without destroying
  the Activity; the ViewModel keeps image state.

## 11. Testing strategy and gaps

The JVM tests construct synthetic JPEG byte streams and exercise:

- marker/entropy scanning across concatenated images;
- MPF tag/entry offset arithmetic;
- GContainer length vs. actual secondary image length;
- XMP, ISO 21496-1 and IPTC round trips;
- XMP sanitization;
- the gamma/gain monotonicity and tag override rules;
- resolution budgeting and color matrix white-point preservation;
- live-histogram EV bounds, axis ticks and quantile calculations.

A fake 1×1 ExifInterface target is exercised only at runtime because
`androidx.exifinterface` requires Android classes. True HDR rendering, window
color-mode scheduling and MediaStore writes likewise require a physical device.
Manual verification steps are listed in the README. If you change a byte-level
format path, add a unit test and validate an exported file on at least one
Android 14+ device with a HDR-capable display.
