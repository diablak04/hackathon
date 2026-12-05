<script setup lang="ts">
import { ref, onMounted, onUnmounted, watch, nextTick, type ComponentPublicInstance } from "vue"
import { useMusicStore } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import StationArtwork from "./StationArtwork.vue"
import { Radio } from "@lucide/vue"

const music = useMusicStore()
const scroller = ref<HTMLElement | null>(null)
const cardEls = ref<(HTMLElement | null)[]>([])
const metrics = ref<{ width: number; scaleY: number; opacity: number }[]>([])

let rafPending = false

function setCardRef(el: Element | ComponentPublicInstance | null, idx: number) {
  cardEls.value[idx] = el instanceof HTMLElement ? el : null
}

function updateCarouselMetrics() {
  const container = scroller.value
  if (!container) return
  const cRect = container.getBoundingClientRect()
  const cCenter = cRect.left + cRect.width / 2
  const half = Math.max(1, cRect.width / 2)

  metrics.value = music.stations.map((_, idx) => {
    const el = cardEls.value[idx]
    if (!el) return { width: 200, scaleY: 1, opacity: 1 }
    const r = el.getBoundingClientRect()
    const center = r.left + r.width / 2
    const dist = Math.min(1, Math.abs(center - cCenter) / half)
    // Im blizej lewej lub prawej krawedzi, tym bardziej wezszy/przeskalowany kafelek
    const width = Math.round(230 - Math.pow(dist, 1.3) * 115)
    const scaleY = Number((1 - dist * 0.08).toFixed(3))
    const opacity = Number((1 - dist * 0.3).toFixed(3))
    return { width, scaleY, opacity }
  })
}

function onScroll() {
  if (rafPending) return
  rafPending = true
  requestAnimationFrame(() => {
    rafPending = false
    updateCarouselMetrics()
  })
}

watch(() => music.stations.length, async () => {
  await nextTick()
  updateCarouselMetrics()
})

onMounted(async () => {
  await nextTick()
  updateCarouselMetrics()
  window.addEventListener("resize", updateCarouselMetrics)
})

onUnmounted(() => {
  window.removeEventListener("resize", updateCarouselMetrics)
})
</script>

<template>
  <div class="flex h-full flex-col justify-center">
    <div
      ref="scroller"
      @scroll="onScroll"
      class="flex items-center gap-3 overflow-x-auto px-4 py-4 snap-x snap-mandatory [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
    >
      <button
        v-for="(st, idx) in music.stations"
        :key="st.id"
        :ref="(el) => setCardRef(el, idx)"
        @click="music.playStation(st)"
        class="relative h-64 shrink-0 snap-center overflow-hidden rounded-[28px] text-left shadow-lg"
        :class="[
          MOTION.button,
          music.currentStation.id === st.id && music.isPlaying ? 'ring-3 ring-[var(--md-primary)]' : '',
        ]"
        :style="{
          width: (metrics[idx]?.width ?? 210) + 'px',
          transform: 'scaleY(' + (metrics[idx]?.scaleY ?? 1) + ')',
          opacity: metrics[idx]?.opacity ?? 1,
        }"
      >
        <StationArtwork :station="st" />
        <div class="absolute inset-0 bg-gradient-to-t from-black/85 via-black/20 to-transparent"></div>

        <div
          v-if="music.currentStation.id === st.id && music.isPlaying"
          class="absolute right-3 top-3 flex h-9 w-9 items-center justify-center rounded-[14px] bg-[var(--md-primary)] text-[var(--md-on-primary)]"
        >
          <Radio class="h-4 w-4 animate-pulse" />
        </div>

        <div class="absolute inset-x-0 bottom-0 p-4">
          <p class="truncate text-base font-bold text-white">{{ st.name }}</p>
          <p class="truncate text-xs text-white/75">{{ st.moodLabel }}</p>
        </div>
      </button>
    </div>
    <p class="mt-2 text-center text-xs font-medium text-[var(--md-on-surface-variant)]">
      Przewijaj palcem w poziomie · dotknij, aby włączyć po prawej
    </p>
  </div>
</template>
