import { describe, it, expect } from "vitest"
import { MATERIAL_PRESETS, TOUCH_TOKENS } from "../../src/design-system/tokens"
import { applyMaterialYouTheme } from "../../src/lib/materialYou"
import { t } from "../../src/i18n"
import { mockLauncherBridge, mockServerClient } from "../../src/services/mocks"

describe("Segment 1 Foundation", () => {
  it("has 12 Material presets and valid touch minimums", () => {
    expect(MATERIAL_PRESETS.length).toBe(12)
    expect(TOUCH_TOKENS.hardMinHit).toBeGreaterThanOrEqual(48)
    expect(TOUCH_TOKENS.minHit).toBeGreaterThanOrEqual(56)
  })

  it("applies AMOLED pure black surface", () => {
    applyMaterialYouTheme("#4C8C4A", "amoled")
    expect(document.documentElement.style.getPropertyValue("--md-surface")).toBe("#000000")
  })

  it("resolves Polish i18n strings with interpolation", () => {
    expect(t("onboarding.stepIndicator", { current: 2, total: 3 })).toBe("Krok 2 z 3")
  })

  it("provides ~40 mock launcher apps and working server ping", async () => {
    const apps = await mockLauncherBridge.listApps()
    expect(apps.length).toBeGreaterThanOrEqual(40)
    const status = await mockServerClient.ping()
    expect(status.status).toBe("online")
  })
})
