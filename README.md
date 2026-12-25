# OB Studio

Application Android **100 % hors ligne, sans publicité et sans serveur externe** permettant d’optimiser des vidéos et des photos pour obtenir des **statuts WhatsApp d’une netteté maximale (Full HD / HD)**, puis de les partager directement vers **WhatsApp** ou **WhatsApp Business**.

## Stack technique
- **Kotlin** + **Jetpack Compose** (Material 3, thème sombre studio)
- **MVVM** + `StateFlow` / Coroutines
- **AndroidX Media3 Transformer** (accélération matérielle, **Master Statut HD** VBR propre 4,5–7 Mbps, **suppression automatique des bandes noires**, **pré‑filtre GPU** débruitage doux + micro‑netteté GLSL, **Personnalisé 1–8 Mbps**, SDR, 30 fps, AAC 48 kHz)
- **ImageOptimizer** (`inSampleSize` anti-OOM 50 MP / 108 MP, orientation EXIF physique, conversion forcée `sRGB`, suppression GPS)
- **Android Photo Picker** (aucune permission de stockage intrusive)
- **FileProvider** + **MediaStore** (`Movies/OB Studio` & `Pictures/OB Studio`)
- **Jetpack DataStore Preferences**

## Conseil Statut optimal
Publiez **directement dans « Mon statut »** (sur Android, passer par la discussion « Vous » puis transférer réduit le poids de moitié : ex. `1,6 Mo` au lieu de `3,1 Mo`).

## Confidentialité
- Aucune permission `INTERNET` ni `ACCESS_NETWORK_STATE`.
- Aucune donnée envoyée vers un serveur externe.

## Téléchargement & Installation
Téléchargez le dernier APK directement : [OBStudio-v1.1.0.apk](https://github.com/OB-39/OB-Studio-Android/raw/main/releases/OBStudio-v1.1.0.apk).

Via ADB :
```bash
adb install -r OBStudio-v1.1.0.apk
adb shell am start -n com.obstudio.app/.MainActivity
```

## Compilation locale
```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```
