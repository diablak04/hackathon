<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { useAppStore } from "@/stores/appStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import { Thermometer, Droplets, Wind, Server } from "@lucide/vue"

const homeStore = useHomeStore()
const appStore = useAppStore()
</script>

<template>
  <div class="flex flex-1 flex-row gap-3 lg:gap-4 h-full min-h-0 min-w-0 overflow-hidden w-full">
    <section
      class="flex flex-1 flex-col justify-between rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 lg:p-8"
      :class="MOTION.colorFlow"
    >
      <div class="flex items-center justify-between">
        <div>
          <p class="text-xs font-bold uppercase tracking-wider text-[var(--md-primary)]">
            Środowisko i czujniki
          </p>
          <h2 class="mt-1 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
            Klimat w domu
          </h2>
        </div>

        <span
          class="rounded-[18px] px-3.5 py-1 text-xs font-bold"
          :class="appStore.isServerConnected ? 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]'"
        >
          {{ appStore.isServerConnected ? "Dane z serwera" : "Oczekuje na serwer" }}
        </span>
      </div>

      <div class="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div class="rounded-[26px] bg-[var(--md-surface-high)] p-5">
          <div class="flex items-center gap-2 text-xs font-bold uppercase text-[var(--md-on-surface-variant)]">
            <Thermometer class="h-4 w-4 text-[var(--md-primary)]" />
            Wewnątrz
          </div>
          <p class="mt-3 text-4xl font-black text-[var(--md-on-surface)]">
            {{ homeStore.weather.indoorTemp }}°C
          </p>
        </div>

        <div class="rounded-[26px] bg-[var(--md-surface-high)] p-5">
          <div class="flex items-center gap-2 text-xs font-bold uppercase text-[var(--md-on-surface-variant)]">
            <Droplets class="h-4 w-4 text-[var(--md-primary)]" />
            Wilgotność
          </div>
          <p class="mt-3 text-4xl font-black text-[var(--md-on-surface)]">
            {{ homeStore.weather.humidity }}%
          </p>
        </div>

        <div class="rounded-[26px] bg-[var(--md-surface-high)] p-5">
          <div class="flex items-center gap-2 text-xs font-bold uppercase text-[var(--md-on-surface-variant)]">
            <Wind class="h-4 w-4 text-[var(--md-primary)]" />
            Na zewnątrz
          </div>
          <p class="mt-3 text-4xl font-black text-[var(--md-on-surface)]">
            {{ homeStore.weather.outdoorTemp }}°C
          </p>
        </div>
      </div>

      <div class="flex items-center gap-3 rounded-[24px] bg-[var(--md-surface-low)] p-4 text-xs text-[var(--md-on-surface-variant)]">
        <Server class="h-4 w-4 shrink-0 text-[var(--md-primary)]" />
        <span>
          Widok gotowy pod synchronizację termostatów i czujników z serwera backendowego.
        </span>
      </div>
    </section>

    <aside class="flex shrink-0 flex-col gap-3 w-80 xl:w-[340px] min-h-0 overflow-hidden">
      <TopStatusPill />
      <div
        class="flex flex-1 flex-col justify-center rounded-[32px] bg-[var(--md-surface-container)] p-6 text-center shadow-xl shadow-black/25"
        :class="MOTION.colorFlow"
      >
        <p class="text-sm font-bold text-[var(--md-on-surface)]">Harmonogram klimatu</p>
        <p class="mt-1 text-xs text-[var(--md-on-surface-variant)]">
          Reguły ogrzewania i wentylacji zostaną podpięte do API serwera.
        </p>
      </div>
    </aside>
  </div>
</template>
