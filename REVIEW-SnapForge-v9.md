# SnapForge v9 review

- Python version verified from source pin + artifact: source pins
  youtubedl-android 0.18.1 (gradle/libs.versions.toml); the 0.18.1
  library AAR from Maven Central contains libpython.zip.so with
  usr/lib/python3.12/ -> bundled Python is 3.12.
- res/raw/ytdlp precompiled in place with host Python 3.12.3
  (tools/precompile_ytdlp.py --expect-python 3.12 --in-place):
  1047 modules, 3,080,686 -> 8,571,673 bytes, --version verified
  2026.12.12, ~0.38s on host.
- versionName 9.0.0 / versionCode 13.
- Unproven: APK build (Gradle daemon dies here) and on-device speed;
  CI + phone test needed. Engine update from Settings replaces the
  zipapp with a .py-only one (no .pyc) — acceptable, still works.
- Not pushed to GitHub, per owner instruction.
