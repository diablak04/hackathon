# Hub domowy z AI

Tablet na ścianie jako hub inteligentnego domu. Hub **rozpoznaje domownika po twarzy**, a **polecenie głosowe zamienia w automatyzację**: Kowalski mówi „o 19 zgaś światło” i o 19:00 światło gaśnie.

## Co działa

- **Rozpoznawanie twarzy** w przeglądarce (biblioteka Human). Na serwer trafiają tylko wektory cech twarzy, nie zdjęcia.
- **Głos → automatyzacja**:
  1. Przytrzymujesz przycisk i mówisz.
  2. Whisper zamienia mowę na tekst.
  3. Claude zamienia tekst na regułę JSON (urządzenie, godzina, powtarzanie).
  4. Serwer zapisuje regułę i wykonuje ją o czasie.
- **Parser zapasowy**: bez internetu lub klucza proste polecenia po polsku nadal działają.
- **Uprawnienia**: dziecko nie otworzy zamka drzwi.
- **Zegar demo**: na pokazie można przestawić godzinę i przyspieszyć czas.
- **Prawdziwa żarówka** przez Tuya Cloud (LSC Smart Connect z Action). Pozostałe urządzenia są symulowane.

## Uruchomienie

Wymagania: Java 21, [Bun](https://bun.sh).

```powershell
# 1. konfiguracja (opcjonalnie: bez kluczy działa parser zapasowy i symulacja)
copy .env.example .env

# 2. backend (Spring Boot, port 8080)
cd server
.\mvnw.cmd spring-boot:run

# 3. frontend (drugi terminal)
cd web
bun install
bun run dev        # https://<ip-komputera>:5173
```

Na tablecie otwórz `https://<ip-komputera>:5173` i zaakceptuj certyfikat testowy. Kamera i mikrofon wymagają HTTPS.

Wersja produkcyjna: `bun run build` w `web/`, a potem sam backend serwuje gotową stronę pod `http://localhost:8080`.

## Przykładowe polecenia

| Polecenie | Efekt |
|---|---|
| „o 19 zgaś światło” | reguła na 19:00, światło w salonie |
| „za 10 sekund włącz ekspres” | reguła za 10 s |
| „codziennie o 7 rano odsłoń rolety” | reguła codzienna |
| „wieczorem o 8 zgaś wszystkie światła” | 20:00, wszystkie lampy |
| „ustaw lampkę na 30 procent” | od razu |

## Struktura

- `server/`: backend w Javie (Spring Boot).
  - `ai/`: Claude, parser zapasowy, Whisper.
  - `home/`: stan domu, harmonogram reguł, Tuya.
  - `api/`: REST i SSE.
- `web/`: frontend (Bun, Vite, React, Tailwind).
  - `face.ts`: rozpoznawanie twarzy.
  - `useRecorder.ts`: nagrywanie głosu.
- `docs/`: karta pracy.
