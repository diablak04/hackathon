/**
 * Adres backendu.
 * - Dev (Vite na :56767): backend na :8080 tego samego hosta.
 * - Serwer: front serwuje sam backend (HTTPS przez tailscale serve) -> ten sam adres co strona.
 * - VITE_BACKEND_URL w .env frontu nadpisuje oba przypadki.
 */
const DEV_PORT = "56767"
/** Ten sam klucz, w ktorym kreator pierwszego uruchomienia (services/apiClient) zapisuje adres serwera. */
const SERVER_KEY = "homedock.serverUrl"

/** Adres serwera wpisany w kreatorze albo na ekranie blokady (aplikacja z wydania nie zna adresu Twojego huba). */
export function getSavedServer(): string | null {
  try {
    const saved = localStorage.getItem(SERVER_KEY)?.trim().replace(/\/+$/, "")
    return saved ? (/^https?:\/\//i.test(saved) ? saved : `http://${saved}`) : null
  } catch {
    return null
  }
}

/** Zapisuje adres serwera ("192.168.1.20:8080" albo pelny URL) i przeladowuje aplikacje. */
export function setSavedServer(address: string) {
  let url = address.trim().replace(/\/$/, "")
  if (!/^https?:\/\//.test(url)) url = `http://${url}`
  if (!/:\d+$/.test(url.replace(/^https?:\/\//, ""))) url = `${url}:8080`
  localStorage.setItem(SERVER_KEY, url)
  window.location.reload()
}

export function getBackendHttpUrl(): string {
  const saved = getSavedServer()
  if (saved) return saved
  const override = import.meta.env.VITE_BACKEND_URL as string | undefined
  if (override) return override.replace(/\/$/, "")
  if (typeof window === "undefined") return "http://localhost:8080"
  if (window.location.port === DEV_PORT) return `http://${window.location.hostname}:8080`
  return window.location.origin
}

export function getBackendWsUrl(): string {
  return getBackendHttpUrl().replace(/^http/, "ws") + "/ws/hub"
}
