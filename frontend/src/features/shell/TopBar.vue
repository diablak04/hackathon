<script setup lang="ts">
import { ref, computed } from "vue"
import { useRouter } from "vue-router"
import { useHomeStore } from "@/stores/homeStore"
import { useSimulatorStore } from "@/store/simulatorStore"
import { MOTION } from "@/lib/motion"
import { t } from "@/i18n"
import DsChip from "@/design-system/components/DsChip.vue"
import { Sparkles, Bell, ChevronDown, User, Wrench, Moon } from "@lucide/vue"

const store = useHomeStore()
const sim = useSimulatorStore()
const router = useRouter()

const openPanel = ref<"none" | "server" | "notifications">("none")

const unreadCount = computed(() => sim.notifications.filter((n) => !n.read).length)

const serverChipTone = computed<"success" | "warning" | "error">(() => {
  if (sim.serverStatus.status === "online") return "success"
  if (sim.serverStatus.status === "connecting") return "warning"
  return "error"
})

const serverLabel = computed(() => {
  if (sim.serverStatus.status === "online") return t("shell.topbar.serverOnline")
  if (sim.serverStatus.status === "connecting") return t("shell.topbar.serverConnecting")
  return t("shell.topbar.serverOffline")
})

function togglePanel(target: "server" | "notifications") {
  if (openPanel.value === target) {
    openPanel.value = "none"
    return
  }
  openPanel.value = target
  if (target === "notifications") sim.markAllNotificationsRead()
}
</script>

<template>
  <header class="relative flex h-[64px] shrink-0 items-center justify-between gap-3 rounded-[28px] bg-[var(--md-surface-container)] px-4">
    <!-- Lewa strona: Logo wyrownane z siatka + stan serwera + profil -->
    <div class="flex min-w-0 items-center gap-3">
      <button
        type="button"
        @click="store.isAmbient = true"
        :aria-label="t('shell.rail.ambientToggle')"
        class="flex h-12 w-12 shrink-0 items-center justify-center rounded-[18px] bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)]"
        :class="MOTION.button"
      >
        <Sparkles class="h-6 w-6" />
      </button>

      <span class="hidden text-xl font-bold tracking-tight text-[var(--md-on-surface)] sm:inline">
        {{ t("app.name") }}
      </span>

      <DsChip :tone="serverChipTone" @click="togglePanel('server')">
        <span
          class="h-2.5 w-2.5 rounded-full"
          :class="
            sim.serverStatus.status === 'online'
              ? 'bg-[var(--md-success)]'
              : sim.serverStatus.status === 'connecting'
              ? 'bg-[var(--md-warning)]'
              : 'bg-[var(--md-error)]'
          "
        ></span>
        <span>{{ serverLabel }}</span>
      </DsChip>

      <DsChip @click="store.cycleProfile()">
        <User class="h-4 w-4 text-[var(--md-primary)]" />
        <span>{{ store.activeProfile.name }}</span>
      </DsChip>
    </div>

    <!-- Prawa strona: /dev/kit, usypianie, powiadomienia, chevron panelu -->
    <div class="flex items-center gap-2">
      <DsChip @click="router.push('/dev/kit')" class="hidden md:inline-flex">
        <Wrench class="h-4 w-4" />
        <span>/dev/kit</span>
      </DsChip>

      <button
        type="button"
        @click="store.isAmbient = true"
        :aria-label="t('shell.rail.ambientToggle')"
        class="flex min-h-[48px] min-w-[48px] items-center justify-center rounded-full bg-[var(--md-surface-high)] text-[var(--md-on-surface)] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)]"
        :class="MOTION.button"
      >
        <Moon class="h-5 w-5" />
      </button>

      <button
        type="button"
        @click="togglePanel('notifications')"
        :aria-label="t('shell.topbar.notificationsTitle')"
        class="relative flex min-h-[48px] min-w-[48px] items-center justify-center rounded-full bg-[var(--md-surface-high)] text-[var(--md-on-surface)] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)]"
        :class="MOTION.button"
      >
        <Bell class="h-5 w-5" />
        <span
          v-if="unreadCount > 0"
          class="absolute -right-0.5 -top-0.5 flex h-5 min-w-5 items-center justify-center rounded-full bg-[var(--md-error)] px-1 text-[12px] font-bold text-white tabular-nums"
        >
          {{ unreadCount }}
        </span>
      </button>

      <button
        type="button"
        :aria-label="t('shell.topbar.quickPanelLabel')"
        class="flex min-h-[48px] min-w-[48px] items-center justify-center rounded-full bg-[var(--md-surface-high)] text-[var(--md-on-surface)] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)]"
        :class="MOTION.button"
      >
        <ChevronDown class="h-5 w-5" />
      </button>
    </div>

    <!-- Popover szczegolow serwera -->
    <div
      v-if="openPanel === 'server'"
      class="absolute left-4 top-[72px] z-50 w-80 rounded-[24px] border border-[var(--md-outline-variant)] bg-[var(--md-surface-high)] p-5 shadow-lg"
    >
      <div class="flex items-center justify-between">
        <span class="text-base font-bold text-[var(--md-on-surface)]">{{ serverLabel }}</span>
        <button type="button" @click="openPanel = 'none'" class="text-sm font-semibold text-[var(--md-primary)]">
          {{ t("common.close") }}
        </button>
      </div>
      <div class="mt-3 space-y-1.5 text-sm text-[var(--md-on-surface-variant)] tabular-nums">
        <p>{{ t("shell.topbar.serverAddress") }}: <strong class="text-[var(--md-on-surface)]">{{ sim.serverStatus.address }}</strong></p>
        <p>{{ t("shell.topbar.serverLatency") }}: <strong class="text-[var(--md-on-surface)]">{{ sim.serverStatus.latencyMs }} ms</strong></p>
        <p>{{ t("shell.topbar.serverLastSync") }}: <strong class="text-[var(--md-on-surface)]">{{ sim.serverStatus.lastSyncAt }}</strong></p>
      </div>
    </div>

    <!-- Popover powiadomien -->
    <div
      v-if="openPanel === 'notifications'"
      class="absolute right-4 top-[72px] z-50 w-96 max-w-[calc(100vw-2rem)] rounded-[24px] border border-[var(--md-outline-variant)] bg-[var(--md-surface-high)] p-5 shadow-lg"
    >
      <div class="flex items-center justify-between pb-3">
        <span class="text-base font-bold text-[var(--md-on-surface)]">{{ t("shell.topbar.notificationsTitle") }}</span>
        <button type="button" @click="openPanel = 'none'" class="text-sm font-semibold text-[var(--md-primary)]">
          {{ t("common.close") }}
        </button>
      </div>
      <p v-if="sim.notifications.length === 0" class="text-sm text-[var(--md-on-surface-variant)]">
        {{ t("shell.topbar.notificationsEmpty") }}
      </p>
      <div v-else class="max-h-64 space-y-2 overflow-y-auto">
        <div
          v-for="n in sim.notifications"
          :key="n.id"
          class="rounded-[18px] bg-[var(--md-surface-container)] p-3.5"
        >
          <div class="flex items-center justify-between text-sm font-bold text-[var(--md-on-surface)]">
            <span>{{ n.title }}</span>
            <span class="text-xs text-[var(--md-on-surface-variant)] tabular-nums">{{ n.time }}</span>
          </div>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">{{ n.body }}</p>
        </div>
      </div>
    </div>
  </header>
</template>
