import { defineStore } from "pinia"
import { ref } from "vue"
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

export const useDevicesStore = defineStore("devices", () => {
  const devices = ref<HubDevice[]>([])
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
        if (e.type === "DEVICES_SYNC" && Array.isArray(e.payload)) devices.value = e.payload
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

  return { devices, online, connect, toggle }
})
