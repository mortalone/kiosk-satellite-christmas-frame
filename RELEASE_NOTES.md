## Christmas Frame Overlay v0.3.1

- Fix PNG asset loading inside Kiosk Satellite: pack `assets/*.png` directly inside `plugin.jar` and load via `ClassLoader.getResourceAsStream()` (with ZIP/directory fallback).
- Add missing `"entities"` capability so all two-way Home Assistant switches, selects, and `juleramme_telemetri` register automatically in Home Assistant.
