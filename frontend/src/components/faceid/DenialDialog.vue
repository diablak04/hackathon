<script setup lang="ts">
import { computed, ref, watch } from "vue"
import { lastDenial } from "@/lib/hubSession"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { MOTION } from "@/lib/motion"

/**
 * Odmowa z backendu (brak uprawnien, limit godzin) z powodem po polsku.
 * Gdy chodzi o cos, na co rodzic moze dac zgode (np. WATCH_TV), pokazuje klawiature PIN rodzica.
 */
const face = useFaceIdStore()
const pin = ref("")
const minutes = ref(60)
const error = ref("")
const success = ref("")
const working = ref(false)

const PERMISSION_LABEL: Record<string, string> = {
  WATCH_TV: "telewizję",
  PLAY_MUSIC: "muzykę",
  CONTROL_DEVICES: "sterowanie urządzeniami",
  CONTROL_LOCKS: "zamki i drzwi",
  MANAGE_AUTOMATIONS: "automatyzacje",
  OWN_TASKS: "zadania",
}

const denial = computed(() => lastDenial.value)
/** PIN ma sens, gdy przy hubie jest dziecko albo gosc i ktos z rodzicow ma ustawiony PIN. */
const pinPossible = computed(() =>
  !!denial.value?.permission
  && face.present.some((m) => m.role === "CHILD" || m.role === "GUEST")
  && face.members.some((m) => m.hasPin),
)

watch(denial, () => {
  pin.value = ""
  error.value = ""
  success.value = ""
})

function press(d: string) {
  if (pin.value.length < 8) pin.value += d
}

async function approve() {
  if (!denial.value?.permission || pin.value.length < 4) return
  working.value = true
  error.value = ""
  try {
    const r = await face.approveWithPin(pin.value, denial.value.permission, minutes.value)
    const retry = denial.value.retry
    success.value = `${r.approvedBy} zgodził(a) się na ${PERMISSION_LABEL[denial.value.permission] ?? "to"} na ${minutes.value} min.`
      + (retry ? " Już wykonuję…" : " Spróbuj jeszcze raz.")
    setTimeout(() => {
      close()
      retry?.()
    }, retry ? 1200 : 2500)
  } catch (e) {
    error.value = (e as Error).message
    pin.value = ""
  } finally {
    working.value = false
  }
}

function close() {
  lastDenial.value = null
}
</script>

<template>
  <div
    v-if="denial && !denial.locked"
    class="fixed inset-0 z-[95] flex items-center justify-center bg-black/50 p-4"
    @click.self="close"
  >
    <div class="flex w-full max-w-sm flex-col gap-4 rounded-[28px] bg-[var(--md-surface-container)] p-6 text-[var(--md-on-surface)] shadow-2xl">
      <h2 class="text-xl font-bold">Nie teraz</h2>
      <p class="text-sm text-[var(--md-on-surface-variant)]">{{ denial.message }}</p>

      <template v-if="pinPossible && !success">
        <p class="text-sm font-semibold">Zgoda rodzica – PIN</p>
        <div class="flex justify-center gap-2 text-2xl tracking-[0.5em]">
          <span v-for="i in 4" :key="i">{{ pin.length >= i ? "●" : "○" }}</span>
          <span v-if="pin.length > 4">{{ "●".repeat(pin.length - 4) }}</span>
        </div>
        <div class="grid grid-cols-3 gap-2">
          <button
            v-for="d in ['1', '2', '3', '4', '5', '6', '7', '8', '9']"
            :key="d"
            class="rounded-[18px] bg-[var(--md-surface-high)] py-3 text-xl font-semibold"
            :class="MOTION.button"
            @click="press(d)"
          >
            {{ d }}
          </button>
          <button class="rounded-[18px] bg-[var(--md-surface-high)] py-3 text-sm" :class="MOTION.button" @click="pin = pin.slice(0, -1)">⌫</button>
          <button class="rounded-[18px] bg-[var(--md-surface-high)] py-3 text-xl font-semibold" :class="MOTION.button" @click="press('0')">0</button>
          <button
            class="rounded-[18px] bg-[var(--md-primary)] py-3 text-sm font-bold text-[var(--md-on-primary)] disabled:opacity-50"
            :class="MOTION.button"
            :disabled="working || pin.length < 4"
            @click="approve"
          >
            OK
          </button>
        </div>
        <label class="flex items-center justify-between text-sm text-[var(--md-on-surface-variant)]">
          Na ile
          <select v-model.number="minutes" class="rounded-[12px] bg-[var(--md-surface-high)] px-3 py-2">
            <option :value="30">30 min</option>
            <option :value="60">1 godz.</option>
            <option :value="120">2 godz.</option>
          </select>
        </label>
      </template>

      <p v-if="error" class="text-sm font-semibold text-rose-400">{{ error }}</p>
      <p v-if="success" class="text-sm font-semibold text-emerald-400">{{ success }}</p>

      <button
        class="self-end rounded-[16px] bg-[var(--md-surface-high)] px-5 py-2 text-sm font-semibold"
        :class="MOTION.button"
        @click="close"
      >
        Zamknij
      </button>
    </div>
  </div>
</template>
