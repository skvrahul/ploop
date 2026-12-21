# ploop logo assets — v1.0

This is an editable, hand-redrawn vector interpretation of the approved ploop identity concept. The linked-loop symbol and custom lowercase wordmark are filled SVG paths: no raster images, live fonts or external dependencies. The preview is provided for reference; use the individual vector files in design work.

## Pick the right file

| Need | File |
|---|---|
| Primary logo on charcoal or dark backgrounds | `svg/ploop-lockup-dark.svg` |
| Primary logo on white or light backgrounds | `svg/ploop-lockup-light.svg` |
| Single-color printing and engraving | `svg/ploop-lockup-black.svg` or `svg/ploop-lockup-white.svg` |
| Compact navigation, avatar, favicon | `svg/ploop-symbol-*.svg` |
| Wordmark only | `svg/ploop-wordmark-*.svg` |
| Rounded icon for presentation | `svg/ploop-icon-dark.svg` or `svg/ploop-icon-mint.svg` |
| Square iOS or general app icon master | `platform/ploop-app-icon-dark.svg` or mint alternative |
| Android adaptive icon | `platform/android-adaptive-{foreground,background,monochrome}.svg` |

Transparent PNGs are provided for all lockups, wordmarks and standalone symbols. Square app icon PNGs are opaque RGB and available at 1024, 512 and 192 px. Rounded preview icons have transparent corners; do **not** use them as iOS App Store masters (let the OS apply its mask). Android adaptive layers use a 108 × 108 coordinate space; preview the mask on real devices and integrate these into the project's actual resource configuration. SVG itself is not an Android VectorDrawable.

## Colors

- Brand mint — #7DE2B5
- Charcoal — #101618
- Off-white — #F1F5F4
- Forest — #146B46
- Monochrome — #000000 / #FFFFFF

Default recommendation: mint symbol and off-white wordmark on charcoal; dark forest lockup on a light background. Preserve the exact mark silhouette and wordmark spacing. Do not recolor the identity according to recovery/health status.

## Minimum size and spacing

Suggested starting points, subject to real-device checks: symbol ≥24 px, horizontal lockup ≥120 px wide (prefer 140+). Use at least one tenth of the symbol height as clear space on all sides. Never stretch, rotate, add texture, gradients, outlines or shadows to the logo. At very small sizes, choose the symbol alone. All logo variants except icon tiles and the preview are transparent.

## Figma and engineering

Import SVGs directly into Figma as editable vectors. Use SVGs as the source of truth. The text in the wordmark is already outlined, so no font needs installing. For iOS/Android, wire the appropriate exported asset into the project's asset catalog/resource pipeline, then test platform-specific masking, contrast, icon sizes and launch/splash presentation.

The artwork is a vector reconstruction rather than a pixel-identical trace of the AI-generated concept. Geometry has been normalized for consistency across the entire suite. Brand/legal clearance and app-store/device integration have not been performed.
