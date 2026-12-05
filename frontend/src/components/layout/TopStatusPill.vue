<script setup lang="ts">
import { useAppStore } from "@/stores/appStore"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"

const appStore = useAppStore()
const homeStore = useHomeStore()
</script>

<template>
  <div
    class="flex h-12 shrink-0 items-center justify-between gap-2 rounded-[20px] bg-[var(--md-surface-container)] px-3.5 shadow-md"
    :class="MOTION.colorFlow"
  >
    <button
      type="button"
      @click="appStore.settingsOpen = true"
      title="Status połączenia z serwerem"
      class="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)] hover:text-[var(--md-on-surface)]"
    >
      <span
        class="h-2.5 w-2.5 rounded-full"
        :class="appStore.isServerConnected ? 'bg-emerald-400' : 'bg-amber-400'"
      ></span>
      <span>HomeDock</span>
    </button>

    <div class="flex items-center gap-1.5">
      <button
        type="button"
        @click="homeStore.cycleProfile()"
        title="Zmień aktywny profil"
        class="flex h-7 items-center gap-1.5 rounded-[12px] bg-[var(--md-surface-high)] px-2.5 text-xs font-bold text-[var(--md-on-surface)]"
        :class="MOTION.button"
      >
        <span
          class="h-2 w-2 rounded-full"
          :style="{ backgroundColor: homeStore.activeProfile.seed }"
        ></span>
        <span>{{ homeStore.activeProfile.name }}</span>
      </button>

      <span class="rounded-[12px] bg-[var(--md-primary-container)] px-2.5 py-1 text-xs font-bold text-[var(--md-on-primary-container)]">
        {{ homeStore.weather.indoorTemp }}°C · {{ homeStore.weather.humidity }}%
      </span>
    </div>
  </div>
</template>
