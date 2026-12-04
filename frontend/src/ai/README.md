# Moduł AI frontendu

`useHubAi(store, videoRef)` w `HomeView.vue` robi trzy rzeczy:

- **WebSocket `/ws/hub`**:
  - stan urządzeń na żywo (`DEVICES`, `DEVICE_STATE`) i lista automatyzacji (`AUTOMATIONS`);
  - wykonana automatyzacja (`AUTOMATION_FIRED`) pokazuje się w `store.aiSuggestion`;
  - `store.wsConnected` steruje znaczkiem „Backend Live”.
- **„Przytrzymaj i mów”**: mikrofon nagrywa PCM 16 kHz i wysyła go przez `AUDIO_START`, dane binarne i `AUDIO_END`. Backend zamienia mowę na tekst (Whisper), a Claude wywołuje narzędzia. Odpowiedź przychodzi jako `TRANSCRIPT` i `ASSISTANT_CHUNK`, a tablet czyta ją na głos (`speechSynthesis`).
- **Rozpoznawanie twarzy** (`faceRecognition.ts`, biblioteka Human):
  - ustawia `store.activeUser` i wysyła `USER {user, role}`, dzięki czemu asystent wie, kto mówi, a dziecko nie otworzy zamka;
  - gdy nikogo nie ma przez 30 s, włącza `presenceMode = "ambient"`;
  - zdjęcia zostają na tablecie, do backendu trafiają tylko wektory cech.

Rejestracja domownika (np. w ustawieniach):

```ts
await ai.enroll("Michał", "dorosly", (done, total) => console.log(done, total))
```

Kamera i mikrofon działają tylko na `https://` albo `localhost`. Na tablecie w sieci lokalnej jest kilka wyjść:
- `adb reverse tcp:56767 tcp:56767` i `adb reverse tcp:8080 tcp:8080`, a potem `http://localhost:56767`;
- HTTPS w Vite przez `@vitejs/plugin-basic-ssl`;
- w natywnym WebView przyznać uprawnienia w `onPermissionRequest`.
