<script setup lang="ts">
import { ref, computed } from "vue"
import { useNow } from "@vueuse/core"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import { Sparkles, Mic, Radio, CloudSun, Sun, Droplets } from "@lucide/vue"

const store = useHomeStore()
const isHoldingMic = ref(false)
const now = useNow()
let voiceTimer: ReturnType<typeof setTimeout> | null = null

const formattedTime = computed(() =>
  now.value.toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
)
const formattedDate = computed(() =>
  now.value.toLocaleDateString("pl-PL", { weekday: "long", day: "numeric", month: "long" })
)

function startHoldVoice() {
  if (voiceTimer) clearTimeout(voiceTimer)
  isHoldingMic.value = true
  store.voiceState = "listening"
  store.voiceHint = "Słucham Cię... mów naturalnie"
}

function stopHoldVoice() {
  if (!isHoldingMic.value) return
  isHoldingMic.value = false
  store.voiceState = "processing"
  store.voiceHint = "Przetwarzam intencję..."
  voiceTimer = setTimeout(() => {
    store.voiceState = "idle"
    store.voiceHint = "Przytrzymaj lub powiedz „Hej Dom”"
  }, 2000)
}

function triggerQuickVoice() {
  if (voiceTimer) clearTimeout(voiceTimer)
  store.voiceState = "listening"
  store.voiceHint = "Nasłuch „Hej Dom” · czekam na koniec wypowiedzi"
  voiceTimer = setTimeout(() => {
    store.voiceState = "processing"
    store.voiceHint = "Rozumiem intencję wypowiedzi..."
    voiceTimer = setTimeout(() => {
      store.voiceState = "idle"
      store.voiceHint = "Przytrzymaj lub powiedz „Hej Dom”"
    }, 2000)
  }, 2200)
}
</script>

<template>
  <div class="relative flex h-full w-full flex-col">
    <!-- Wciety przycisk mikrofonu M3 Expressive -->
    <button
      @click="triggerQuickVoice"
      title="Szybka komenda głosowa"
      class="hidden lg:flex absolute -left-6 top-1/2 z-40 h-14 w-14 -translate-y-1/2 items-center justify-center bg-[var(--md-primary)] text-[var(--md-on-primary)] ring-[10px] ring-[var(--md-surface)] shadow-lg"
      :class="[MOTION.snappy, MOTION.press, MOTION.morphShape(store.voiceState !== 'idle')]"
    >
      <Radio v-if="store.voiceState === 'listening'" class="h-5 w-5 animate-pulse" />
      <Mic v-else class="h-5 w-5" />
    </button>

    <!-- Bezszwowa bryla L-ksztaltna w bogatym tonie surface-container -->
    <div class="pointer-events-none hidden lg:block absolute inset-0 drop-shadow-[0_12px_28px_rgba(0,0,0,0.28)]">
      <div class="absolute inset-x-0 top-0 h-[60%] rounded-[34px] bg-[var(--md-surface-container)]" :class="MOTION.colorFlow"></div>
      <div class="absolute inset-y-0 left-0 w-[45%] rounded-[34px] bg-[var(--md-surface-container)]" :class="MOTION.colorFlow"></div>
      <svg
        viewBox="0 0 32 32"
        class="absolute left-[45%] top-[60%] h-8 w-8 fill-[var(--md-surface-container)]"
        :class="MOTION.colorFlow"
      >
        <path d="M0,0 L32,0 A32,32 0 0,0 0,32 Z" />
      </svg>
    </div>

    <div class="relative z-10 flex h-full w-full flex-col justify-between rounded-[34px] bg-[var(--md-surface-container)] p-7 shadow-xl lg:bg-transparent lg:p-10 lg:shadow-none">
      <div class="flex flex-1 items-center justify-center lg:h-[60%] lg:flex-none">
        <Transition
          mode="out-in"
          :enter-active-class="MOTION.heroContent.enterActive"
          :enter-from-class="MOTION.heroContent.enterFrom"
          :enter-to-class="MOTION.heroContent.enterTo"
          :leave-active-class="MOTION.heroContent.leaveActive"
          :leave-from-class="MOTION.heroContent.leaveFrom"
          :leave-to-class="MOTION.heroContent.leaveTo"
        >
          <!-- M3 Expressive Flower Voice Orb -->
          <div
            v-if="store.voiceState !== 'idle'"
            key="voice-active"
            class="flex flex-col items-center text-center"
          >
            <div class="relative flex h-36 w-36 items-center justify-center">
              <span class="absolute h-full w-full animate-ping rounded-full bg-[var(--md-primary)] opacity-20"></span>
              <svg
                viewBox="0 0 100 100"
                class="h-28 w-28 animate-[spin_10s_linear_infinite] fill-[var(--md-primary)] drop-shadow-lg"
              >
                <path d="M50,4 C59,4 63,12 71,15 C79,18 87,15 92,22 C97,29 91,37 93,46 C95,55 96,61 91,69 C86,77 78,76 72,83 C66,90 61,96 50,96 C39,96 34,90 28,83 C22,76 14,77 9,69 C4,61 5,55 7,46 C9,37 3,29 8,22 C13,15 21,18 29,15 C37,12 41,4 50,4 Z" />
              </svg>
              <Sparkles class="absolute h-8 w-8 text-[var(--md-on-primary)]" />
            </div>
            <p class="mt-5 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
              {{ store.voiceHint }}
            </p>
          </div>

          <!-- Wyraziste Summary Dnia -->
          <div
            v-else
            key="summary-calm"
            class="flex flex-col items-center text-center"
          >
            <span class="rounded-full bg-[var(--md-surface-high)] px-4 py-1 text-xs font-bold uppercase tracking-widest text-[var(--md-primary)]">
              {{ store.activeProfile.name }} · {{ formattedDate }}
            </span>
            <h2 class="mt-3 text-7xl font-black tracking-tighter text-[var(--md-on-surface)] sm:text-8xl lg:text-[7.25rem] lg:leading-none">
              {{ formattedTime }}
            </h2>

            <div class="mt-7 flex flex-wrap items-center justify-center gap-3">
              <div class="flex items-center gap-2 rounded-[18px] bg-[var(--md-surface-high)] px-5 py-2.5 text-sm font-semibold text-[var(--md-on-surface)]">
                <CloudSun class="h-5 w-5 text-[var(--md-primary)]" />
                <span>{{ store.weather.condition }}</span>
              </div>
              <div class="flex items-center gap-2 rounded-full bg-[var(--md-primary-container)] px-5 py-2.5 text-sm font-bold text-[var(--md-on-primary-container)]">
                <Sun class="h-5 w-5" />
                <span>{{ store.weather.outdoorTemp }}° / {{ store.weather.indoorTemp }}°C</span>
              </div>
              <div class="flex items-center gap-2 rounded-[18px] bg-[var(--md-tertiary-container)] px-5 py-2.5 text-sm font-bold text-[var(--md-on-tertiary-container)]">
                <Droplets class="h-5 w-5" />
                <span>{{ store.weather.humidity }}%</span>
              </div>
            </div>
          </div>
        </Transition>
      </div>

      <!-- Morfujaca kapsula mowy M3 Expressive -->
      <div class="mt-6 flex items-end lg:mt-0 lg:h-[40%] lg:w-[41%]">
        <button
          @pointerdown="startHoldVoice"
          @pointerup="stopHoldVoice"
          @pointercancel="stopHoldVoice"
          @pointerleave="isHoldingMic && stopHoldVoice()"
          class="flex h-16 w-full select-none items-center gap-3.5 px-3 pr-6 text-left touch-none"
          :class="[
            MOTION.snappy,
            MOTION.press,
            isHoldingMic || store.voiceState === 'listening'
              ? 'rounded-[20px] bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-lg scale-[1.02]'
              : 'rounded-full bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]',
          ]"
        >
          <span
            class="flex h-10 w-10 shrink-0 items-center justify-center"
            :class="[
              MOTION.snappy,
              isHoldingMic || store.voiceState === 'listening' ? 'rounded-xl bg-[var(--md-on-primary)] text-[var(--md-primary)]' : 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]',
            ]"
          >
            <Sparkles class="h-4 w-4" />
          </span>
          <span class="truncate text-sm font-bold">
            {{ isHoldingMic ? "Słucham... puść aby wysłać" : store.voiceHint }}
          </span>
        </button>
      </div>
    </div>
  </div>
</template>
