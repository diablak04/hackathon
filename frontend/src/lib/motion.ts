export const MOTION = {
  // Sprezyny M3 Expressive z delikatnym odbiciem (overshoot)
  spring: "transition-all duration-500 ease-[cubic-bezier(0.34,1.56,0.64,1)]",
  snappy: "transition-all duration-350 ease-[cubic-bezier(0.34,1.56,0.64,1)]",
  colorFlow: "transition-colors duration-500 ease-out",

  // Morfing ksztaltu przy wcisnieciu palcem (ugiecie + zmiana zaokraglen)
  press: "active:scale-[0.92] active:rounded-[16px] transition-all duration-200 ease-[cubic-bezier(0.34,1.56,0.64,1)]",

  // Morfing ksztaltu aktywny/nieaktywny (squircle <-> full pill)
  morphShape: (active: boolean) =>
    active
      ? "rounded-full scale-[1.02]"
      : "rounded-[18px]",

  viewSwap: {
    enterActive: "transition-all duration-500 ease-[cubic-bezier(0.34,1.56,0.64,1)]",
    enterFrom: "opacity-0 scale-[0.96] translate-y-2",
    enterTo: "opacity-100 scale-100 translate-y-0",
    leaveActive: "transition-all duration-200 ease-in",
    leaveFrom: "opacity-100 scale-100",
    leaveTo: "opacity-0 scale-[0.97]",
  },

  heroContent: {
    enterActive: "transition-all duration-500 ease-[cubic-bezier(0.34,1.56,0.64,1)]",
    enterFrom: "opacity-0 translate-y-3 scale-95",
    enterTo: "opacity-100 translate-y-0 scale-100",
    leaveActive: "transition-all duration-200 ease-in",
    leaveFrom: "opacity-100 translate-y-0 scale-100",
    leaveTo: "opacity-0 -translate-y-2 scale-95",
  },

  stackCard: (offset: number) => {
    if (offset === 0) return "z-30 translate-y-0 scale-100 bg-[var(--md-surface-high)] shadow-xl shadow-black/25"
    if (offset === 1) return "z-20 -translate-y-6 scale-[0.94] bg-[var(--md-secondary-container)] shadow-lg shadow-black/20"
    return "z-10 -translate-y-12 scale-[0.88] bg-[var(--md-tertiary-container)] opacity-90"
  },

  fanCard: (slot: number) => {
    if (slot === 0) return "z-30 rotate-0 translate-x-0 translate-y-0 scale-100 opacity-100 shadow-xl shadow-black/30"
    if (slot === 1) return "z-20 -rotate-12 -translate-x-5 translate-y-2 scale-95 opacity-95 shadow-lg shadow-black/20"
    return "z-10 -rotate-[22deg] -translate-x-10 translate-y-4 scale-90 opacity-85"
  },
} as const
