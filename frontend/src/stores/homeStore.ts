import { defineStore } from "pinia"
import { ref, computed, watch } from "vue"
import { applyMaterialYouTheme } from "@/lib/materialYou"
import { androidBridge, type AndroidSystemState } from "@/services/androidBridge"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { useDevicesStore } from "@/stores/devicesStore"
import { getBackendHttpUrl } from "@/lib/api"

export type VoiceState = "idle" | "listening" | "processing"
export type ScreenMode = "active" | "screensaver" | "locked"
export type NavSection = "home" | "music" | "tv" | "climate" | "tasks" | "apps" | "settings"

export interface QuickControl {
  id: string
  label: string
  isOn: boolean
}


export const useHomeStore = defineStore("home", () => {
  const isAmbient = ref(false)
  const screenMode = ref<ScreenMode>("active")
  /** Kofeina: ekran nie gasnie i hub sie nie wylogowuje z braku aktywnosci (pamietane na tablecie). */
  const caffeineEnabled = ref(typeof localStorage !== "undefined" && localStorage.getItem("homedock.caffeine") === "1")
  const activeNav = ref<NavSection>("home")
  const systemState = ref<AndroidSystemState>(androidBridge.getSystemState())

  if (typeof window !== "undefined") {
    androidBridge.onStateUpdated((next) => {
      systemState.value = next
    })
  }

  const profiles = [
    { name: "Wszyscy", short: "W", seed: "#4C8C4A" },
    { name: "Michał", short: "M", seed: "#3B82F6" },
    { name: "Ania", short: "A", seed: "#E05A47" },
    { name: "Gość", short: "G", seed: "#64748B" },
  ]
  const activeProfileIndex = ref(0)
  const faceId = useFaceIdStore()
  /** Profil = osoba rozpoznana przez Face ID (kolor motywu z listy wg kolejnosci). */
  const activeProfile = computed(() => {
    const who = faceId.current
    if (!who) return profiles[activeProfileIndex.value] ?? profiles[0]!
    if (who.role === "GUEST") return profiles[3]!
    const seed = profiles[1 + (Math.max(0, faceId.members.findIndex((m) => m.id === who.id)) % 2)]!.seed
    return { name: who.name, short: who.name.charAt(0).toUpperCase(), seed }
  })
  const activeSeedHex = ref(profiles[0]!.seed)

  /** Na zewnatrz: /api/v1/weather (Open-Meteo przez serwer, odswiezane co 10 min). */
  const outdoor = ref<{ available: boolean; outdoorTemp: number | null; condition: string; icon: string; place: string } | null>(null)
  async function refreshWeather() {
    try {
      const res = await fetch(`${getBackendHttpUrl()}/api/v1/weather`)
      if (res.ok) outdoor.value = await res.json()
    } catch {
      // offline - zostaje ostatni odczyt
    }
  }
  if (typeof window !== "undefined") {
    void refreshWeather()
    setInterval(refreshWeather, 10 * 60_000)
  }

  // W domu: nasz czujnik (ESP32 + KY-028). Wilgotnosc tylko, gdy czujnik ja mierzy.
  const devicesStore = useDevicesStore()
  const fmt = (n: number) => n.toFixed(1).replace(".", ",").replace(",0", "")
  const weather = computed(() => {
    const s = devicesStore.indoor
    const o = outdoor.value
    return {
      condition: o?.available ? o.condition : "Brak danych o pogodzie",
      icon: o?.icon ?? "cloud",
      place: o?.place ?? "",
      outdoorTemp: o?.available && o.outdoorTemp != null ? fmt(o.outdoorTemp) : null,
      indoorTemp: s?.temperature != null ? fmt(s.temperature) : null,
      humidity: s?.humidity != null ? Math.round(s.humidity) : null,
      live: !!s,
    }
  })

  const mockControls = ref<QuickControl[]>([
    { id: "q1", label: "Salon", isOn: false },
    { id: "q2", label: "Kuchnia", isOn: false },
    { id: "q3", label: "Rolety", isOn: false },
    { id: "q4", label: "LED TV", isOn: false },
    { id: "q5", label: "Sypialnia", isOn: false },
    { id: "q6", label: "Zamek", isOn: true },
    { id: "q7", label: "Przedpokój", isOn: false },
    { id: "q8", label: "Audio", isOn: true },
    { id: "q9", label: "Klimat", isOn: true },
  ])

  /** Prawdziwe urzadzenia z backendu; makieta tylko gdy backend nie odpowiada. */
  const quickControls = computed<QuickControl[]>(() => {
    const list = devicesStore.devices
    if (!list.length) return mockControls.value
    return list.map((d) => ({
      id: d.id,
      label: list.filter((x) => x.name === d.name).length > 1 ? `${d.name} · ${d.room}` : d.name,
      isOn: d.isOn,
    }))
  })

  const activeControlsCount = computed(() => quickControls.value.filter((c) => c.isOn).length)


  const voiceState = ref<VoiceState>("idle")
  const voiceHint = ref("Przytrzymaj lub powiedz „Hey Jarvis”")

  
  
  function toggleCaffeine() {
    caffeineEnabled.value = !caffeineEnabled.value
    localStorage.setItem("homedock.caffeine", caffeineEnabled.value ? "1" : "0")
  }

  function enterScreensaver() {
    screenMode.value = "screensaver"
    isAmbient.value = true
    androidBridge.setBrightness(50)
  }

  /** Dotkniecie wygaszacza -> ekran blokady (kamera Face ID + PIN domownika). */
  function openLockScreen() {
    screenMode.value = "locked"
    isAmbient.value = false
    androidBridge.setBrightness(-1)
  }

  /** Ekran blokady potwierdzil osobe (twarz albo PIN) - wracamy do pulpitu. */
  function finishUnlock() {
    screenMode.value = "active"
    isAmbient.value = false
  }

  function refreshSystemState() {
    systemState.value = androidBridge.getSystemState()
  }

  function setThemeSeed(hex: string) {
    activeSeedHex.value = hex
    applyMaterialYouTheme(hex)
  }

  function cycleProfile() {
    activeProfileIndex.value = (activeProfileIndex.value + 1) % profiles.length
    setThemeSeed(activeProfile.value.seed)
  }

  function toggleQuickControl(id: string) {
    if (devicesStore.devices.length) return devicesStore.toggle(id)
    const item = mockControls.value.find((q) => q.id === id)
    if (item) item.isOn = !item.isOn
  }


  applyMaterialYouTheme(activeSeedHex.value)
  watch(caffeineEnabled, (on) => {
    faceId.keepAwake = on
    androidBridge.keepScreenOn(on)
  }, { immediate: true })
  watch(() => activeProfile.value.seed, (seed) => setThemeSeed(seed))

  return {
    isAmbient,
    screenMode,
    caffeineEnabled,
    toggleCaffeine,
    enterScreensaver,
    openLockScreen,
    finishUnlock,
    activeNav,
    systemState,
    refreshSystemState,
    activeProfile,
    activeSeedHex,
    weather,
    quickControls,
    activeControlsCount,
    voiceState,
    voiceHint,
    setThemeSeed,
    cycleProfile,
    toggleQuickControl,
  }
})
