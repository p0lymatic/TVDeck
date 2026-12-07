# TVDeck Monorepo

Unified repository for **TVDeck** — rootless Android TV manager, embedded Web UI, and Material 3 Expressive mobile companion.

## Structure

- `tv/` — Android TV app (`app.p0lymatic.tvdeck`, universal 32-bit/64-bit APK)
- `companion/` — Mobile companion app (`app.p0lymatic.tvdeck.companion`, Monet + Material 3 Expressive)
- `web/` — Embedded React + Vite + Tailwind Web UI (outputs to `tv/app/src/main/assets/web/`)
- `.github/workflows/` — CI (`ci.yml`) and universal APK GitHub Releases (`release.yml`)

## Local Build

```bash
# 1. Build Web UI into tv/ assets
cd web && npm ci && npm run build

# 2. Build universal TV APK (32-bit armeabi-v7a + 64-bit arm64-v8a)
cd ../tv && ./gradlew assembleRelease

# 3. Build universal Companion APK
cd ../companion && ./gradlew assembleRelease
```

## GitHub Actions Release Signing (Optional)

By default, releases fall back to debug signing so APKs install out of the box. To sign with your own release keystore, add these repository secrets:

- `KEYSTORE_BASE64` — Base64-encoded `.jks` / `.keystore` file
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`
