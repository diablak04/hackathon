import { argbFromHex, hexFromArgb, themeFromSourceColor } from "@material/material-color-utilities"

export interface MaterialSeed {
  id: string
  label: string
  hex: string
}

export const MATERIAL_SEEDS: MaterialSeed[] = [
  { id: "sage", label: "Szałwia", hex: "#386A20" },
  { id: "pixel", label: "Pixel Błękit", hex: "#1A73E8" },
  { id: "terracotta", label: "Terakota", hex: "#B33B15" },
  { id: "lavender", label: "Lawenda", hex: "#6750A4" },
]

export function applyMaterialYouTheme(sourceHex: string) {
  if (typeof document === "undefined") return
  const theme = themeFromSourceColor(argbFromHex(sourceHex))
  const p = theme.palettes.primary
  const s = theme.palettes.secondary
  const t = theme.palettes.tertiary
  const n = theme.palettes.neutral
  const nv = theme.palettes.neutralVariant

  const root = document.documentElement
  const vars: Record<string, string> = {
    "--md-surface": hexFromArgb(n.tone(98)),
    "--md-surface-low": hexFromArgb(n.tone(95)),
    "--md-surface-container": hexFromArgb(n.tone(92)),
    "--md-surface-high": hexFromArgb(n.tone(88)),
    "--md-surface-lowest": "#ffffff",
    "--md-on-surface": hexFromArgb(n.tone(10)),
    "--md-on-surface-variant": hexFromArgb(nv.tone(30)),
    "--md-outline-variant": hexFromArgb(nv.tone(80)),

    "--md-primary": hexFromArgb(p.tone(40)),
    "--md-on-primary": "#ffffff",
    "--md-primary-container": hexFromArgb(p.tone(90)),
    "--md-on-primary-container": hexFromArgb(p.tone(10)),

    "--md-secondary-container": hexFromArgb(s.tone(90)),
    "--md-on-secondary-container": hexFromArgb(s.tone(10)),

    "--md-tertiary-container": hexFromArgb(t.tone(90)),
    "--md-on-tertiary-container": hexFromArgb(t.tone(10)),

    // Synchronizacja zmiennych shadcn-vue (Slider, Switch) z Material You
    "--primary": hexFromArgb(p.tone(40)),
    "--primary-foreground": "#ffffff",
    "--secondary": hexFromArgb(s.tone(90)),
    "--secondary-foreground": hexFromArgb(s.tone(10)),
  }

  for (const [k, v] of Object.entries(vars)) {
    root.style.setProperty(k, v)
  }
}
