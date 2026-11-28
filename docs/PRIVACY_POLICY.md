# Polityka prywatności: Planer leków (szkic)

> TODO(human): to szkic opisujący faktyczne działanie aplikacji, nie tekst prawny. Przed publikacją
> w Google Play uzupełnij dane administratora i kontakt, wybierz adres publikacji (np. GitHub Pages)
> i daj tekst do sprawdzenia osobie znającej RODO.

Ostatnia aktualizacja: TODO(human)

## Kto odpowiada za aplikację

TODO(human): imię i nazwisko albo nazwa, adres e-mail do kontaktu w sprawach prywatności.

## Jakie dane aplikacja przetwarza

Aplikacja przechowuje wyłącznie dane wpisane przez użytkownika:

- leki i suplementy (nazwa, substancja, dawka, postać, notatki, kolor),
- harmonogramy przyjmowania i pory dnia,
- historię przyjęć i pominięć,
- stan zapasu i jego zmiany,
- ustawienia aplikacji.

Te dane mogą dotyczyć zdrowia. Są zapisywane tylko w pamięci urządzenia.

## Czego aplikacja nie robi

- Nie ma kont użytkowników ani logowania.
- Nie wysyła danych użytkownika na żaden serwer.
- Nie zawiera reklam, analityki, zdalnych logów ani bibliotek śledzących.
- Nie udostępnia danych osobom trzecim.

## Połączenia z internetem

Jedyne połączenie to pobieranie publicznego katalogu produktów leczniczych (plik bazy i manifest)
z GitHub Releases repozytorium aplikacji, domyślnie raz na 7 dni i tylko przez Wi-Fi. Żądanie nie
zawiera danych użytkownika ani identyfikatorów urządzenia. Serwer GitHub, jak każdy serwer,
widzi adres IP urządzenia; zasady GitHub: https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement

## Uprawnienia

- Powiadomienia i dokładne alarmy: przypomnienia o dawkach.
- Uruchamianie po restarcie: ponowne ustawienie przypomnień.
- Aparat (opcjonalnie): skanowanie kodu kreskowego opakowania. Obraz jest analizowany na urządzeniu i nie jest zapisywany.
- Internet: pobieranie katalogu.
- Wyłączenie optymalizacji baterii (opcjonalnie): niezawodność przypomnień.

## Kopie zapasowe

- Eksport do pliku JSON wykonuje użytkownik i sam wybiera miejsce zapisu. Plik nie jest szyfrowany.
- Automatyczna kopia Androida (Google) może obejmować bazę danych aplikacji i ustawienia, zgodnie
  z ustawieniami kopii zapasowej na urządzeniu. Katalog leków nie jest kopiowany.

## Usunięcie danych

Usunięcie aplikacji albo wyczyszczenie jej danych w ustawieniach systemu usuwa wszystkie dane z urządzenia.
Kopie wyeksportowane przez użytkownika trzeba usunąć samodzielnie.

## Dzieci

TODO(human): określ grupę docelową aplikacji (wymagane w Google Play).

---

## Notatki do formularza Data Safety (Google Play)

Na podstawie kodu w tej wersji:

| Pytanie | Odpowiedź | Uzasadnienie |
|---|---|---|
| Czy aplikacja zbiera lub udostępnia dane użytkownika? | Nie | Dane nie opuszczają urządzenia; „zbieranie” w rozumieniu Play oznacza przesyłanie poza urządzenie. |
| Dane o zdrowiu | Nie zbierane | Przechowywane tylko lokalnie. |
| Szyfrowanie w trakcie przesyłania | Nie dotyczy danych użytkownika | Katalog pobierany przez HTTPS. |
| Czy można poprosić o usunięcie danych? | Nie dotyczy | Brak danych na serwerze; usunięcie aplikacji usuwa dane. |
| Biblioteki zewnętrzne | ML Kit (model wbudowany, przetwarzanie na urządzeniu) | TODO(human): sprawdź aktualne oświadczenie Google o danych ML Kit i wpływ na formularz. |

TODO(human): deklaracja uprawnienia `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (D26) i `SCHEDULE_EXACT_ALARM` w Play Console.
