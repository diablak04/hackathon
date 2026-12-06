<script setup lang="ts">
import { computed } from "vue"
import { useNow } from "@vueuse/core"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import ExpressiveMicButton from "./ExpressiveMicButton.vue"
import { CloudSun, Sun, Moon, Cloud, CloudFog, CloudRain, CloudSnow, CloudLightning, Droplets, Thermometer, House } from "@lucide/vue"

const store = useHomeStore()
const ICONS = { sun: Sun, moon: Moon, "cloud-sun": CloudSun, cloud: Cloud, fog: CloudFog, rain: CloudRain, snow: CloudSnow, storm: CloudLightning } as const
const weatherIcon = computed(() => ICONS[store.weather.icon as keyof typeof ICONS] ?? Cloud)
const now = useNow()

const hoursText = computed(() =>
  String(now.value.getHours()).padStart(2, "0")
)
const minutesText = computed(() =>
  String(now.value.getMinutes()).padStart(2, "0")
)
const weekdayText = computed(() =>
  now.value.toLocaleDateString("pl-PL", { weekday: "long" })
)
const dayMonthText = computed(() =>
  now.value.toLocaleDateString("pl-PL", { day: "numeric", month: "long" })
)
</script>

<template>
  <div class="relative flex h-full w-full flex-col">
    <!-- Bezszwowa bryla L-ksztaltna w bogatym tonie surface-container -->
    <div class="pointer-events-none hidden lg:block absolute inset-0">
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

    <div class="relative z-10 flex h-full w-full flex-col justify-between rounded-[34px] bg-[var(--md-surface-container)] p-6 lg:bg-transparent lg:p-8">
      <!-- Gora: Wyrazisty Zegar + czysta dwuliniowa/prosta Data (ZERO WSZYSCY, ZERO kropek!) -->
      <div class="flex flex-1 flex-col items-center justify-center text-center lg:h-[60%] lg:flex-none">
        <p class="text-lg font-medium capitalize tracking-wide text-[var(--md-on-surface-variant)] sm:text-xl">
          {{ weekdayText }}, {{ dayMonthText }}
        </p>

        <h2 class="mt-2 flex items-baseline justify-center text-[5.75rem] font-black leading-none tracking-tighter tabular-nums sm:text-[7.5rem] lg:text-[8.5rem]">
          <span class="text-[var(--md-on-surface)]">{{ hoursText }}</span>
          <span class="mx-1 text-[var(--md-primary)]">:</span>
          <span class="text-[var(--md-on-surface)]">{{ minutesText }}</span>
        </h2>

        <div class="mt-6 flex flex-wrap items-center justify-center gap-3">
          <!-- pogoda na zewnatrz (Open-Meteo przez serwer) -->
          <div class="flex items-center gap-2 rounded-[18px] bg-[var(--md-surface-high)] px-4 py-2 text-sm font-semibold text-[var(--md-on-surface)]" :title="store.weather.place">
            <component :is="weatherIcon" class="h-4 w-4 text-[var(--md-primary)]" />
            <span>{{ store.weather.condition }}<template v-if="store.weather.outdoorTemp != null"> · {{ store.weather.outdoorTemp }}°C</template></span>
          </div>
          <!-- w domu: nasz czujnik ESP32 (kropka = odczyt na zywo) -->
          <div
            v-if="store.weather.indoorTemp != null"
            class="flex items-center gap-2 rounded-[18px] bg-[var(--md-secondary-container)] px-4 py-2 text-sm font-bold text-[var(--md-on-secondary-container)]"
            title="Czujnik temperatury w domu (ESP32)"
          >
            <House class="h-4 w-4" />
            <span>W domu {{ store.weather.indoorTemp }}°C</span>
            <span class="h-2 w-2 animate-pulse rounded-full bg-emerald-400"></span>
          </div>
          <div v-else class="flex items-center gap-2 rounded-[18px] bg-[var(--md-surface-high)] px-4 py-2 text-sm font-semibold text-[var(--md-on-surface-variant)]">
            <Thermometer class="h-4 w-4" />
            <span>Czujnik w domu offline</span>
          </div>
          <div
            v-if="store.weather.humidity != null"
            class="flex items-center gap-2 rounded-[18px] bg-[var(--md-tertiary-container)] px-4 py-2 text-sm font-bold text-[var(--md-on-tertiary-container)]"
          >
            <Droplets class="h-4 w-4" />
            <span>{{ store.weather.humidity }}%</span>
          </div>
        </div>
      </div>

      <!-- Dol-lewo: JEDEN duzy wyrazisty przycisk mikrofonu w strefie kciuka -->
      <div class="mt-4 flex items-center justify-center lg:mt-0 lg:h-[40%] lg:w-[45%]">
        <ExpressiveMicButton />
      </div>
    </div>
  </div>
</template>
