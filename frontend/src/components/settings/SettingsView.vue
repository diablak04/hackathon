<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { ShieldCheck, Camera, Home, RotateCcw, Check } from "@lucide/vue"

const store = useHomeStore()
</script>

<template>
  <div class="flex flex-1 flex-col gap-5 rounded-[32px] bg-[var(--md-surface-container)] p-7 shadow-xl shadow-black/20 overflow-y-auto min-h-0">
    <div>
      <h2 class="text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
        Ustawienia systemu
      </h2>
      <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
        Zarządzaj uprawnieniami Androida oraz trybem Launchera tabletu.
      </p>
    </div>

    <div class="grid grid-cols-1 gap-4 md:grid-cols-3">
      <div class="flex flex-col justify-between rounded-[28px] bg-[var(--md-surface-high)] p-6">
        <div>
          <ShieldCheck class="h-7 w-7 text-[var(--md-primary)]" />
          <h3 class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Dostęp Root</h3>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
            Sterowanie ładowaniem i jasnością ekranu.
          </p>
        </div>
        <button
          @click="androidBridge.requestRoot()"
          class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold"
          :class="[
            MOTION.button,
            MOTION.morphShape(store.systemState.hasRoot),
            store.systemState.hasRoot
              ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
              : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
          ]"
        >
          <Check v-if="store.systemState.hasRoot" class="h-4 w-4" />
          <span>{{ store.systemState.hasRoot ? "Root aktywny" : "Przyznaj Root" }}</span>
        </button>
      </div>

      <div class="flex flex-col justify-between rounded-[28px] bg-[var(--md-surface-high)] p-6">
        <div>
          <Camera class="h-7 w-7 text-[var(--md-primary)]" />
          <h3 class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Kamera i mikrofon</h3>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
            Obsługa głosu oraz wykrywanie obecności.
          </p>
        </div>
        <button
          @click="androidBridge.requestAppPermissions()"
          class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold"
          :class="[
            MOTION.button,
            MOTION.morphShape(store.systemState.cameraGranted && store.systemState.micGranted),
            store.systemState.cameraGranted && store.systemState.micGranted
              ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
              : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
          ]"
        >
          <Check v-if="store.systemState.cameraGranted && store.systemState.micGranted" class="h-4 w-4" />
          <span>{{ store.systemState.cameraGranted && store.systemState.micGranted ? "Przyznane" : "Przyznaj uprawnienia" }}</span>
        </button>
      </div>

      <div class="flex flex-col justify-between rounded-[28px] bg-[var(--md-surface-high)] p-6">
        <div>
          <Home class="h-7 w-7 text-[var(--md-primary)]" />
          <h3 class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Domyślny Launcher</h3>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
            Uruchamia HomeDock jako ekran główny.
          </p>
        </div>
        <button
          @click="androidBridge.requestLauncherRole()"
          class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold"
          :class="[
            MOTION.button,
            MOTION.morphShape(store.systemState.isDefaultLauncher),
            store.systemState.isDefaultLauncher
              ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
              : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
          ]"
        >
          <Check v-if="store.systemState.isDefaultLauncher" class="h-4 w-4" />
          <span>{{ store.systemState.isDefaultLauncher ? "Aktywny Launcher" : "Ustaw jako Launcher" }}</span>
        </button>
      </div>
    </div>

    <div class="mt-auto flex justify-end pt-2">
      <button
        @click="androidBridge.resetOnboarding()"
        class="flex h-12 items-center gap-2 rounded-[20px] bg-[var(--md-surface-high)] px-5 text-sm font-bold text-[var(--md-on-surface-variant)] hover:bg-[var(--md-secondary-container)]"
        :class="MOTION.button"
      >
        <RotateCcw class="h-4 w-4" />
        <span>Otwórz kreator wstępny</span>
      </button>
    </div>
  </div>
</template>
