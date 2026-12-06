import { ref } from "vue"
import { getSavedServerUrl, toWebSocketHubUrl } from "@/services/apiClient"
import { registerSocket, reportDenial } from "@/lib/hubSession"

export type HubConnectionStatus = "disconnected" | "connecting" | "connected" | "error"

export interface HubMessage<T = unknown> {
  type: string
  payload?: T
}

type MessageHandler = (msg: HubMessage) => void

const status = ref<HubConnectionStatus>("disconnected")
const lastError = ref<string | null>(null)

let ws: WebSocket | null = null
let reconnectTimer: ReturnType<typeof setTimeout> | null = null
let manualClose = false
const listeners = new Set<MessageHandler>()

function clearReconnectTimer() {
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
}

function scheduleReconnect() {
  if (manualClose || reconnectTimer || typeof window === "undefined") return
  reconnectTimer = setTimeout(() => {
    reconnectTimer = null
    connect()
  }, 4000)
}

function connect() {
  if (typeof window === "undefined") return
  if (ws && (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING)) {
    return
  }

  manualClose = false
  clearReconnectTimer()
  status.value = "connecting"
  lastError.value = null

  try {
    const url = toWebSocketHubUrl(getSavedServerUrl())
    ws = new WebSocket(url)

    const socket = ws
    ws.onopen = () => {
      registerSocket(socket) // bilet Face ID - backend wie, kto steruje
      status.value = "connected"
      lastError.value = null
    }

    ws.onmessage = (event) => {
      try {
        const parsed = JSON.parse(event.data) as HubMessage
        if (!parsed || typeof parsed.type !== "string") return
        const text = (parsed as { text?: string }).text
        if (parsed.type === "ERROR" && text) reportDenial(text)
        listeners.forEach((handler) => handler(parsed))
      } catch {
        // Ignoruj niepoprawne ramki JSON
      }
    }

    ws.onerror = () => {
      status.value = "error"
      lastError.value = "Brak połączenia z serwerem WebSocket"
    }

    ws.onclose = () => {
      ws = null
      if (!manualClose) {
        status.value = "disconnected"
        scheduleReconnect()
      }
    }
  } catch {
    ws = null
    status.value = "error"
    lastError.value = "Nieprawidłowy adres serwera WebSocket"
    scheduleReconnect()
  }
}

function disconnect() {
  manualClose = true
  clearReconnectTimer()
  if (ws) {
    ws.close()
    ws = null
  }
  status.value = "disconnected"
}

function reconnect() {
  disconnect()
  connect()
}

function subscribe(handler: MessageHandler): () => void {
  listeners.add(handler)
  return () => {
    listeners.delete(handler)
  }
}

export const hubSocket = {
  status,
  lastError,
  connect,
  disconnect,
  reconnect,
  subscribe,
}
