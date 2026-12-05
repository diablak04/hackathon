export type ThemeMode = "dark" | "light" | "amoled"
export type AnimationLevel = "full" | "reduced" | "off"

export const GRID_TOKENS = {
  unit: 4,
  step: 8,
  gap: 16,
  paddingExpanded: 24,
  paddingCompact: 16,
  railExpanded: 96,
  railMedium: 80,
  bottomBarCompact: 72,
  topbarHeight: 64,
  miniPlayerHeight: 80,
} as const

export const TOUCH_TOKENS = {
  hardMinHit: 48,
  minHit: 56,
  primaryAction: 64,
  voiceAction: 72,
  playButton: 88,
  minGap: 12,
  doubleTapGuardMs: 250,
} as const

export const SHAPE_TOKENS = {
  card: 32,
  tile: 24,
  button: 20,
  pill: 9999,
} as const

export const MOTION_TOKENS = {
  pressMs: 100,
  smallMs: 200,
  viewMs: 350,
  heroMs: 500,
  easing: "cubic-bezier(0.2, 0, 0, 1)",
} as const

export const MATERIAL_PRESETS = [
  { id: "forest", label: "Ciemna zieleń", hex: "#4C8C4A" },
  { id: "sage", label: "Szałwia", hex: "#5B8A72" },
  { id: "cobalt", label: "Kobalt", hex: "#3B82F6" },
  { id: "ocean", label: "Ocean", hex: "#0284C7" },
  { id: "teal", label: "Morski", hex: "#0D9488" },
  { id: "amber", label: "Bursztyn", hex: "#D97706" },
  { id: "coral", label: "Koral", hex: "#E05A47" },
  { id: "crimson", label: "Karmazyn", hex: "#DC2626" },
  { id: "plum", label: "Śliwka", hex: "#9333EA" },
  { id: "lavender", label: "Lawenda", hex: "#6750A4" },
  { id: "indigo", label: "Indygo", hex: "#4F46E5" },
  { id: "slate", label: "Łupek", hex: "#64748B" },
] as const
