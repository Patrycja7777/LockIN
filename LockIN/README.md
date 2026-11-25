# LockIN — pierwsza wersja aplikacji Android

Prosty, tekstowy interfejs do nauki z własnych materiałów. Projekt jest kompletny:
zawiera aplikację, konfigurację Gradle, lokalną bazę Room/SQLite, testy i przykładowe kursy.

## Uruchomienie w Android Studio

1. Rozpakuj ZIP do folderu bez spacji, np. `D:\AndroidProjects`.
2. W Android Studio wybierz **File → Open** i wskaż wypakowany folder **LockIN**,
   zawierający plik `settings.gradle.kts`.
3. Poczekaj na synchronizację Gradle. Pierwsza synchronizacja potrzebuje internetu
   do pobrania bibliotek. Sama aplikacja działa offline.
4. Jeśli Android Studio poprosi o składniki SDK, zainstaluj **Android SDK Platform 35**
   i **Build Tools 35.0.0**. Jako Gradle JDK ustaw JDK 17 lub 21; zwykle wystarczy
   odpowiednia wbudowana wersja JDK z Android Studio.
5. Podłącz telefon, włącz debugowanie USB, zaakceptuj połączenie na telefonie,
   wybierz urządzenie przy przycisku **Run** i uruchom konfigurację **app**.

Minimum aplikacji: **Android 7.0 / API 24**. Identyfikator pakietu: `com.example.lockin`.
Nie trzeba przygotowywać osobnego pliku bazy danych. Aplikacja tworzy bazę na telefonie.

## Cztery zakładki

| Zakładka | Działanie |
| --- | --- |
| Kursy | Lista dodanych kursów, procent postępu, wejście do materiałów i przycisk „Dodaj plik” w prawym górnym rogu. |
| Kalendarz | Pusty ekran przeznaczony do późniejszej rozbudowy. |
| Statystyki | Kursy, procent zaliczenia, liczba zaliczonych materiałów i ostatnie wyniki egzaminów. |
| Personalizacja | Pusty ekran przeznaczony do późniejszej rozbudowy. |

## Jak dodać pierwszy kurs

1. Skopiuj na telefon plik z katalogu `examples`, np. `quiz_cisco.json`.
2. W aplikacji otwórz **Kursy → Dodaj plik** i wskaż ten plik.
3. W oknie importu wybierz **Pytania ABCD**. Nazwę kursu możesz pozostawić pustą;
   zostanie odczytana z pliku.
4. Wybierz **Importuj**. Po imporcie aplikacja otworzy kurs.
5. Zaznacz odpowiedź i wybierz **Sprawdź odpowiedź**. Poprawna odpowiedź zalicza materiał.

W `quiz_cisco.json` jest 10 autorskich pytań przykładowych. Po zaliczeniu trzech
statystyki pokażą **30%**. Ponowne zaliczenie tego samego pytania nie zwiększa licznika.

### Pliki przykładowe i kategorie

| Plik | Kategoria w oknie importu |
| --- | --- |
| `quiz_cisco.json` lub `quiz_cisco.zip` | Pytania ABCD |
| `quiz_przyklad.csv` | Pytania ABCD |
| `teoria_kontenery.json` | Teoria do czytania |
| `teoria_notatki.md` | Teoria do czytania |
| `kod_przyklady.json` | Kod |
| `funkcja.py` | Kod |
| `kod_paczka.zip` | Kod |

JSON i ZIP z tym samym identyfikatorem przykładowego kursu zastępują ten sam kurs
po potwierdzeniu, zamiast tworzyć jego duplikat.

## Zasady działania

- **Teoria i kod:** czytasz kolejne materiały i wybierasz „Oznacz jako przerobione”.
  Przycisk „Cofnij zaliczenie” przywraca materiał do powtórek.
- **Pytania ABCD:** obsługiwany jest jeden poprawny wybór lub wiele poprawnych wyborów.
  W zadaniu wielokrotnego wyboru trzeba zaznaczyć dokładnie cały poprawny zestaw.
- **Tryb nauki:** wynik, prawidłowe odpowiedzi i wyjaśnienie pojawiają się po sprawdzeniu.
- **Egzamin:** losuje maksymalnie 50 pytań z kursu, bez limitu czasu. Wynik i rozwiązania
  pojawiają się po zakończeniu. Pytania bez odpowiedzi są liczone jako błędne.
  Poprawne odpowiedzi zaliczają odpowiednie materiały w kursie. Błędna odpowiedź
  nie odbiera wcześniejszego zaliczenia.
- **Statystyki:** `zaliczone materiały / wszystkie materiały × 100%`, zaokrąglone w dół
  do całych procentów. Postęp kursu i wynik pojedynczego egzaminu są liczone osobno.
- **Ponowny import:** wymagane jest potwierdzenie zastąpienia kursu. Niezmienione
  materiały zachowują postęp. Materiały ze zmienioną treścią dostają status niezaliczonych.
- **Wyzeruj postęp / Usuń kurs:** operacje wymagają potwierdzenia w aplikacji.
- **Zapis:** kursy, zaliczenia i wyniki egzaminów są zapisywane lokalnie na telefonie.
  Nie trzeba trzymać oryginalnego pliku w tym samym miejscu po zakończeniu importu.

Kod jest wyświetlany z zachowaniem wcięć i przewijaniem poziomym. Tekst można zaznaczyć
i skopiować systemowym menu. Kod oraz polecenia z laboratoriów wykonujesz we własnym
środowisku poza aplikacją. Markdown jest na razie prezentowany jako tekst;
nagłówki `##` w plikach MD/TXT dzielą teorię na osobne materiały.

W tej wersji nie ma synchronizacji ani eksportu postępu. Odinstalowanie aplikacji
lub wyczyszczenie jej danych usuwa lokalną bazę. Zachowaj swoje pliki z materiałami.

## Formaty importu

Szczegółowy opis znajduje się w [FORMATY_IMPORTU.md](FORMATY_IMPORTU.md).
Importer obsługuje ustalony schemat JSON/CSV; dowolny dokument PDF, arkusz czy dowolna
obca struktura JSON nie stają się automatycznie bazą pytań.

## Budowanie i testy

Windows, terminal w katalogu projektu:

```bat
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```

Linux/macOS:

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

APK po kompilacji: `app/build/outputs/apk/debug/app-debug.apk`.
Raport testów: `app/build/reports/tests/testDebugUnitTest/index.html`.

Użyte wersje: AGP 8.9.2, Gradle 8.11.1, Kotlin 2.1.20, KSP 2.1.20-2.0.1,
Compose BOM 2025.04.01, Room 2.7.2. Wersje są przypięte w projekcie.

## Najważniejsze pliki kodu

| Plik | Odpowiedzialność |
| --- | --- |
| `MainActivity.kt` | Uruchomienie aplikacji. |
| `MainViewModel.kt` | Nawigacja, import, stan nauki i egzaminu. |
| `ui/LockInApp.kt` | Cztery zakładki, okna dialogowe i widoki materiałów. |
| `importer/CourseImporter.kt` | Rozpoznawanie i walidacja plików oraz paczek ZIP. |
| `importer/CsvReader.kt` | CSV z separatorami, cudzysłowami i polami wielowierszowymi. |
| `data/LockInDatabase.kt` | Tabele, zapytania i schemat lokalnej bazy. |
| `data/CourseRepository.kt` | Zapis importu i postępów w transakcjach. |
| `data/Models.kt` | Kategorie kursów, treści materiałów i zasady sprawdzania odpowiedzi. |

Pliki Kotlin znajdują się w `app/src/main/java/com/example/lockin`.
Przy przyszłej zmianie schematu bazy trzeba dodać migrację Room i zwiększyć jej wersję.
Projekt nie używa automatycznego kasowania bazy podczas aktualizacji.
