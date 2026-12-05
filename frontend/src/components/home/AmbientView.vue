<script setup lang="ts">
import { computed } from "vue"
import { useNow } from "@vueuse/core"
import { useHomeStore } from "@/stores/homeStore"
import { useTaskStore } from "@/stores/taskStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { BatteryCharging, CloudSun, Droplets, CheckSquare } from "@lucide/vue"

const store = useHomeStore()
const taskStore = useTaskStore()
const now = useNow()

const formattedTime = computed(() =>
  now.value.toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
)
const formattedDate = computed(() =>
  now.value.toLocaleDateString("pl-PL", { weekday: "long", day: "numeric", month: "long" })
)

function wakeFromAmbient() {
  store.isAmbient = false
  androidBridge.setBrightness(85)
}
</script>

<template>
  <main
    @click="wakeFromAmbient"
    class="flex h-full min-h-[calc(100vh-2rem)] cursor-pointer flex-col items-center justify-between rounded-[36px] bg-[var(--md-surface-container)] p-10 text-center shadow-2xl lg:min-h-0"
    :class="[MOTION.press, MOTION.colorFlow]"
  >
    <div class="flex w-full max-w-4xl items-center justify-between text-sm">
      <span class="rounded-full bg-[var(--md-secondary-container)] px-4 py-1.5 font-bold text-[var(--md-on-secondary-container)]">
        {{ store.activeProfile.name }} · Tryb pasywny
      </span>
      <span class="flex items-center gap-1.5 rounded-full bg-[var(--md-surface-high)] px-4 py-1.5 font-bold text-[var(--md-on-surface)]">
        <BatteryCharging class="h-4 w-4 text-[var(--md-primary)]" />
        80%
      </span>
    </div>

    <div class="flex flex-col items-center">
      <p class="text-xl font-medium capitalize text-[var(--md-on-surface-variant)]">{{ formattedDate }}</p>
      <h1 class="mt-2 text-8xl font-black tracking-tighter text-[var(--md-on-surface)] sm:text-9xl">
        {{ formattedTime }}
      </h1>
      <div class="mt-8 flex flex-wrap items-center justify-center gap-4 text-base">
        <span class="flex items-center gap-2 rounded-[18px] bg-[var(--md-surface-high)] px-4 py-2 font-semibold text-[var(--md-on-surface)]">
          <CloudSun class="h-5 w-5 text-[var(--md-primary)]" />
          {{ store.weather.outdoorTemp }}°C / {{ store.weather.indoorTemp }}°C
        </span>
        <span class="flex items-center gap-2 rounded-full bg-[var(--md-tertiary-container)] px-4 py-2 font-bold text-[var(--md-on-tertiary-container)]">
          <Droplets class="h-5 w-5" />
          {{ store.weather.humidity }}%
        </span>
        <span v-if="!taskStore.isGuestMode" class="flex items-center gap-2 rounded-[18px] bg-[var(--md-secondary-container)] px-4 py-2 font-bold text-[var(--md-on-secondary-container)]">
          <CheckSquare class="h-5 w-5" />
          {{ taskStore.pendingCount }} do zrobienia
        </span>
      </div>
    </div>

    <div class="flex items-center gap-3 rounded-full bg-[var(--md-primary-container)] px-6 py-3 text-sm font-bold text-[var(--md-on-primary-container)]">
      <span class="relative flex h-2.5 w-2.5">
        <span class="absolute inline-flex h-full w-full animate-ping rounded-full bg-[var(--md-primary)] opacity-75"></span>
        <span class="relative inline-flex h-2.5 w-2.5 rounded-full bg-[var(--md-primary)]"></span>
      </span>
      <span>Dotknij ekran lub powiedz „Hej Dom”</span>
    </div>
  </main>
</template>
