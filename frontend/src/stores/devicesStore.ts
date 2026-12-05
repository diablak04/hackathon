import { defineStore } from "pinia"
import { computed, ref } from "vue"
import { getBackendWsUrl } from "@/lib/api"
import { registerSocket, reportDenial } from "@/lib/hubSession"

/**
 * Prawdziwe urzadzenia domu z backendu (DEVICES_SYNC / DEVICE_UPDATED po WebSockecie).
 * Zmiany robione przez AI, automatyzacje i przyciski widac tu od razu.
 */
export interface HubDevice {
  id: string
  name: string
  room: string
  type: string
  isOn: boolean
  value: number | null
}

/** Odczyt prawdziwego czujnika (ESP32): SENSORS_SYNC / SENSORS_UPDATED. */
export interface SensorReading {
  sensorId: string
  room: string
  temperature: number | null
  humidity: number | null
  at: string
}

/** Odczyt starszy niz 5 min = czujnik offline (tak samo liczy backend). */
const STALE_MS = 5 * 60_000

export const useDevicesStore = defineStore("devices", () => {
  const devices = ref<HubDevice[]>([])
  const sensors = ref<SensorReading[]>([])
  const now = ref(Date.now())
  if (typeof window !== "undefined") setInterval(() => (now.value = Date.now()), 30_000)

  /** Najswiezszy aktualny odczyt temperatury (najpierw z pokoju tabletu). */
  const indoor = computed(() => {
    const fresh = sensors.value.filter((s) => s.temperature != null && now.value - Date.parse(s.at) < STALE_MS)
    const sorted = [...fresh].sort((a, b) => Date.parse(b.at) - Date.parse(a.at))
    return sorted.find((s) => s.room.toLowerCase() === "salon") ?? sorted[0] ?? null
  })
  const online = ref(false)
  let ws: WebSocket | null = null
  let retry: ReturnType<typeof setTimeout> | undefined

  function connect() {
    if (typeof window === "undefined" || ws) return
    ws = new WebSocket(getBackendWsUrl())
    ws.onopen = () => {
      online.value = true
      registerSocket(ws!)
    }
    ws.onmessage = (msg) => {
      try {
        const e = JSON.parse(msg.data)
        if ((e.type === "SENSORS_SYNC" || e.type === "SENSORS_UPDATED") && Array.isArray(e.payload)) {
          sensors.value = e.payload
          now.value = Date.now()
        } else if (e.type === "DEVICES_SYNC" && Array.isArray(e.payload)) devices.value = e.payload
        else if (e.type === "DEVICE_UPDATED" && e.payload?.id) {
          const i = devices.value.findIndex((d) => d.id === e.payload.id)
          if (i >= 0) devices.value[i] = e.payload
          else devices.value.push(e.payload)
        } else if (e.type === "ERROR" && e.text) reportDenial(e.text)
      } catch {
        // inne ramki
      }
    }
    ws.onclose = () => {
      ws = null
      online.value = false
      clearTimeout(retry)
      retry = setTimeout(connect, 3000)
    }
  }

  function toggle(id: string) {
    const d = devices.value.find((x) => x.id === id)
    if (!d || !ws || ws.readyState !== WebSocket.OPEN) return
    ws.send(JSON.stringify({ type: "TOGGLE_DEVICE", deviceId: id, isOn: !d.isOn }))
  }

  return { devices, sensors, indoor, online, connect, toggle }
})
