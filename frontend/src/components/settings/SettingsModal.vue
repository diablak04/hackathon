<script setup lang="ts">
import { ref, watch } from "vue"
import { useAppStore } from "@/stores/appStore"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import { X, Server, ShieldCheck, RefreshCw, RotateCcw, Users } from "@lucide/vue"

const appStore = useAppStore()
const homeStore = useHomeStore()

const serverInput = ref(appStore.serverUrl)

watch(
  () => appStore.settingsOpen,
  (open) => {
    if (open) {
      serverInput.value = appStore.serverUrl
      appStore.detectRoot()
    }
  }
)

async function saveAndTestServer() {
  appStore.updateServerUrl(serverInput.value)
  await appStore.verifyServer(serverInput.value)
}

function toggleRoot() {
  if (appStore.rootEnabled && appStore.rootInfo.status === "granted") {
    appStore.disableRootAccess()
  } else {
    appStore.grantRootAccess()
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="appStore.settingsOpen"
      class="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4 backdrop-blur-sm"
      @click.self="appStore.settingsOpen = false"
    >
      <div
        class="w-full max-w-xl rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-2xl shadow-black/40 space-y-5"
        :class="MOTION.colorFlow"
      >
        <div class="flex items-center justify-between">
          <div>
            <p class="text-xs font-bold uppercase tracking-wider text-[var(--md-primary)]">
              HomeDock
            </p>
            <h2 class="text-xl font-bold text-[var(--md-on-surface)]">Ustawienia</h2>
          </div>
          <button
            type="button"
            @click="appStore.settingsOpen = false"
            class="flex h-10 w-10 items-center justify-center rounded-[14px] bg-[var(--md-surface-high)] text-[var(--md-on-surface)]"
            :class="MOTION.button"
          >
            <X class="h-5 w-5" />
          </button>
        </div>

        <!-- Profil domownika -->
        <div class="rounded-[24px] bg-[var(--md-surface-low)] p-4 space-y-3">
          <div class="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            <Users class="h-4 w-4 text-[var(--md-primary)]" />
            Aktywny profil
          </div>
          <div class="grid grid-cols-2 gap-2 sm:grid-cols-4">
            <button
              v-for="(profile, idx) in homeStore.profiles"
              :key="profile.name"
              type="button"
              @click="homeStore.setProfile(idx)"
              class="flex items-center gap-2.5 p-2.5 text-left"
              :class="[
                MOTION.button,
                MOTION.morphShape(homeStore.activeProfileIndex === idx),
                homeStore.activeProfileIndex === idx
                  ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]'
                  : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)]',
              ]"
            >
              <span
                class="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-black text-white"
                :style="{ backgroundColor: profile.seed }"
              >
                {{ profile.short }}
              </span>
              <span class="truncate text-xs font-bold">{{ profile.name }}</span>
            </button>
          </div>
        </div>

        <!-- Adres serwera -->
        <div class="rounded-[24px] bg-[var(--md-surface-low)] p-4 space-y-3">
          <div class="flex items-center justify-between">
            <span class="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
              <Server class="h-4 w-4 text-[var(--md-primary)]" />
              Serwer backendowy
            </span>
            <span
              class="rounded-[12px] px-2.5 py-0.5 text-[11px] font-bold"
              :class="appStore.isServerConnected ? 'bg-emerald-500/20 text-emerald-300' : 'bg-amber-500/20 text-amber-300'"
            >
              {{ appStore.isServerConnected ? "Połączono" : "Offline" }}
            </span>
          </div>
          <div class="flex gap-2">
            <input
              v-model="serverInput"
              type="url"
              class="h-11 flex-1 rounded-[16px] bg-[var(--md-surface-high)] px-3.5 text-sm text-[var(--md-on-surface)] focus:outline-none focus:ring-2 focus:ring-[var(--md-primary)]"
            />
            <button
              type="button"
              @click="saveAndTestServer"
              class="flex h-11 items-center gap-1.5 rounded-[18px] bg-[var(--md-primary)] px-4 text-xs font-bold text-[var(--md-on-primary)]"
              :class="MOTION.button"
            >
              <RefreshCw class="h-3.5 w-3.5" :class="appStore.checkingServer ? 'animate-spin' : ''" />
              Połącz
            </button>
          </div>
        </div>

        <!-- Root -->
        <div class="rounded-[24px] bg-[var(--md-surface-low)] p-4 space-y-2.5">
          <div class="flex items-center justify-between">
            <span class="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
              <ShieldCheck class="h-4 w-4 text-[var(--md-primary)]" />
              Dostęp Root
            </span>
            <span class="text-xs font-bold text-[var(--md-on-surface)]">
              {{ appStore.rootInfo.status === "granted" ? "Aktywny" : appStore.rootInfo.status === "available" ? "Dostępny" : "Brak" }}
            </span>
          </div>
          <p class="text-xs text-[var(--md-on-surface-variant)]">
            {{ appStore.rootInfo.message }}
          </p>
          <div class="flex gap-2 pt-1">
            <button
              type="button"
              @click="toggleRoot"
              :disabled="!appStore.rootInfo.hasNativeBridge || appStore.rootInfo.status === 'unavailable'"
              class="rounded-[16px] bg-[var(--md-secondary-container)] px-3.5 py-2 text-xs font-bold text-[var(--md-on-secondary-container)] disabled:opacity-40"
              :class="MOTION.button"
            >
              {{ appStore.rootEnabled && appStore.rootInfo.status === "granted" ? "Wyłącz Root" : "Przydziel Root" }}
            </button>
            <button
              type="button"
              @click="appStore.detectRoot()"
              class="rounded-[16px] bg-[var(--md-surface-high)] px-3.5 py-2 text-xs font-bold text-[var(--md-on-surface)]"
              :class="MOTION.button"
            >
              Odśwież wykrywanie
            </button>
          </div>
        </div>

        <div class="flex items-center justify-between pt-1">
          <button
            type="button"
            @click="appStore.reopenOnboarding()"
            class="flex items-center gap-2 rounded-[18px] bg-[var(--md-surface-high)] px-4 py-2.5 text-xs font-bold text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-highest)]"
            :class="MOTION.button"
          >
            <RotateCcw class="h-3.5 w-3.5" />
            Uruchom kreator startowy
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>
