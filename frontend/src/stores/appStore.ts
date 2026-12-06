import { defineStore } from "pinia"
import { ref, computed } from "vue"
import {
  checkServerHealth,
  getSavedServerUrl,
  saveServerUrl,
} from "@/services/apiClient"
import { hubSocket } from "@/services/hubSocket"
import { androidBridge, type RootDetectionResult } from "@/services/androidBridge"

export type NavSection = "home" | "music" | "tv" | "climate" | "tasks"

const STORAGE_ONBOARDING_DONE_KEY = "homedock.onboardingDone"

export const useAppStore = defineStore("app", () => {
  const onboardingDone = ref(
    typeof window !== "undefined" &&
      window.localStorage.getItem(STORAGE_ONBOARDING_DONE_KEY) === "true"
  )
  const onboardingStep = ref(0)
  const settingsOpen = ref(false)

  const activeNav = ref<NavSection>("home")
  const isAmbient = ref(false)

  const serverUrl = ref(getSavedServerUrl())
  const checkingServer = ref(false)
  const serverReachable = ref<boolean | null>(null)

  const rootEnabled = ref(androidBridge.isRootEnabled())
  const rootInfo = ref<RootDetectionResult>(androidBridge.detectRoot())

  const isServerConnected = computed(
    () => hubSocket.status.value === "connected" || serverReachable.value === true
  )

  function setAmbient(value: boolean) {
    isAmbient.value = value
    androidBridge.setBrightness(value ? 15 : 85)
  }

  function toggleAmbient() {
    setAmbient(!isAmbient.value)
  }

  function detectRoot() {
    rootInfo.value = androidBridge.detectRoot()
    rootEnabled.value = androidBridge.isRootEnabled()
    return rootInfo.value
  }

  function grantRootAccess() {
    const result = androidBridge.requestRootAccess()
    rootInfo.value = result
    rootEnabled.value = androidBridge.isRootEnabled()
    return result
  }

  function disableRootAccess() {
    androidBridge.setRootEnabled(false)
    rootEnabled.value = false
    rootInfo.value = androidBridge.detectRoot()
  }

  async function verifyServer(customUrl?: string): Promise<boolean> {
    checkingServer.value = true
    try {
      const targetUrl = customUrl !== undefined ? saveServerUrl(customUrl) : serverUrl.value
      serverUrl.value = targetUrl
      const ok = await checkServerHealth(targetUrl)
      serverReachable.value = ok
      return ok
    } finally {
      checkingServer.value = false
    }
  }

  function updateServerUrl(nextUrl: string) {
    serverUrl.value = saveServerUrl(nextUrl)
    hubSocket.reconnect()
  }

  function completeOnboarding() {
    onboardingDone.value = true
    onboardingStep.value = 0
    if (typeof window !== "undefined") {
      window.localStorage.setItem(STORAGE_ONBOARDING_DONE_KEY, "true")
    }
    hubSocket.connect()
  }

  function reopenOnboarding() {
    onboardingStep.value = 0
    onboardingDone.value = false
    settingsOpen.value = false
    if (typeof window !== "undefined") {
      window.localStorage.removeItem(STORAGE_ONBOARDING_DONE_KEY)
    }
  }

  function connectHub() {
    hubSocket.connect()
  }

  return {
    onboardingDone,
    onboardingStep,
    settingsOpen,
    activeNav,
    isAmbient,
    serverUrl,
    checkingServer,
    serverReachable,
    hubStatus: hubSocket.status,
    hubError: hubSocket.lastError,
    isServerConnected,
    rootEnabled,
    rootInfo,
    setAmbient,
    toggleAmbient,
    detectRoot,
    grantRootAccess,
    disableRootAccess,
    verifyServer,
    updateServerUrl,
    completeOnboarding,
    reopenOnboarding,
    connectHub,
  }
})
