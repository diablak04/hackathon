# Karta pracy: hub domowy z AI

Hackathon smart home, zespół 3 osoby, ok. 20 h, kod generowany przez AI.

## 1. Produkt w jednym zdaniu

Hub domowy jako oprogramowanie wieloplatformowe: jeden ekran, który rano mówi domownikowi, co go dziś czeka (pogoda, zadania, stan domu), pozwala porozmawiać z AI i sterować domem, a sam proponuje, co warto zautomatyzować.

Nie budujemy sprzętu. Ta sama aplikacja działa na tablecie ściennym, telefonie, laptopie i w przeglądarce.

## 2. Kryteria jury i jak na nie odpowiadamy

| Kryterium | Nasza odpowiedź |
|---|---|
| Innovation | AI nie tylko rozmawia, ale samo proponuje działania; każdą akcję da się wyjaśnić i cofnąć |
| Real impact | Poranne podsumowanie oszczędza czas; licznik oszczędności w zł i kWh |
| Business potential | Oprogramowanie bez własnego sprzętu: działa na tablecie, który klient już ma; freemium + B2B (deweloperzy, hotele) |
| Clean UI/UX | Jeden ekran „Dziś", duże kafle, tryb spoczynku, obsługa głosem |
| Direct fit | Codzienny rytuał: rano brief, w ciągu dnia sterowanie, wieczorem podsumowanie |
| Technical execution | Działające demo na dwóch urządzeniach naraz, synchronizacja na żywo |

## 3. Zakres

### Musi być (MVP)

- [ ] **Ekran „Dziś"**: powitanie, pogoda, zadania na dziś, stan domu, karty propozycji.
- [ ] **Podsumowanie dnia**: krótki tekst generowany przez AI z pogody, zadań i stanu domu (rano plan, wieczorem bilans).
- [ ] **Pogoda**: bieżąca i prognoza na dziś, z podpowiedzią praktyczną („weź parasol", „zamknij okna przed 15:00").
- [ ] **Zadania na dziś**: lista, dodawanie, odhaczanie; także przez rozmowę z AI.
- [ ] **Rozmowa z AI**: czat tekstowy, AI zna stan domu, pogodę i zadania oraz potrafi wykonywać akcje (włącz światło, dodaj zadanie).
- [ ] **Sterowanie domem**: pomieszczenia i ok. 12 symulowanych urządzeń (światła, ogrzewanie, rolety, gniazdka, zamek, czujniki).
- [ ] **Synchronizacja na żywo**: zmiana na telefonie od razu widoczna na tablecie.
- [ ] **Układ adaptacyjny**: tablet poziomo, telefon pionowo, okno na laptopie.

### Warto dodać (wyróżniki)

- [ ] **Karty propozycji**: „Zauważyłem, że…, proponuję…, ok. X zł/mies." z przyciskami Włącz/Odrzuć.
- [ ] **Oś czasu z „Dlaczego?" i „Cofnij"** przy każdej akcji AI i automatyzacji.
- [ ] **Głos**: mówienie do huba i odczytywanie odpowiedzi.
- [ ] **Tryb spoczynku**: zegar, pogoda i najbliższe zadanie, gdy nikt nie dotyka ekranu.
- [ ] **Licznik oszczędności** w zł i kWh.
- [ ] **Sceny**: „Wychodzę", „Dobranoc", „Film".
- [ ] **Powłoka-launcher na Androida**: hub jako ekran główny tabletu.

### Poza zakresem

Logowanie i konta, parowanie prawdziwych urządzeń, aplikacja w sklepach, płatności, wiele domów.

## 4. Kluczowe rzeczy, o których łatwo zapomnieć

- **Proaktywność zamiast samego czatu.** Rozmowa z AI jest w 2026 r. standardem (Alexa+, Gemini for Home). Punkty za innowację da to, że hub sam coś proponuje i robi.
- **Zaufanie.** AI pyta o potwierdzenie przy akcjach wrażliwych (zamek, alarm, brama). Każda akcja trafia na oś czasu i da się ją cofnąć.
- **AI wykonuje akcje przez narzędzia, nie przez tekst.** Model wywołuje zdefiniowane funkcje (`ustaw_urzadzenie`, `dodaj_zadanie`, `utworz_regule`), a serwer je waliduje i wykonuje.
- **Reguły wykonuje silnik, nie model.** LLM raz tworzy regułę jako JSON, a deterministyczny silnik ją uruchamia. Demo nie czeka wtedy na model.
- **Odporność demo.** Odpowiedzi AI w cache, dane startowe wgrywane jednym poleceniem, przycisk „reset demo", zapasowe nagranie wideo.
- **Przyspieszony zegar.** Symulator musi umieć przewinąć dzień w minutę, żeby jury zobaczyło poranek, popołudnie i wieczór.
- **Domownicy.** Proste profile bez logowania (np. Ania, Tomek): każdy ma swoje zadania, a hub wita po imieniu.
- **Prywatność.** Bez kamer, dane domu zostają na serwerze domowym; do modelu trafia tylko to, co potrzebne. To obawa nr 1 użytkowników (65%).
- **Czytelność z daleka.** Hub wisi na ścianie: duża typografia, wysoki kontrast, tryb nocny, cele dotykowe min. 48 px.
- **Język.** Interfejs i AI po polsku; pitch w języku wymaganym przez organizatora.
- **Jedno źródło prawdy.** Stan domu trzyma serwer, a wszystkie ekrany tylko go odbierają.

## 5. Architektura

```
 Tablet (launcher/WebView)   Telefon (PWA)   Laptop (przeglądarka)
            \                     |                    /
             \------- REST (akcje) + SSE (stan na żywo) -------/
                                  |
                       Serwer (jeden proces Node)
   +------------+-----------+-------------+------------+-----------+
   | API REST   | Strumień  | Symulator   | Silnik     | Moduł AI  |
   |            | SSE       | domu+zegar  | reguł      | (LLM)     |
   +------------+-----------+-------------+------------+-----------+
          |                                                  |
       SQLite                              API pogody, API modelu
```

### Stos

| Warstwa | Technologia |
|---|---|
| Frontend | React + Vite + TypeScript, Tailwind, shadcn/ui, Framer Motion, PWA |
| Backend | Node + Fastify, SSE, SQLite + Drizzle |
| Wspólne typy | Zod w pakiecie `shared` |
| AI | Claude API: narzędzia (tool use) i structured output |
| Pogoda | Open-Meteo (bez klucza API) |
| Głos | Web Speech API w przeglądarce |
| Android | Kotlin, jedna aktywność `HOME` z WebView |
| Repo | Monorepo pnpm: `web`, `server`, `shared`, `android` |

### Moduły serwera

| Moduł | Odpowiada za |
|---|---|
| `devices` | Model pomieszczeń i urządzeń, zmiana stanu |
| `simulator` | Przyspieszony zegar, generator historii, zużycie energii |
| `rules` | Zapis i wykonywanie automatyzacji, sceny |
| `tasks` | Zadania domowników |
| `weather` | Pobieranie i cache pogody |
| `brief` | Podsumowanie poranne i wieczorne |
| `assistant` | Rozmowa z AI, narzędzia, potwierdzenia |
| `insights` | Wykrywanie wzorców i karty propozycji |
| `timeline` | Dziennik akcji, „Dlaczego?", „Cofnij" |
| `events` | Strumień SSE do wszystkich ekranów |

### Ekrany

1. **Dziś**: brief, pogoda, zadania, karty propozycji, skróty scen.
2. **Dom**: pomieszczenia i urządzenia.
3. **Asystent**: rozmowa tekstowa i głosowa.
4. **Oś czasu**: co się wydarzyło, dlaczego, cofnij.
5. **Spoczynek**: zegar, pogoda, najbliższe zadanie.

## 6. Podział pracy

### Osoba A: frontend i UX

- [ ] Szkielet aplikacji, nawigacja, motyw jasny i ciemny
- [ ] Ekran „Dziś"
- [ ] Ekran „Dom" z kaflami urządzeń
- [ ] Ekran „Asystent" (czat, potem głos)
- [ ] Oś czasu
- [ ] Tryb spoczynku
- [ ] Układ adaptacyjny: tablet, telefon, laptop
- [ ] Szlif: animacje, stany ładowania i błędów

### Osoba B: backend i symulator

- [ ] Szkielet serwera, baza, dane startowe, „reset demo"
- [ ] Moduł urządzeń i API REST
- [ ] Strumień SSE
- [ ] Symulator z przyspieszonym zegarem i historią 14 dni
- [ ] Zadania i pogoda
- [ ] Silnik reguł i sceny
- [ ] Oś czasu z cofaniem
- [ ] Model energii i licznik oszczędności

### Osoba C: AI, integracja i pitch

- [ ] Kontrakt API w `shared` (razem z A i B, godz. 0-2)
- [ ] Asystent: prompt systemowy, narzędzia, potwierdzenia
- [ ] Brief poranny i wieczorny
- [ ] Karty propozycji z historii zdarzeń
- [ ] Polecenie w języku naturalnym zamieniane na regułę
- [ ] Cache odpowiedzi AI na demo
- [ ] Powłoka-launcher na Androida
- [ ] Slajdy, scenariusz demo, nagranie zapasowe

## 7. Harmonogram (20 h)

| Godziny | Etap | Efekt na koniec |
|---|---|---|
| 0-2 | Kontrakt API, makiety, szkielet monorepo | Każdy może pracować niezależnie na atrapach danych |
| 2-8 | Budowa równoległa: rdzeń | Ekran „Dziś" i „Dom" działają na prawdziwym API, czat odpowiada |
| 8-9 | Punkt kontrolny | Decyzja, które wyróżniki wchodzą |
| 9-14 | Wyróżniki | Karty propozycji, oś czasu, głos, sceny |
| 14-16 | Integracja | Pełna ścieżka demo przechodzi od początku do końca |
| 16-18 | Szlif UX, dane demo, launcher | Wygląda dobrze na tablecie i telefonie |
| 18-20 | Próby pitchu, nagranie zapasowe, zamrożenie kodu | Trzy udane próby z rzędu |

Zasada: od 16. godziny żadnych nowych funkcji, tylko poprawki.

## 8. Praca w repo

- Każda zmiana przez branch i PR; `main` wymaga jednej akceptacji.
- Małe PR-y, akceptacja w ciągu kilku minut, żeby nikogo nie blokować.
- Każdy pracuje głównie w swoim katalogu (`web`, `server`, `shared`/`android`).
- Zmiana w `shared` wymaga ogłoszenia reszcie zespołu.
- Klucze API tylko w `.env`, nigdy w repo (repo jest publiczne).

## 9. Ryzyka

| Ryzyko | Zabezpieczenie |
|---|---|
| Wolna lub niedostępna sieć na demo | Cache odpowiedzi AI i pogody, nagranie zapasowe |
| AI wykona złą akcję na scenie | Walidacja narzędzi na serwerze, potwierdzenia, przetestowane polecenia demo |
| Rozjazd frontendu i backendu | Wspólne schematy Zod, punkt kontrolny w 8. godzinie |
| Zakres za duży | Lista „Musi być" zamknięta przed wyróżnikami |
| Android zawiedzie | Ten sam produkt działa w przeglądarce |
| Głos nie działa w hałasie sali | Zawsze dostępny czat tekstowy |

## 10. Scenariusz demo (3 min)

1. **Problem (20 s):** 57% ma 3+ aplikacje do domu, tylko 27% oszczędza dzięki nim czas.
2. **Poranek (40 s):** tablet w trybie spoczynku budzi się, hub wita Anię, czyta brief: pogoda, 3 zadania, stan domu.
3. **Rozmowa (40 s):** „Wychodzę o 8, przygotuj dom" → AI gasi światła, obniża ogrzewanie, dodaje zadanie; widać to na telefonie.
4. **Propozycja (30 s):** karta „Ogrzewanie działa, gdy nikogo nie ma, ok. 45 zł/mies." → Włącz.
5. **Zaufanie (30 s):** przewinięcie dnia, oś czasu, „Dlaczego?", „Cofnij".
6. **Biznes (20 s):** działa na sprzęcie, który klient już ma; model i rynek.

## 11. Definicja ukończenia

- [ ] Pełny scenariusz demo przechodzi trzy razy z rzędu bez błędu.
- [ ] Działa jednocześnie na tablecie i telefonie.
- [ ] „Reset demo" przywraca stan startowy w kilka sekund.
- [ ] Demo działa przy wyłączonym internecie (na cache) albo mamy nagranie.
- [ ] README opisuje uruchomienie w trzech poleceniach.

## 12. Do ustalenia

- Kto jest osobą A, B i C.
- Czy organizator daje sprzęt, API lub dane i jak waży kryteria.
- Jakie urządzenie pokażemy na demo (tablet z Androidem?).
- Nazwa produktu.
