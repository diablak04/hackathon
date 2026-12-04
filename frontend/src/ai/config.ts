// Adres backendu (Spring Boot). Nadpisz w frontend/.env.local:  VITE_BACKEND_URL=http://192.168.x.x:8080
export const BACKEND_URL: string =
  (import.meta.env.VITE_BACKEND_URL as string | undefined) ?? `${location.protocol}//${location.hostname}:8080`

export const WS_URL = BACKEND_URL.replace(/^http/, "ws") + "/ws/hub"

/** Modele rozpoznawania twarzy. Domyslnie CDN; offline: skopiuj modele do public/models i ustaw VITE_FACE_MODELS=/models/ */
export const FACE_MODELS_URL: string =
  (import.meta.env.VITE_FACE_MODELS as string | undefined) ??
  "https://cdn.jsdelivr.net/npm/@vladmandic/human@3.3.6/models/"
