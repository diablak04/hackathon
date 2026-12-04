# Moduł AI dla frontendu Vue

Moduł dodaje do huba:
- **rozpoznawanie twarzy**: kto stoi przed tabletem;
- **głos → automatyzacje**: „o 19 zgaś światło” zapisuje regułę, a o 19:00 lampa gaśnie.

Mózg działa na serwerze AI w `server/` (Spring Boot, port 8080). Ten folder to klient dla Vue.

## Instalacja w projekcie Vue

1. Skopiuj `src/ai/` do `src/ai/` w projekcie Vue.
2. Zainstaluj bibliotekę: `bun add @vladmandic/human@3.3.6`.
3. Jeśli serwer AI nie działa na tym samym komputerze co frontend, utwórz `.env.local`:
   ```
   VITE_AI_URL=http://<ip-komputera-z-serwerem-AI>:8080
   ```

## Podpięcie w `HomeView.vue`

```vue
<script setup lang="ts">
import { ref } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { useFacePresence } from "@/ai/useFacePresence"
import { useAiAssistant } from "@/ai/useAiAssistant"

const store = useHomeStore()
const cam = ref<HTMLVideoElement | null>(null)

// 1) Twarz -> kto jest w domu
const face = useFacePresence(cam, {
  onArrive: (p) => {
    store.presenceMode = "dashboard"
    androidBridge.wakeScreen()
    if (p.kind === "member") store.activeUser = p.match.name
  },
  onLeave: () => (store.presenceMode = "ambient"),
})

// 2) Głos/tekst -> plan -> wykonanie teraz albo automatyzacja
const ai = useAiAssistant(store, face.user, {
  onFired: (a) => (store.aiSuggestion = "Wykonano: " + a.summary),
})
</script>

<template>
  <!-- podgląd kamery (może być malutki albo ukryty: class="hidden") -->
  <video ref="cam" class="h-16 w-16 rounded-xl object-cover -scale-x-100" />

  <!-- przycisk "przytrzymaj i mów" -->
  <Button
    @pointerdown="ai.startListening()"
    @pointerup="ai.stopListening()"
    @pointercancel="ai.stopListening()"
  >
    {{ ai.phase.value === "listening" ? "Słucham…" : ai.phase.value === "thinking" ? "Myślę…" : "Mów" }}
  </Button>

  <!-- odpowiedź asystenta -->
  <p v-if="ai.lastPlan.value">{{ ai.lastPlan.value.reply }}</p>

  <!-- zaplanowane automatyzacje -->
  <div v-for="a in ai.automations.value" :key="a.id">
    {{ new Date(a.nextFire).toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" }) }}
    · {{ a.summary }} <button @click="ai.cancelAutomation(a.id)">Anuluj</button>
  </div>
</template>
```

Rejestracja domownika, np. w ustawieniach:

```ts
await face.enroll("Michał", "dorosly", (done, total) => console.log(`${done}/${total}`))
```

## Co robi moduł

| Plik | Rola |
|---|---|
| `aiClient.ts` | wywołania serwera AI i typy (`AiPlan`, `AiAction`) |
| `faceRecognition.ts` | wektory cech twarzy (Human, WebGL); zdjęcia nie opuszczają tabletu |
| `useFacePresence.ts` | pętla kamery: `presence`, `user`, `enroll()` |
| `voiceRecorder.ts` | nagrywanie „naciśnij i mów” oraz odczyt odpowiedzi na głos |
| `useAiAssistant.ts` | polecenie → plan → `store.toggleDevice` / `setDeviceValue`, harmonogram automatyzacji |

Dopóki backend nie przejmie harmonogramu, automatyzacje wykonuje frontend. Zapisuje je w `localStorage`, więc przetrwają odświeżenie strony.

## Kontrakt API (dla backendu)

Backend w Javie może wołać ten sam serwer zamiast frontendu.

`POST /api/ai/parse`, przykład zapytania:

```json
{
  "text": "o 19 zgaś światło",
  "user": { "name": "Michał", "role": "dorosly" },
  "devices": [{ "id": "l1", "name": "Lampa główna", "room": "Salon", "type": "light", "isOn": true, "value": 75 }],
  "now": "2026-12-04T18:30:00"
}
```

Odpowiedź:

```json
{
  "ok": true,
  "text": "o 19 zgaś światło",
  "reply": "Jasne, Michał. O 19:00 zgaszę lampę główną.",
  "source": "claude",
  "summary": "O 19:00 zgaś lampę główną",
  "trigger": { "type": "at", "time": "19:00", "repeat": "once", "fireAt": "2026-12-04T19:00" },
  "actions": [{ "deviceId": "l1", "isOn": false, "value": null }]
}
```

Znaczenie pól:
- `trigger.type`:
  - `now`: wykonaj od razu;
  - `at`: o godzinie `time`;
  - `in`: za `delaySeconds`.
- `repeat`: `once` (raz) albo `daily` (codziennie).
- `value`: jasność w % dla `light`, temperatura w °C dla `thermostat`. `null` znaczy bez zmiany.
- `isOn` dla `lock`: `true` = zamknięte.
- `ok: false`: polecenie niezrozumiane albo zabronione, np. dziecko otwiera drzwi. Wtedy w `reply` jest wyjaśnienie.

Pozostałe endpointy:

| Endpoint | Wejście | Wynik |
|---|---|---|
| `POST /api/ai/voice` | multipart: `audio`, `durationMs`, `context` (JSON z `user`, `devices`, `now`) | to samo co `parse`, plus rozpoznany `text` |
| `POST /api/ai/transcribe` | multipart: `audio` | sam tekst; przydaje się, gdy nagrywa natywny Android (`androidBridge.startVoice`) |
| `GET /api/ai/status` | – | czy działa Claude i Whisper |
| `GET /api/faces` | – | baza twarzy domowników |
| `POST /api/members` | – | dodanie domownika |
| `POST /api/members/{id}/faces` | – | dodanie ujęcia twarzy |

## Ważne: HTTPS na tablecie

Przeglądarka i WebView dają dostęp do kamery i mikrofonu tylko na stronach `https://` albo `localhost`. Pod adresem `http://10.x.x.x:56767` kamera i mikrofon **nie zadziałają**. Są trzy sposoby:

- **Frontend przez HTTPS**: `bun add -D @vitejs/plugin-basic-ssl` i `plugins: [basicSsl()]` w `vite.config.ts`. Na tablecie trzeba raz zaakceptować certyfikat.
- **Tablet po USB**: `adb reverse tcp:56767 tcp:56767` i `adb reverse tcp:8080 tcp:8080`, a w WebView otwierasz `http://localhost:56767`.
- **Natywna aplikacja**: w aplikacji z WebView obsłuż `WebChromeClient.onPermissionRequest` i przyznaj uprawnienia `VIDEO_CAPTURE` i `AUDIO_CAPTURE`.
