# SmartHub Backend – Zasady i Architektura (dla zespołu i AI)

## 1. Co zostało zrobione
- **Moduł `music/` (Comfy Radio):**
  - `RadioStation`, `RadioState`, `RadioService`, `RadioController` (`/api/v1/radio/**`).
  - Darmowe strumienie bez kluczy API (kuratorowane SomaFM na poranki/deszcz/święta + pobieranie na żywo z Radio Browser API z cachem 10 min).
  - Synchronizacja na żywo przez WebSocket (`RADIO_SYNC` przy połączeniu oraz `RADIO_UPDATED` przez `ApplicationEventPublisher`).
  - Narzędzia Spring AI w `AssistantTools`: `playComfyRadio(mood)` oraz `stopRadio()`.
- **WebSocket (`WebSocketConfig`):**
  - Odblokowane obie ścieżki: `/ws/hub` oraz `/ws` (frontend łączy się z `/ws/hub`).

## 2. Zasady dodawania nowych funkcji (SZUFLADKI!)
1. **Każda funkcja ma własny pakiet w `com.smarthub.backend`:**
   - `smarthome/` – urządzenia i sceny
   - `music/` – radio i nastroje audio
   - `tv/` – darmowa telewizja HLS FTA/FAST z iptv-org (`/api/v1/tv/**`, `TV_SYNC`, `TV_UPDATED`)
   - `tasks/` – taski domowników w lokalnej bazie H2 (`/api/v1/tasks/**`, `TASKS_SYNC`, `TASKS_UPDATED`)
   - `brief/` – summary dnia i pogoda
   - `notifications/` – powiadomienia z Androida + Quick Reply AI (w planie)
   - `household/` – domownicy, kamera, Tryb Gościa (w planie)
   - `automation/` – reguły IF-THEN i harmonogram
   - `ai/` – orkiestracja LLM, STT i `@Tool` (tylko deleguje wywołania do serwisów wyżej!)
2. **Komunikacja z frontendem przez Eventy Springa:**
   - Serwis modułu publikuje zdarzenie przez `ApplicationEventPublisher`.
   - `HubWebSocketHandler` nasłuchuje przez `@EventListener` i rozsyła je do klientów (nie wstrzykujcie sesji WS bezpośrednio do kontrolerów).
3. **Narzędzia AI (`AssistantTools`):**
   - Nowe akcje dla LLM dodawajcie jako lekkie metody `@Tool` wywołujące serwisy z odpowiednich pakietów.
4. **Bezpieczeństwo i baza danych:**
   - Hasła i klucze API trzymamy wyłącznie w `Backend/.env` (ignorowane w `.gitignore`).
   - Zmiany schematu PostgreSQL robimy wyłącznie przez nowe migracje Flyway (`V2__...sql`, `V3__...sql`).

## 3. Lokalna baza danych
- Profil `local` używa wbudowanej bazy plikowej **H2** (`./data/smarthub`, `MODE=PostgreSQL`) – zero zewnętrznych serwerów czy Neona.
