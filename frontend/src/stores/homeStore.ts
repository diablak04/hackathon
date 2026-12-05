import { defineStore } from "pinia"
import { ref, computed, watch } from "vue"
import { applyMaterialYouTheme } from "@/lib/materialYou"
import { androidBridge, type AndroidSystemState } from "@/services/androidBridge"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { useDevicesStore } from "@/stores/devicesStore"

export type VoiceState = "idle" | "listening" | "processing"
export type ScreenMode = "active" | "screensaver" | "locked"
export type NavSection = "home" | "music" | "tv" | "climate" | "tasks" | "apps" | "settings"

export interface QuickControl {
  id: string
  label: string
  isOn: boolean
}

export interface FanScene {
  id: string
  title: string
  subtitle: string
  roleClass: string
}

export const useHomeStore = defineStore("home", () => {
  const isAmbient = ref(false)
  const screenMode = ref<ScreenMode>("active")
  const caffeineEnabled = ref(false)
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

  const mockWeather = {
    condition: "Lekkie zachmurzenie",
    outdoorTemp: 5,
    indoorTemp: 22,
    humidity: 46,
  }
  // W domu: prawdziwy czujnik (ESP32), gdy wysyla odczyty; inaczej wartosci przykladowe.
  const devicesStore = useDevicesStore()
  const weather = computed(() => {
    const s = devicesStore.indoor
    return {
      ...mockWeather,
      indoorTemp: s?.temperature != null ? s.temperature.toFixed(1).replace(".", ",") : mockWeather.indoorTemp,
      humidity: s?.humidity != null ? Math.round(s.humidity) : mockWeather.humidity,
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

  const fanScenes = ref<FanScene[]>([
    { id: "s1", title: "Spokojny dzień", subtitle: "Naturalne światło · 22°C", roleClass: "bg-[var(--md-primary)] text-[var(--md-on-primary)]" },
    { id: "s2", title: "Wieczorne kino", subtitle: "Przygaszone LED · Audio", roleClass: "bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]" },
    { id: "s3", title: "Fokus w domu", subtitle: "Chłodna barwa · Cisza", roleClass: "bg-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]" },
  ])
  const activeFanIndex = ref(0)

  const voiceState = ref<VoiceState>("idle")
  const voiceHint = ref("Przytrzymaj lub powiedz „Hej Dom”")

  
  
  function toggleCaffeine() {
    caffeineEnabled.value = !caffeineEnabled.value
  }

  function enterScreensaver() {
    screenMode.value = "screensaver"
    isAmbient.value = true
    androidBridge.setBrightness(50)
  }

  /** Wyjscie z wygaszacza: blokada to Face ID (nakladka LockScreen) - odblokowuje twarz albo PIN domownika. */
  function openLockScreen() {
    screenMode.value = "active"
    isAmbient.value = false
    androidBridge.setBrightness(-1)
  }

  /** Zgodnosc z ekranem blokady Kazia - prawdziwe odblokowanie robi Face ID. */
  function unlockWithPin(_pin: string): boolean {
    openLockScreen()
    return !faceId.locked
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

  function cycleFanScene() {
    activeFanIndex.value = (activeFanIndex.value + 1) % fanScenes.value.length
  }

  applyMaterialYouTheme(activeSeedHex.value)
  watch(() => activeProfile.value.seed, (seed) => setThemeSeed(seed))

  return {
    isAmbient,
    screenMode,
    caffeineEnabled,
    toggleCaffeine,
    enterScreensaver,
    openLockScreen,
    unlockWithPin,
    activeNav,
    systemState,
    refreshSystemState,
    activeProfile,
    activeSeedHex,
    weather,
    quickControls,
    activeControlsCount,
    fanScenes,
    activeFanIndex,
    voiceState,
    voiceHint,
    setThemeSeed,
    cycleProfile,
    toggleQuickControl,
    cycleFanScene,
  }
})
