<script setup lang="ts">
import { useRouter } from "vue-router"
import { useSimulatorStore } from "@/store/simulatorStore"
import { MATERIAL_PRESETS, type ThemeMode } from "@/design-system/tokens"
import { mockFaceService } from "@/services/mocks"
import { t } from "@/i18n"
import DsButton from "@/design-system/components/DsButton.vue"
import DsCard from "@/design-system/components/DsCard.vue"
import DsChip from "@/design-system/components/DsChip.vue"
import { ArrowLeft } from "@lucide/vue"

const router = useRouter()
const sim = useSimulatorStore()
const modes: ThemeMode[] = ["dark", "light", "amoled"]
</script>

<template>
  <div class="h-[100dvh] w-screen overflow-y-auto bg-[var(--md-surface)] p-6 text-[var(--md-on-surface)]">
    <div class="mx-auto flex max-w-6xl flex-col gap-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-[32px] font-bold tracking-tight">{{ t("devKit.title") }}</h1>
          <p class="text-base text-[var(--md-on-surface-variant)]">{{ t("devKit.subtitle") }}</p>
        </div>
        <DsButton variant="tonal" @click="router.push('/')">
          <ArrowLeft class="h-5 w-5" />
          <span>{{ t("devKit.backToHome") }}</span>
        </DsButton>
      </div>

      <!-- Motyw i presety -->
      <DsCard>
        <h2 class="mb-4 text-[24px] font-bold">{{ t("devKit.themeHeading") }}</h2>
        <div class="flex flex-wrap gap-3">
          <DsChip
            v-for="mode in modes"
            :key="mode"
            :selected="sim.themeMode === mode"
            @click="sim.setTheme(mode)"
          >
            {{ t("devKit.modes." + mode) }}
          </DsChip>
        </div>
        <div class="mt-4 flex flex-wrap gap-2.5">
          <button
            v-for="preset in MATERIAL_PRESETS"
            :key="preset.id"
            type="button"
            @click="sim.setTheme(sim.themeMode, preset.hex)"
            class="flex min-h-[48px] items-center gap-2 rounded-full border px-4 text-sm font-semibold"
            :class="sim.seedHex === preset.hex ? 'border-[var(--md-primary)] bg-[var(--md-surface-high)]' : 'border-[var(--md-outline-variant)] bg-[var(--md-surface-low)]'"
          >
            <span class="h-4 w-4 rounded-full" :style="{ backgroundColor: preset.hex }"></span>
            <span>{{ preset.label }}</span>
          </button>
        </div>
      </DsCard>

      <!-- Stany przyciskow i chipow -->
      <DsCard>
        <h2 class="mb-4 text-[24px] font-bold">{{ t("devKit.statesHeading") }}</h2>
        <div class="flex flex-wrap items-center gap-3">
          <DsButton>{{ t("devKit.states.default") }}</DsButton>
          <DsButton force-pressed>{{ t("devKit.states.pressed") }}</DsButton>
          <DsButton force-focused>{{ t("devKit.states.focused") }}</DsButton>
          <DsButton selected>{{ t("devKit.states.selected") }}</DsButton>
          <DsButton disabled>{{ t("devKit.states.disabled") }}</DsButton>
          <DsButton loading>{{ t("devKit.states.loading") }}</DsButton>
          <DsButton error>{{ t("devKit.states.error") }}</DsButton>
          <DsButton variant="tonal">Tonal</DsButton>
          <DsButton variant="outlined">Outlined</DsButton>
        </div>
        <div class="mt-4 flex flex-wrap items-center gap-3">
          <DsChip>Chip domyślny</DsChip>
          <DsChip selected>Chip wybrany</DsChip>
          <DsChip tone="success">Online</DsChip>
          <DsChip tone="warning">Ostrzeżenie</DsChip>
          <DsChip tone="error">Błąd</DsChip>
          <DsChip disabled>Wyłączony</DsChip>
        </div>
      </DsCard>

      <!-- Symulator zdarzen -->
      <DsCard>
        <h2 class="mb-4 text-[24px] font-bold">{{ t("devKit.simulatorHeading") }}</h2>
        <div class="flex flex-wrap gap-3">
          <DsButton variant="tonal" @click="sim.forceServer('online')">{{ t("devKit.sim.forceServerOnline") }}</DsButton>
          <DsButton variant="danger" @click="sim.forceServer('offline')">{{ t("devKit.sim.forceServerOffline") }}</DsButton>
          <DsButton variant="outlined" @click="mockFaceService.emitRecognized('Anna')">{{ t("devKit.sim.recognizeAnna") }}</DsButton>
          <DsButton variant="outlined" @click="mockFaceService.emitUnknown()">{{ t("devKit.sim.recognizeUnknown") }}</DsButton>
          <DsButton variant="outlined" @click="mockFaceService.emitLost()">{{ t("devKit.sim.loseFace") }}</DsButton>
          <DsButton variant="tonal" @click="sim.pushTestNotification('Symulator', 'Testowe powiadomienie z panelu dev')">
            {{ t("devKit.sim.pushNotification") }}
          </DsButton>
          <DsButton variant="tonal" @click="sim.toggleMockMedia()">{{ t("devKit.sim.toggleMedia") }}</DsButton>
          <DsButton variant="danger" @click="sim.triggerDoorEvent()">{{ t("devKit.sim.doorAlert") }}</DsButton>
        </div>
      </DsCard>
    </div>
  </div>
</template>
