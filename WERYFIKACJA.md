# Weryfikacja projektu LockIN

Data: 2026-11-25 (Europe/Warsaw).

- `assembleDebug`: zakończone powodzeniem; wygenerowano APK.
- `testDebugUnitTest`: 29 testów, 0 niepowodzeń, 0 błędów.
- `lintDebug`: 0 błędów; 11 ostrzeżeń (9 o nowszych wersjach bibliotek, reguły kopii zapasowej i brak własnej ikony aplikacji).
- Manifest wygenerowanego APK: pakiet `com.example.lockin`, minimum API 24, target API 35.
- Testy interfejsu wykonano w Robolectric na konfiguracji API 28. Nie wykonywano testu na fizycznym telefonie.

| Grupa testów | Liczba | Wynik |
| --- | ---: | --- |
| JSON / CSV / TSV / TXT / kod / ZIP, walidacja i wszystkie dołączone przykłady | 23 | OK |
| Lokalna baza, trwałość postępu, ponowny import i historia egzaminów | 4 | OK |
| Cztery zakładki oraz zaliczenie materiału i aktualizacja statystyk | 2 | OK |

Test bazy potwierdza przejście od 0% do 30% po zaliczeniu 3 z 10 materiałów oraz zachowanie 30% po zamknięciu i ponownym otwarciu bazy. Test interfejsu potwierdza zmianę statystyk po ręcznym zaliczeniu teorii.
