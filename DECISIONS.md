# Decyzje techniczne

Odstępstwa od specyfikacji oraz decyzje, których specyfikacja nie rozstrzyga. Każdy wpis ma datę i uzasadnienie.

## 2026-11-28 · M0

### D1. compileSdk 37.1, targetSdk 36
Specyfikacja: „targetSdk: najnowsze wymagane przez Google Play”. Od 31.08.2026 Google Play wymaga API 36 dla nowych aplikacji i aktualizacji, więc `targetSdk = 36`.
`compileSdk` to 37.1, bo aktualne biblioteki AndroidX (Compose BOM 2026.11, hilt-navigation-compose 1.4) wymagają kompilacji co najmniej z API 37.1. Kompilacja z nowszym SDK nie zmienia zachowania aplikacji na urządzeniu. Lint zgłasza ostrzeżenie `OldTargetApi`, akceptujemy je świadomie.

### D2. AGP 9 z wbudowaną obsługą Kotlina
Android Gradle Plugin 9.5 kompiluje Kotlina sam, bez wtyczki `org.jetbrains.kotlin.android`. Gradle 9.8, Kotlin 2.4, KSP 2.3 (wersje KSP nie są już powiązane z wersją Kotlina).

### D3. JUnit 5 bez wtyczki android-junit5
Testy jednostkowe JVM uruchamiamy przez `useJUnitPlatform()` (JUnit Jupiter 6.x z BOM). Testy instrumentalne zostają na JUnit 4 (AndroidJUnitRunner nie obsługuje Jupitera bez dodatkowej wtyczki). Wystarcza to do wymagań z sekcji 10 i usuwa zależność od wtyczki zewnętrznej.

### D4. ktlint (styl `ktlint_official`), bez detekt
Specyfikacja dopuszcza ktlint lub detekt. Wybrany ktlint przez wtyczkę Gradle `org.jlleitschuh.gradle.ktlint`, bo formatuje kod automatycznie (`./gradlew ktlintFormat`).

### D5. Identyfikator aplikacji `pl.drugplanner`
Specyfikacja zostawia `<package>` otwarty. Nazwa wyświetlana: „Planer leków” (pl), „Medication Planner” (en). Można zmienić przed publikacją; po publikacji w Google Play `applicationId` jest stały.

### D6. Język domyślny
`values/strings.xml` zawiera polski (domyślny), `values-en/` angielski. `resources.properties` deklaruje `unqualifiedResLocale=pl`, a `locales_config.xml` udostępnia wybór języka w ustawieniach systemu (Android 13+).

### D7. Testy instrumentalne w CI na emulatorze API 34
Osobne zadanie CI uruchamia `connectedDebugAndroidTest` przez `reactivecircus/android-emulator-runner`. Lokalne środowisko budowania (kontener w chmurze) nie ma KVM, więc testy instrumentalne są weryfikowane wyłącznie w CI.
