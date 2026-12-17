# VOID design system

About 95% monochrome, with one red accent. Built for a 43" 1080p panel whose UI renders at **1280×720 px, 213 dpi =
960×540 dp** (measured). Implemented in `res/values/{colors,dimens}.xml` and `ui/design/Tokens.kt`; keep the three in sync.

## Colour

| Token | Value | Use |
|---|---|---|
| `void_bg` | `#080808` | window and drawer background |
| `void_surface` | `#111111` | menu panel |
| `void_tile` | `#1B1B1D` | tile at rest, panel stroke |
| `void_tile_focused` | `#F5F5F5` | focused tile / row / button disc |
| `void_text` | `#F5F5F5` | primary text, clock, wordmark, monochrome logos at rest |
| `void_text_secondary` | `#969696` | date, AM/PM, values, unfocused drawer labels |
| `void_on_focused` | `#080808` | logos and text on a focused surface |
| `void_accent` | `#FF3B30` | wordmark square, reorder mark, hidden-app mark. Nothing else |

Monochrome artwork: VOID turns each app's banner (or icon) into an alpha mask by separating the logo from its
background (`core/MonoMask.kt`). Off-white at rest, near-black when focused. Art that can't be separated cleanly
(coverage < 2% or > 80%) falls back to the app name in text. "Original" artwork is a per-user option.

## Type

- **Dot matrix**, drawn rather than loaded from a font file: the wordmark, clock and numerals. `core/DotMatrixFont.kt` holds
  original 5×7 glyphs (0–9, A–Z, `:` `.` `-`). `ui/dot/DotMatrixView` draws every dot in one `drawPoints` call with round
  caps. Wordmark: pitch 3.4 dp, dot 2.6 dp. Clock: pitch 12 dp, dot 9 dp (about 84 dp tall).
- **Everything else**: system `sans-serif` / `sans-serif-medium` (Roboto on this TV). No bundled or downloaded fonts.
- Sizes (sp): title 24–30, row 17, tile label 15, date 20, menu title 15.

## Layout (dp)

- Safe area: 48 horizontal, 32 top, 28 bottom (about 5% horizontal overscan margin).
- Tile 132×80, radius 12, 12 gap. Six tiles plus gaps = 864 = the width inside the safe area. Focus ring: 4 dp gap, 2 dp stroke.
- Clock block starts 104 dp from the top. Date 22 dp below the clock.
- Drawer: 6-column grid, the same tiles with labels always visible.
- Menu: 340 dp panel, 48 dp rows, radius 16. Settings: 38% heading column, 62% list, 52 dp rows.

## Home regions (exactly four)

1. Wordmark plus red square (top-left).
2. Inputs (only if a TV-input app exists) and Settings line icons (top-right). Disc fills off-white on focus.
3. Clock (system 12/24 h by default, AM/PM shown small and secondary, no seconds, no blinking colon) and date
   (locale's best "EEEE d MMMM" pattern).
4. Dock: installed favourites, then the All apps tile (3×3 dot grid).

## Focus

Focused tile: fill `#1B1B1D` → `#F5F5F5`, art `#F5F5F5` → `#080808`, outer ring, scale 1.06 (Subtle: 1.04), label fades
in below it (dock) or brightens (drawer). Focus never disappears, and parents don't clip it (`clipChildren=false`).
Rows and menu items invert the same way through state-list drawables.

## Motion

| Token | Standard | Subtle |
|---|---|---|
| focus / scale | 140 ms | 120 ms |
| colour | 120 ms (leads scale) | 100 ms |
| drawer in | 200 ms (fade + 24 dp rise) | 180 ms |
| menu in / out | 150 / 120 ms (fade + 0.96→1 scale) | 130 / 110 ms |

Ease-out (`DecelerateInterpolator(1.6)`). Only transform, alpha and colour change, never layout. Every animation can be
interrupted and retargets from its current value, so held keys never queue animations. **Reduced motion**, either VOID's
setting or the system animator scale set to 0, makes every transition instant.

## Accessibility

Tiles expose the app name as their content description. Decorative views (dots, marks) are hidden from TalkBack. The clock
announces the time in the system format. Headings are marked as headings (API 28+). Layers underneath (home under
drawer/menu) are hidden from accessibility while covered. There are no hover-only or touch-only actions: every action is
reachable with the D-pad, and the MENU key is an alternative to long-press OK.
