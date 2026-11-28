# Polityka prywatności: Planer leków

Ostatnia aktualizacja: 28 listopada 2026

## Kto odpowiada za aplikację

Administratorem jest Planer leków. Kontakt w sprawach prywatności: bartekpatryk07@gmail.com.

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
z GitHub Releases repozytorium aplikacji (dane pochodzą z Rejestru Produktów Leczniczych prowadzonego przez Centrum e-Zdrowia), domyślnie raz na 7 dni i tylko przez Wi-Fi. Żądanie nie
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

---

Aplikacja nie jest dystrybuowana przez Google Play (decyzja D26), więc formularz Data Safety nie jest
potrzebny. Gdyby to się zmieniło: aplikacja nie zbiera danych w rozumieniu Play (nic nie opuszcza urządzenia),
a uprawnienia `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` i `SCHEDULE_EXACT_ALARM` wymagają deklaracji w Play Console.
