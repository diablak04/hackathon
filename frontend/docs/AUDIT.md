# Audyt Frontendu Smart Dock (HomeDock OS)

## 1. Zidentyfikowane błędy UX/UI z sekcji 1
1. **Przycisk mikrofonu ucięty** przy lewej krawędzi karty Hero (ujemny offset `-left-6`). -> Usunąć i przenieść do wnętrza karty Hero jako pełny przycisk `72dp`.
2. **Wklęsłe wycięcie L-shape i pierścień wokół karty** wygląda jak artefakt z-index. -> Przejść na czysty CSS Grid z jednolitymi kartami `rounded-[32px]`.
3. **Zegar nie jest wyśrodkowany** i zostawia ogromną pustą przestrzeń pod sobą; pigułka głosu wisi osobno. -> Pionowe centrowanie flex/grid i zintegrowany pasek głosu u dołu karty Hero.
4. **Karta Sterowanie**: duża pustka, małe przyciski `44px` bez ikon/stanu, pasek 6 segmentów bez znaczenia, nieinteraktywny licznik. -> Przebudować na **Ulubione** (kafelki `>=160x96dp`, ikona `32px`, linia stanu, filtr aktywnych, paginacja snap-scroll).
5. **Karta Zadań** w stanie pustym zajmuje ~550px dla 1 zdania, bez nagłówka. -> Dodać nagłówek + pierścień postępu + kompaktowy stan pusty oddający wysokość.
6. **Karta HOMEDOCK (Topbar)** oddzielona szczeliną i tajemniczą kropką. -> Stały Topbar `64dp` wyrównany do krawędzi z pełnymi etykietami stanu serwera.
7. **Zduplikowane dane pogody** w Topbarze i Hero. -> Usunąć pogodę z Topbaru.
8. **Niejednoznaczne `5° / 22°C`**. -> Wyraźne etykiety „Na zewnątrz” i „W domu”.
9. **Zduplikowane „WSZYSCY”** w chipie profilu i nad zegarem. -> Profil wyłącznie w Topbarze; w Hero opcjonalne powitanie.
10. **Karta Scen** z obróconymi, uciętymi kartami wystającymi poza rodzica i bezużytecznym kółkiem. -> Zastąpić poziomą karuzelą równych kart `min 200x120dp` + przyciskiem „Wszystkie”.
11. **Lewy rail**: małe ikony, niski kontrast, brak etykiet/liczników, niewyrównane logo. -> Rail `96dp` / `80dp` (lub dolny pasek `72dp`), cele `64x56dp`, ikony `28px`, etykiety `14sp`, logo wyrównane do górnej krawędzi.
12. **Niespójne marginesy i stałe `max-w-[1440px]`**. -> `100dvh` wypełniające cały viewport z równym paddingiem `24dp` (`16dp` compact).
13. **Nieczytelne drobne wersaliki (<14sp) i niski kontrast chipów**. -> Minimum `14sp`, kontrast WCAG AA `4.5:1` / `3:1`.
14. **Niejasna semantyka stanów** (np. Zamek). -> Zawsze ikona + tekst stanu + wyraźny kolor semantyczny (otwarty = ostrzeżenie).

## 2. Dług techniczny i komponenty do usunięcia/przepisania
- **Zależność sieciowa czcionki:** `@import url(fonts.googleapis.com)` w `main.css` -> zastąpiono lokalnym `@fontsource-variable/roboto-flex`.
- **Wydajność:** `backdrop-blur` na nakładkach i `shadow-xl` na kafelkach -> przejście na płaskie powierzchnie tonalne i animowanie wyłącznie `transform` oraz `opacity`.
- **Brak i18n:** Zahardkodowane napisy w komponentach -> scentralizowane w `src/i18n/pl.ts`.
- **Bezpośrednie wywołania `fetch` / `WebSocket` w store’ach:** docelowo ukryte za interfejsami w `src/services/contracts.ts`.
- **Komponenty do przepisania w Etapach 2–7:** `HeroCanvas.vue`, `QuickControlsCard.vue`, `TaskStackCard.vue`, `SceneFanCard.vue`, `MusicView.vue`, `TasksView.vue`, `TvView.vue`, `AmbientView.vue`, `SettingsView.vue`.
