# Design Guidelines — JSystems brand

Design system extracted from the live homepage of [jsystems.pl](https://jsystems.pl/) on 2026-12-03 (desktop viewport 1280 px, cookies declined, third-party chat and Cookiebot widgets excluded). Machine-readable values live in [`assets/design-tokens.json`](../assets/design-tokens.json); this document explains how to use them.

Values marked *derived* were not observed on the site and are proposed only to complete the palette.

## Assets

| File | What it is | Notes |
|---|---|---|
| [`assets/homepage.png`](../assets/homepage.png) | Full-page reference screenshot of the homepage | Visual reference for Manual QA comparisons |
| [`assets/logo.svg`](../assets/logo.svg) | JSystems wordmark, colour version (230 × 72) | Same artwork as [`assets/brand/jsystems.svg`](../assets/brand/jsystems.svg) |
| [`assets/favicon.png`](../assets/favicon.png) | Favicon, PNG 96 × 96 | Served by the site as `image/png` |
| [`assets/design-tokens.json`](../assets/design-tokens.json) | Colours, typography, spacing, radii, shadows, components | Source of truth for tokens |

No font files are stored in the repository: the brand font (Poppins) is loaded from Google Fonts, see [Typography](#typography).

## Colors

### Brand

| Token | Hex | Usage |
|---|---|---|
| `brand.primary` | `#800000` | The brand maroon. Primary buttons, links-as-CTA ("Kontakt"), icons, top bar, footer contact block |
| `brand.primaryDark` | `#5A0000` | Start of the brand gradient, pressed/hover states |
| `brand.primaryLight` | `#A00000` | End of icon gradient, hover highlight |
| `brand.primaryBright` | `#C00000` | End of the "HOT" badge gradient |
| `brand.logoRed` | `#ED1C24` | Logo only — do not use as a UI colour |
| `brand.logoGray` | `#656263` | Logo only |
| `brand.accent` | `#1565C0` | Secondary blue CTA ("Szkolenie dedykowane…"); use sparingly, at most one per screen |
| `brand.accentLight` | `#1976D2` | Middle stop of the blue CTA gradient |
| `brand.success` / `successBg` | `#2E7D32` / `#E8F5E9` | Positive status pill ("Wolne miejsca", "Gwarantowany") |
| `brand.warning` / `warningBg` | `#F57F17` / `#FFF8E1` | Warning status pill ("Ostatnie miejsca") |
| `brand.error` / `errorBg` | `#C62828` / `#FFEBEE` | *Derived.* Error messages and failed states, styled like the status pills |
| `brand.priceOnDark` | `#FF7A7A` | Prices on dark rows |

### Backgrounds

| Token | Value | Usage |
|---|---|---|
| `background.default` | `#FFFFFF` | Light sections, cards, inputs |
| `background.light` | `#DEDEDE` | Grey band behind testimonials |
| `background.dark` | `#0D1117` | Hero frame and rounded dark panels |
| `background.darker` | `#0B0F1A` | Full-width dark sections (course lists) |
| `background.darkSurface` | `#111827` | Image placeholders on dark |
| `background.topBar` | `rgba(128,0,0,0.92)` | Fixed top announcement bar |
| `background.brandOverlay` | `rgba(128,0,0,0.67)` + `backdrop-filter: blur(3px)` | Text panels over photos |
| `background.glass` | `rgba(255,255,255,0.15)` | Glass badges on dark or maroon |
| `background.darkCard` / `darkRow` / `darkChip` | white at 4 % / 6 % / 7 % | Cards, list rows and chips on dark sections |
| `background.tooltip` | `#2A2A2A` | Tooltips |

### Text

| Token | Value | Usage |
|---|---|---|
| `text.primary` | `#000000` | Body text and nav on light backgrounds |
| `text.heading` | `#1A1A1A` | Large headings on light backgrounds |
| `text.input` | `#333333` | Input text |
| `text.secondary` | `#555555` | Supporting copy |
| `text.muted` | `#888888` | Hints, "…oraz setki innych firm" |
| `text.brand` | `#800000` | Accent headings ("Zaufali nam") |
| `text.onDark` | `#FFFFFF` | Text on maroon or dark |
| `text.onDarkHeading` | `#F0F0F0` | Headings on dark sections |
| `text.onDarkSecondary` | `#D6D6D6` | Meta on dark (trainer, duration) |
| `text.onDarkMuted` | `#ADADAD` | Small labels on dark ("cena netto") |
| `text.onDarkBody` | `rgba(255,255,255,0.85)` | Long text on maroon panels |

Borders: `#D5D5D5` / `#E6E6E6` on light, white at 8–30 % on dark, `rgba(128,0,0,0.25)` for outline buttons.

### Gradients

- **Brand panel**: `linear-gradient(145deg, #5A0000 0%, #800000 30%, #A80000 60%, #C41010 100%)`. Used for large hero slides and feature panels.
- **Brand icon**: `linear-gradient(135deg, #800000, #A00000)`. Used for round icon badges.
- **HOT badge**: `linear-gradient(135deg, #800000, #C00000)`.
- **Blue CTA**: `linear-gradient(135deg, #1565C0, #1976D2, #1565C0)`.

## Typography

- **Family:** `Poppins, "Poppins Fallback", Arial, sans-serif` everywhere, including buttons and inputs (the site's search buttons fall back to Arial; that is a site quirk, so use Poppins).
- **Source:** Google Fonts. Load the same weights as the site:
  ```html
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=Poppins:ital,wght@0,400;0,500;0,700;0,800;1,400;1,700&display=swap" rel="stylesheet">
  ```
  Or self-host via the `@fontsource/poppins` package. Poppins is published under the SIL Open Font License; confirm it fits your distribution.
- **Fallback metrics:** the site defines `@font-face "Poppins Fallback"` → `local("Arial")` with `size-adjust: 108.6%; ascent-override: 96.68%; descent-override: 32.23%; line-gap-override: 9.21%` (regular). Bold uses `size-adjust: 103.83%`. This reduces layout shift while Poppins loads.
- **No custom fonts downloaded:** the only self-hosted fonts on the site are Font Awesome 6 icon fonts, which are an icon set, not brand typography. If you need icons, add Font Awesome or a comparable icon library through the package manager.

### Weight scale

| Token | Weight | Usage |
|---|---|---|
| regular | 400 | Body copy |
| medium | 500 | Inputs, labels, category text |
| semibold | 600 | Secondary buttons, meta *(not loaded from Google, so it is synthesised; prefer 500 or 700)* |
| bold | 700 | Nav, buttons, card titles, pills |
| extrabold | 800 | Section titles, slide titles, prices, hero motto |
| black | 900 | Big display numbers only *(synthesised)* |

### Size scale

| Token | Size | Typical use |
|---|---|---|
| `2xs` | 9 px | "HOT" badge |
| `xs` | 11 px | Tiny captions |
| `sm` | 13 px | Small buttons, captions |
| `base-sm` | 14 px | Pills, compact buttons, secondary text |
| `base` | 16 px | Body |
| `md` / `lg` | 17 / 18 px | Top bar, nav links, row titles |
| `xl` | 20 px | Primary button text, lead paragraphs |
| `2xl` | 22 px | Card / slide titles (800) |
| `3xl`–`4xl` | 26–28 px | Sub-section titles on dark |
| `5xl`–`8xl` | 32–38 px | Section titles |
| `display` | 130 px | Single hero statistic ("97") |

Line height: 1.2 for headings, 1.3 for card titles, 1.4–1.5 for body. Letter spacing: 0.3–0.5 px on buttons, 1.5 px on uppercase badges, 4 px on the uppercase hero motto.

## Spacing

The base unit is **4 px**, with common steps of 4, 8, 12, 16, 20, 24, 28, 32, 40 and 50 px.

- Component padding: pills `5px 13px`; compact buttons `9px 18px`; inputs `14px 18px`; primary buttons `14px 40–50px`; light cards `40px 30px 34px`.
- Grid gaps: 18 px (course grid), 20 px (cards), 28 px (feature cards).
- Section vertical padding: 60 px (compact), 80 px (default), 130 px (large intro).
- Header padding: `20px 50px`. Top bar: `11px 24px`.
- Container max width: 1400 px; reading column 960 px. Large dark panels are inset about 18 px from the viewport edges.

## Border radius

| Token | Value | Usage |
|---|---|---|
| `xs` | 4 px | Tiny badges ("HOT") |
| `sm` | 8 px | Inputs, textarea, compact buttons |
| `md` | 12 px | Dark cards and list rows |
| `search` | 14 px | Hero search bar |
| `lg` | 16 px | Light feature cards, brand panels |
| `xl` | 20 px | Status pills, grey bands |
| `2xl` | 40 px | Large section panels |
| `full` | 50 px | **Default for buttons, badges and the hero frame**, giving the site its pill-shaped look |
| `circle` | 50 % | Avatars, icon badges, carousel arrows |

## Shadows

- `card`: `0 8px 32px rgba(0,0,0,0.12)`, the default card elevation.
- `cardSoft`: `0 6px 25px rgba(0,0,0,0.1)`, for light feature cards.
- `brandGlow`: `0 4px 25px rgba(128,0,0,0.3)`, a maroon glow under primary buttons and icon badges.
- `search`: `0 10px 40px rgba(0,0,0,0.28)`, for the floating search field.

## Components

### Top bar
Fixed, full width, 45 px tall, background `rgba(128,0,0,0.92)`, white text at 17 px. Promo text on the left (bold uppercase lead-in followed by regular text), and phone and e-mail links (600) with small round icons on the right.

### Header and navigation
Fixed, transparent over the hero, padding `20px 50px`. Logo on the left (≈207 × 72). Compact search field (white, pill, 14 px / 500 text, maroon magnifier). Nav links are 18 px / 700 in black, each followed by a small → arrow when it opens a dropdown; the CTA link "Kontakt" is maroon `#800000`. New items get a "HOT" badge (9 px / 700, maroon gradient, radius 4 px).

### Buttons
| Variant | Look | Use for |
|---|---|---|
| **Primary** | `#800000` fill, white 20 px / 700, padding `14px 50px`, radius 50 px, maroon glow | The main action in a section |
| **Primary compact** | `#800000`, white 14 px / 700, `9px 18px`, radius 8 px | Row actions ("Sprawdź →"), dense UIs such as a chat send button |
| **Secondary** | White fill, maroon 18 px / 700, `14px 40px`, radius 50 px, soft dark shadow | Actions on maroon or dark backgrounds |
| **Outline** | Transparent, maroon text, `1px solid rgba(128,0,0,0.25)`, `8px 20px`, 13 px / 700 | Tertiary links inside cards |
| **Ghost on dark** | Transparent, white text and 1 px white border, pill | Actions on maroon footer |
| **Accent** | Blue gradient, white 22 px / 800, pill | Rare promotional CTA only |
| **Icon circle** | White circle, maroon icon, `#E6E6E6` border, small shadow | Carousel arrows, icon-only actions |

Buttons that lead somewhere end with a "→" arrow icon after the label.

### Inputs and forms
- Default field: white, `14px 18px` padding, radius 8 px, 16 px text, no visible border (it sits on a maroon background).
- Hero search: white at 97 % in a 14 px-radius container with a large shadow, maroon search icon on the left, and a solid maroon "Szukaj" button attached on the right.
- Labels on maroon: white, 20 px / 500.
- *Derived:* on white backgrounds, give fields a `1px solid #D5D5D5` border and a maroon border on focus.

### Status pills and badges
- **Success**: `#E8F5E9` background, `#2E7D32` text, 14 px / 700, `5px 13px`, radius 20 px, with a check icon.
- **Warning**: `#FFF8E1` background, `#F57F17` text, same shape.
- **Glass badge** on dark or maroon: white at 15 % with a white 30 % border, uppercase 18 px / 700, letter spacing 1.5 px, pill shape, with a small icon in front.

### Cards
- **Light feature card**: white, radius 16 px, `cardSoft` shadow, a 58 px round maroon-gradient icon on top, centred title (bold) and text, then an outline button.
- **Dark course card**: white-4 % fill with a white-8 % border, radius 12 px, image on top, then a 16 px / 700 title in `#F0F0F0`.
- **Dark list row**: white-6 % fill, radius 12 px, logo, title (18 px / 700), trainer chip, date, duration, status pills, price in `#FF7A7A` with "cena netto" underneath, and a compact primary button.
- **Photo card**: background image under a `rgba(128,0,0,0.67)` overlay with `blur(3px)`, a white 32 px / 700 title, and a white secondary button.

### Hero
A large rounded panel (radius 50 px, inset from the viewport) with a dark video or photo and a soft gradient overlay. In the centre sits an uppercase motto in a maroon pill, then the search bar, then a carousel of brand-gradient slides (radius 16 px) with a glass badge, an 800-weight title, date and duration meta, and a white pill button.

### Footer contact block
Full-width `#800000` section with a subtle particle texture: a white 34 px / 800 heading, a 20 px subline, and large contact links (28 px / 800) with icons. Below it is a contact form with white fields, white labels and a ghost-on-dark submit button. The link sitemap below that is black 14 px / 500 text on white, with maroon group headings marked by →.

## Logo usage

- Use [`assets/logo.svg`](../assets/logo.svg) (colour version: red `#ED1C24` dots and grey `#656263` lettering) on **white or light** backgrounds.
- On **dark, photo or maroon** backgrounds the site renders the same file in white with CSS: `filter: brightness(0) invert(1);`. Use this rather than a separate file (no white variant is published).
- Keep the aspect ratio of 230 : 72, with a minimum height of about 32 px. Place it top-left in the header at roughly 72 px tall on desktop.
- Do not recolour it to the UI maroon `#800000`, and do not add effects.

## Visual style summary

JSystems presents itself as a confident, corporate training provider: a deep **maroon** brand colour paired with near-black dark sections and clean white content areas. The look is bold and dense, with heavy Poppins headings (700–800), large rounded **pill shapes** for buttons, badges and even whole panels, and soft, generous shadows. Glassy translucent badges, maroon gradients and subtle tech-themed background textures add energy without becoming playful. Trust signals (guarantees, ratings, client logos, certificates) and clear "Sprawdź →" calls to action dominate the page. The tone is professional, sales-oriented and very Polish-market specific.
