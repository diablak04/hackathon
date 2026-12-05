<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { ShieldCheck, ShieldAlert, Camera, Home, RotateCcw, Check } from "@lucide/vue"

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
          <ShieldAlert v-if="store.systemState.rootStatus === 'denied'" class="h-7 w-7 text-red-400" />
          <ShieldCheck v-else class="h-7 w-7 text-[var(--md-primary)]" />
          <h3 class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Dostęp Root</h3>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
            Sterowanie ładowaniem i jasnością ekranu.
          </p>
        </div>
        <button
          :disabled="store.systemState.rootStatus === 'granted' || store.systemState.rootStatus === 'denied' || store.systemState.rootStatus === 'checking'"
          @click="androidBridge.requestRoot()"
          class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold disabled:active:scale-100"
          :class="[
            MOTION.button,
            MOTION.morphShape(store.systemState.rootStatus === 'granted'),
            store.systemState.rootStatus === 'denied'
              ? 'cursor-not-allowed bg-red-500/20 text-red-300 ring-1 ring-red-500/30'
              : store.systemState.rootStatus === 'granted'
              ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
              : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
          ]"
        >
          <Check v-if="store.systemState.rootStatus === 'granted'" class="h-4 w-4" />
          <span>
            {{
              store.systemState.rootStatus === "granted"
                ? "Root aktywny"
                : store.systemState.rootStatus === "denied"
                ? "Odmówiono Roota"
                : store.systemState.rootStatus === "checking"
                ? "Sprawdzanie..."
                : "Przyznaj Root"
            }}
          </span>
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
          :disabled="store.systemState.cameraGranted && store.systemState.micGranted"
          @click="androidBridge.requestAppPermissions()"
          class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold disabled:active:scale-100"
          :class="[
            MOTION.button,
            MOTION.morphShape(store.systemState.cameraGranted && store.systemState.micGranted),
            store.systemState.cameraGranted && store.systemState.micGranted
              ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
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
          :disabled="store.systemState.isDefaultLauncher"
          @click="androidBridge.requestLauncherRole()"
          class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold disabled:active:scale-100"
          :class="[
            MOTION.button,
            MOTION.morphShape(store.systemState.isDefaultLauncher),
            store.systemState.isDefaultLauncher
              ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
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
