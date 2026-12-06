<script setup lang="ts">
import { ref, onMounted, onUnmounted } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { useAssistantStore } from "@/stores/assistantStore"
import { androidBridge } from "@/services/androidBridge"
import { Mic, Radio } from "@lucide/vue"

const store = useHomeStore()
/** Nagranie idzie do naszego asystenta (Whisper + Qwen na serwerze), nie do makiety. */
const ai = useAssistantStore()
const AUTO_MAX_MS = 7000

const MAX_HOLD_MS = 10_000
const HOLD_THRESHOLD_MS = 220
const RING_RADIUS = 54
const RING_CIRCUMFERENCE = 2 * Math.PI * RING_RADIUS

const activeMode = ref<"idle" | "hold" | "auto">("idle")
const holdProgress = ref(0)
const voiceLevel = ref(0)
const morphPath = ref("")
const statusLabel = ref("Przytrzymaj lub kliknij")

let pointerDownAt = 0
let holdTimer: ReturnType<typeof setTimeout> | null = null
let holdRaf: number | null = null
let shapeRaf: number | null = null
let mockAutoTimer: ReturnType<typeof setTimeout> | null = null

// Parametry plynnego morfingu SVG (pofalowane kolko <-> idealne kolo)
let currentAmp = 4.6
let rotationAngle = 0
let currentScale = 1

function buildScallopedPath(amp: number, rotRad: number): string {
  const cx = 60
  const cy = 60
  const baseR = 42
  const lobes = 10
  const steps = 90
  const pts: string[] = []
  for (let i = 0; i <= steps; i++) {
    const theta = (i / steps) * Math.PI * 2
    const r = baseR + amp * Math.cos(lobes * (theta - rotRad))
    const x = cx + r * Math.cos(theta)
    const y = cy + r * Math.sin(theta)
    pts.push((i === 0 ? "M" : "L") + x.toFixed(2) + "," + y.toFixed(2))
  }
  return pts.join(" ") + " Z"
}

function tickShape() {
  const isBusy = activeMode.value !== "idle"
  const targetAmp = isBusy ? 0 : 4.6
  currentAmp += (targetAmp - currentAmp) * 0.16
  if (!isBusy) {
    rotationAngle += 0.006
  }
  const targetScale = isBusy ? 1 + voiceLevel.value * 0.1 : 1
  currentScale += (targetScale - currentScale) * 0.2

  morphPath.value = buildScallopedPath(currentAmp, rotationAngle)
  shapeRaf = requestAnimationFrame(tickShape)
}

function startHoldProgress() {
  const start = performance.now()
  function frame(now: number) {
    if (activeMode.value !== "hold") return
    const elapsed = now - start
    const ratio = Math.min(1, elapsed / MAX_HOLD_MS)
    holdProgress.value = ratio
    const leftSec = Math.max(0, Math.ceil((MAX_HOLD_MS - elapsed) / 1000))
    statusLabel.value = "Słucham (" + leftSec + "s)"
    if (ratio >= 1) {
      finishHold()
      return
    }
    holdRaf = requestAnimationFrame(frame)
  }
  holdRaf = requestAnimationFrame(frame)
}

function stopTimers() {
  if (holdTimer) {
    clearTimeout(holdTimer)
    holdTimer = null
  }
  if (holdRaf !== null) {
    cancelAnimationFrame(holdRaf)
    holdRaf = null
  }
  if (mockAutoTimer) {
    clearTimeout(mockAutoTimer)
    mockAutoTimer = null
  }
}

function onPointerDown() {
  // Jesli trwa tryb auto (po kliknieciu), kolejne dotkniecie go zatrzymuje
  if (activeMode.value === "auto") {
    stopListening("Zakończono")
    return
  }
  if (activeMode.value === "hold") return

  pointerDownAt = performance.now()
  holdTimer = setTimeout(() => {
    activeMode.value = "hold"
    holdProgress.value = 0
    void ai.startRecording()
    startHoldProgress()
  }, HOLD_THRESHOLD_MS)
}

function onPointerUp() {
  if (holdTimer) {
    clearTimeout(holdTimer)
    holdTimer = null
  }
  const elapsed = performance.now() - pointerDownAt
  if (activeMode.value === "hold") {
    finishHold()
  } else if (elapsed < HOLD_THRESHOLD_MS && activeMode.value === "idle") {
    startAutoSilenceMode()
  }
}

function finishHold() {
  stopTimers()
  activeMode.value = "idle"
  holdProgress.value = 0
  voiceLevel.value = 0
  void ai.stopRecording()
  statusLabel.value = "Przytrzymaj lub kliknij"
}

function startAutoSilenceMode() {
  activeMode.value = "auto"
  holdProgress.value = 0
  statusLabel.value = "Mów — dotknij, aby wysłać"
  void ai.startRecording()
  // bez drugiego dotkniecia wysylamy po kilku sekundach
  mockAutoTimer = setTimeout(() => stopListening("Wysyłam…"), AUTO_MAX_MS)
}

function stopListening(label = "Przytrzymaj lub kliknij") {
  stopTimers()
  activeMode.value = "idle"
  holdProgress.value = 0
  voiceLevel.value = 0
  void ai.stopRecording()
  statusLabel.value = label
  if (label !== "Przytrzymaj lub kliknij") {
    setTimeout(() => {
      if (activeMode.value === "idle") statusLabel.value = "Przytrzymaj lub kliknij"
    }, 1800)
  }
}

let unsubVoice: (() => void) | null = null

onMounted(() => {
  morphPath.value = buildScallopedPath(currentAmp, 0)
  shapeRaf = requestAnimationFrame(tickShape)
  unsubVoice = androidBridge.onVoiceEvent((ev) => {
    voiceLevel.value = ev.level
    if (!ev.active && activeMode.value !== "idle") {
      stopListening(ev.reason === "silence" ? "Wykryto ciszę" : "Przytrzymaj lub kliknij")
    }
  })
})

onUnmounted(() => {
  stopTimers()
  if (shapeRaf !== null) cancelAnimationFrame(shapeRaf)
  if (unsubVoice) unsubVoice()
})
</script>

<template>
  <div class="flex flex-col items-center gap-3">
    <button
      type="button"
      @pointerdown.prevent="onPointerDown"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
      @pointerleave="activeMode === 'hold' && finishHold()"
      class="relative flex h-36 w-36 select-none items-center justify-center touch-none focus-visible:outline-none"
      :aria-label="statusLabel"
    >
      <svg viewBox="0 0 120 120" class="pointer-events-none absolute inset-0 h-full w-full overflow-visible">
        <!-- Tlo okregu progress baru podczas trzymania -->
        <circle
          v-if="activeMode === 'hold'"
          cx="60"
          cy="60"
          :r="RING_RADIUS"
          fill="none"
          stroke="var(--md-surface-high)"
          stroke-width="6"
        />
        <!-- Rosnacy okragly progress bar (max 10s) -->
        <circle
          v-if="activeMode === 'hold'"
          cx="60"
          cy="60"
          :r="RING_RADIUS"
          fill="none"
          stroke="var(--md-primary)"
          stroke-width="6"
          stroke-linecap="round"
          transform="rotate(-90 60 60)"
          :stroke-dasharray="RING_CIRCUMFERENCE"
          :stroke-dashoffset="RING_CIRCUMFERENCE * (1 - holdProgress)"
        />
        <!-- Delikatny pierscien podczas trybu auto-ciszy -->
        <circle
          v-if="activeMode === 'auto'"
          cx="60"
          cy="60"
          :r="RING_RADIUS"
          fill="none"
          stroke="var(--md-primary)"
          stroke-width="3"
          class="opacity-50 animate-pulse"
        />

        <!-- Plynnie morfujacy ksztalt M3 Expressive: falowane kolko <-> idealne kolo -->
        <path
          :d="morphPath"
          :transform="'translate(60 60) scale(' + currentScale.toFixed(3) + ') translate(-60 -60)'"
          :fill="activeMode !== 'idle' ? 'var(--md-primary)' : 'var(--md-primary-container)'"
        />
      </svg>

      <Radio
        v-if="activeMode !== 'idle'"
        class="relative z-10 h-12 w-12 text-[var(--md-on-primary)]"
      />
      <Mic
        v-else
        class="relative z-10 h-12 w-12 text-[var(--md-on-primary-container)]"
      />
    </button>

    <span class="text-sm font-semibold text-[var(--md-on-surface-variant)] tabular-nums">
      {{ activeMode === "idle" && store.voiceHint ? store.voiceHint : statusLabel }}
    </span>
  </div>
</template>
