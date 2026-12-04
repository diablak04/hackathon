declare global {
  interface Window {
    AndroidRoot?: {
      setChargeLimit: (percent: number) => void
      setBrightness: (level: number) => void
      wakeScreen: () => void
      startVoice: () => void
      stopVoice: () => void
    }
  }
}

export const androidBridge = {
  isNative(): boolean {
    return typeof window !== "undefined" && Boolean(window.AndroidRoot)
  },
  setChargeLimit(percent: number) {
    if (window.AndroidRoot) window.AndroidRoot.setChargeLimit(percent)
    else console.log("[MOCK ROOT] Limit ladowania baterii:", percent + "%")
  },
  setBrightness(level: number) {
    if (window.AndroidRoot) window.AndroidRoot.setBrightness(level)
    else console.log("[MOCK ROOT] Jasnosc ekranu:", level + "%")
  },
  wakeScreen() {
    if (window.AndroidRoot) window.AndroidRoot.wakeScreen()
    else console.log("[MOCK ROOT] Wybudzono ekran")
  },
  startVoice() {
    if (window.AndroidRoot) window.AndroidRoot.startVoice()
    else console.log("[MOCK VOICE] Start nagrywania glosu")
  },
}
