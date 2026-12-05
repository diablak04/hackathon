import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { applyMaterialYouTheme } from "@/lib/materialYou"

export type VoiceState = "idle" | "listening" | "processing"
export type NavSection = "home" | "music" | "tv" | "climate" | "tasks"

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
  const activeNav = ref<NavSection>("home")

  const profiles = [
    { name: "Wszyscy", short: "W", seed: "#386A20" },
    { name: "Michał", short: "M", seed: "#1A73E8" },
    { name: "Ania", short: "A", seed: "#B33B15" },
    { name: "Gość", short: "G", seed: "#535F70" },
  ]
  const activeProfileIndex = ref(0)
  const activeProfile = computed(() => profiles[activeProfileIndex.value] ?? profiles[0]!)
  const activeSeedHex = ref(profiles[0]!.seed)

  const weather = ref({
    condition: "Lekkie zachmurzenie",
    outdoorTemp: 5,
    indoorTemp: 22,
    humidity: 46,
  })

  const quickControls = ref<QuickControl[]>([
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

  const activeControlsCount = computed(() => quickControls.value.filter((c) => c.isOn).length)

  const fanScenes = ref<FanScene[]>([
    { id: "s1", title: "Spokojny dzień", subtitle: "Naturalne światło · 22°C", roleClass: "bg-[var(--md-primary)] text-[var(--md-on-primary)]" },
    { id: "s2", title: "Wieczorne kino", subtitle: "Przygaszone LED · Audio", roleClass: "bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]" },
    { id: "s3", title: "Fokus w domu", subtitle: "Chłodna barwa · Cisza", roleClass: "bg-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]" },
  ])
  const activeFanIndex = ref(0)

  const voiceState = ref<VoiceState>("idle")
  const voiceHint = ref("Przytrzymaj lub powiedz „Hej Dom”")

  function setThemeSeed(hex: string) {
    activeSeedHex.value = hex
    applyMaterialYouTheme(hex)
  }

  function cycleProfile() {
    activeProfileIndex.value = (activeProfileIndex.value + 1) % profiles.length
    setThemeSeed(activeProfile.value.seed)
  }

  function toggleQuickControl(id: string) {
    const item = quickControls.value.find((q) => q.id === id)
    if (item) item.isOn = !item.isOn
  }

  function cycleFanScene() {
    activeFanIndex.value = (activeFanIndex.value + 1) % fanScenes.value.length
  }

  // Inicjalizacja domyslnej palety Material You przy starcie
  applyMaterialYouTheme(activeSeedHex.value)

  return {
    isAmbient,
    activeNav,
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
