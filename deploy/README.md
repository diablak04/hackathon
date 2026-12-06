# Hub na serwerze domowym

Wszystko w `~/hub` na serwerze (ten sam, na którym jest Ollama z Qwen):

| Plik | Co to |
|---|---|
| `app.jar` | backend (Spring Boot) – serwuje też front z `front/` |
| `front/` | zbudowany front (`bun run build` → `dist`) |
| `data/smarthub.mv.db` | baza H2: domownicy, twarze, PIN, automatyzacje |
| `.env` | klucze (Groq STT, SENSOR_KEY), `OLLAMA_BASE_URL=http://localhost:11434`, `FRONTEND_DIR`, `hub.tts.python` |
| `tts-venv/` | Python z `edge-tts` (głos Zofii) |

Usługa: `systemctl --user {status|restart|stop} hub`, logi: `journalctl --user -u hub -f`.
Startuje sama po restarcie serwera (`loginctl enable-linger`).

## Wgranie zmian (z laptopa)
```bash
deploy/deploy-server.sh          # sam backend
deploy/deploy-server.sh --front  # backend + front
```
Baza i `.env` na serwerze zostają nietknięte.

## Adresy
- przez Tailscale: `http://<ip-tailscale-serwera>:8080` (kamera/mikrofon w przeglądarce wymagają HTTPS – patrz niżej)
- HTTPS: po włączeniu „HTTPS Certificates” w panelu Tailscale: `tailscale serve --bg 8080`
- aplikacja Capacitor: `VITE_BACKEND_URL=<adres serwera>` przy buildzie; przy adresie `http` w `capacitor.config`
  `server.cleartext: true` i `android.allowMixedContent: true`
