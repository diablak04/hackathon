import { getBackendHttpUrl } from "@/lib/api"
import { apiFetch } from "@/lib/hubSession"

const STORAGE_SERVER_URL_KEY = "homedock.serverUrl"

/** Domyslnie ten sam adres co reszta aplikacji (serwer / dev / VITE_BACKEND_URL). */
export function getDefaultServerUrl(): string {
  return getBackendHttpUrl()
}

export function getSavedServerUrl(): string {
  if (typeof window === "undefined") return getDefaultServerUrl()
  const saved = window.localStorage.getItem(STORAGE_SERVER_URL_KEY)
  return saved && saved.trim() ? normalizeServerUrl(saved) : getDefaultServerUrl()
}

export function saveServerUrl(url: string): string {
  const normalized = normalizeServerUrl(url)
  if (typeof window !== "undefined") {
    window.localStorage.setItem(STORAGE_SERVER_URL_KEY, normalized)
  }
  return normalized
}

export function normalizeServerUrl(raw: string): string {
  const trimmed = raw.trim().replace(/\/+$/, "")
  if (!trimmed) return getDefaultServerUrl()
  if (/^https?:\/\//i.test(trimmed)) return trimmed
  return `http://${trimmed}`
}

export function toWebSocketHubUrl(httpUrl: string): string {
  const normalized = normalizeServerUrl(httpUrl)
  const wsBase = normalized.replace(/^http:/i, "ws:").replace(/^https:/i, "wss:")
  return `${wsBase}/ws/hub`
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  // przez apiFetch: bilet Face ID (X-Hub-Session) i okno odmowy, jak w reszcie huba
  const res = await apiFetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
  })

  if (!res.ok) {
    throw new Error(`HTTP ${res.status}`)
  }

  const contentType = res.headers.get("content-type") ?? ""
  if (contentType.includes("application/json")) {
    return (await res.json()) as T
  }
  return undefined as T
}

export async function checkServerHealth(customUrl?: string): Promise<boolean> {
  const baseUrl = customUrl ? normalizeServerUrl(customUrl) : getSavedServerUrl()
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 3500)

  try {
    // Sprawdzamy lekki endpoint API; dowolna odpowiedz HTTP oznacza zywy serwer
    const res = await fetch(`${baseUrl}/api/v1/tasks`, {
      method: "GET",
      signal: controller.signal,
    })
    return res.ok
  } catch {
    return false
  } finally {
    clearTimeout(timer)
  }
}

export const apiClient = {
  get: <T>(path: string) => request<T>(path, { method: "GET" }),
  post: <T>(path: string, body?: unknown) =>
    request<T>(path, {
      method: "POST",
      body: body !== undefined ? JSON.stringify(body) : undefined,
    }),
  patch: <T>(path: string, body?: unknown) =>
    request<T>(path, {
      method: "PATCH",
      body: body !== undefined ? JSON.stringify(body) : undefined,
    }),
  delete: <T = void>(path: string) => request<T>(path, { method: "DELETE" }),
}
