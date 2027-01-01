# SnapForge v6 (6.0.0)
- Quality label = short side: vertical 1080x1920 shows 1080p (was 1920p), 720x1280=720p, 360x640=360p. Duplicate "1080p" note removed from info line. Presets cap short side via -S res:N.
- Link check: 10-min in-memory cache per URL; no second full probe when formats exist; socket-timeout 15, retries 3, extractor-retries 2, --no-warnings (also search).
- Download start/transfer: --concurrent-fragments 4, --http-chunk-size 10M, socket-timeout 20, bounded retries. aria2 is NOT bundled in this tree, so not used.
- Unproven: no APK build/phone test here; real speed depends on network/VPN and yt-dlp extractor. Download still re-probes via yt-dlp (library gives no reusable info-json), so first-byte still waits for extraction.
