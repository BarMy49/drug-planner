# Planer leków

Prosta aplikacja na Androida (offline), która przypomina o lekach i suplementach, liczy pozostały zapas i pokazuje na widgecie, co jeszcze trzeba dziś przyjąć.

> Aplikacja nie zastępuje lekarza ani farmaceuty. Zapisuje wyłącznie to, co wpisze użytkownik, i nie zawiera treści medycznych.

## Budowanie

Wymagania: JDK 17+ (CI używa 21), Android SDK z platformą `android-37.1`.

```bash
./gradlew assembleDebug          # APK debug
./gradlew testDebugUnitTest      # testy jednostkowe (JUnit 5)
./gradlew connectedDebugAndroidTest  # testy instrumentalne (emulator/urządzenie)
./gradlew ktlintCheck lintDebug  # jakość kodu
./gradlew ktlintFormat           # automatyczne formatowanie
```

## Struktura

Jeden moduł `:app`, pakiety (`data/`, `domain/`, `reminders/`, `widget/`, `scanner/`, `ui/`, `backup/`). Logika domenowa w `domain/` jest czystym Kotlinem bez zależności od Androida.

## Wydanie

Tag `vX.Y.Z` (zgodny z `versionName`) uruchamia `.github/workflows/release.yml`: podpisane APK (R8), test uruchomienia na emulatorze
i GitHub Release z opisem z `docs/release-notes/vX.Y.Z.md`. Sekrety repozytorium:
`RELEASE_KEYSTORE_BASE64` (plik `.jks` w base64), `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
Lokalnie: te same zmienne, z `RELEASE_STORE_FILE` wskazującym plik klucza, i `./gradlew assembleRelease`.
