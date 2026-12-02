# Android final test pass screenshots

Taken on the headless emulator (Pixel-like, 1080x2400), debug build, shrunk to 50 percent.

- `01-home.png`: Home on first run with a name set: greeting, no-trip card, Do it now shortcuts
- `02-trip-dashboard.png`: Trip dashboard with an active trip, readiness and tool tiles
- `03-expense-form.png`: Money > Expenses form: category, fee, paid by, heading chooser
- `04-budget-banner.png`: Budget banner at 85 percent used (80 percent alert)
- `05-documents-masked.png`: Documents wallet: passport with masked number, expiry warning
- `06-camera-overlay.png`: Camera: gallery photo with French text, translated overlay boxes and translated text
- `07-camera-scan.png`: Camera: live Scan on the emulator virtual scene
- `08-nearby-offline.png`: Nearby in airplane mode: offline banner, tiles still usable
- `09-nearby-offline-buttons.png`: Nearby offline: update buttons disabled with a clear message
- `10-listening-quality.png`: HQ dialog: listening quality, translation quality, clearer listening
- `11-group-expense.png`: Group expense form after Create the group
- `12-explore-font-1.3.png`: Explore at font scale 1.3: sub-tabs wrap onto two rows, nothing clipped

## Polish pass (polish-*.png)

- polish-nearby-debug: Nearby, 49 places found in under 10 s (debug build)
- polish-mic-denied-2: Speak after the microphone was refused for good: message under the orb and Open phone settings
- polish-maps-location-denied: Maps, My location refused: message on the map with Open phone settings
- polish-maps-offline-panel: Offline Map panel now scrolls into view when the tile is tapped
- polish-receipt-view, polish-pickup-card, polish-plan-week, polish-taxi-card, polish-pin-delay: receipt photo, pickup card, My Plan week with a repeating item, taxi card, app PIN wrong-PIN countdown
(The minified, non-debuggable build blocks screenshots on purpose, so its Nearby test was read from the screen text instead.)
