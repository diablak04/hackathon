export const MOTION = {
  spring: "transition-all duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]",
  snappy: "transition-all duration-300 ease-[cubic-bezier(0.22,1,0.36,1)]",
  colorFlow: "transition-colors duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]",
  press: "active:scale-[0.96] transition-transform duration-150 ease-out",

  viewSwap: {
    enterActive: "transition-all duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]",
    enterFrom: "opacity-0 scale-[0.985]",
    enterTo: "opacity-100 scale-100",
    leaveActive: "transition-all duration-250 ease-in",
    leaveFrom: "opacity-100 scale-100",
    leaveTo: "opacity-0 scale-[0.985]",
  },

  heroContent: {
    enterActive: "transition-all duration-450 ease-[cubic-bezier(0.22,1,0.36,1)]",
    enterFrom: "opacity-0 translate-y-2 scale-[0.98]",
    enterTo: "opacity-100 translate-y-0 scale-100",
    leaveActive: "transition-all duration-200 ease-in",
    leaveFrom: "opacity-100 translate-y-0 scale-100",
    leaveTo: "opacity-0 -translate-y-2 scale-[0.98]",
  },

  stackCard: (offset: number) => {
    if (offset === 0) return "z-30 translate-y-0 scale-100 bg-[var(--md-surface-lowest)] shadow-[0_8px_24px_rgba(0,0,0,0.06)]"
    if (offset === 1) return "z-20 -translate-y-6 scale-[0.95] bg-[var(--md-secondary-container)]"
    return "z-10 -translate-y-12 scale-[0.90] bg-[var(--md-surface-high)]"
  },

  fanCard: (slot: number) => {
    if (slot === 0) return "z-30 rotate-0 translate-x-0 translate-y-0 scale-100 opacity-100 shadow-md"
    if (slot === 1) return "z-20 -rotate-12 -translate-x-5 translate-y-2 scale-95 opacity-95 shadow-sm"
    return "z-10 -rotate-[22deg] -translate-x-10 translate-y-4 scale-90 opacity-85"
  },
} as const
