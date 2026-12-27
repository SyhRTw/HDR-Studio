# Third-party notices

HDR Studio's own source code is released under the MIT License (see [LICENSE](LICENSE)).
The app bundles or depends on the following third-party works:

| Component | Author / Project | License | Use |
| --- | --- | --- | --- |
| AndroidLiquidGlass / Backdrop | Kyant0 — https://github.com/Kyant0/AndroidLiquidGlass | Apache-2.0 | `io.github.kyant0:backdrop:2.0.2`, rendering the liquid-glass bottom bar |
| Shapes | Kyant0 — https://github.com/Kyant0/Shapes | Apache-2.0 | `io.github.kyant0:shapes:1.2.1`, capsule geometry used by the bottom bar |
| Jetpack Compose, AndroidX, Material Components | The Android Open Source Project | Apache-2.0 | UI, lifecycle, ExifInterface |
| Kotlin & kotlinx.coroutines | JetBrains s.r.o. | Apache-2.0 | Language, coroutines |
| Material Icons | Google / The Android Open Source Project | Apache-2.0 | UI icons |
| Compact ICC Profiles (`sRGB-v2-magic.icc`, `DisplayP3-v2-magic.icc`, `Rec2020-v2-magic.icc`) | saucecontrol — https://github.com/saucecontrol/Compact-ICC-Profiles | CC0-1.0 | Bundled color profiles in `app/src/main/assets/icc/` |

The Ultra HDR container layout, hdrgm XMP fields, MPF index and ISO 21496-1
gain-map metadata follow the public documentation:

* Ultra HDR Image Format v1.0 / v1.1 — Android Developers
  https://developer.android.com/media/platform/hdr-image-format
* CIPA DC-x 007-2009 Multi-Picture Format
* ISO/IEC 21496-1 (gain map metadata; implemented from public descriptions)

No source code from those specifications is included as a library; the encoder
and detector are HDR Studio's own implementation. The `libultrahdr` project was
consulted as a compatibility reference while developing the format code.

License texts are in [`licenses/`](licenses/):
* [Apache License 2.0](licenses/Apache-2.0.txt)
* [CC0 1.0 Universal](licenses/CC0-1.0.txt)

If you redistribute an APK or a modified source tree, keep this file, the
`licenses/` directory and the original license headers intact.
