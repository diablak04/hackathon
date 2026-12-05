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
    class="flex h-full min-h-[calc(100vh-2rem)] cursor-pointer flex-col items-center justify-between rounded-[36px] bg-white p-10 text-center shadow-[0_2px_12px_rgba(0,0,0,0.04)] lg:min-h-0"
    :class="MOTION.press"
  >
    <div class="flex w-full max-w-4xl items-center justify-between text-sm text-zinc-400">
      <span class="rounded-full bg-zinc-100 px-4 py-1.5 font-medium text-zinc-600">
        {{ store.activeProfile.name }} · Tryb pasywny
      </span>
      <span class="flex items-center gap-1.5 rounded-full bg-zinc-100 px-4 py-1.5 font-medium text-zinc-600">
        <BatteryCharging class="h-4 w-4 text-emerald-600" />
        80%
      </span>
    </div>

    <div class="flex flex-col items-center">
      <p class="text-xl capitalize text-zinc-400">{{ formattedDate }}</p>
      <h1 class="mt-2 text-8xl font-semibold tracking-tight text-zinc-900 sm:text-9xl">
        {{ formattedTime }}
      </h1>
      <div class="mt-8 flex flex-wrap items-center justify-center gap-6 text-lg text-zinc-500">
        <span class="flex items-center gap-2">
          <CloudSun class="h-5 w-5 text-amber-500" />
          {{ store.weather.outdoorTemp }}°C / {{ store.weather.indoorTemp }}°C
        </span>
        <span class="flex items-center gap-2">
          <Droplets class="h-5 w-5 text-sky-500" />
          {{ store.weather.humidity }}%
        </span>
        <span v-if="!taskStore.isGuestMode" class="flex items-center gap-2">
          <CheckSquare class="h-5 w-5 text-zinc-700" />
          {{ taskStore.pendingCount }} do zrobienia
        </span>
      </div>
    </div>

    <div class="flex items-center gap-3 rounded-full bg-zinc-100 px-6 py-3 text-sm text-zinc-500">
      <span class="relative flex h-2.5 w-2.5">
        <span class="absolute inline-flex h-full w-full animate-ping rounded-full bg-zinc-900 opacity-40"></span>
        <span class="relative inline-flex h-2.5 w-2.5 rounded-full bg-zinc-900"></span>
      </span>
      <span>Dotknij ekran lub powiedz „Hej Dom”</span>
    </div>
  </main>
</template>
