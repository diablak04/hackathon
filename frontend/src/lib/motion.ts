export const MOTION = {
  // Jedna spójna klasa dla wszystkich interaktywnych przycisków (oficjalna krzywa M3 Emphasized)
  button:
    "transition-[transform,border-radius,background-color,color,box-shadow] duration-250 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.94]",

  // Plytki nacisk dla calych kart (bez zmiany border-radius przy dotyku)
  cardPress:
    "transition-[transform,background-color,color,box-shadow] duration-250 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.98]",

  // Plynne przetasowanie stosu kart i wachlarza
  cardSpatial:
    "transition-[transform,opacity,background-color,box-shadow] duration-450 ease-[cubic-bezier(0.2,0,0,1)]",

  // Same kolory dla statycznych kontenerow tla
  colorFlow:
    "transition-colors duration-400 ease-out",

  // Bezpieczny morfing ksztaltu: squircle (14px) <-> pelna pigulka (28px), NIGDY 9999px!
  morphShape: (active: boolean) =>
    active ? "rounded-[28px]" : "rounded-[14px]",

  // Bezpieczny morfing malych kropek (np. selektor koloru 24px): kolko (12px) <-> squircle (7px)
  morphDot: (active: boolean) =>
    active ? "rounded-[12px]" : "rounded-[7px]",

  viewSwap: {
    enterActive: "transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]",
    enterFrom: "opacity-0 scale-[0.98] translate-y-1.5",
    enterTo: "opacity-100 scale-100 translate-y-0",
    leaveActive: "transition-[transform,opacity] duration-150 ease-in",
    leaveFrom: "opacity-100 scale-100",
    leaveTo: "opacity-0 scale-[0.98]",
  },

  heroContent: {
    enterActive: "transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]",
    enterFrom: "opacity-0 translate-y-2 scale-[0.98]",
    enterTo: "opacity-100 translate-y-0 scale-100",
    leaveActive: "transition-[transform,opacity] duration-150 ease-in",
    leaveFrom: "opacity-100 translate-y-0 scale-100",
    leaveTo: "opacity-0 -translate-y-1.5 scale-[0.98]",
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
