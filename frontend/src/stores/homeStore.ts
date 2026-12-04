import { defineStore } from "pinia"
import { ref, computed } from "vue"

export type DeviceType = "light" | "thermostat" | "lock" | "tv"
export type VoiceState = "idle" | "listening" | "processing"

export interface SmartDevice {
  id: string
  name: string
  room: string
  type: DeviceType
  isOn: boolean
  value?: number
}

export interface DailyTask {
  id: string
  title: string
  owner: string
  done: boolean
}

export interface HomeScene {
  id: string
  label: string
  hint: string
}

export const useHomeStore = defineStore("home", () => {
  const presenceMode = ref<"ambient" | "dashboard">("dashboard")
  const activeProfile = ref("Wszyscy")
  const profiles = ["Wszyscy", "Michał", "Ania", "Gość"]

  const dockBattery = ref(78)
  const chargeLimitEnabled = ref(true)
  const wsConnected = ref(false)

  const weatherSummary = ref({
    condition: "Częściowe zachmurzenie",
    outdoorTemp: 4,
    indoorTemp: 22,
    outdoorHumidity: 68,
    indoorHumidity: 46,
  })

  const dailyTasks = ref<DailyTask[]>([
    { id: "t1", title: "Wynieść odpady bio", owner: "Wszyscy", done: true },
    { id: "t2", title: "Odebrać paczkę z paczkomatu", owner: "Michał", done: false },
    { id: "t3", title: "Kupić mleko i kawę ziarnistą", owner: "Ania", done: false },
    { id: "t4", title: "Podlać rośliny w salonie", owner: "Wszyscy", done: false },
  ])

  const completedTasksCount = computed(() => dailyTasks.value.filter((t) => t.done).length)
  const pendingTasksCount = computed(() => dailyTasks.value.filter((t) => !t.done).length)

  const activeScene = ref<string>("relaks")
  const scenes: HomeScene[] = [
    { id: "poranek", label: "Poranek", hint: "Rolety w górę · 22°C" },
    { id: "kino", label: "Kino", hint: "Światła 15% · TV" },
    { id: "relaks", label: "Relaks", hint: "Ciepłe światło · 22°C" },
    { id: "noc", label: "Dobranoc", hint: "Zamek · Światła OFF" },
  ]

  const devices = ref<SmartDevice[]>([
    { id: "l1", name: "Lampa główna", room: "Salon", type: "light", isOn: true, value: 75 },
    { id: "l2", name: "Taśma LED", room: "Salon", type: "light", isOn: true, value: 40 },
    { id: "t1", name: "Termostat główny", room: "Salon", type: "thermostat", isOn: true, value: 22 },
    { id: "tv1", name: "Telewizor OLED", room: "Salon", type: "tv", isOn: false },
    { id: "l3", name: "Oświetlenie blatu", room: "Kuchnia", type: "light", isOn: false, value: 60 },
    { id: "d1", name: "Zamek wejściowy", room: "Przedpokój", type: "lock", isOn: true },
  ])

  const rooms = computed(() => ["Wszystkie", ...new Set(devices.value.map((d) => d.room))])

  const wakeWordEnabled = ref(true)
  const voiceState = ref<VoiceState>("idle")
  const lastVoiceIntent = ref<string>("Powiedz „Hej Dom” lub przytrzymaj przycisk")

  function toggleTask(id: string) {
    const task = dailyTasks.value.find((t) => t.id === id)
    if (task) task.done = !task.done
  }

  function toggleDevice(id: string, nextState?: boolean) {
    const dev = devices.value.find((d) => d.id === id)
    if (!dev) return
    dev.isOn = nextState !== undefined ? nextState : !dev.isOn
  }

  function setDeviceValue(id: string, val: number) {
    const dev = devices.value.find((d) => d.id === id)
    if (!dev) return
    dev.value = val
  }

  return {
    presenceMode,
    activeProfile,
    profiles,
    dockBattery,
    chargeLimitEnabled,
    wsConnected,
    weatherSummary,
    dailyTasks,
    completedTasksCount,
    pendingTasksCount,
    activeScene,
    scenes,
    devices,
    rooms,
    wakeWordEnabled,
    voiceState,
    lastVoiceIntent,
    toggleTask,
    toggleDevice,
    setDeviceValue,
  }
})
