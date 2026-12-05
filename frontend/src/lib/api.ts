/**
 * Adres backendu.
 * - Dev (Vite na :56767): backend na :8080 tego samego hosta.
 * - Serwer: front serwuje sam backend (HTTPS przez tailscale serve) -> ten sam adres co strona.
 * - VITE_BACKEND_URL w .env frontu nadpisuje oba przypadki.
 */
const DEV_PORT = "56767"

export function getBackendHttpUrl(): string {
  const override = import.meta.env.VITE_BACKEND_URL as string | undefined
  if (override) return override.replace(/\/$/, "")
  if (typeof window === "undefined") return "http://localhost:8080"
  if (window.location.port === DEV_PORT) return `http://${window.location.hostname}:8080`
  return window.location.origin
}

export function getBackendWsUrl(): string {
  return getBackendHttpUrl().replace(/^http/, "ws") + "/ws/hub"
}
