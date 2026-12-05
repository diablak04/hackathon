import { argbFromHex, hexFromArgb, themeFromSourceColor } from "@material/material-color-utilities"

export interface MaterialSeed {
  id: string
  label: string
  hex: string
}

export const MATERIAL_SEEDS: MaterialSeed[] = [
  { id: "sage", label: "Szałwia", hex: "#4C8C4A" },
  { id: "cobalt", label: "Kobalt", hex: "#3B82F6" },
  { id: "coral", label: "Koral", hex: "#E05A47" },
  { id: "violet", label: "Fiolet", hex: "#8B5CF6" },
  { id: "slate", label: "Łupek", hex: "#64748B" },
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
    // Expressive Rich Tonal Surfaces (zero sterylnej bieli)
    "--md-surface": hexFromArgb(n.tone(8)),
    "--md-surface-low": hexFromArgb(n.tone(11)),
    "--md-surface-container": hexFromArgb(n.tone(15)),
    "--md-surface-high": hexFromArgb(n.tone(21)),
    "--md-surface-highest": hexFromArgb(n.tone(27)),
    "--md-on-surface": hexFromArgb(n.tone(94)),
    "--md-on-surface-variant": hexFromArgb(nv.tone(76)),
    "--md-outline-variant": hexFromArgb(nv.tone(32)),

    // Zywe akcenty M3 Expressive
    "--md-primary": hexFromArgb(p.tone(80)),
    "--md-on-primary": hexFromArgb(p.tone(20)),
    "--md-primary-container": hexFromArgb(p.tone(30)),
    "--md-on-primary-container": hexFromArgb(p.tone(92)),

    "--md-secondary-container": hexFromArgb(s.tone(30)),
    "--md-on-secondary-container": hexFromArgb(s.tone(92)),

    "--md-tertiary-container": hexFromArgb(t.tone(30)),
    "--md-on-tertiary-container": hexFromArgb(t.tone(92)),

    // Synchronizacja zmiennych shadcn-vue (Slider, Input)
    "--background": hexFromArgb(n.tone(8)),
    "--foreground": hexFromArgb(n.tone(94)),
    "--muted": hexFromArgb(n.tone(24)),
    "--muted-foreground": hexFromArgb(nv.tone(76)),
    "--border": hexFromArgb(nv.tone(32)),
    "--primary": hexFromArgb(p.tone(80)),
    "--primary-foreground": hexFromArgb(p.tone(20)),
    "--secondary": hexFromArgb(s.tone(30)),
    "--secondary-foreground": hexFromArgb(s.tone(92)),
  }

  for (const [k, v] of Object.entries(vars)) {
    root.style.setProperty(k, v)
  }
}
