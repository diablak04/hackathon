<script setup lang="ts">
import { computed, ref, watch } from "vue"
import { useAssistantStore } from "@/stores/assistantStore"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { MOTION } from "@/lib/motion"
import { Sparkles, X, Clock, Ban, Send } from "@lucide/vue"

/**
 * Odpowiedz asystenta: co uslyszal, co zrobil (lista akcji), czego odmowil, aktywne automatyzacje.
 * Pole tekstowe = to samo co glos (przydatne w glosnej sali na pokazie).
 */
const ai = useAssistantStore()
const face = useFaceIdStore()
const input = ref("")
let hideTimer: ReturnType<typeof setTimeout> | undefined

const r = computed(() => ai.last)
const KIND_ICON: Record<string, string> = { now: "⚡", automation: "⏰", cancel: "✖", media: "🎵", task: "✅" }

// samo sie chowa po chwili, chyba ze ktos z nim pracuje
watch(() => ai.last, () => scheduleHide())
function scheduleHide(ms = 12000) {
  clearTimeout(hideTimer)
  hideTimer = setTimeout(() => (ai.panelOpen = false), ms)
}
function keepOpen() {
  clearTimeout(hideTimer)
}

watch(() => ai.panelOpen, (open) => open && ai.loadAutomations())
watch(() => face.locked, (locked) => locked && (ai.panelOpen = false))

function submit() {
  const t = input.value
  input.value = ""
  void ai.sendText(t)
}

function formatWhen(iso: string | null, repeat: string) {
  if (!iso) return repeat === "always" ? "🌡 zawsze" : "🌡 czujnik" // automatyzacja od temperatury
  const d = new Date(iso)
  const hm = d.toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
  return repeat === "daily" ? `codziennie ${hm}` : hm
}
</script>

<template>
  <Transition
    enter-active-class="transition duration-300 ease-out"
    enter-from-class="translate-y-6 opacity-0"
    leave-active-class="transition duration-200 ease-in"
    leave-to-class="translate-y-6 opacity-0"
  >
    <div
      v-if="ai.panelOpen && !face.locked"
      class="fixed bottom-4 right-4 z-[70] flex max-h-[80vh] w-[min(440px,calc(100vw-2rem))] flex-col gap-3 overflow-y-auto rounded-[28px] bg-[var(--md-surface-container)] p-5 text-[var(--md-on-surface)] shadow-2xl shadow-black/40"
      @pointerdown="keepOpen"
      @focusin="keepOpen"
    >
      <div class="flex items-center justify-between">
        <span class="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[var(--md-primary)]">
          <Sparkles class="h-4 w-4" /> Asystent
        </span>
        <button class="rounded-full p-1 text-[var(--md-on-surface-variant)]" @click="ai.panelOpen = false"><X class="h-5 w-5" /></button>
      </div>

      <template v-if="r">
        <p v-if="r.text" class="text-sm italic text-[var(--md-on-surface-variant)]">„{{ r.text }}”</p>
        <p class="text-lg font-semibold leading-snug">{{ r.reply }}</p>

        <ul v-if="r.done?.length" class="flex flex-col gap-1.5">
          <li
            v-for="(d, i) in r.done"
            :key="i"
            class="flex items-center gap-2 rounded-[14px] bg-[var(--md-surface-high)] px-3 py-2 text-sm"
          >
            <span>{{ KIND_ICON[d.kind] ?? "•" }}</span>
            <span>{{ d.summary }}</span>
          </li>
        </ul>
        <ul v-if="r.denied?.length" class="flex flex-col gap-1.5">
          <li v-for="(d, i) in r.denied" :key="i" class="flex items-center gap-2 rounded-[14px] bg-rose-500/15 px-3 py-2 text-sm text-rose-300">
            <Ban class="h-4 w-4 shrink-0" /> {{ d }}
          </li>
        </ul>
      </template>

      <div v-if="ai.automations.length" class="flex flex-col gap-1.5">
        <span class="text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">Zaplanowane</span>
        <div
          v-for="a in ai.automations"
          :key="a.id"
          class="flex items-center gap-2 rounded-[14px] bg-[var(--md-secondary-container)] px-3 py-2 text-sm text-[var(--md-on-secondary-container)]"
        >
          <Clock class="h-4 w-4 shrink-0" />
          <span class="flex-1">{{ a.summary }}</span>
          <span class="text-xs opacity-70">{{ formatWhen(a.nextFire, a.repeat) }}</span>
          <button class="rounded-full p-1 opacity-70 hover:opacity-100" title="Anuluj" @click="ai.cancelAutomation(a.id)"><X class="h-4 w-4" /></button>
        </div>
      </div>

      <form class="flex gap-2" @submit.prevent="submit">
        <input
          v-model="input"
          :disabled="ai.busy"
          placeholder="Albo wpisz polecenie…"
          class="flex-1 rounded-[16px] bg-[var(--md-surface-high)] px-4 py-2.5 text-sm outline-none focus:ring-2 focus:ring-[var(--md-primary)]"
        />
        <button
          :disabled="ai.busy || !input.trim()"
          class="flex items-center justify-center rounded-[16px] bg-[var(--md-primary)] px-4 text-[var(--md-on-primary)] disabled:opacity-50"
          :class="MOTION.button"
        >
          <Send class="h-4 w-4" />
        </button>
      </form>
    </div>
  </Transition>
</template>
