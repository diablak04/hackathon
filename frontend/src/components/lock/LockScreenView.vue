<script setup lang="ts">
import { ref, onMounted, onUnmounted } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import { EXPRESSIVE_SHAPES } from "@/lib/expressiveShapes"
import { Camera, Delete, ShieldAlert } from "@lucide/vue"

const store = useHomeStore()

const shapePath = ref<string>(EXPRESSIVE_SHAPES[0]!)
const pin = ref("")
const pinError = ref(false)
const videoRef = ref<HTMLVideoElement | null>(null)
const hasCameraStream = ref(false)
let mediaStream: MediaStream | null = null

const digits = ["1", "2", "3", "4", "5", "6", "7", "8", "9"]

function pickRandomShape() {
  const idx = Math.floor(Math.random() * EXPRESSIVE_SHAPES.length)
  shapePath.value = EXPRESSIVE_SHAPES[idx] ?? EXPRESSIVE_SHAPES[0]!
}

function pressDigit(d: string) {
  if (pinError.value || pin.value.length >= 4) return
  pin.value += d
  if (pin.value.length === 4) {
    const ok = store.unlockWithPin(pin.value)
    if (!ok) {
      pinError.value = true
      setTimeout(() => {
        pin.value = ""
        pinError.value = false
      }, 650)
    } else {
      pin.value = ""
    }
  }
}

function backspace() {
  if (pinError.value || pin.value.length === 0) return
  pin.value = pin.value.slice(0, -1)
}

onMounted(async () => {
  pickRandomShape()
  if (typeof navigator !== "undefined" && navigator.mediaDevices?.getUserMedia) {
    try {
      mediaStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "user" }, audio: false })
      if (videoRef.value) {
        videoRef.value.srcObject = mediaStream
        hasCameraStream.value = true
      }
    } catch {
      hasCameraStream.value = false
    }
  }
})

onUnmounted(() => {
  if (mediaStream) {
    mediaStream.getTracks().forEach((t) => t.stop())
    mediaStream = null
  }
})
</script>

<template>
  <main class="flex h-full w-full flex-col items-center justify-center gap-6 bg-[var(--md-surface)] p-6 select-none">
    <!-- Miejsce na kamerke w losowym ksztalcie M3 Expressive -->
    <div class="relative flex h-36 w-36 items-center justify-center">
      <svg viewBox="0 0 100 100" class="h-full w-full overflow-visible">
        <defs>
          <mask id="lockCameraMask">
            <rect width="100" height="100" fill="black" />
            <path :d="shapePath" fill="white" />
          </mask>
        </defs>
        <path :d="shapePath" fill="var(--md-primary-container)" />
        <foreignObject v-show="hasCameraStream" width="100" height="100" mask="url(#lockCameraMask)">
          <video
            ref="videoRef"
            autoplay
            playsinline
            muted
            class="h-full w-full object-cover scale-x-[-1]"
          ></video>
        </foreignObject>
      </svg>

      <div
        v-if="!hasCameraStream"
        class="pointer-events-none absolute inset-0 flex items-center justify-center text-[var(--md-on-primary-container)]"
      >
        <Camera class="h-10 w-10" />
      </div>
    </div>

    <!-- Wskaznik 4 cyfr PIN (morfujace kropki Expressive) -->
    <div class="flex items-center gap-4">
      <div
        v-for="i in 4"
        :key="i"
        class="h-4 w-4"
        :class="[
          MOTION.snappy,
          pinError
            ? 'rounded-[5px] bg-red-400 scale-110'
            : i <= pin.length
            ? 'rounded-full bg-[var(--md-primary)] scale-125'
            : 'rounded-[6px] bg-[var(--md-surface-high)]',
        ]"
      ></div>
    </div>

    <p v-if="pinError" class="flex items-center gap-1.5 text-sm font-semibold text-red-400">
      <ShieldAlert class="h-4 w-4" />
      <span>Nieprawidłowy PIN</span>
    </p>
    <p v-else class="text-sm font-medium text-[var(--md-on-surface-variant)]">
      Wpisz PIN domownika
    </p>

    <!-- Klawiatura PIN Pad (bez wyboru uzytkownika) -->
    <div class="grid w-full max-w-[300px] grid-cols-3 gap-3">
      <button
        v-for="d in digits"
        :key="d"
        type="button"
        @click="pressDigit(d)"
        class="flex h-16 items-center justify-center rounded-[24px] bg-[var(--md-surface-container)] text-2xl font-bold text-[var(--md-on-surface)] hover:bg-[var(--md-surface-high)] focus-visible:outline-none"
        :class="MOTION.button"
      >
        {{ d }}
      </button>

      <div class="h-16"></div>

      <button
        type="button"
        @click="pressDigit('0')"
        class="flex h-16 items-center justify-center rounded-[24px] bg-[var(--md-surface-container)] text-2xl font-bold text-[var(--md-on-surface)] hover:bg-[var(--md-surface-high)] focus-visible:outline-none"
        :class="MOTION.button"
      >
        0
      </button>

      <button
        type="button"
        @click="backspace"
        aria-label="Usuń cyfrę"
        class="flex h-16 items-center justify-center rounded-[24px] bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)] focus-visible:outline-none"
        :class="MOTION.button"
      >
        <Delete class="h-6 w-6" />
      </button>
    </div>
  </main>
</template>
