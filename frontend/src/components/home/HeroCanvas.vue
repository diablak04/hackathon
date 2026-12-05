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
    <!-- Wciety przycisk mikrofonu Material You -->
    <button
      @click="triggerQuickVoice"
      title="Szybka komenda głosowa"
      class="hidden lg:flex absolute -left-6 top-1/2 z-40 h-14 w-14 -translate-y-1/2 items-center justify-center rounded-full bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] ring-[10px] ring-[var(--md-surface-low)] shadow-sm"
      :class="[MOTION.snappy, MOTION.press]"
    >
      <Radio v-if="store.voiceState === 'listening'" class="h-5 w-5 animate-pulse" />
      <Mic v-else class="h-5 w-5" />
    </button>

    <!-- Bezszwowa bryla L-ksztaltna M3 -->
    <div class="pointer-events-none hidden lg:block absolute inset-0 drop-shadow-[0_2px_10px_rgba(0,0,0,0.03)]">
      <div class="absolute inset-x-0 top-0 h-[60%] rounded-[32px] bg-[var(--md-surface-lowest)]" :class="MOTION.colorFlow"></div>
      <div class="absolute inset-y-0 left-0 w-[45%] rounded-[32px] bg-[var(--md-surface-lowest)]" :class="MOTION.colorFlow"></div>
      <svg
        viewBox="0 0 32 32"
        class="absolute left-[45%] top-[60%] h-8 w-8 fill-[var(--md-surface-lowest)]"
        :class="MOTION.colorFlow"
      >
        <path d="M0,0 L32,0 A32,32 0 0,0 0,32 Z" />
      </svg>
    </div>

    <div class="relative z-10 flex h-full w-full flex-col justify-between rounded-[32px] bg-[var(--md-surface-lowest)] p-7 shadow-sm lg:bg-transparent lg:p-10 lg:shadow-none">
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
          <div
            v-if="store.voiceState !== 'idle'"
            key="voice-active"
            class="flex flex-col items-center text-center"
          >
            <div class="relative flex h-32 w-32 items-center justify-center">
              <span class="absolute h-full w-full animate-ping rounded-full bg-[var(--md-primary)] opacity-15"></span>
              <span class="absolute h-24 w-24 animate-pulse rounded-full bg-[var(--md-primary-container)]"></span>
              <div class="relative flex h-16 w-16 items-center justify-center rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md">
                <Sparkles class="h-7 w-7" />
              </div>
            </div>
            <p class="mt-6 text-2xl font-medium tracking-tight text-[var(--md-on-surface)]">
              {{ store.voiceHint }}
            </p>
          </div>

          <div
            v-else
            key="summary-calm"
            class="flex flex-col items-center text-center"
          >
            <p class="text-sm font-medium uppercase tracking-widest text-[var(--md-on-surface-variant)]">
              {{ store.activeProfile.name }} · {{ formattedDate }}
            </p>
            <h2 class="mt-2 text-7xl font-semibold tracking-tight text-[var(--md-on-surface)] sm:text-8xl">
              {{ formattedTime }}
            </h2>

            <div class="mt-8 flex flex-wrap items-center justify-center gap-3 sm:gap-4">
              <div class="flex items-center gap-2.5 rounded-full bg-[var(--md-surface-container)] px-5 py-2.5 text-base font-medium text-[var(--md-on-surface)]">
                <CloudSun class="h-5 w-5 text-[var(--md-primary)]" />
                <span>{{ store.weather.condition }}</span>
              </div>
              <div class="flex items-center gap-2 rounded-full bg-[var(--md-secondary-container)] px-5 py-2.5 text-base font-medium text-[var(--md-on-secondary-container)]">
                <Sun class="h-5 w-5" />
                <span>{{ store.weather.outdoorTemp }}° / {{ store.weather.indoorTemp }}°C</span>
              </div>
              <div class="flex items-center gap-2 rounded-full bg-[var(--md-tertiary-container)] px-5 py-2.5 text-base font-medium text-[var(--md-on-tertiary-container)]">
                <Droplets class="h-5 w-5" />
                <span>{{ store.weather.humidity }}%</span>
              </div>
            </div>
          </div>
        </Transition>
      </div>

      <!-- Dolna lewa kapsula mowy M3 -->
      <div class="mt-6 flex items-end lg:mt-0 lg:h-[40%] lg:w-[41%]">
        <button
          @pointerdown="startHoldVoice"
          @pointerup="stopHoldVoice"
          @pointercancel="stopHoldVoice"
          @pointerleave="isHoldingMic && stopHoldVoice()"
          class="flex h-16 w-full select-none items-center gap-3.5 rounded-full px-3 pr-6 text-left touch-none"
          :class="[
            MOTION.snappy,
            MOTION.press,
            isHoldingMic || store.voiceState === 'listening'
              ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md'
              : 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]',
          ]"
        >
          <span
            class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full"
            :class="isHoldingMic || store.voiceState === 'listening' ? 'bg-[var(--md-surface-lowest)] text-[var(--md-primary)]' : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]'"
          >
            <Sparkles class="h-4 w-4" />
          </span>
          <span class="truncate text-sm font-medium">
            {{ isHoldingMic ? "Słucham... puść aby wysłać" : store.voiceHint }}
          </span>
        </button>
      </div>
    </div>
  </div>
</template>
