<script setup lang="ts">
import { computed, ref } from "vue"
import { ROLE_LABEL, useFaceIdStore, type Role } from "@/stores/faceIdStore"
import { MOTION } from "@/lib/motion"
import { useAssistantStore } from "@/stores/assistantStore"
import { chooseVoice, chosenVoiceName, polishVoices, say, SERVER_VOICES } from "@/lib/voice"

/**
 * Domownicy (przycisk ustawien w pasku bocznym): kto jest przy hubie, dodawanie osob (wlasciciel),
 * Tryb Goscia, limit godzin TV dla dzieci, PIN rodzica, dodatkowe ujecia wlasnej twarzy.
 * Co widac, zalezy od uprawnien z biletu - i tak sprawdza je serwer.
 */
defineEmits<{ close: [] }>()
const face = useFaceIdStore()
const ai = useAssistantStore()

const status = ref("")
const newName = ref("")
const newRole = ref<Role>("CHILD")
const pin = ref("")
const tvHours = ref<Record<string, string>>({})

const me = computed(() => face.current)
const isOwner = computed(() => me.value?.role === "OWNER" && face.onlyAdults)
const canRules = computed(() => face.can("MANAGE_RULES") && face.onlyAdults)
const canGuest = computed(() => face.can("TOGGLE_GUEST_MODE") && face.onlyAdults)
/** Kazdy domownik ma swoj PIN do ekranu blokady; u rodzica ten sam PIN daje tez zgody dzieciom. */
const canPin = computed(() => !!face.current && face.current.role !== "GUEST")
const people = computed(() => face.members.filter((m) => m.role !== "GUEST"))

async function run(fn: () => Promise<unknown>, ok?: string) {
  try {
    await fn()
    if (ok) status.value = ok
  } catch (e) {
    status.value = (e as Error).message
  }
}

const addPerson = () => {
  const name = newName.value.trim()
  if (!name) return
  return run(async () => {
    const n = await face.addMember(name, newRole.value, (t) => (status.value = t))
    status.value = n ? `Dodano: ${name} (${n} ujęć twarzy)` : `Dodano ${name}, ale nie widzę twarzy – dodaj ujęcia później`
    newName.value = ""
  })
}
const addMyFace = () => run(async () => {
  const n = await face.addMyFace((t) => (status.value = t))
  status.value = `Dodano ${n} ujęć`
})
const toggleGuest = () => run(() => face.setGuestMode(face.guestMode ? 0 : 120), face.guestMode ? "Tryb Gościa wyłączony" : "Tryb Gościa na 2 godziny")
const savePin = () => run(async () => {
  const has = await face.setPin(pin.value)
  pin.value = ""
  status.value = has ? "PIN zapisany" : "PIN usunięty"
})
const saveTvHours = (id: string) => run(() => face.setRule(id, "hours:WATCH_TV", tvHours.value[id] ?? ""), "Zapisano godziny telewizji")
const remove = (id: string, name: string) => {
  if (confirm(`Usunąć ${name}? Jego twarz zostanie skasowana.`)) return run(() => face.removeMember(id), `Usunięto: ${name}`)
}
</script>

<template>
  <div class="fixed inset-0 z-[80] flex items-center justify-center bg-black/50 p-4" @click.self="$emit('close')">
    <div class="flex max-h-[90vh] w-full max-w-lg flex-col gap-5 overflow-y-auto rounded-[28px] bg-[var(--md-surface-container)] p-6 text-[var(--md-on-surface)] shadow-2xl">
      <div class="flex items-center justify-between">
        <h2 class="text-xl font-bold">Domownicy</h2>
        <button class="rounded-[14px] bg-[var(--md-surface-high)] px-4 py-2 text-sm" :class="MOTION.button" @click="$emit('close')">Zamknij</button>
      </div>

      <p class="text-sm text-[var(--md-on-surface-variant)]">
        Przy hubie: <b>{{ face.present.map((m) => `${m.name} (${ROLE_LABEL[m.role]})`).join(", ") || "nikt" }}</b>
        <span v-if="face.present.length > 1"> – działają uprawnienia wspólne dla wszystkich</span>
      </p>

      <ul class="flex flex-col gap-2">
        <li v-for="m in people" :key="m.id" class="flex flex-col gap-2 rounded-[18px] bg-[var(--md-surface-high)] p-3">
          <div class="flex items-center justify-between">
            <span><b>{{ m.name }}</b> · {{ ROLE_LABEL[m.role] }} · {{ m.faces }} ujęć<span v-if="m.hasPin"> · PIN</span></span>
            <button v-if="isOwner && m.role !== 'OWNER'" class="text-xs text-rose-400" @click="remove(m.id, m.name)">usuń</button>
          </div>
          <form v-if="canRules && m.role === 'CHILD'" class="flex items-center gap-2 text-sm" @submit.prevent="saveTvHours(m.id)">
            TV w godzinach
            <input v-model="tvHours[m.id]" placeholder="16:00-19:00" class="w-32 rounded-[12px] bg-[var(--md-surface-container)] px-3 py-1" />
            <button class="rounded-[12px] bg-[var(--md-secondary-container)] px-3 py-1 text-[var(--md-on-secondary-container)]">Zapisz</button>
          </form>
        </li>
      </ul>

      <form v-if="isOwner" class="flex flex-wrap items-center gap-2" @submit.prevent="addPerson">
        <input v-model="newName" placeholder="Imię" maxlength="60" class="w-36 rounded-[14px] bg-[var(--md-surface-high)] px-3 py-2 text-sm" />
        <select v-model="newRole" class="rounded-[14px] bg-[var(--md-surface-high)] px-3 py-2 text-sm">
          <option value="CHILD">dziecko</option>
          <option value="USER">dorosły</option>
          <option value="ADMIN">rodzic (admin)</option>
        </select>
        <button class="rounded-[14px] bg-[var(--md-primary)] px-4 py-2 text-sm font-bold text-[var(--md-on-primary)]" :class="MOTION.button">
          Dodaj i zapisz twarz
        </button>
      </form>

      <div class="flex flex-wrap gap-2">
        <button v-if="me && me.role !== 'GUEST'" class="rounded-[14px] bg-[var(--md-surface-high)] px-4 py-2 text-sm" :class="MOTION.button" @click="addMyFace">
          Dodaj ujęcia mojej twarzy
        </button>
        <button v-if="canGuest" class="rounded-[14px] bg-[var(--md-surface-high)] px-4 py-2 text-sm" :class="MOTION.button" @click="toggleGuest">
          {{ face.guestMode ? "Wyłącz Tryb Gościa" : "Włącz Tryb Gościa (2 godz.)" }}
        </button>
        <button class="rounded-[14px] bg-[var(--md-surface-high)] px-4 py-2 text-sm" :class="MOTION.button" @click="ai.setWakeEnabled(!ai.wakeEnabled)">
          🎙️ Nasłuch „{{ ai.wakeLabel }}”: {{ ai.wakeEnabled ? "włączony" : "wyłączony" }}
        </button>
        <button class="rounded-[14px] bg-[var(--md-tertiary-container)] px-4 py-2 text-sm text-[var(--md-on-tertiary-container)]" :class="MOTION.button" @click="face.lock('Zablokowano ręcznie')">
          🔒 Zablokuj
        </button>
      </div>

      <label class="flex items-center gap-2 text-sm">
        Głos huba
        <select
          :value="chosenVoiceName ?? ''"
          class="max-w-[260px] flex-1 rounded-[12px] bg-[var(--md-surface-high)] px-3 py-2"
          @change="chooseVoice(($event.target as HTMLSelectElement).value || null); say('Cześć, tak teraz brzmię.')"
        >
          <option value="">Automatycznie (Zofia z serwera, a bez niej najlepszy z przeglądarki)</option>
          <option v-for="v in SERVER_VOICES" :key="v.id" :value="v.id">{{ v.label }}</option>
          <option v-for="v in polishVoices" :key="v.name" :value="v.name">{{ v.name }}</option>
        </select>
      </label>

      <form v-if="canPin" class="flex items-center gap-2 text-sm" @submit.prevent="savePin">
        {{ face.can("GRANT_OVERRIDE") ? "Mój PIN (logowanie i zgody)" : "Mój PIN do logowania" }}
        <input v-model="pin" inputmode="numeric" maxlength="4" pattern="\d{4}|" placeholder="4 cyfry (puste = usuń)" class="w-44 rounded-[12px] bg-[var(--md-surface-high)] px-3 py-2" />
        <button class="rounded-[12px] bg-[var(--md-secondary-container)] px-3 py-2 text-[var(--md-on-secondary-container)]">Zapisz</button>
      </form>

      <p v-if="!face.onlyAdults && face.present.length" class="text-xs text-[var(--md-on-surface-variant)]">
        Ustawienia domu można zmieniać tylko wtedy, gdy przy hubie są sami dorośli.
      </p>
      <p v-if="status" class="text-sm font-semibold">{{ status }}</p>
    </div>
  </div>
</template>
