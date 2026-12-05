<script setup lang="ts">
import { ref, computed } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { ShieldCheck, ShieldAlert, Camera, Home, Check, ArrowLeft, ArrowRight } from "@lucide/vue"

const store = useHomeStore()
const step = ref(0)

const rootLabel = computed(() => {
  if (store.systemState.rootStatus === "granted") return "Dostęp Root aktywny"
  if (store.systemState.rootStatus === "denied") return "Nie przyznano dostępu Root"
  if (store.systemState.rootStatus === "checking") return "Sprawdzanie uprawnień..."
  return "Przyznaj dostęp Root"
})

const steps = computed(() => [
  {
    id: "root",
    icon: store.systemState.rootStatus === "denied" ? ShieldAlert : ShieldCheck,
    title: "Uprawnienia administratora",
    description: "Pozwala kontrolować ładowanie baterii w docku oraz jasność ekranu tabletu.",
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
    title: "Kamera i mikrofon",
    description: "Umożliwia obsługę asystenta głosowego oraz wykrywanie obecności domowników.",
    buttonText:
      store.systemState.cameraGranted && store.systemState.micGranted
        ? "Kamera i mikrofon aktywne"
        : "Przyznaj uprawnienia",
    done: store.systemState.cameraGranted && store.systemState.micGranted,
    denied: false,
    disabled: store.systemState.cameraGranted && store.systemState.micGranted,
    action: () => androidBridge.requestAppPermissions(),
  },
  {
    id: "launcher",
    icon: Home,
    title: "Ekran główny tabletu",
    description: "Ustaw HomeDock jako domyślny Launcher, aby uruchamiał się od razu po starcie.",
    buttonText: store.systemState.isDefaultLauncher
      ? "Ustawiono jako Launcher"
      : "Ustaw jako Launcher",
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
  <main class="flex h-full w-full flex-col justify-between p-4 lg:p-8">
    <div class="flex items-center justify-center gap-2 pt-2">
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
        <div
          :key="current.id"
          class="flex w-full max-w-xl flex-col items-center rounded-[36px] bg-[var(--md-surface-container)] p-10 text-center shadow-2xl shadow-black/25 lg:p-14"
        >
          <div
            class="flex h-16 w-16 items-center justify-center rounded-[22px]"
            :class="
              current.denied
                ? 'bg-red-500/20 text-red-400'
                : current.done
                ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]'
                : 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]'
            "
          >
            <Check v-if="current.done" class="h-8 w-8" />
            <component :is="current.icon" v-else class="h-8 w-8" />
          </div>

          <h1 class="mt-7 text-3xl font-bold tracking-tight text-[var(--md-on-surface)] lg:text-4xl">
            {{ current.title }}
          </h1>

          <p class="mt-3 max-w-md text-base leading-relaxed text-[var(--md-on-surface-variant)]">
            {{ current.description }}
          </p>

          <button
            :disabled="current.disabled"
            @click="current.action()"
            class="mt-9 flex h-14 items-center gap-2.5 px-8 text-base font-bold shadow-md disabled:active:scale-100"
            :class="[
              MOTION.button,
              MOTION.morphShape(current.done),
              current.denied
                ? 'cursor-not-allowed bg-red-500/20 text-red-300 ring-1 ring-red-500/30'
                : current.done
                ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
                : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
            ]"
          >
            <Check v-if="current.done" class="h-5 w-5" />
            <ShieldAlert v-else-if="current.denied" class="h-5 w-5" />
            <span>{{ current.buttonText }}</span>
          </button>
        </div>
      </Transition>
    </div>

    <div class="flex items-center justify-between pb-2">
      <button
        @click="goBack"
        class="flex h-14 items-center gap-2 rounded-[24px] bg-[var(--md-surface-container)] px-7 text-base font-bold text-[var(--md-on-surface)] shadow-md"
        :class="[MOTION.button, step === 0 ? 'invisible pointer-events-none' : '']"
      >
        <ArrowLeft class="h-5 w-5" />
        <span>Cofnij</span>
      </button>

      <button
        @click="goNext"
        class="flex h-14 items-center gap-2 rounded-[24px] bg-[var(--md-primary)] px-8 text-base font-bold text-[var(--md-on-primary)] shadow-md"
        :class="MOTION.button"
      >
        <span>{{ step === steps.length - 1 ? "Zakończ" : "Dalej" }}</span>
        <ArrowRight class="h-5 w-5" />
      </button>
    </div>
  </main>
</template>
