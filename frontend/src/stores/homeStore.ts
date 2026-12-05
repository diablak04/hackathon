import { defineStore } from "pinia"
import { ref, computed } from "vue"

export type VoiceState = "idle" | "listening" | "processing"
export type NavSection = "home" | "music" | "tv" | "climate" | "tasks"

export interface QuickControl {
  id: string
  label: string
  isOn: boolean
}

export interface DailyTask {
  id: string
  title: string
  time: string
  owner: string
  done: boolean
}

export interface FanScene {
  id: string
  title: string
  subtitle: string
  tone: string
}

export const useHomeStore = defineStore("home", () => {
  const isAmbient = ref(false)
  const activeNav = ref<NavSection>("home")

  const profiles = [
    { name: "Wszyscy", short: "W" },
    { name: "Michał", short: "M" },
    { name: "Ania", short: "A" },
    { name: "Gość", short: "G" },
  ]
  const activeProfileIndex = ref(0)
  const activeProfile = computed(() => profiles[activeProfileIndex.value] ?? profiles[0]!)

  const weather = ref({
    condition: "Lekkie zachmurzenie",
    outdoorTemp: 5,
    indoorTemp: 22,
    humidity: 46,
  })

  // Siatka 3x3 pigułek (dolno-srodkowa karta)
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

  // Stos kart taskow na dzis (prawy srodek)
  const dailyTasks = ref<DailyTask[]>([
    { id: "t1", title: "Odebrać paczkę z paczkomatu", time: "Do 18:00", owner: "Michał", done: false },
    { id: "t2", title: "Kupić mleko i kawę ziarnistą", time: "Popołudnie", owner: "Ania", done: false },
    { id: "t3", title: "Podlać rośliny w salonie", time: "Wieczór", owner: "Wszyscy", done: false },
  ])
  const frontTaskIndex = ref(0)

  // Wachlarz 3 scen (prawy dol)
  const fanScenes = ref<FanScene[]>([
    { id: "s1", title: "Spokojny dzień", subtitle: "Naturalne światło · 22°C", tone: "bg-zinc-900 text-white" },
    { id: "s2", title: "Wieczorne kino", subtitle: "Przygaszone LED · Audio", tone: "bg-zinc-200 text-zinc-900" },
    { id: "s3", title: "Fokus w domu", subtitle: "Chłodna barwa · Cisza", tone: "bg-zinc-300 text-zinc-800" },
  ])
  const activeFanIndex = ref(0)

  // Abstrakcyjna mowa (UI)
  const voiceState = ref<VoiceState>("idle")
  const voiceHint = ref("Przytrzymaj lub powiedz „Hej Dom”")

  function cycleProfile() {
    activeProfileIndex.value = (activeProfileIndex.value + 1) % profiles.length
  }

  function toggleQuickControl(id: string) {
    const item = quickControls.value.find((q) => q.id === id)
    if (item) item.isOn = !item.isOn
  }

  function focusTask(idx: number) {
    frontTaskIndex.value = idx
  }

  function toggleTaskDone(id: string) {
    const task = dailyTasks.value.find((t) => t.id === id)
    if (!task) return
    task.done = !task.done
    if (task.done) {
      frontTaskIndex.value = (frontTaskIndex.value + 1) % dailyTasks.value.length
    }
  }

  function cycleFanScene() {
    activeFanIndex.value = (activeFanIndex.value + 1) % fanScenes.value.length
  }

  return {
    isAmbient,
    activeNav,
    activeProfile,
    weather,
    quickControls,
    activeControlsCount,
    dailyTasks,
    frontTaskIndex,
    fanScenes,
    activeFanIndex,
    voiceState,
    voiceHint,
    cycleProfile,
    toggleQuickControl,
    focusTask,
    toggleTaskDone,
    cycleFanScene,
  }
})
