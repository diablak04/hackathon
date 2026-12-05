export function getStationArtworkUrl(id: string, name: string): string | null {
  const n = (id + " " + name).toLowerCase()
  if (n.includes("groovesalad") || n.includes("groove salad")) return "https://somafm.com/img3/groovesalad-400.jpg"
  if (n.includes("lush")) return "https://somafm.com/img3/lush-400.jpg"
  if (n.includes("dronezone") || n.includes("drone zone")) return "https://somafm.com/img3/dronezone-400.jpg"
  if (n.includes("deepspace") || n.includes("deep space")) return "https://somafm.com/img3/deepspaceone-400.jpg"
  if (n.includes("christmas")) return "https://somafm.com/img3/christmas-400.jpg"
  if (n.includes("jolly")) return "https://somafm.com/img3/jollysoul-400.jpg"
  return null
}

const ART_GRADIENTS = [
  "from-violet-600/80 via-fuchsia-500/70 to-amber-400/70",
  "from-emerald-600/80 via-teal-500/70 to-cyan-400/70",
  "from-rose-600/80 via-orange-500/70 to-amber-300/70",
  "from-blue-600/80 via-indigo-500/70 to-purple-400/70",
  "from-amber-600/80 via-red-500/70 to-pink-500/70",
  "from-cyan-600/80 via-sky-500/70 to-indigo-400/70",
]

export function getFallbackGradient(seed: string): string {
  let hash = 0
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0
  }
  return ART_GRADIENTS[Math.abs(hash) % ART_GRADIENTS.length]!
}
