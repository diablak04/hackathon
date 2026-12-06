export type RootStatus = "idle" | "checking" | "granted" | "denied"

export interface AndroidSystemState {
  onboardingDone: boolean
  hasRoot: boolean
  rootStatus: RootStatus
  cameraGranted: boolean
  micGranted: boolean
  notificationsGranted: boolean
  isDefaultLauncher: boolean
}

/**
 * Aplikacja w launcherze. Kontrakt z natywna czescia (Kotlin, PackageManager):
 *   AndroidRoot.getInstalledAppsJson(): string  -> JSON [{ packageName, label, icon?, category? }]
 *       icon     = "data:image/png;base64,..." (ikona 96-128 px; opcjonalnie)
 *       category = "media" | "social" | "tools" | "games" | "other" (z ApplicationInfo.category)
 *   AndroidRoot.launchApp(packageName): boolean -> startActivity(getLaunchIntentForPackage(pkg))
 *   zdarzenie window "android-packages-changed" po instalacji / odinstalowaniu (ACTION_PACKAGE_*)
 */
export interface LauncherApp {
  packageName: string
  label: string
  icon?: string
  category?: "media" | "social" | "tools" | "games" | "other"
}

export interface VoiceTelemetryEvent {
  active: boolean
  mode: "hold" | "auto" | "idle"
  level: number
  reason?: string
}

declare global {
  interface Window {
    AndroidRoot?: {
      getSystemStateJson: () => string
      requestRoot: () => void
      requestAppPermissions: () => void
      requestLauncherRole: () => void
      completeOnboarding: () => void
      resetOnboarding: () => void
      setChargeLimit: (percent: number) => void
      setBrightness: (level: number) => void
      wakeScreen: () => void
      startVoiceListening: (mode: string) => void
      stopVoiceListening: () => void
      playRadio: (url: string) => void
      stopRadio: () => void
      setRadioVolume: (percent: number) => void
      getInstalledAppsJson?: () => string
      keepScreenOn?: (enabled: boolean) => void
      launchApp?: (packageName: string) => boolean
    }
  }
}

const MOCK_KEY = "homedock_mock_system_state"

const DEFAULT_MOCK_STATE: AndroidSystemState = {
  onboardingDone: false,
  hasRoot: false,
  rootStatus: "idle",
  cameraGranted: false,
  micGranted: false,
  notificationsGranted: false,
  isDefaultLauncher: false,
}

function loadMockState(): AndroidSystemState {
  if (typeof localStorage !== "undefined") {
    try {
      const raw = localStorage.getItem(MOCK_KEY)
      if (raw) {
        const parsed = JSON.parse(raw)
        if (parsed && typeof parsed === "object") {
          return { ...DEFAULT_MOCK_STATE, ...parsed }
        }
      }
    } catch {}
  }
  return { ...DEFAULT_MOCK_STATE }
}

function saveAndEmitMock(next: AndroidSystemState) {
  if (typeof localStorage !== "undefined") {
    localStorage.setItem(MOCK_KEY, JSON.stringify(next))
  }
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent("android-state-updated", { detail: next }))
  }
}

export const androidBridge = {
  isNative(): boolean {
    return typeof window !== "undefined" && Boolean(window.AndroidRoot)
  },
  getSystemState(): AndroidSystemState {
    if (window.AndroidRoot?.getSystemStateJson) {
      try {
        return JSON.parse(window.AndroidRoot.getSystemStateJson())
      } catch {}
    }
    return loadMockState()
  },
  requestRoot() {
    if (window.AndroidRoot?.requestRoot) {
      window.AndroidRoot.requestRoot()
    } else {
      const s = loadMockState()
      s.hasRoot = true
      s.rootStatus = "granted"
      saveAndEmitMock(s)
    }
  },
  requestAppPermissions() {
    if (window.AndroidRoot?.requestAppPermissions) {
      window.AndroidRoot.requestAppPermissions()
    } else {
      const s = loadMockState()
      s.cameraGranted = true
      s.micGranted = true
      s.notificationsGranted = true
      saveAndEmitMock(s)
    }
  },
  requestLauncherRole() {
    if (window.AndroidRoot?.requestLauncherRole) {
      window.AndroidRoot.requestLauncherRole()
    } else {
      const s = loadMockState()
      s.isDefaultLauncher = true
      saveAndEmitMock(s)
    }
  },
  completeOnboarding() {
    if (window.AndroidRoot?.completeOnboarding) {
      window.AndroidRoot.completeOnboarding()
    } else {
      const s = loadMockState()
      s.onboardingDone = true
      saveAndEmitMock(s)
    }
  },
  resetOnboarding() {
    if (window.AndroidRoot?.resetOnboarding) {
      window.AndroidRoot.resetOnboarding()
    } else {
      const s = loadMockState()
      s.onboardingDone = false
      saveAndEmitMock(s)
    }
  },
  onStateUpdated(cb: (state: AndroidSystemState) => void): () => void {
    const handler = (ev: Event) => {
      const custom = ev as CustomEvent<AndroidSystemState>
      if (custom.detail) cb(custom.detail)
    }
    window.addEventListener("android-state-updated", handler)
    return () => window.removeEventListener("android-state-updated", handler)
  },
  startVoiceListening(mode: "hold" | "auto") {
    if (window.AndroidRoot?.startVoiceListening) {
      window.AndroidRoot.startVoiceListening(mode)
    }
  },
  stopVoiceListening() {
    if (window.AndroidRoot?.stopVoiceListening) {
      window.AndroidRoot.stopVoiceListening()
    }
  },
  onVoiceEvent(cb: (ev: VoiceTelemetryEvent) => void): () => void {
    const handler = (ev: Event) => {
      const custom = ev as CustomEvent<VoiceTelemetryEvent>
      if (custom.detail) cb(custom.detail)
    }
    window.addEventListener("android-voice-event", handler)
    return () => window.removeEventListener("android-voice-event", handler)
  },
  setChargeLimit(percent: number) {
    if (window.AndroidRoot) window.AndroidRoot.setChargeLimit(percent)
  },
  setBrightness(level: number) {
    if (window.AndroidRoot) window.AndroidRoot.setBrightness(level)
  },
  wakeScreen() {
    if (window.AndroidRoot) window.AndroidRoot.wakeScreen()
  },
  playRadio(url: string) {
    if (window.AndroidRoot?.playRadio) window.AndroidRoot.playRadio(url)
  },
  stopRadio() {
    if (window.AndroidRoot?.stopRadio) window.AndroidRoot.stopRadio()
  },
  setRadioVolume(percent: number) {
    if (window.AndroidRoot?.setRadioVolume) window.AndroidRoot.setRadioVolume(percent)
  },
  /** Kofeina na tablecie: FLAG_KEEP_SCREEN_ON (Android nie wygasi ekranu sam). */
  keepScreenOn(enabled: boolean) {
    window.AndroidRoot?.keepScreenOn?.(enabled)
  },
  /** Zainstalowane aplikacje (na tablecie z PackageManagera; w przegladarce - podglad przykladowych). */
  listApps(): LauncherApp[] {
    if (window.AndroidRoot?.getInstalledAppsJson) {
      try {
        const list = JSON.parse(window.AndroidRoot.getInstalledAppsJson()) as LauncherApp[]
        return Array.isArray(list) ? list.filter((a) => a && a.packageName && a.label) : []
      } catch {
        return []
      }
    }
    return PREVIEW_APPS
  },
  canLaunchApps(): boolean {
    return Boolean(window.AndroidRoot?.launchApp)
  },
  launchApp(packageName: string): boolean {
    if (window.AndroidRoot?.launchApp) return window.AndroidRoot.launchApp(packageName) !== false
    return false
  },
  onPackagesChanged(cb: () => void): () => void {
    window.addEventListener("android-packages-changed", cb)
    return () => window.removeEventListener("android-packages-changed", cb)
  },
}

/** Podglad w przegladarce (bez tabletu) - zeby bylo widac uklad; na Androidzie nieuzywane. */
const PREVIEW_APPS: LauncherApp[] = [
  ["YouTube", "media"], ["Spotify", "media"], ["Netflix", "media"], ["Galeria", "media"], ["Podcasty", "media"],
  ["WhatsApp", "social"], ["Messenger", "social"], ["Telegram", "social"], ["Discord", "social"],
  ["Chrome", "tools"], ["Kalendarz", "tools"], ["Kalkulator", "tools"], ["Zegar", "tools"], ["Mapy", "tools"],
  ["Pliki", "tools"], ["Notatki", "tools"], ["Pogoda", "tools"], ["Ustawienia", "other"], ["Kamera", "other"],
  ["Sklep Play", "other"], ["Szachy", "games"], ["Sudoku", "games"],
].map(([label, category]) => ({
  packageName: "preview." + label!.toLowerCase().replace(/\s+/g, ""),
  label: label!,
  category: category as LauncherApp["category"],
}))
