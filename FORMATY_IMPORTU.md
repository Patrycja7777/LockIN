# Formaty importu LockIN

Jeden import tworzy lub aktualizuje **jeden kurs**. Kategorię wyświetlania wybierasz
w oknie importu: teoria, kod lub pytania ABCD. Aplikacja nie wymaga osobnego pliku SQLite.

## Obsługiwane rozszerzenia

| Kategoria | Pliki |
| --- | --- |
| Pytania ABCD | `.json`, `.csv`, `.tsv`, `.zip` |
| Teoria | `.json`, `.csv`, `.tsv`, `.txt`, `.md`, `.markdown`, `.zip` |
| Kod | Jak teoria oraz `.kt`, `.kts`, `.java`, `.py`, `.js`, `.ts`, `.tsx`, `.jsx`, `.c`, `.cpp`, `.h`, `.cs`, `.go`, `.rs`, `.php`, `.rb`, `.swift`, `.sql`, `.sh`, `.bash`, `.ps1`, `.yaml`, `.yml`, `.xml`, `.html`, `.css`, `.conf`, `.ini`, `Dockerfile` |

ZIP jest rozpoznawany także po sygnaturze pliku. Plik bez rozszerzenia może zostać
rozpoznany jako JSON po pierwszym nawiasie; w kategorii teoria/kod może być zwykłym tekstem.
Zalecane kodowanie to **UTF-8**, także z BOM. Obsługiwane jest UTF-16 z BOM;
przy niepoprawnym UTF-8 importer próbuje Windows-1250 i wyświetla o tym informację.

## JSON — zalecany format

```json
{
  "schemaVersion": 1,
  "id": "moj-kurs-sieci",
  "title": "Sieci komputerowe",
  "items": [
    {
      "id": "ipv4-001",
      "question": "Ile bitów ma adres IPv4?",
      "options": [
        {"id": "A", "text": "16"},
        {"id": "B", "text": "32"},
        {"id": "C", "text": "64"},
        {"id": "D", "text": "128"}
      ],
      "correct": ["B"],
      "explanation": "Adres IPv4 ma 32 bity."
    }
  ]
}
```

`schemaVersion` jest opcjonalne; jeśli je podasz, ta wersja aplikacji wymaga wartości `1`.
`id` kursu powinno być stałe przy aktualizacjach. Jeżeli go zabraknie, tożsamość kursu
powstaje z nazwy pliku i wybranej kategorii. Wtedy zmiana nazwy pliku tworzy inny kurs.
Takie same jawne `id` w dwóch plikach oznaczają ten sam kurs.

Każdy materiał również powinien mieć stałe, unikalne `id` (do 160 znaków).
Bez `id` aplikacja wylicza je z treści; identyczne materiały bez własnych identyfikatorów
w jednym pliku będą uznane za duplikaty. Zmiana treści zeruje zaliczenie danego materiału.

### Pytania ABCD

- Treść pytania: `question`.
- Odpowiedzi: `options`. Można użyć tablicy obiektów jak powyżej, tablicy tekstów
  `["pierwsza", "druga"]`,
  albo obiektu `{"A":"pierwsza","B":"druga"}`.
- W tablicy zwykłych tekstów identyfikatory A, B, C… są nadawane według kolejności.
- Poprawne odpowiedzi: `correct: ["A"]` albo np. `correct: ["A", "C"]`.
- Obsługiwany jest też zapis `"correct": "A|C"` i numery liczone **od 1**,
  np. `"correct": [2]` oznacza drugą odpowiedź, jeżeli odpowiedzi nie mają identyfikatorów liczbowych.
- Pytanie musi mieć od 2 do 26 niepustych odpowiedzi i co najmniej jedną poprawną.
- Opcjonalne pola: `title`, `explanation`, `code`, `language`.

### Teoria

Wybierz kategorię **Teoria do czytania** i użyj materiałów w takiej postaci:

```json
{
  "id": "kontenery-teoria",
  "title": "Kontenery — notatki",
  "items": [
    {
      "id": "obrazy",
      "title": "Obraz i kontener",
      "text": "Tutaj wpisujesz teorię.\n\nTutaj kolejny akapit."
    }
  ]
}
```

### Kod

Wybierz kategorię **Kod**:

```json
{
  "id": "python-podstawy",
  "title": "Python — przykłady",
  "items": [
    {
      "id": "petla-for",
      "title": "Pętla for",
      "text": "Przeczytaj kod i przewidź wynik.",
      "code": "for i in range(3):\n    print(i)\n",
      "language": "python",
      "explanation": "Program wypisze liczby 0, 1 i 2 w osobnych wierszach."
    }
  ]
}
```

### Dodatkowe zgodne nazwy pól

Importer akceptuje także listę materiałów bez zewnętrznego obiektu kursu.
Może odczytać obiekt `course`/`kurs` i listy o nazwie `questions`, `materials`, `lessons`,
`pytania` lub `materialy`. Podstawowe polskie nazwy pól też są obsługiwane:
`nazwa`, `tytul`, `tresc`, `pytanie`, `odpowiedzi`, `poprawna`, `poprawne`, `wyjasnienie`, `kod`, `jezyk`.
Wielkość liter, polskie znaki w nazwach pól oraz podkreślenia nie zmieniają ich znaczenia.
Najłatwiej tworzyć nowe zestawy przez skopiowanie jednego z plików w `examples`.

## CSV i TSV

Wymagany jest nagłówek. CSV wykrywa przecinek, średnik lub tabulator; TSV używa tabulatora.
Wszystkie wiersze danych muszą mieć tyle pól co nagłówek.

Przykład pytań ze średnikiem:

```csv
id;question;A;B;C;D;correct;explanation
q1;Ile bitów ma IPv4?;16;32;64;128;B;Adres IPv4 ma 32 bity.
q2;Wskaż protokoły transportowe;TCP;UDP;Ethernet;ARP;A|B;Poprawne są TCP i UDP.
```

Dla teorii użyj kolumn `id;title;text`. Dla kodu: `id;title;text;code;language;explanation`
(pole `text` i wyjaśnienie mogą być puste).

Jeżeli pole zawiera separator lub nowy wiersz, zamknij je w podwójnych cudzysłowach.
Cudzysłów wewnątrz takiego pola zapisuj dwukrotnie, np. `"print(""OK"")"`.
Nagłówki odpowiedzi mogą mieć też postać `option_A`, `answer_A` lub `odpowiedz_A`.

## TXT, Markdown i pliki źródłowe

Plik kodu tworzy jeden materiał. Wcięcia i nowe wiersze są zachowywane.
Plik MD/TXT w kategorii teorii można podzielić nagłówkami `## `:

```text
## Pierwszy temat
Treść pierwszego materiału.

## Drugi temat
Treść drugiego materiału.
```

Każdy taki rozdział jest osobno zaliczany. Nagłówki znajdujące się wewnątrz bloków
kodu oznaczonych trzema znakami backtick nie dzielą materiału.

## ZIP

ZIP może zawierać jeden JSON/CSV/TSV albo wiele plików zgodnych z wybraną kategorią.
Materiały ze wszystkich zgodnych plików zostaną połączone w jeden kurs w kolejności wpisów ZIP.
W paczce z pojedynczym JSON-em jego `id` i `title` określają kurs.
W paczce z wieloma plikami kurs jest identyfikowany nazwą ZIP-a i kategorią;
ścieżki plików stanowią część identyfikatora materiałów, więc zachowuj je przy aktualizacjach.

Nieobsługiwane załączniki, np. obrazy i PDF-y, są pomijane z komunikatem.
Ukryte pliki oraz `__MACOSX` także są pomijane. ZIP-y wewnątrz ZIP-ów nie są obsługiwane.
Żaden plik z ZIP-a nie jest uruchamiany ani wypakowywany do ścieżki wskazanej w archiwum.

Limity pierwszej wersji: plik wejściowy do 8 MB, ZIP do 20 MB po rozpakowaniu,
do 200 wpisów ZIP, do 5000 materiałów na kurs, do 200 000 znaków w polu treści/kodu/wyjaśnienia.
Błąd walidacji blokuje zapis całego importu.
