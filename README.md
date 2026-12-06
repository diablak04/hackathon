# HomeDock

Tablet na ścianie, który zna domowników. Rozpoznaje twarz i odblokowuje się sam. Na „Hey Jarvis” słucha polecenia, a potem włącza światło, puszcza muzykę albo bajki, dopisuje zadanie albo mówi, jaka jest pogoda. Dziecko dostaje telewizję tylko w swoich godzinach, chyba że rodzic się zgodzi.

Model językowy działa na komputerze w domu, przez Ollamę. Polecenia nie trafiają do żadnej chmury AI.

## Serwer

Jedno polecenie. Instalator sprawdza, czego brakuje, i dociąga to sam: Javę, Pythona do głosu i Ollamę z modelem. Potem pyta o klucze i rejestruje usługę, która wstaje razem z komputerem.

**Linux, macOS, WSL**

```bash
curl -fsSL https://github.com/diablak04/hackathon/releases/latest/download/install.sh | bash
```

**Windows** (PowerShell)

```powershell
irm https://github.com/diablak04/hackathon/releases/latest/download/install.ps1 | iex
```

W trakcie instalacji padną trzy pytania:

1. **Gdzie ma działać AI**: lokalnie (Ollama, domyślnie), Ollama na innym komputerze w sieci albo OpenAI.
2. **Klucz Groq** do rozpoznawania mowy. Darmowy, do wzięcia na [console.groq.com/keys](https://console.groq.com/keys). Bez niego asystent przyjmuje tylko tekst.
3. **Klucz OpenAI**, ale tylko gdy wybierzesz OpenAI.

Instalator od razu sprawdza, czy klucze działają. Na koniec wypisuje adres panelu i adres do wpisania w aplikacji na tablecie.

Ponowne uruchomienie tego samego polecenia aktualizuje program. Baza i konfiguracja zostają.

<details>
<summary>Instalacja bez pytań, inny katalog albo port</summary>

```bash
curl -fsSL https://github.com/diablak04/hackathon/releases/latest/download/install.sh \
  | HOMEDOCK_STT_KEY=gsk_... bash -s -- --yes --port 8090 --dir /opt/homedock
```

| Zmienna / opcja | Znaczenie |
|---|---|
| `--dir`, `HOMEDOCK_DIR` | katalog instalacji (domyślnie `~/homedock`, na Windows `%LOCALAPPDATA%\HomeDock`) |
| `--port`, `HOMEDOCK_PORT` | port serwera, domyślnie 8080 |
| `--version`, `HOMEDOCK_VERSION` | konkretne wydanie, np. `v1.0.0` |
| `--yes`, `HOMEDOCK_YES=1` | bez pytań |
| `HOMEDOCK_AI` | `ollama`, `remote` albo `openai` |
| `HOMEDOCK_OLLAMA_URL`, `HOMEDOCK_MODEL` | adres Ollamy i model (domyślnie `qwen3:8b`, przy mniej niż 12 GB RAM `qwen3:4b`) |
| `HOMEDOCK_STT_KEY`, `HOMEDOCK_OPENAI_KEY` | klucze Groq i OpenAI |

Na Windows ustaw zmienne przed poleceniem, np. `$env:HOMEDOCK_PORT = "8090"`.
</details>

## Tablet

**[Pobierz HomeDock.apk](https://github.com/diablak04/hackathon/releases/latest/download/HomeDock.apk)** (Android 8.0 lub nowszy)

1. Otwórz plik na tablecie i zezwól na instalację z tego źródła.
2. Przy pierwszym uruchomieniu przyznaj dostęp do kamery i mikrofonu i ustaw HomeDock jako ekran główny.
3. Na ekranie blokady wpisz adres serwera, np. `192.168.1.20:8080`. Instalator podaje go na końcu.
4. Pierwsza osoba przed kamerą zostaje właścicielem. Kolejnych domowników i ich twarze dodaje się w Ustawieniach.

Albo z komputera, przez kabel: `adb install HomeDock.apk`.

Panel działa też w przeglądarce pod tym samym adresem. Przeglądarka da jednak dostęp do kamery i mikrofonu tylko przez HTTPS albo na `localhost`, więc na tablecie lepiej używać aplikacji.

## Na co dzień

```
homedock status      czy działa
homedock logs        logi na żywo
homedock restart     po zmianie .env
homedock update      najnowsza wersja
homedock uninstall   usunięcie (zapyta, czy skasować bazę)
```

Konfiguracja jest w pliku `.env` w katalogu instalacji:

| Klucz | Co to |
|---|---|
| `HUB_AI_PROVIDER` | `ollama` albo `openai` |
| `OLLAMA_BASE_URL`, `OLLAMA_MODEL` | gdzie jest Ollama i który model |
| `OPENAI_API_KEY` | tylko dla OpenAI |
| `STT_API_KEY` | klucz Groq (Whisper large-v3) |
| `SENSOR_KEY` | wygenerowany przy instalacji. Ten sam wpisz w `esp32/hub_termometr/secrets.h` |
| `SERVER_PORT` | port serwera |

## Jak to działa

```
 tablet (Android)                     serwer domowy
┌──────────────────────┐   HTTP/WS   ┌─────────────────────────────────────┐
│ Vue 3 w WebView      │ ──────────▶ │ Spring Boot 4, Java 21              │
│ Face ID (Human, ONNX)│             │  ├─ asystent: Spring AI + Ollama    │
│ mikrofon → /ws/wake  │ ──────────▶ │  │   (qwen3:8b, 16 narzędzi)        │
└──────────────────────┘             │  ├─ "Hey Jarvis": openWakeWord      │
                                     │  ├─ mowa → tekst: Whisper (Groq)    │
 ESP32 + termometr ───── HTTP ─────▶ │  ├─ tekst → mowa: edge-tts (Zofia)  │
                                     │  └─ baza H2: domownicy, twarze, PIN │
                                     └─────────────────────────────────────┘
```

- **Polecenia** obsługuje model z narzędziami: urządzenia, automatyzacje czasowe i temperaturowe, radio, telewizja, zadania, pogoda. Stację albo kanał model wybiera sam z katalogu aplikacji, dopasowując je do prośby i pory dnia.
- **Uprawnienia** sprawdza serwer przy każdym narzędziu, nie model. Dziecko poza swoimi godzinami dostaje odmowę, a rodzic może ją zdjąć PIN-em.
- **Twarze** porównuje serwer. Tablet wysyła tylko wektor cech, nigdy zdjęcia.
- **Słowo „Hey Jarvis”** wykrywa serwer na strumieniu z mikrofonu tabletu. Dopiero po nim nagranie idzie do rozpoznawania mowy.

Zestaw 31 testowych poleceń (`eval/`) przechodzi w całości na lokalnym `qwen3:8b`.

## Rozwój

| Gałąź | Co jest w środku |
|---|---|
| `feature/ai-integration` | serwer (`Backend/`), instalatory, skrypty w `deploy/` |
| `feature/lockscreen-faceid` | front (`frontend/`) |
| `android-launcher` | aplikacja na Androida (`launcher/`) |

```bash
cd Backend && ./mvnw spring-boot:run     # serwer na :8080
cd frontend && bun install && bun dev   # front na :56767
deploy/release.sh v1.1.0                # nowe wydanie: jar, front, APK, instalatory
```

Szczegóły wdrożenia na serwer domowy są w [deploy/README.md](deploy/README.md), a czujnik ESP32 w [esp32/README.md](esp32/README.md).

## Zespół

Wiktor: AI, Face ID, serwer. Kaziu: interfejs i aplikacja na Androida. Kefirski136: backend i baza.
