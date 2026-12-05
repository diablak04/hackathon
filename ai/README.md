# Moduł AI huba

AI robi dwie rzeczy:
- **rozpoznaje domownika po twarzy**;
- **zamienia polecenie głosowe w działanie**: od razu („zapal lampkę”) albo jako automatyzację, którą dom wykona sam („o 19 zgaś światło”).

Moduł działa samodzielnie (port 8081) i nie zmienia kodu `Backend/` ani `frontend/`. Połączymy go, gdy obie części będą gotowe.

## Uruchomienie

```powershell
cd ai
copy .env.example .env      # ANTHROPIC_API_KEY, STT_API_KEY
.\mvnw.cmd spring-boot:run
```

Strona testowa jest pod http://localhost:8081/. Ma kamerę z rozpoznawaniem twarzy, przycisk „przytrzymaj i mów”, przykładowe polecenia, symulowany dom, listę automatyzacji i zegar demo.

## Jak to działa

```
mowa ─▶ Whisper (SpeechToTextService) ─▶ tekst
tekst + kto mówi (twarz) + lista urządzeń ─▶ Claude (Spring AI) ─▶ narzędzia (AiTools):
    controlDevice        – zrób teraz
    scheduleAutomation   – zrób o 19:00 / za 10 min / codziennie  ─▶ AutomationService (harmonogram)
    listAutomations, cancelAutomation
                                            ─▶ HomePort ─▶ urządzenia
```

- **Parser zapasowy** (`FallbackCommandParser`): działa bez klucza, bez internetu, a także wtedy, gdy model odpowie, ale nie wywoła narzędzia. Dom zawsze reaguje.
- **Uprawnienia**: dziecko nie steruje zamkiem drzwi, ani od razu, ani w automatyzacji.
- **Wynik każdego polecenia** zawiera listę `done`, czyli to, co dom faktycznie wykonał, a nie tylko odpowiedź tekstową.
- **Zegar demo** (`POST /api/ai/clock {"time":"18:59:50"}`): automatyzacja „o 19” wykona się na oczach jury.

## Łączenie z Backend/ i frontend/ (później)

| Moduł AI | Co podpinamy |
|---|---|
| `HomePort` | adapter na `SmartHomeService` kolegi zamiast `SimulatedHome` |
| `AiTools`, `AssistantService.systemPrompt` | `.tools(...)` w ich `VoicePipelineService` |
| `SpeechToTextService` | zamiast `transcribeStubOrProvider` |
| `FaceStore` | tabela w Postgresie (Flyway) |
| rozpoznawanie twarzy ze strony testowej | composable w `frontend/src/ai/` |

Przykładowe podpięcie jest w szkicach PR #27 (backend) i #28 (frontend).

## API (port 8081)

| Metoda | Ścieżka | Opis |
|---|---|---|
| POST | `/api/ai/command` | `{text, user, role, room}`, zwraca `{ok, reply, done[], denied[], source}` |
| POST | `/api/ai/voice` | multipart: `audio`, `durationMs`, `user`, `role` |
| GET | `/api/ai/state` | urządzenia, automatyzacje, historia, zegar, status modelu |
| DELETE | `/api/ai/automations/{id}` | anulowanie automatyzacji |
| POST | `/api/ai/clock` | zegar demo |
| POST | `/api/ai/reset` | reset demo |
| GET, POST, DELETE | `/api/ai/members`, `/api/ai/members/{id}/faces`, `/api/ai/faces` | domownicy i wektory twarzy (bez zdjęć) |
