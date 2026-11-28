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

## 2026-11-28 · M1

### D8. Dopasowanie wpisu historii do dawki po (scheduleId, plannedDate)
Harmonogram ma jedną godzinę, więc daje najwyżej jedną dawkę dziennie. `DoseCalculator` łączy `IntakeLog` i `Snooze` z dawką po parze (scheduleId, plannedDate), a nie po godzinie. Dzięki temu zmiana godziny pory dnia po przyjęciu dawki nie „odtwarza” jej jako niewziętej. `plannedTime` jest nadal zapisywany (historia) i zostaje unikalny indeks (scheduleId, plannedDate, plannedTime) ze specyfikacji. Dodatkowo `StockDao.recordIntake` sprawdza istniejący wpis dla (scheduleId, plannedDate), więc podwójne stuknięcie nie odejmie zapasu dwa razy.

### D9. Przesunięcie posiłkowe tylko dla pór dnia
Specyfikacja mówi, że godzina pory oznacza godzinę posiłku. Dla harmonogramu z konkretną godziną (EXACT) przyjmujemy, że użytkownik podał godzinę przyjęcia, więc relacja do posiłku jest tylko opisem i nie przesuwa czasu.

### D10. `plannedTime` w IntakeLog to godzina z harmonogramu bez przesunięcia
Zgodnie z modelem `Dose` (plannedTime + effectiveTime). Przesunięcie może przenieść `effectiveTime` na sąsiedni dzień (np. „Przed snem 22:00, 150 min po jedzeniu” → 00:30), ale dawka należy do swojego `plannedDate`.

### D11. Sygnatury DoseCalculator
`dosesFor(date, input, now, zone)`: dane (leki, harmonogramy, pory, logi, drzemki) są zebrane w `DoseCalculator.Input`, a dodatkowo potrzebne są leki (Dose zawiera medication) i `now` (do statusów DUE/OVERDUE). `nextTriggerTime(now, input, zone, stockCheckTime)` nigdy nie zwraca chwili późniejszej niż najbliższa północ, więc przegląda tylko wczoraj, dziś i jutro. Dodatkowo `dosesToNotify(now, input, zone, lookback = 15 min)` zwraca dawki, których przypomnienie wypadło w ostatnim kwadransie (pokrywa okno setWindow i opóźnienia Doze); użyje go AlarmReceiver w M3.

### D12. Ponowne przypomnienia po drzemce
Po drzemce kolejne przypomnienia liczone są od końca drzemki (remindAt + k × interwał), z tym samym limitem powtórzeń.

### D13. Klucz drzemki
`Snooze` ma klucz główny (scheduleId, plannedDate): nowa drzemka tej samej dawki zastępuje poprzednią. Wzięcie lub pominięcie dawki usuwa jej drzemkę w tej samej transakcji.

### D14. Zapas: zaokrąglanie i ruchy
Zapas jest liczony z dokładnością do 0,001 (`StockMath`), żeby sumy ułamków (0,1 × 10) nie dryfowały. Początkowy zapas przy dodaniu leku zapisujemy jako ruch REFILL, a korektę jako ruch CORRECTION o różnicę, więc stan zawsze wynika z dziennika ruchów. Gdy lek nie ma włączonego śledzenia zapasu (`trackStock = false`), przyjęcie nie tworzy ruchu. Ujemny zapas daje prognozę 0 dni.

### D15. Klucze obce
Usunięcie leku usuwa kaskadowo harmonogramy, historię, ruchy i drzemki (ekran szczegółów wymaga potwierdzenia). Usunięcie harmonogramu zostawia historię (`scheduleId` → null). Pory dnia używanej w harmonogramie nie można usunąć (RESTRICT). Ruch INTAKE po cofnięciu traci powiązanie z usuniętym logiem (`intakeLogId` → null), a ruch UNDO ma `intakeLogId = null`.

### D16. Typy kolumn
`LocalDate` i `LocalTime` jako tekst ISO (np. `2027-03-28`, `08:00`), `Instant` jako milisekundy epoki, enumy jako nazwy. Czytelne w eksporcie i sortowalne.

### D17. Domyślne pory dnia z zasobów
Wstawiane przy tworzeniu bazy (`DefaultSlotsCallback`) z etykietami z `strings.xml`, więc w angielskiej wersji systemu nazwy będą angielskie. Później użytkownik może je edytować.

## 2026-11-28 · M2

### D18. Kreator bez kroku „źródło” do czasu M5
Kreator z sekcji 8 zaczyna się od wyboru: katalog, skan albo ręcznie. Katalog i skaner powstają w M5, więc w M2 kreator ma trzy kroki (dane leku → harmonogramy → zapas). Krok wyboru źródła zostanie dodany w M5.

### D19. Harmonogram doraźny w kreatorze
Harmonogram AS_NEEDED nie tworzy dawek ani przypomnień. Służy jako domyślna ilość w oknie „Dawka doraźna” na ekranie Dziś. Dawkę doraźną można też zapisać dla leku bez takiego harmonogramu (domyślnie 1).

### D20. Grupowanie na ekranie Dziś
Dawki z pór dnia są grupowane po porze („Rano · 08:00”), a dawki o konkretnej godzinie tworzą grupę z samą godziną. Grupy są ułożone według najwcześniejszego czasu przyjęcia. Gdy przesunięcie posiłkowe zmienia godzinę, karta pokazuje godzinę przyjęcia.

### D21. Hilt EntryPoint
`AppEntryPoint` daje dostęp do repozytoriów poza klasami wstrzykiwanymi przez Hilt. Wykorzystają go widget, receivery (M3, M4) i test akceptacyjny M2, który działa na prawdziwej bazie aplikacji w emulatorze.

## 2026-11-28 · M3

### D22. Bez powtórek po niezwiązanym alarmie
`DoseCalculator.dosesToNotify` przyjmuje chwilę ostatniego przetworzenia (`lastProcessed`, zapisywaną w DataStore) i pokazuje tylko przypomnienia z przedziału (lastProcessed, now], najwyżej 15 minut wstecz. Dzięki temu alarm drzemki innego leku nie powtarza przypomnienia, które przed chwilą się pojawiło, a alarm spóźniony przez Doze lub okno setWindow nadal je pokaże. Zegar cofnięty ręcznie (lastProcessed w przyszłości) daje okno 15 minut.

### D23. Powiadomienia czyszczone po zmianie danych
Gdy dawka zostanie potwierdzona w aplikacji lub na widgecie, `ReminderEngine.onDataChanged` usuwa powiadomienia, w których nie została już żadna otwarta dawka. Klucze dawek są zapisane w extras powiadomienia.

### D24. Jeden punkt czasowy = lokalna data i godzina przyjęcia
Dawki grupujemy po `effectiveTime` (z przesunięciem posiłkowym). ID powiadomienia to liczba minut od epoki dla tej lokalnej daty i godziny, z tagiem `doses`; ostrzeżenia o zapasie mają tag `stock` i ID leku.

### D25. Sprawdzenie zapasu
Odbywa się przy każdym alarmie od godziny pierwszej pory dnia (domyślnie Rano), a `nextTriggerTime` gwarantuje alarm o tej godzinie. Ostrzeżenie pojawia się najwyżej raz dziennie na lek (data zapisana w DataStore).

### D26. Uprawnienie REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
Specyfikacja każe linkować do `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, a ta akcja wymaga uprawnienia `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (nie było na liście w sekcji 5). Dodaliśmy je. Przycisk jest dostępny tylko na ekranie Niezawodność, pod wyjaśnieniem. Decyzja (28.11.2026): uprawnienie zostaje, bo aplikacja nie będzie publikowana w Google Play. Gdyby to się zmieniło, trzeba zamienić je na `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (lista ustawień, bez uprawnienia), bo Play dopuszcza je tylko w wąskich przypadkach.

### D27. Onboarding przy pierwszym uruchomieniu
Trzy kroki: opis z zastrzeżeniem, zgody (powiadomienia, dokładne alarmy), godziny pór dnia. Można go pominąć; zgody da się nadać później na ekranie Niezawodność, do którego prowadzi baner na ekranie Dziś.

### D28. Weryfikacja kryteriów M3
Automatycznie (emulator w CI): powiadomienie o należnej dawce i akcja „Wziąłem” obsłużona przez receiver zmniejsza zapas i usuwa powiadomienie. Doze, restart i działanie przy zamkniętej aplikacji na prawdziwym telefonie są opisane w `docs/MANUAL_TESTS.md`; nie da się ich wiarygodnie sprawdzić w CI.

## 2026-11-28 · M4

### D29. Dane widgetu jako przepływ
Widget obserwuje te same dane co ekran Dziś (`IntakeRepository.observeInput`) i zegar co minutę, dopóki trwa sesja Glance. Dzięki temu `updateAll()` przy aktywnej sesji nie pokaże starych danych, a o północy przepływ przełącza się na nowy dzień. Poza sesją `updateAll()` uruchamia `provideGlance` od nowa. `updatePeriodMillis = 0`.

### D30. Logika widgetu poza Glance
`WidgetModel` (czysty Kotlin) wylicza grupy pozostałych dawek, stan „wszystko wzięte” i pierwszą jutrzejszą godzinę; jest testowany jednostkowo. Odłożone (SNOOZED) dawki zostają na widgecie, bo nadal trzeba je dziś przyjąć.

### D31. Rozmiary widgetu
Mały: poniżej 200 × 110 dp (najbliższa pora i liczba dawek). Średni i duży: lista z przyciskiem ✓ (48 dp). Kolory z `GlanceTheme`, który na Androidzie 12+ używa dynamicznych kolorów i trybu ciemnego.

### D32. Odświeżanie przez DataRefreshListener
`WidgetRefresher` jest dodany do zbioru `DataRefreshListener`, który `ReminderEngine` wywołuje po każdej zmianie danych, po alarmie (także o północy) i po zdarzeniach systemowych (zmiana czasu i strefy).

## 2026-11-28 · M5

### D33. Eksport RPL
Decyzja (28.11.2026): źródłem jest pełny eksport XML Rejestru Produktów Leczniczych z Centrum e-Zdrowia, `https://rejestry.ezdrowie.gov.pl/api/rpl/medicinal-products/public-pl-report/6.0.0/overall.xml` (format v6.0.0, ok. 75 MB, ok. 23 tys. produktów). `rpl_source.py` czyta go strumieniowo i mapuje: `rodzajPreparatu="ludzki"` → produkt dla ludzi; `waznoscPozwolenia` „Pozwolenie zawieszone” albo data przed `stanNaDzien` → pozwolenie nieaktywne; `kodGTIN` → EAN; opakowania `skasowane="TAK"` są pomijane; wielkość opakowania to liczba × pojemność pierwszej jednostki opakowania (np. 10 × 2,5 ml = 25 ml), a jednostką jest jednostka pojemności; kategoria dostępności (OTC, Rp, …) to najczęstsza wśród opakowań. Inna wersja formatu (przestrzeń nazw) jest odrzucana, więc workflow się zatrzyma, a aplikacja zostanie przy starym katalogu. Na portalu nie znaleźliśmy osobnej licencji; rejestr jest jawną informacją publiczną, a aplikacja podaje źródło w Ustawieniach. Z eksportu z 28.11.2026 powstaje baza 10 MB: 18 115 produktów i 58 695 opakowań z poprawnym kodem (opakowania bez kodu GTIN są pomijane).

### D34. Pusty katalog w assets
Aplikacja zawiera pustą bazę `assets/catalog/catalog.db` (sam schemat), bo bez ustalonych warunków licencji nie publikujemy danych z rejestru. Wyszukiwarka i skaner działają, ale do pierwszej synchronizacji nic nie znajdą; skan nieznanego kodu otwiera formularz ręczny z zapisanym EAN.

### D35. Builder w Pythonie, schemat z eksportu Room
Builder (Python, tylko biblioteka standardowa) tworzy tabele z pliku `app/schemas/...CatalogDatabase/1.json`, razem z `room_master_table` i `PRAGMA user_version`, więc plik przechodzi walidację Room przy `createFromAsset` i po podmianie. Normalizacja tekstu i EAN jest zaimplementowana dwa razy (Python i Kotlin) i sprawdzana tymi samymi wektorami (`test_vectors.json`). Oprócz 14-cyfrowych kodów z zerem normalizacja przyjmuje UPC-A (12 cyfr) i odrzuca kody z błędną sumą kontrolną.

### D36. Hosting katalogu
GitHub Releases tego repozytorium, stały tag `catalog-latest`. Manifest: `https://github.com/BarMy49/drug-planner/releases/download/catalog-latest/manifest.json` (`BuildConfig.CATALOG_MANIFEST_URL`). Plik bazy ma w nazwie wersję, a manifest jest wysyłany jako ostatni. Manifest ma dodatkowe pole `schemaVersion`; aplikacja ignoruje katalog o innym schemacie lub kraju.

### D37. Podmiana katalogu
Plik jest pobierany do `noBackupFilesDir` (ten sam system plików co baza), sprawdzany (rozmiar, sha256, `user_version`, `PRAGMA integrity_check`), a potem `CatalogStore` zamyka bazę i podmienia plik jednym `ATOMIC_MOVE`. Każdy błąd usuwa plik tymczasowy i zostawia poprzedni katalog. Wersja zainstalowanego katalogu jest w osobnym DataStore `catalog_state` (0 = wersja z assets), który nie trafia do kopii Androida (D45).

### D38. Synchronizacja
`CatalogSyncWorker` co 7 dni, domyślnie tylko sieć bez limitu (`UNMETERED`, ustawienie „tylko Wi-Fi”). „Synchronizuj teraz” to jawne żądanie użytkownika, więc wystarcza dowolna sieć. Błąd: ponowienie z wykładniczym opóźnieniem (do 3 prób). WorkManager jest inicjalizowany przez aplikację z `HiltWorkerFactory`. Pobieranie nie wysyła identyfikatorów (stały User-Agent, bez ciasteczek i cache).

### D39. Postać leku z opisu w rejestrze
Skan i wybór z katalogu ustawiają postać na podstawie słów kluczowych w opisie (np. „tabletki” → TABLET, „syrop/roztwór/zawiesina” → LIQUID, „do wstrzykiwań” → INJECTION). Nieznany opis daje OTHER; użytkownik może to zmienić w formularzu. Wielkość opakowania staje się zapasem początkowym, a jednostka opakowania jednostką leku.

### D40. Skaner
`LifecycleCameraController` z własnym analizatorem ML Kit (bez dodatkowej biblioteki `camera-mlkit-vision`), formaty EAN-13 i EAN-8, pierwszy poprawny kod kończy skan. Wynik wraca do poprzedniego ekranu przez `SavedStateHandle`. Aparat jest opcjonalny (`uses-feature required=false`).

### D41. Kreator: krok „Skąd dodać”
Kreator ma teraz cztery kroki: źródło (wyszukiwarka z podpowiedziami od 2 znaków, skan, ręcznie) → dane → harmonogramy → zapas. Uzupełnia D18.

## M6: Historia, kopia zapasowa, wykończenie

### D42. Historia liczona z dziennika i bieżących harmonogramów
Przyszłe dawki nie są zapisywane (D-M1), więc historia dnia to dawki wyliczone przez `DoseCalculator` z bieżących harmonogramów plus wpisy z dziennika. Dawka z przeszłości bez wpisu jest „nieprzyjęta” (status OVERDUE po oknie 60 min). Wpisy, które nie pasują do żadnej bieżącej dawki (doraźne, z usuniętego lub zmienionego harmonogramu, z zarchiwizowanego lub usuniętego leku), są pokazywane osobno i nie wpływają na znacznik dnia. Skutek: edycja harmonogramu z datą początku w przeszłości zmienia też przeszłe znaczniki „nieprzyjęte”. Wpisy przyjęte i pominięte nigdy nie znikają. Jeśli to przeszkadza, trzeba będzie wersjonować harmonogramy (zamykać stary `endDate` przy edycji), co zostawiamy na później.

### D43. Znaczniki dni
Priorytet: nieprzyjęta > dzień w toku > wszystkie przyjęte > wszystkie pominięte > część pominięta. Dni bez zaplanowanych dawek i dni przyszłe nie mają znacznika. Każdy stan ma inny kształt (●, ◐, ○, ✕), nie tylko kolor, a komórka ma opis dla TalkBack („data, stan”). Tydzień zaczyna się w poniedziałek. Nie można przejść do miesięcy po bieżącym.

### D44. Format kopii zapasowej
Jeden plik JSON (`schemaVersion` 1, `app` = `pl.drugplanner`) z lekami, porami dnia, harmonogramami, dziennikiem i ruchami zapasu. Bez ustawień, drzemek i katalogu. Plik nie jest szyfrowany; ostrzega o tym opis w Ustawieniach. Import najpierw sprawdza cały plik (odwołania, daty, godziny), potem pokazuje podgląd, a zapis odbywa się w jednej transakcji. „Zastąp” wymaga drugiego potwierdzenia i zachowuje oryginalne identyfikatory. „Dołącz” dodaje leki jako nowe (nowe identyfikatory) i łączy pory dnia o tej samej nazwie i godzinie, więc dwukrotne dołączenie tego samego pliku zdubluje leki. Pliki z nowszym `schemaVersion` są odrzucane, nieznane pola ignorowane.

### D45. Automatyczna kopia Androida
`allowBackup=true` z regułami `include`: tylko `app.db` (z `-wal`/`-shm`) i `datastore/settings.preferences_pb`. Katalog leków (`catalog.db`) i jego wersja (`catalog_state`) są wyłączone, bo na nowym urządzeniu katalog pobierze się ponownie; dlatego wersja katalogu została przeniesiona do osobnego DataStore. Stan alarmów nie jest kopiowany; po przywróceniu silnik przypomnień planuje alarm od nowa przy pierwszym uruchomieniu.

### D46. Odstęp od paska stanu
Aplikacja działa w trybie edge-to-edge (wymagany przy targetSdk 36). Ekrany Ustawień i Historii bez własnego paska aplikacji dostały `statusBarsPadding`, żeby treść nie wchodziła pod pasek stanu.

### D47. Polityka prywatności
Szkic w `docs/PRIVACY_POLICY.md` opisuje faktyczne działanie aplikacji (dane tylko na urządzeniu, jedyny ruch sieciowy to pobieranie katalogu). Administrator: „Planer leków” z adresem kontaktowym podanym przez właściciela (decyzja 28.11.2026). Tekst nie był sprawdzany przez prawnika. Notatki do formularza Data Safety w Google Play są w tym samym pliku.
