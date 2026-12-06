export const MOTION = {
  button:
    "transition-[transform,opacity] duration-100 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] touch-manipulation select-none",
  cardPress:
    "transition-transform duration-100 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] touch-manipulation select-none",
  cardSpatial:
    "transition-[transform,opacity] duration-350 ease-[cubic-bezier(0.2,0,0,1)]",
  snappy:
    "transition-[transform,opacity] duration-200 ease-[cubic-bezier(0.2,0,0,1)]",
  colorFlow: "",

  morphShape: (active: boolean) =>
    active ? "rounded-full" : "rounded-[20px]",

  morphDot: (active: boolean) =>
    active ? "rounded-full" : "rounded-[8px]",

  viewSwap: {
    enterActive: "transition-[transform,opacity] duration-350 ease-[cubic-bezier(0.2,0,0,1)]",
    enterFrom: "opacity-0 scale-[0.985]",
    enterTo: "opacity-100 scale-100",
    leaveActive: "transition-[transform,opacity] duration-200 ease-[cubic-bezier(0.2,0,0,1)]",
    leaveFrom: "opacity-100 scale-100",
    leaveTo: "opacity-0 scale-[0.985]",
  },

  heroContent: {
    enterActive: "transition-[transform,opacity] duration-500 ease-[cubic-bezier(0.2,0,0,1)]",
    enterFrom: "opacity-0 translate-y-2 scale-[0.985]",
    enterTo: "opacity-100 translate-y-0 scale-100",
    leaveActive: "transition-[transform,opacity] duration-200 ease-[cubic-bezier(0.2,0,0,1)]",
    leaveFrom: "opacity-100 translate-y-0 scale-100",
    leaveTo: "opacity-0 -translate-y-1.5 scale-[0.985]",
  },

  stackCard: (offset: number) => {
    if (offset === 0) return "z-30 translate-y-0 scale-100 bg-[var(--md-surface-high)]"
    if (offset === 1) return "z-20 -translate-y-6 scale-[0.95] bg-[var(--md-secondary-container)]"
    return "z-10 -translate-y-12 scale-[0.90] bg-[var(--md-tertiary-container)] opacity-90"
  },

  fanCard: (slot: number) => {
    if (slot === 0) return "z-30 rotate-0 translate-x-0 translate-y-0 scale-100 opacity-100"
    if (slot === 1) return "z-20 -rotate-12 -translate-x-5 translate-y-2 scale-95 opacity-95"
    return "z-10 -rotate-[22deg] -translate-x-10 translate-y-4 scale-90 opacity-85"
  },
} as const
