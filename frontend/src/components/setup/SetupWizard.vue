<script setup lang="ts">
import { ref, computed } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { t } from "@/i18n"
import { ShieldCheck, ShieldAlert, Camera, Home, Check, ArrowLeft, ArrowRight } from "@lucide/vue"

const store = useHomeStore()
const step = ref(0)

const rootLabel = computed(() => {
  if (store.systemState.rootStatus === "granted") return t("onboarding.rootGranted")
  if (store.systemState.rootStatus === "denied") return t("onboarding.rootDenied")
  if (store.systemState.rootStatus === "checking") return t("onboarding.rootChecking")
  return t("onboarding.rootAction")
})

const steps = computed(() => [
  {
    id: "root",
    icon: store.systemState.rootStatus === "denied" ? ShieldAlert : ShieldCheck,
    title: t("onboarding.rootTitle"),
    description: t("onboarding.rootDesc"),
    buttonText: rootLabel.value,
    done: store.systemState.rootStatus === "granted",
    denied: store.systemState.rootStatus === "denied",
    disabled:
      store.systemState.rootStatus === "granted" ||
      store.systemState.rootStatus === "denied" ||
      store.systemState.rootStatus === "checking",
    action: () => androidBridge.requestRoot(),
  },
  {
    id: "permissions",
    icon: Camera,
    title: t("onboarding.permTitle"),
    description: t("onboarding.permDesc"),
    buttonText:
      store.systemState.cameraGranted && store.systemState.micGranted
        ? t("onboarding.permDone")
        : t("onboarding.permAction"),
    done: store.systemState.cameraGranted && store.systemState.micGranted,
    denied: false,
    disabled: store.systemState.cameraGranted && store.systemState.micGranted,
    action: () => androidBridge.requestAppPermissions(),
  },
  {
    id: "launcher",
    icon: Home,
    title: t("onboarding.launcherTitle"),
    description: t("onboarding.launcherDesc"),
    buttonText: store.systemState.isDefaultLauncher
      ? t("onboarding.launcherDone")
      : t("onboarding.launcherAction"),
    done: store.systemState.isDefaultLauncher,
    denied: false,
    disabled: store.systemState.isDefaultLauncher,
    action: () => androidBridge.requestLauncherRole(),
  },
])

const current = computed(() => steps.value[step.value] ?? steps.value[0]!)

function goBack() {
  if (step.value > 0) step.value--
}

function goNext() {
  if (step.value < steps.value.length - 1) {
    step.value++
  } else {
    androidBridge.completeOnboarding()
  }
}
</script>

<template>
  <!-- Pelny ekran bez zaokraglen i bez wewnetrznego kafelka -->
  <main class="flex h-full w-full flex-col justify-between bg-[var(--md-surface)] p-6 md:p-10">
    <div class="flex items-center justify-between">
      <span class="text-sm font-semibold text-[var(--md-on-surface-variant)] tabular-nums">
        {{ t("onboarding.stepIndicator", { current: step + 1, total: steps.length }) }}
      </span>
      <div class="flex items-center gap-2">
        <span
          v-for="(s, idx) in steps"
          :key="s.id"
          class="h-2 rounded-full"
          :class="[
            MOTION.cardSpatial,
            idx === step ? 'w-10 bg-[var(--md-primary)]' : 'w-2.5 bg-[var(--md-surface-high)]',
          ]"
        ></span>
      </div>
    </div>

    <div class="flex flex-1 items-center justify-center">
      <Transition
        mode="out-in"
        :enter-active-class="MOTION.heroContent.enterActive"
        :enter-from-class="MOTION.heroContent.enterFrom"
        :enter-to-class="MOTION.heroContent.enterTo"
        :leave-active-class="MOTION.heroContent.leaveActive"
        :leave-from-class="MOTION.heroContent.leaveFrom"
        :leave-to-class="MOTION.heroContent.leaveTo"
      >
        <div :key="current.id" class="flex max-w-2xl flex-col items-center text-center">
          <div
            class="flex h-20 w-20 items-center justify-center rounded-[24px]"
            :class="
              current.denied
                ? 'bg-[var(--md-error)]/20 text-[var(--md-error)]'
                : current.done
                ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]'
                : 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]'
            "
          >
            <Check v-if="current.done" class="h-9 w-9" />
            <component :is="current.icon" v-else class="h-9 w-9" />
          </div>

          <h1 class="mt-8 text-[32px] font-bold leading-tight tracking-tight text-[var(--md-on-surface)] md:text-[42px]">
            {{ current.title }}
          </h1>

          <p class="mt-4 max-w-lg text-[18px] leading-relaxed text-[var(--md-on-surface-variant)]">
            {{ current.description }}
          </p>

          <button
            type="button"
            :disabled="current.disabled"
            @click="current.action()"
            class="mt-10 flex min-h-[64px] items-center gap-3 px-8 text-[18px] font-semibold focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)] disabled:active:scale-100"
            :class="[
              MOTION.button,
              MOTION.morphShape(current.done),
              current.denied
                ? 'cursor-not-allowed border border-[var(--md-error)]/40 bg-[var(--md-error)]/15 text-[var(--md-error)]'
                : current.done
                ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
                : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
            ]"
          >
            <Check v-if="current.done" class="h-6 w-6" />
            <ShieldAlert v-else-if="current.denied" class="h-6 w-6" />
            <span>{{ current.buttonText }}</span>
          </button>
        </div>
      </Transition>
    </div>

    <div class="flex items-center justify-between">
      <button
        type="button"
        @click="goBack"
        class="flex min-h-[56px] items-center gap-2 rounded-[20px] bg-[var(--md-surface-container)] px-7 text-base font-semibold text-[var(--md-on-surface)] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)]"
        :class="[MOTION.button, step === 0 ? 'invisible pointer-events-none' : '']"
      >
        <ArrowLeft class="h-5 w-5" />
        <span>{{ t("common.back") }}</span>
      </button>

      <button
        type="button"
        @click="goNext"
        class="flex min-h-[56px] items-center gap-2 rounded-[20px] bg-[var(--md-primary)] px-8 text-base font-semibold text-[var(--md-on-primary)] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)]"
        :class="MOTION.button"
      >
        <span>{{ step === steps.length - 1 ? t("common.finish") : t("common.next") }}</span>
        <ArrowRight class="h-5 w-5" />
      </button>
    </div>
  </main>
</template>
