## Christmas Frame Overlay v0.5.2

- **Antique Brass Clock Countdown (`Nytår (Fest!)`)**:
  - Added a photorealistic ornate Victorian brass-and-gold clock face (`ny_antique_clock`) with crisp Roman numerals and live animated hour, minute, and crimson-gold second hands.
  - Glows softly in the final 60 seconds before midnight (growing +12%) and displays a dramatic pulsing **`10`..`1`** countdown numeral in the final 10 seconds (or live `HH:MM:SS` / `GODT NYTÅR!`).
- **Animated Clinking Champagne Toast**:
  - Added photorealistic crystal champagne flutes (`ny_champagne`) that smoothly glide together, tilt, and clink with a golden sparkle burst every ~5.5 seconds around midnight (`23:45–02:00` in `Automatisk`, always visible in manual `Nytår (Fest!)` preview).
- **Animated Luxury "HAPPY NEW YEAR" / "GODT NYTÅR YYYY" Banner**:
  - Serif gold lettering with a live sweeping metallic champagne-gold-white shimmer, gentle breathing float, and twinkling star glints beneath the top garland (fades in gently every 22s during Dec 31 daytime/evening; continuously visible after midnight or in manual preview).
- **Observability**:
  - `juleramme_telemetri` now reports `+ny4` when all 4 photorealistic New Year WebP assets load cleanly.
- **Compatibility**:
  - Manifest remains strictly at 20 settings and 3 commands (all existing settings preserved on update).

## Christmas Frame Overlay v0.5.1

- **Photorealistic New Year Artwork (embedded transparent WebP)**:
  - Upgraded the New Year bordbombe to a studio-quality brushed metallic champagne-gold cylinder with embossed popping champagne bottles, clinking flutes, matte black lid, warm rim glow, and subtle golden confetti/glitter flecks around the base — paired with the animated long coiled burning fuse and live spark fountain.
  - Added a festive hanging New Year top garland (metallic gold, silver & matte black beaded swags, balloon clusters, curly serpentine ribbons, hanging stars, and animated twinkling fairy lights) flush along the top edge.
- **Richer Buildup ("Optakt") & Cinema-Grade "HELT GAS" Party Mode ("Fest!")**:
  - `Nytår (Optakt)` now includes golden foil confetti, graceful curling metallic streamers, rising champagne bubbles, twinkling shimmer stars, and elegant gold corner fireworks every 10–18s.
  - `Nytår (Fest!)` goes all-out with:
    - **Blazing New Year Sparklers (`stjernekastere / kastestjerner`)**: Two angled metallic sparkler sticks framing the screen with incandescent 8-point crackling star tips and a lively fountain of golden-white needle sparks.
    - **Cinema-Grade Fireworks**: Sky flash bloom behind each burst, 3 distinct styles (Golden Willow with drooping weeping trails, Double-Ring Chrysanthemum, Glittering Brocade Crown), double-pass luminous spark trails, comet-tailed rockets, and a midnight **Grand Finale** (23:30–02:00) firing frequent double-rocket salvos every 0.35–0.85s.
    - **3D Metallic Serpentine Streamers & Glinting Foil Confetti**: Multi-layered curling ribbons with shadow edge and specular highlight plus flat-on metallic glint flashes on tumbling confetti.
- **Observability**:
  - `juleramme_telemetri` asset summary now includes `+ny` when the embedded New Year WebP assets load cleanly.
- **Compatibility**:
  - Manifest remains at 20 settings and 3 commands (all existing settings preserved on update).

## Christmas Frame Overlay v0.5.0

- **Seasonal & Celebration Engine (`select.juleramme_tema`)**:
  - `Automatisk` smoothly transitions between **Christmas / Winter** (1–26 Dec), **New Year Buildup** (27–30 Dec & 1 Jan 02:00–2 Jan), **New Year Party** (31 Dec all day & 1 Jan 00:00–02:00 climax), and **year-round HA countdowns** (`birthday`, `anniversary`, `event` within 14 days).
  - Manual override options in Home Assistant: `Automatisk`, `Jul / Vinter`, `Nytår (Optakt)`, `Nytår (Fest!)`, `Fødselsdag`, `Bryllupsdag`, `Mærkedag`, `Slukket`.
- **New Year Long-Fuse Bordbombe & Fireworks**:
  - Animated metallic bordbombe with a **very long coiled burning fuse** that burns down smoothly in real time from 27 Dec 00:00 to 1 Jan 00:00 with a live sputtering spark fountain at the tip and a crisp countdown pill (`Xd XXt XXm` / `HH:MM:SS`).
  - Pops open at midnight on 1 Jan with colorful streamers and `"GODT NYTÅR YYYY!"`.
  - Calm golden/champagne shimmer & occasional corner fireworks during buildup; escalating multi-color fireworks, confetti & streamers on New Year's Eve.
  - Added `triggerFireworkNow` command.
- **Year-Round HA Countdown Widget (`countdownEntity`)**:
  - Optional entity (`type|days|title|years|date`) shows a frosted-glass corner card with vector cake (birthday), interlocking wedding rings + Danish anniversary milestone name (anniversary), or star badge (event).
  - Full celebration effects (Danish flags, balloons, confetti / floating hearts) on the day itself.
- **Observability**:
  - `juleramme_telemetri` now reports active `theme`, firework/confetti counts, and countdown summary.
- **Compatibility**:
  - Manifest kept strictly at 20 settings (`icicleBreakIntervalSec` now defaults to `35` in code). Existing Christmas snow, icicles, and calendar candle remain intact (candle auto-hides 25–26 Dec in `Automatisk`).
