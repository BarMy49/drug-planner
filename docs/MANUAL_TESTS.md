# Testy ręczne

Lista z sekcji 10 specyfikacji. Wykonuj na fizycznym telefonie (najlepiej także Xiaomi, Samsung lub Huawei) i na emulatorze z API 26 i najnowszym.
Przed testem: dodaj lek z harmonogramem o konkretnej godzinie za 2–3 minuty. Zapisuj wynik w tabeli na końcu.

## 1. Tryb Doze

1. Podłącz telefon przez USB, ekran wyłączony.
2. `adb shell dumpsys battery unplug`
3. `adb shell dumpsys deviceidle force-idle`
4. Sprawdź `adb shell dumpsys deviceidle get deep` → `IDLE`.
5. Poczekaj na godzinę dawki.
6. Oczekiwane: powiadomienie przychodzi o czasie (z dokładnymi alarmami do 1 min; bez zgody do 10 min).
7. Sprzątanie: `adb shell dumpsys deviceidle unforce` i `adb shell dumpsys battery reset`.

Podgląd ustawionego alarmu: `adb shell dumpsys alarm | grep -A3 pl.drugplanner`.

## 2. Restart telefonu

1. Ustaw dawkę za 5 minut.
2. Uruchom telefon ponownie i nie otwieraj aplikacji.
3. Oczekiwane: powiadomienie przychodzi o czasie (SystemEventsReceiver po BOOT_COMPLETED).
4. Wariant: wyłącz telefon tak, żeby przegapił godzinę dawki (do 15 min). Po włączeniu powiadomienie pojawia się od razu.

## 3. Ręczna zmiana godziny i strefy

1. Wyłącz automatyczną datę i godzinę.
2. Przestaw zegar o 1 h do przodu tak, żeby minąć godzinę dawki. Oczekiwane: dawka na ekranie Dziś jest zaległa, przypomnienie się pojawia, alarm ustawiony na kolejny termin.
3. Przestaw zegar z powrotem. Oczekiwane: brak zdublowanych przypomnień, kolejny alarm poprawny.
4. Zmień strefę (np. Europa/Warszawa → Azja/Tokio). Oczekiwane: dawki zostają przy tych samych godzinach lokalnych (08:00 rano w nowej strefie), widget się odświeża.

## 4. Odebranie zgód

1. Ustawienia systemu → aplikacja → Powiadomienia: wyłącz. Oczekiwane: na ekranie Dziś baner „Przypomnienia mogą nie przychodzić o czasie”, ekran Niezawodność pokazuje „Wyłączone”.
2. Android 12+: Ustawienia → Aplikacje → Dostęp specjalny → Alarmy i przypomnienia: wyłącz. Oczekiwane: baner, ekran Niezawodność pokazuje brak dokładnych alarmów, przypomnienia przychodzą z opóźnieniem do 10 min (setWindow).
3. Włącz z powrotem. Oczekiwane: baner znika po powrocie do aplikacji, alarm przestawiony na dokładny (`dumpsys alarm`).
4. Wyłącz tylko kanał „Przypomnienia o lekach”. Oczekiwane: baner.

## 5. Akcje przy zamkniętej aplikacji

1. Zamknij aplikację (usuń z ostatnich).
2. Z powiadomienia: „Wziąłem”. Oczekiwane: powiadomienie znika, zapas mniejszy, dawka „Wzięta” na ekranie Dziś i na widgecie.
3. „Pomiń”: dawka „Pominięta”, zapas bez zmian.
4. „Za 15 min”: powiadomienie znika i wraca po 15 minutach.
5. Kilka dawek o tej samej godzinie: jedno powiadomienie z listą, „Wszystkie wzięte” oznacza wszystkie.
6. Brak reakcji: przypomnienie wraca co 15 min, maksymalnie 3 razy (ustawienie).
7. Ekran blokady: przy włączonej prywatności widać tylko „Czas na leki”.
8. Widget: ✓ przy zamkniętej aplikacji oznacza dawkę i zmniejsza zapas.

## 6. Tryb samolotowy przy synchronizacji katalogu

1. Włącz tryb samolotowy, Ustawienia → Katalog → Synchronizuj teraz.
2. Oczekiwane: komunikat o błędzie, dotychczasowy katalog działa (wyszukiwanie zwraca wyniki).
3. Przerwij pobieranie w trakcie (wyłącz Wi-Fi). Oczekiwane: katalog bez zmian, kolejna synchronizacja się udaje.
4. Pełna synchronizacja z rejestru na fizycznym telefonie (ok. 75 MB). Oczekiwane: data katalogu i ok. 18 tys. produktów w ustawieniach, wyszukiwanie i skaner działają; zapisz czas w tabeli.

## 7. Kopia zapasowa i historia

1. Ustawienia → Kopia zapasowa → Eksportuj, zapisz plik na Dysku Google lub w Pobranych.
2. Wyczyść dane aplikacji, przejdź onboarding, Importuj ten plik → podgląd pokazuje liczbę leków → Zastąp → potwierdź.
3. Oczekiwane: leki, harmonogramy, zapas i Historia jak przed eksportem; przypomnienia działają.
4. Automatyczna kopia Androida: `adb shell bmgr backupnow pl.drugplanner`, odinstaluj i zainstaluj ponownie (przywrócenie następuje przy instalacji). Oczekiwane: dane wróciły, katalog jest pusty do pierwszej synchronizacji.
5. Historia z TalkBack: każdy dzień czyta datę i stan, wybrany dzień jest oznaczony jako wybrany.

## Wyniki

| Data | Urządzenie / Android | Test | Wynik | Uwagi |
|------|----------------------|------|-------|-------|
|      |                      |      |       |       |
