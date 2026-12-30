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
