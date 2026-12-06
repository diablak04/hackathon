import { argbFromHex, hexFromArgb, themeFromSourceColor } from "@material/material-color-utilities"

export type ThemeMode = "dark" | "light" | "amoled"

export const MATERIAL_SEEDS = [
  { id: "forest", label: "Ciemna zieleń", hex: "#4C8C4A" },
  { id: "cobalt", label: "Kobalt", hex: "#3B82F6" },
  { id: "coral", label: "Koral", hex: "#E05A47" },
  { id: "lavender", label: "Lawenda", hex: "#6750A4" },
] as const

export function applyMaterialYouTheme(sourceHex: string, mode: ThemeMode = "dark") {
  if (typeof document === "undefined") return
  const theme = themeFromSourceColor(argbFromHex(sourceHex))
  const p = theme.palettes.primary
  const s = theme.palettes.secondary
  const t = theme.palettes.tertiary
  const n = theme.palettes.neutral
  const nv = theme.palettes.neutralVariant

  const isLight = mode === "light"
  const isAmoled = mode === "amoled"

  const surface = isAmoled ? "#000000" : hexFromArgb(n.tone(isLight ? 98 : 8))
  const surfaceLow = isAmoled ? "#060706" : hexFromArgb(n.tone(isLight ? 95 : 11))
  const surfaceContainer = isAmoled ? "#0E100E" : hexFromArgb(n.tone(isLight ? 92 : 15))
  const surfaceHigh = isAmoled ? "#181B18" : hexFromArgb(n.tone(isLight ? 88 : 21))
  const surfaceHighest = isAmoled ? "#222622" : hexFromArgb(n.tone(isLight ? 84 : 26))

  const onSurface = hexFromArgb(n.tone(isLight ? 10 : 95))
  const onSurfaceVariant = hexFromArgb(nv.tone(isLight ? 30 : 80))
  const outline = hexFromArgb(n.tone(isLight ? 45 : 58))
  const outlineVariant = hexFromArgb(nv.tone(isLight ? 75 : 34))

  const primary = hexFromArgb(p.tone(isLight ? 38 : 80))
  const onPrimary = hexFromArgb(p.tone(isLight ? 100 : 18))
  const primaryContainer = hexFromArgb(p.tone(isLight ? 90 : 30))
  const onPrimaryContainer = hexFromArgb(p.tone(isLight ? 10 : 92))

  const secondaryContainer = hexFromArgb(s.tone(isLight ? 90 : 30))
  const onSecondaryContainer = hexFromArgb(s.tone(isLight ? 10 : 92))

  const tertiaryContainer = hexFromArgb(t.tone(isLight ? 90 : 30))
  const onTertiaryContainer = hexFromArgb(t.tone(isLight ? 10 : 92))

  const vars: Record<string, string> = {
    "--md-surface": surface,
    "--md-surface-low": surfaceLow,
    "--md-surface-container": surfaceContainer,
    "--md-surface-high": surfaceHigh,
    "--md-surface-highest": surfaceHighest,
    "--md-on-surface": onSurface,
    "--md-on-surface-variant": onSurfaceVariant,
    "--md-outline": outline,
    "--md-outline-variant": outlineVariant,

    "--md-primary": primary,
    "--md-on-primary": onPrimary,
    "--md-primary-container": primaryContainer,
    "--md-on-primary-container": onPrimaryContainer,

    "--md-secondary-container": secondaryContainer,
    "--md-on-secondary-container": onSecondaryContainer,

    "--md-tertiary-container": tertiaryContainer,
    "--md-on-tertiary-container": onTertiaryContainer,

    "--background": surface,
    "--foreground": onSurface,
    "--muted": surfaceHigh,
    "--muted-foreground": onSurfaceVariant,
    "--border": outlineVariant,
    "--primary": primary,
    "--primary-foreground": onPrimary,
    "--secondary": secondaryContainer,
    "--secondary-foreground": onSecondaryContainer,
  }

  const root = document.documentElement
  for (const [k, v] of Object.entries(vars)) {
    root.style.setProperty(k, v)
  }
}
