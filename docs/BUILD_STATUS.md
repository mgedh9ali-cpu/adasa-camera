# Build verification — 2026-12-10 — 0.3.0-alpha
- Compiled all Android/Java sources against Android API 36 with Java 17 target.
- 35 core checks passed: tone, capture timing, fast LUT, RGB alignment and motion rejection.
- Host-only microbenchmark, 12 million synthetic pixels: previous tone loop ~183–193 ms; fixed-point LUT ~54–55 ms (about 3.4×). Not an Android benchmark, excludes JPEG decode/encode and device I/O; tone profiles differ slightly.
- APK built via SDK build tools with aapt2 / D8 / zipalign / apksigner; signature verified and same local development key as 0.2.
- Gradle offline setup still lacks cached AGP dependencies; direct native build successful. GitHub CI not executed.
- Physical phone/camera testing not performed. Image quality, frame rate, preview orientation, tap metering, thermal behavior, long burst compatibility and visible layout remain unverified on hardware.
- Night mode is a JPEG-domain prototype, not RAW HDR or Apple Deep Fusion. It may fall back to single-frame treatment.
