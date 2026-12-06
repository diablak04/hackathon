<script setup lang="ts">
import { ref, onMounted, onUnmounted } from "vue"

const props = defineProps<{
  playing: boolean
}>()

const wavePath = ref("")
let rafId: number | null = null
let phase = 0
let amplitude = 0

function buildWavePath(amp: number, ph: number): string {
  const width = 180
  const midY = 14
  const points: string[] = []
  const step = 4
  for (let x = 0; x <= width; x += step) {
    const y = midY + Math.sin(x * 0.14 + ph) * amp
    points.push((x === 0 ? "M" : "L") + x + "," + y.toFixed(2))
  }
  return points.join(" ")
}

function tick() {
  const targetAmp = props.playing ? 4.5 : 0
  amplitude += (targetAmp - amplitude) * 0.08
  if (Math.abs(amplitude) < 0.05 && !props.playing) amplitude = 0
  if (props.playing || amplitude > 0.05) {
    phase += props.playing ? 0.09 : 0.02
  }
  wavePath.value = buildWavePath(amplitude, phase)
  rafId = requestAnimationFrame(tick)
}

onMounted(() => {
  amplitude = props.playing ? 4.5 : 0
  wavePath.value = buildWavePath(amplitude, 0)
  rafId = requestAnimationFrame(tick)
})

onUnmounted(() => {
  if (rafId !== null) cancelAnimationFrame(rafId)
})
</script>

<template>
  <div class="flex w-full items-center gap-2 py-1">
    <svg viewBox="0 0 260 28" class="h-7 w-full overflow-visible">
      <!-- Nieaktywna sciezka po prawej -->
      <line
        x1="188"
        y1="14"
        x2="258"
        y2="14"
        stroke="var(--md-surface-high)"
        stroke-width="4"
        stroke-linecap="round"
      />
      <!-- Falujacy aktywny pasek (uspokaja sie na pauzie!) -->
      <path
        :d="wavePath"
        fill="none"
        stroke="var(--md-primary)"
        stroke-width="4"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
      <!-- Pionowy uchwyt M3 Expressive -->
      <rect
        x="180"
        y="5"
        width="5"
        height="18"
        rx="2.5"
        fill="var(--md-primary)"
      />
    </svg>
  </div>
</template>
