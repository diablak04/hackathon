import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { deviceApi } from "@/ai/deviceApi"

export type DeviceType = "light" | "thermostat" | "lock" | "tv"

export interface SmartDevice {
  id: string
  name: string
  room: string
  type: DeviceType
  isOn: boolean
  value?: number // jasnosc % lub temperatura C
}

export const useHomeStore = defineStore("home", () => {
  const presenceMode = ref<"ambient" | "dashboard">("dashboard")
  const activeUser = ref("Michal")
  const dockBattery = ref(78)
  const chargeLimitEnabled = ref(true)
  const wsConnected = ref(false)

  const aiSuggestion = ref<string | null>(
    "Wykryto otwarte okno w kuchni przy włączonym ogrzewaniu (23°C). Wyłączyć termostat?"
  )

  const devices = ref<SmartDevice[]>([
    { id: "l1", name: "Lampa główna", room: "Salon", type: "light", isOn: true, value: 75 },
    { id: "l2", name: "Taśma LED TV", room: "Salon", type: "light", isOn: true, value: 40 },
    { id: "tv1", name: "Telewizor OLED", room: "Salon", type: "tv", isOn: false },
    { id: "t1", name: "Termostat", room: "Salon", type: "thermostat", isOn: true, value: 22 },
    { id: "l3", name: "Lampka nocna", room: "Sypialnia", type: "light", isOn: false, value: 30 },
    { id: "t2", name: "Termostat", room: "Sypialnia", type: "thermostat", isOn: true, value: 20 },
    { id: "d1", name: "Zamek główny", room: "Przedpokój", type: "lock", isOn: true },
  ])

  const rooms = computed(() => ["Wszystkie", ...new Set(devices.value.map((d) => d.room))])

  function toggleDevice(id: string, nextState?: boolean) {
    const dev = devices.value.find((d) => d.id === id)
    if (!dev) return
    dev.isOn = nextState !== undefined ? nextState : !dev.isOn
    // backend potwierdzi zmiane przez WebSocket (DEVICE_STATE)
    if (wsConnected.value) deviceApi.set(id, { isOn: dev.isOn })
  }

  function setDeviceValue(id: string, val: number) {
    const dev = devices.value.find((d) => d.id === id)
    if (!dev) return
    dev.value = val
    if (wsConnected.value) deviceApi.set(id, { value: val })
  }

  function dismissAiSuggestion() {
    aiSuggestion.value = null
  }

  return {
    presenceMode,
    activeUser,
    dockBattery,
    chargeLimitEnabled,
    wsConnected,
    aiSuggestion,
    devices,
    rooms,
    toggleDevice,
    setDeviceValue,
    dismissAiSuggestion,
  }
})
