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

Jeden moduł `:app`, pakiety według sekcji 2 specyfikacji (`data/`, `domain/`, `reminders/`, `widget/`, `scanner/`, `ui/`, `backup/`). Logika domenowa w `domain/` jest czystym Kotlinem bez zależności od Androida.

Decyzje odbiegające od specyfikacji: [DECISIONS.md](DECISIONS.md).

## Etapy

- [x] M0: Szkielet
- [x] M1: Dane i domena
- [x] M2: Leki i ekran Dziś
- [x] M3: Przypomnienia
- [x] M4: Widget
- [x] M5: Katalog i skaner
- [ ] M6: Historia, kopia, wykończenie
