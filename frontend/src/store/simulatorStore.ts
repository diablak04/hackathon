import { defineStore } from "pinia"
import { ref } from "vue"
import { mockServerClient, mockFaceService, mockMediaService } from "@/services/mocks"
import type { ServerStatus } from "@/services/contracts"
import type { ThemeMode } from "@/design-system/tokens"
import { applyMaterialYouTheme } from "@/lib/materialYou"

export interface AppNotification {
  id: string
  title: string
  body: string
  time: string
  priority: "normal" | "critical"
  read: boolean
}

export const useSimulatorStore = defineStore("simulator", () => {
  const themeMode = ref<ThemeMode>("dark")
  const seedHex = ref("#4C8C4A")
  const railLabelsEnabled = ref(true)
  const serverStatus = ref<ServerStatus>(mockServerClient.getStatus())
  const recognizedPerson = ref<string>("Wszyscy")
  const notifications = ref<AppNotification[]>([
    {
      id: "n1",
      title: "Ania (Messenger)",
      body: "Będę za 15 min, włączcie światło w salonie.",
      time: "Teraz",
      priority: "normal",
      read: false,
    },
  ])
  const lastDoorEvent = ref<string | null>(null)

  mockServerClient.onStatusChange((s) => {
    serverStatus.value = s
  })
  mockFaceService.onRecognized((ev) => {
    recognizedPerson.value = ev.profileId
  })
  mockFaceService.onUnknownFace(() => {
    recognizedPerson.value = "Gość"
  })
  mockFaceService.onFaceLost(() => {
    recognizedPerson.value = "Wszyscy"
  })

  function setTheme(mode: ThemeMode, hex: string = seedHex.value) {
    themeMode.value = mode
    seedHex.value = hex
    applyMaterialYouTheme(hex, mode)
  }

  function forceServer(state: ServerStatus["status"]) {
    mockServerClient.setMockStatus(state, state === "online" ? 14 : state === "connecting" ? 320 : 0)
  }

  function pushTestNotification(title: string, body: string, priority: "normal" | "critical" = "normal") {
    notifications.value = [
      {
        id: "n-" + Date.now(),
        title,
        body,
        time: new Date().toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" }),
        priority,
        read: false,
      },
      ...notifications.value,
    ]
  }

  function markAllNotificationsRead() {
    notifications.value = notifications.value.map((n) => ({ ...n, read: true }))
  }

  function triggerDoorEvent() {
    lastDoorEvent.value = "Otwarto drzwi wejściowe · " + new Date().toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
    pushTestNotification("Czujnik drzwi", "Wykryto otwarcie drzwi wejściowych", "critical")
  }

  function toggleMockMedia() {
    const st = mockMediaService.getState()
    if (st.playing) mockMediaService.pause()
    else mockMediaService.play()
  }

  applyMaterialYouTheme(seedHex.value, themeMode.value)

  return {
    themeMode,
    seedHex,
    railLabelsEnabled,
    serverStatus,
    recognizedPerson,
    notifications,
    lastDoorEvent,
    setTheme,
    forceServer,
    pushTestNotification,
    markAllNotificationsRead,
    triggerDoorEvent,
    toggleMockMedia,
  }
})
