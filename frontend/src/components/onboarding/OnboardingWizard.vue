<script setup lang="ts">
import { ref, computed, onMounted, watch } from "vue"
import { useAppStore } from "@/stores/appStore"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import {
  Server,
  ShieldCheck,
  ShieldAlert,
  Sparkles,
  RefreshCw,
  ArrowRight,
  ArrowLeft,
  CheckCircle2,
  XCircle,
  SkipForward,
  Cpu,
} from "@lucide/vue"

const appStore = useAppStore()
const homeStore = useHomeStore()

const serverUrlInput = ref(appStore.serverUrl)
const totalSteps = 3

const rootBadge = computed(() => {
  const s = appStore.rootInfo.status
  if (s === "granted") {
    return {
      label: "Przydzielono Root",
      classes: "bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]",
    }
  }
  if (s === "available") {
    return {
      label: "Wykryto mostek · Opcjonalny",
      classes: "bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]",
    }
  }
  if (s === "denied") {
    return {
      label: "Odmówiono",
      classes: "bg-red-500/20 text-red-300",
    }
  }
  return {
    label: "Niedostępny w tym środowisku",
    classes: "bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]",
  }
})

async function handleVerifyServer() {
  appStore.updateServerUrl(serverUrlInput.value)
  await appStore.verifyServer(serverUrlInput.value)
}

function handleDetectRoot() {
  appStore.detectRoot()
}

function handleToggleRootGrant() {
  if (appStore.rootEnabled && appStore.rootInfo.status === "granted") {
    appStore.disableRootAccess()
  } else {
    appStore.grantRootAccess()
  }
}

function nextStep() {
  if (appStore.onboardingStep < totalSteps - 1) {
    appStore.onboardingStep += 1
  } else {
    finishOnboarding()
  }
}

function prevStep() {
  if (appStore.onboardingStep > 0) {
    appStore.onboardingStep -= 1
  }
}

function skipStep() {
  if (appStore.onboardingStep === 1) {
    appStore.disableRootAccess()
  }
  nextStep()
}

function finishOnboarding() {
  appStore.updateServerUrl(serverUrlInput.value)
  appStore.completeOnboarding()
}

watch(
  () => appStore.onboardingStep,
  (step) => {
    if (step === 1) {
      appStore.detectRoot()
    }
  }
)

onMounted(() => {
  appStore.detectRoot()
})
</script>

<template>
  <div class="flex h-full w-full items-center justify-center p-2 lg:p-6">
    <div
      class="flex w-full max-w-3xl flex-col justify-between rounded-[36px] bg-[var(--md-surface-container)] p-6 shadow-2xl shadow-black/30 lg:p-10"
      :class="MOTION.colorFlow"
    >
      <!-- Nagłówek kreatora -->
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-3">
          <div class="flex h-11 w-11 items-center justify-center rounded-[18px] bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
            <Sparkles class="h-5 w-5" />
          </div>
          <div>
            <p class="text-xs font-bold uppercase tracking-wider text-[var(--md-primary)]">
              Pierwsze uruchomienie
            </p>
            <h1 class="text-lg font-bold text-[var(--md-on-surface)]">
              Podstawowa konfiguracja HomeDock
            </h1>
          </div>
        </div>

        <div class="flex items-center gap-3">
          <div class="flex items-center gap-1.5">
            <span
              v-for="idx in totalSteps"
              :key="idx"
              class="h-2.5 transition-all duration-300"
              :class="[
                appStore.onboardingStep === idx - 1
                  ? 'w-7 rounded-full bg-[var(--md-primary)]'
                  : appStore.onboardingStep > idx - 1
                  ? 'w-2.5 rounded-full bg-[var(--md-primary)]/60'
                  : 'w-2.5 rounded-full bg-[var(--md-surface-highest)]',
              ]"
            ></span>
          </div>

          <button
            type="button"
            @click="finishOnboarding"
            class="flex items-center gap-1.5 rounded-[18px] bg-[var(--md-surface-high)] px-3.5 py-2 text-xs font-bold text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-highest)]"
            :class="MOTION.button"
          >
            <SkipForward class="h-3.5 w-3.5" />
            Pomiń całość
          </button>
        </div>
      </div>

      <!-- Treść aktywnego kroku -->
      <div class="my-8 min-h-[290px] flex flex-col justify-center">
        <Transition
          mode="out-in"
          :enter-active-class="MOTION.viewSwap.enterActive"
          :enter-from-class="MOTION.viewSwap.enterFrom"
          :enter-to-class="MOTION.viewSwap.enterTo"
          :leave-active-class="MOTION.viewSwap.leaveActive"
          :leave-from-class="MOTION.viewSwap.leaveFrom"
          :leave-to-class="MOTION.viewSwap.leaveTo"
        >
          <!-- KROK 1: Serwer (szkielet pod przyszłe parowanie) -->
          <div v-if="appStore.onboardingStep === 0" key="step-server" class="space-y-5">
            <div class="flex items-start gap-4">
              <div class="flex h-14 w-14 shrink-0 items-center justify-center rounded-[22px] bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]">
                <Server class="h-7 w-7" />
              </div>
              <div>
                <span class="rounded-[14px] bg-[var(--md-surface-high)] px-2.5 py-0.5 text-[11px] font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
                  Ekran 1 z 3 · Szkic pod rozbudowę
                </span>
                <h2 class="mt-2 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
                  Połączenie z serwerem HomeDock
                </h2>
                <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
                  Aplikacja działa jako czysty klient frontendowy. Wskaż adres serwera lub pomiń ten krok i skonfiguruj go później w ustawieniach.
                </p>
              </div>
            </div>

            <div class="rounded-[24px] bg-[var(--md-surface-low)] p-4 sm:p-5 space-y-3">
              <label class="block text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
                Adres serwera backendowego
              </label>
              <div class="flex flex-col gap-2.5 sm:flex-row">
                <input
                  v-model="serverUrlInput"
                  type="url"
                  placeholder="http://192.168.1.100:8080"
                  class="h-12 flex-1 rounded-[18px] bg-[var(--md-surface-high)] px-4 text-sm font-medium text-[var(--md-on-surface)] placeholder:text-[var(--md-on-surface-variant)] focus:outline-none focus:ring-2 focus:ring-[var(--md-primary)]"
                />
                <button
                  type="button"
                  @click="handleVerifyServer"
                  :disabled="appStore.checkingServer"
                  class="flex h-12 items-center justify-center gap-2 rounded-[20px] bg-[var(--md-secondary-container)] px-5 text-xs font-bold text-[var(--md-on-secondary-container)] disabled:opacity-60"
                  :class="MOTION.button"
                >
                  <RefreshCw class="h-4 w-4" :class="appStore.checkingServer ? 'animate-spin' : ''" />
                  Sprawdź połączenie
                </button>
              </div>

              <div class="flex items-center gap-2 text-xs font-semibold">
                <template v-if="appStore.serverReachable === true">
                  <CheckCircle2 class="h-4 w-4 text-emerald-400" />
                  <span class="text-emerald-300">Serwer odpowiada prawidłowo</span>
                </template>
                <template v-else-if="appStore.serverReachable === false">
                  <XCircle class="h-4 w-4 text-amber-400" />
                  <span class="text-amber-300">Brak odpowiedzi serwera — możesz mimo to pominąć ten ekran</span>
                </template>
                <template v-else>
                  <span class="text-[var(--md-on-surface-variant)]">
                    Docelowo pojawi się tu automatyczne wykrywanie serwera w sieci LAN.
                  </span>
                </template>
              </div>
            </div>
          </div>

          <!-- KROK 2: Wykrywanie i opcjonalne przydzielenie roota -->
          <div v-else-if="appStore.onboardingStep === 1" key="step-root" class="space-y-5">
            <div class="flex items-start gap-4">
              <div class="flex h-14 w-14 shrink-0 items-center justify-center rounded-[22px] bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
                <ShieldCheck v-if="appStore.rootInfo.status === 'granted'" class="h-7 w-7" />
                <ShieldAlert v-else class="h-7 w-7" />
              </div>
              <div>
                <span class="rounded-[14px] bg-[var(--md-surface-high)] px-2.5 py-0.5 text-[11px] font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
                  Ekran 2 z 3 · Opcjonalne uprawnienia
                </span>
                <h2 class="mt-2 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
                  Dostęp Root urządzenia
                </h2>
                <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
                  Wykrywanie natywnego mostka AndroidRoot pozwala sterować jasnością ekranu, limitem ładowania (80%) i wybudzaniem. Przydzielenie jest całkowicie opcjonalne.
                </p>
              </div>
            </div>

            <div class="rounded-[24px] bg-[var(--md-surface-low)] p-5 space-y-4">
              <div class="flex flex-wrap items-center justify-between gap-3">
                <div class="flex items-center gap-2.5">
                  <Cpu class="h-5 w-5 text-[var(--md-primary)]" />
                  <div>
                    <p class="text-sm font-bold text-[var(--md-on-surface)]">
                      {{ appStore.rootInfo.hasNativeBridge ? "Wykryto mostek AndroidRoot" : "Tryb standardowy (bez AndroidRoot)" }}
                    </p>
                    <p class="text-xs text-[var(--md-on-surface-variant)]">
                      {{ appStore.rootInfo.message }}
                    </p>
                  </div>
                </div>

                <span class="rounded-[16px] px-3 py-1 text-xs font-bold" :class="rootBadge.classes">
                  {{ rootBadge.label }}
                </span>
              </div>

              <div v-if="appStore.rootInfo.capabilities.length > 0" class="flex flex-wrap gap-1.5">
                <span
                  v-for="cap in appStore.rootInfo.capabilities"
                  :key="cap"
                  class="rounded-[12px] bg-[var(--md-surface-high)] px-3 py-1 text-xs font-semibold text-[var(--md-on-surface)]"
                >
                  {{ cap }}
                </span>
              </div>

              <div class="flex flex-wrap items-center gap-3 pt-1">
                <button
                  type="button"
                  @click="handleToggleRootGrant"
                  :disabled="!appStore.rootInfo.hasNativeBridge || appStore.rootInfo.status === 'unavailable'"
                  class="flex h-11 items-center gap-2 rounded-[20px] px-5 text-xs font-bold disabled:cursor-not-allowed disabled:opacity-45"
                  :class="[
                    MOTION.button,
                    appStore.rootEnabled && appStore.rootInfo.status === 'granted'
                      ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
                      : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
                  ]"
                >
                  <ShieldCheck class="h-4 w-4" />
                  {{
                    appStore.rootEnabled && appStore.rootInfo.status === "granted"
                      ? "Cofnij przydzielony Root"
                      : "Przydziel dostęp Root"
                  }}
                </button>

                <button
                  type="button"
                  @click="handleDetectRoot"
                  class="flex h-11 items-center gap-2 rounded-[20px] bg-[var(--md-surface-high)] px-4 text-xs font-bold text-[var(--md-on-surface)] hover:bg-[var(--md-surface-highest)]"
                  :class="MOTION.button"
                >
                  <RefreshCw class="h-3.5 w-3.5" />
                  Wykryj ponownie
                </button>
              </div>
            </div>
          </div>

          <!-- KROK 3: Placeholder pod profil / stanowisko -->
          <div v-else key="step-profile" class="space-y-5">
            <div class="flex items-start gap-4">
              <div class="flex h-14 w-14 shrink-0 items-center justify-center rounded-[22px] bg-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]">
                <Sparkles class="h-7 w-7" />
              </div>
              <div>
                <span class="rounded-[14px] bg-[var(--md-surface-high)] px-2.5 py-0.5 text-[11px] font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
                  Ekran 3 z 3 · Szkic pod rozbudowę
                </span>
                <h2 class="mt-2 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
                  Profil startowy i personalizacja
                </h2>
                <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
                  Miejsce na przyszłą konfigurację pokoju, trybu kiosku i motywu. Możesz wybrać domyślny profil lub pominąć ten krok.
                </p>
              </div>
            </div>

            <div class="rounded-[24px] bg-[var(--md-surface-low)] p-5">
              <p class="mb-3 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
                Wybierz profil startowy (opcjonalnie)
              </p>
              <div class="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
                <button
                  v-for="(profile, idx) in homeStore.profiles"
                  :key="profile.name"
                  type="button"
                  @click="homeStore.setProfile(idx)"
                  class="flex items-center gap-3 p-3 text-left"
                  :class="[
                    MOTION.button,
                    MOTION.morphShape(homeStore.activeProfileIndex === idx),
                    homeStore.activeProfileIndex === idx
                      ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md'
                      : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-surface-highest)]',
                  ]"
                >
                  <span
                    class="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl text-xs font-black text-white"
                    :style="{ backgroundColor: profile.seed }"
                  >
                    {{ profile.short }}
                  </span>
                  <span class="truncate text-xs font-bold">{{ profile.name }}</span>
                </button>
              </div>
            </div>
          </div>
        </Transition>
      </div>

      <!-- Stopka z nawigacją kroków -->
      <div class="flex flex-wrap items-center justify-between gap-3 border-t border-[var(--md-outline-variant)]/40 pt-5">
        <button
          type="button"
          @click="prevStep"
          :disabled="appStore.onboardingStep === 0"
          class="flex h-12 items-center gap-2 rounded-[22px] bg-[var(--md-surface-high)] px-5 text-sm font-bold text-[var(--md-on-surface)] disabled:pointer-events-none disabled:opacity-35"
          :class="MOTION.button"
        >
          <ArrowLeft class="h-4 w-4" />
          Wstecz
        </button>

        <div class="flex items-center gap-2.5">
          <button
            type="button"
            @click="skipStep"
            class="flex h-12 items-center gap-2 rounded-[22px] bg-[var(--md-surface-high)] px-5 text-sm font-bold text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-highest)]"
            :class="MOTION.button"
          >
            Pomiń
          </button>

          <button
            type="button"
            @click="nextStep"
            class="flex h-12 items-center gap-2 rounded-[24px] bg-[var(--md-primary)] px-6 text-sm font-bold text-[var(--md-on-primary)] shadow-md"
            :class="MOTION.button"
          >
            <span>{{ appStore.onboardingStep === totalSteps - 1 ? "Zakończ" : "Dalej" }}</span>
            <ArrowRight class="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
