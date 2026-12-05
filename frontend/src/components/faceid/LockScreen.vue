<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from "vue"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { MOTION } from "@/lib/motion"

/** Ekran blokady Face ID nad cala aplikacja. Odblokowuje go WYLACZNIE rozpoznanie twarzy przez serwer. */
const face = useFaceIdStore()
const cam = ref<HTMLVideoElement | null>(null)
const clock = ref("")
const ownerName = ref("")
let timer: ReturnType<typeof setInterval> | undefined

function tick() {
  clock.value = new Date().toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
}

function attachStream() {
  if (cam.value && face.stream && cam.value.srcObject !== face.stream) {
    cam.value.srcObject = face.stream
    cam.value.play().catch(() => {})
  }
}

watch(() => face.stream, attachStream)
watch(cam, attachStream)

onMounted(() => {
  tick()
  timer = setInterval(tick, 1000)
  void face.start()
})
onBeforeUnmount(() => clearInterval(timer))

const RING: Record<string, string> = {
  loading: "ring-[var(--md-outline-variant)]",
  setup: "ring-[var(--md-primary)]",
  idle: "ring-[var(--md-outline-variant)]",
  seen: "ring-amber-400",
  bad: "ring-rose-500",
  ok: "ring-emerald-400",
  nocam: "ring-rose-500",
}

function setup() {
  const n = ownerName.value.trim()
  if (n) void face.setupOwner(n)
}
</script>

<template>
  <Transition
    :leave-active-class="MOTION.viewSwap.leaveActive"
    :leave-from-class="MOTION.viewSwap.leaveFrom"
    :leave-to-class="MOTION.viewSwap.leaveTo"
  >
    <div
      v-if="face.locked"
      class="fixed inset-0 z-[100] flex flex-col items-center justify-center gap-6 bg-[var(--md-surface)] text-[var(--md-on-surface)]"
    >
      <div class="text-7xl font-light tabular-nums tracking-tight">{{ clock }}</div>

      <div
        class="relative h-64 w-64 overflow-hidden rounded-full bg-[var(--md-surface-container)] ring-4 transition-colors duration-500"
        :class="RING[face.phase]"
      >
        <video ref="cam" autoplay muted playsinline class="h-full w-full scale-x-[-1] object-cover"></video>
      </div>

      <div class="flex max-w-md flex-col items-center gap-2 text-center">
        <h1 class="text-3xl font-bold">{{ face.title }}</h1>
        <p class="text-sm text-[var(--md-on-surface-variant)]">{{ face.info }}</p>
      </div>

      <form v-if="face.phase === 'setup'" class="flex gap-2" @submit.prevent="setup">
        <input
          v-model="ownerName"
          placeholder="Twoje imię"
          maxlength="60"
          class="w-44 rounded-[16px] bg-[var(--md-surface-container)] px-4 py-3 text-sm outline-none ring-1 ring-[var(--md-outline-variant)] focus:ring-[var(--md-primary)]"
        />
        <button
          type="submit"
          :disabled="face.busy || !ownerName.trim()"
          class="rounded-[16px] bg-[var(--md-primary)] px-5 py-3 text-sm font-bold text-[var(--md-on-primary)] disabled:opacity-50"
          :class="MOTION.button"
        >
          Jestem właścicielem – zapisz moją twarz
        </button>
      </form>
    </div>
  </Transition>

  <!-- "Hej, Wiktor!" po odblokowaniu i gdy podejdzie ktos inny z domownikow -->
  <Transition
    enter-active-class="transition duration-300 ease-out"
    enter-from-class="-translate-y-4 opacity-0"
    leave-active-class="transition duration-300 ease-in"
    leave-to-class="-translate-y-4 opacity-0"
  >
    <div
      v-if="face.greeting && !face.locked"
      class="fixed left-1/2 top-6 z-[90] -translate-x-1/2 rounded-[24px] bg-[var(--md-primary-container)] px-8 py-4 text-2xl font-bold text-[var(--md-on-primary-container)] shadow-xl"
    >
      {{ face.greeting }}
    </div>
  </Transition>
</template>
