<script setup lang="ts">
import { computed, reactive, ref, watch } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { ROLE_LABEL, useFaceIdStore, type Member, type Role } from "@/stores/faceIdStore"
import { useAssistantStore } from "@/stores/assistantStore"
import { chooseVoice, chosenVoiceName, polishVoices, say, SERVER_VOICES } from "@/lib/voice"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { EXPRESSIVE_SHAPES } from "@/lib/expressiveShapes"
import {
  Users, UserRound, Mic, Tablet, ShieldCheck, ShieldAlert, Camera, Home, RotateCcw, Check, Plus, Trash2,
  ScanFace, KeyRound, Tv, Music, Lock, UserCheck, Volume2,
} from "@lucide/vue"

/**
 * Ustawienia (zakladka Kazia): Domownicy (osoby, role, limity dzieci, Tryb Goscia), Moj profil (PIN, twarz),
 * Asystent (nasluch "Hey Jarvis", glos), Tablet (uprawnienia Androida - karty Kazia).
 * Co mozna zmienic, decyduje serwer wg osoby przy hubie; tu chowamy to, czego i tak nie wolno.
 */
const home = useHomeStore()
const face = useFaceIdStore()
const ai = useAssistantStore()

type Tab = "people" | "me" | "assistant" | "tablet"
const tab = ref<Tab>("people")
const TABS: { id: Tab; label: string; icon: unknown }[] = [
  { id: "people", label: "Domownicy", icon: Users },
  { id: "me", label: "Mój profil", icon: UserRound },
  { id: "assistant", label: "Asystent", icon: Mic },
  { id: "tablet", label: "Tablet", icon: Tablet },
]

const status = ref<{ text: string; ok: boolean } | null>(null)
let statusTimer: ReturnType<typeof setTimeout> | undefined
function flash(text: string, ok = true) {
  status.value = { text, ok }
  clearTimeout(statusTimer)
  statusTimer = setTimeout(() => (status.value = null), 3500)
}
async function run(fn: () => Promise<unknown>, ok?: string) {
  try {
    await fn()
    if (ok) flash(ok)
  } catch (e) {
    flash((e as Error).message, false)
  }
}

// ------------------------------------------------------------------ uprawnienia osoby przy hubie

const me = computed(() => face.current)
const isOwner = computed(() => me.value?.role === "OWNER" && face.onlyAdults)
const canRules = computed(() => face.can("MANAGE_RULES") && face.onlyAdults)
const canGuest = computed(() => face.can("TOGGLE_GUEST_MODE") && face.onlyAdults)
const people = computed(() => face.members.filter((m) => m.role !== "GUEST"))

const ROLE_COLOR: Record<Role, string> = {
  OWNER: "bg-[var(--md-primary)] text-[var(--md-on-primary)]",
  ADMIN: "bg-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]",
  USER: "bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]",
  CHILD: "bg-amber-400/25 text-amber-200",
  GUEST: "bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]",
}
const shapeFor = (i: number) => EXPRESSIVE_SHAPES[i % EXPRESSIVE_SHAPES.length]!

// ------------------------------------------------------------------ Domownicy: dodawanie

const adding = ref(false)
const newName = ref("")
const newRole = ref<Role>("CHILD")
const capture = ref("")
const NEW_ROLES: { id: Role; label: string }[] = [
  { id: "CHILD", label: "Dziecko" },
  { id: "USER", label: "Dorosły" },
  { id: "ADMIN", label: "Rodzic" },
]

async function addPerson() {
  const name = newName.value.trim()
  if (!name) return
  await run(async () => {
    const n = await face.addMember(name, newRole.value, (t) => (capture.value = t))
    capture.value = ""
    flash(n ? `Dodano ${name} (${n} ujęć twarzy)` : `Dodano ${name} – dodaj ujęcia twarzy później`)
    newName.value = ""
    adding.value = false
  })
  capture.value = ""
}

function removePerson(m: Member) {
  if (confirm(`Usunąć ${m.name}? Twarz i zadania tej osoby zostaną skasowane.`)) void run(() => face.removeMember(m.id), `Usunięto: ${m.name}`)
}

// ------------------------------------------------------------------ Domownicy: limity dzieci

interface Limits {
  tvBlocked: boolean
  tvFrom: string
  tvTo: string
  musicBlocked: boolean
  musicFrom: string
  musicTo: string
  loaded: boolean
}
const limits = reactive<Record<string, Limits>>({})
const openChild = ref<string | null>(null)

function parseHours(v: string | undefined): [string, string] {
  const m = v?.match(/^(\d{1,2}:\d{2})-(\d{1,2}:\d{2})/)
  return m ? [m[1]!.padStart(5, "0"), m[2]!.padStart(5, "0")] : ["", ""]
}

async function loadLimits(id: string) {
  const r = await face.getRules(id).catch(() => ({}) as Record<string, string>)
  const [tvFrom, tvTo] = parseHours(r["hours:WATCH_TV"])
  const [musicFrom, musicTo] = parseHours(r["hours:PLAY_MUSIC"])
  limits[id] = {
    tvBlocked: r["deny:WATCH_TV"] === "true",
    tvFrom,
    tvTo,
    musicBlocked: r["deny:PLAY_MUSIC"] === "true",
    musicFrom,
    musicTo,
    loaded: true,
  }
}
watch(openChild, (id) => id && !limits[id] && void loadLimits(id))

async function saveLimits(m: Member) {
  const l = limits[m.id]
  if (!l) return
  const hours = (a: string, b: string) => (a && b ? `${a}-${b}` : "")
  await run(async () => {
    await face.setRule(m.id, "deny:WATCH_TV", l.tvBlocked ? "true" : "")
    await face.setRule(m.id, "hours:WATCH_TV", l.tvBlocked ? "" : hours(l.tvFrom, l.tvTo))
    await face.setRule(m.id, "deny:PLAY_MUSIC", l.musicBlocked ? "true" : "")
    await face.setRule(m.id, "hours:PLAY_MUSIC", l.musicBlocked ? "" : hours(l.musicFrom, l.musicTo))
  }, `Zapisano limity: ${m.name}`)
}

const toggleGuest = () =>
  run(() => face.setGuestMode(face.guestMode ? 0 : 120), face.guestMode ? "Tryb Gościa wyłączony" : "Tryb Gościa włączony na 2 godziny")

// ------------------------------------------------------------------ Moj profil

const pin = ref("")
const pinMsg = ref("")
const myFace = ref("")
async function savePin(remove = false) {
  if (!remove && !/^\d{4}$/.test(pin.value)) {
    pinMsg.value = "PIN to 4 cyfry"
    return
  }
  try {
    const has = await face.setPin(remove ? "" : pin.value)
    pin.value = ""
    pinMsg.value = has ? "PIN zapisany – działa na ekranie blokady" : "PIN usunięty"
  } catch (e) {
    pinMsg.value = (e as Error).message
  }
}
function pinDigit(d: string) {
  pinMsg.value = ""
  if (d === "<") pin.value = pin.value.slice(0, -1)
  else if (pin.value.length < 4) pin.value += d
}
const myMember = computed(() => face.members.find((m) => m.id === me.value?.id))
const addMyFace = () =>
  run(async () => {
    const n = await face.addMyFace((t) => (myFace.value = t))
    myFace.value = ""
    flash(`Dodano ${n} ujęć Twojej twarzy`)
  })
</script>

<template>
  <div class="flex min-h-0 flex-1 flex-col gap-4 overflow-hidden rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20">
    <!-- naglowek + zakladki (aktywna = pigulka, nieaktywne = zaokraglony kwadrat) -->
    <header class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 class="text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">Ustawienia</h2>
        <p class="text-sm text-[var(--md-on-surface-variant)]">
          Przy hubie: <b>{{ face.present.map((m) => m.name).join(", ") || "nikt" }}</b>
        </p>
      </div>
      <nav class="flex gap-1.5 rounded-[24px] bg-[var(--md-surface-high)] p-1.5">
        <button
          v-for="t in TABS"
          :key="t.id"
          type="button"
          class="flex h-11 items-center gap-2 px-4 text-sm font-bold"
          :class="[MOTION.button, tab === t.id ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'rounded-[16px] text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-container)]']"
          style="transition-property: border-radius, background-color, color, transform"
          @click="tab = t.id"
        >
          <component :is="t.icon" class="h-4 w-4" />
          <span class="hidden sm:inline">{{ t.label }}</span>
        </button>
      </nav>
    </header>

    <Transition
      mode="out-in"
      :enter-active-class="MOTION.viewSwap.enterActive"
      :enter-from-class="MOTION.viewSwap.enterFrom"
      :enter-to-class="MOTION.viewSwap.enterTo"
      :leave-active-class="MOTION.viewSwap.leaveActive"
      :leave-from-class="MOTION.viewSwap.leaveFrom"
      :leave-to-class="MOTION.viewSwap.leaveTo"
    >
      <!-- ============================ DOMOWNICY ============================ -->
      <div v-if="tab === 'people'" key="people" class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1">
        <p v-if="!face.onlyAdults && face.present.length" class="rounded-[20px] bg-amber-400/15 px-4 py-3 text-sm text-amber-200">
          Domowników i limity można zmieniać tylko wtedy, gdy przy hubie są sami dorośli.
        </p>

        <div class="grid grid-cols-1 gap-3 lg:grid-cols-2">
          <div
            v-for="(m, i) in people"
            :key="m.id"
            class="flex flex-col gap-3 rounded-[28px] bg-[var(--md-surface-high)] p-4"
            :class="openChild === m.id ? 'lg:col-span-2' : ''"
          >
            <div class="flex items-center gap-3">
              <div class="relative flex h-14 w-14 shrink-0 items-center justify-center text-lg font-black">
                <svg viewBox="0 0 100 100" class="absolute inset-0 h-full w-full" :class="me?.id === m.id ? 'animate-[spin_18s_linear_infinite] fill-[var(--md-primary)]' : 'fill-[var(--md-primary-container)]'">
                  <path :d="shapeFor(i)" />
                </svg>
                <span class="relative" :class="me?.id === m.id ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-primary-container)]'">{{ m.name.charAt(0).toUpperCase() }}</span>
              </div>
              <div class="min-w-0 flex-1">
                <p class="truncate text-base font-bold text-[var(--md-on-surface)]">
                  {{ m.name }} <span v-if="me?.id === m.id" class="text-xs font-semibold text-[var(--md-primary)]">· to Ty</span>
                </p>
                <div class="mt-1 flex flex-wrap items-center gap-1.5 text-xs">
                  <span class="rounded-full px-2.5 py-0.5 font-bold" :class="ROLE_COLOR[m.role]">{{ ROLE_LABEL[m.role] }}</span>
                  <span class="flex items-center gap-1 text-[var(--md-on-surface-variant)]"><ScanFace class="h-3.5 w-3.5" />{{ m.faces }}</span>
                  <span v-if="m.hasPin" class="flex items-center gap-1 text-[var(--md-on-surface-variant)]"><KeyRound class="h-3.5 w-3.5" />PIN</span>
                </div>
              </div>
              <button
                v-if="canRules && m.role === 'CHILD'"
                type="button"
                class="h-10 px-4 text-sm font-bold"
                :class="[MOTION.button, openChild === m.id ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'rounded-[14px] bg-[var(--md-surface-container)] text-[var(--md-on-surface)]']"
                style="transition-property: border-radius, background-color, transform"
                @click="openChild = openChild === m.id ? null : m.id"
              >
                Limity
              </button>
              <button
                v-if="isOwner && m.role !== 'OWNER'"
                type="button"
                aria-label="Usuń osobę"
                class="flex h-10 w-10 items-center justify-center rounded-full text-[var(--md-on-surface-variant)] hover:bg-rose-500/15 hover:text-rose-300"
                :class="MOTION.button"
                @click="removePerson(m)"
              >
                <Trash2 class="h-4 w-4" />
              </button>
            </div>

            <!-- zmiana roli (wlasciciel) -->
            <div v-if="isOwner && m.role !== 'OWNER' && openChild === m.id" class="flex flex-wrap items-center gap-1.5 text-sm">
              <span class="mr-1 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">Rola</span>
              <button
                v-for="r in NEW_ROLES"
                :key="r.id"
                type="button"
                class="h-9 px-3.5 font-semibold"
                :class="[MOTION.button, m.role === r.id ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[12px] bg-[var(--md-surface-container)] text-[var(--md-on-surface-variant)]']"
                @click="m.role !== r.id && run(() => face.setRole(m.id, r.id), `${m.name}: ${r.label.toLowerCase()}`)"
              >
                {{ r.label }}
              </button>
            </div>

            <!-- limity dziecka: TV i muzyka - blokada albo godziny -->
            <Transition
              enter-active-class="transition-[opacity,transform] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
              enter-from-class="opacity-0 -translate-y-2"
            >
              <div v-if="openChild === m.id && limits[m.id]" class="grid grid-cols-1 gap-3 md:grid-cols-2">
                <div
                  v-for="row in [
                    { key: 'tv', label: 'Telewizja', icon: Tv },
                    { key: 'music', label: 'Muzyka i radio', icon: Music },
                  ]"
                  :key="row.key"
                  class="flex flex-col gap-3 rounded-[22px] bg-[var(--md-surface-container)] p-4"
                >
                  <div class="flex items-center justify-between">
                    <span class="flex items-center gap-2 font-bold text-[var(--md-on-surface)]"><component :is="row.icon" class="h-4 w-4" />{{ row.label }}</span>
                    <!-- przelacznik M3: kciuk rosnie po wlaczeniu -->
                    <button
                      type="button"
                      role="switch"
                      :aria-checked="!(limits[m.id] as any)[row.key + 'Blocked']"
                      class="relative h-8 w-14 rounded-full transition-colors duration-200"
                      :class="(limits[m.id] as any)[row.key + 'Blocked'] ? 'bg-[var(--md-surface-high)] ring-2 ring-[var(--md-outline-variant)]' : 'bg-[var(--md-primary)]'"
                      @click="(limits[m.id] as any)[row.key + 'Blocked'] = !(limits[m.id] as any)[row.key + 'Blocked']"
                    >
                      <span
                        class="absolute top-1/2 -translate-y-1/2 rounded-full transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)]"
                        :class="(limits[m.id] as any)[row.key + 'Blocked'] ? 'left-2 h-4 w-4 bg-[var(--md-outline-variant)]' : 'left-7 h-6 w-6 bg-[var(--md-on-primary)]'"
                      ></span>
                    </button>
                  </div>
                  <p v-if="(limits[m.id] as any)[row.key + 'Blocked']" class="flex items-center gap-1.5 text-sm text-rose-300"><Lock class="h-4 w-4" />Zablokowane (rodzic może dać zgodę PIN-em)</p>
                  <div v-else class="flex items-center gap-2 text-sm text-[var(--md-on-surface-variant)]">
                    tylko od
                    <input v-model="(limits[m.id] as any)[row.key + 'From']" type="time" class="rounded-[12px] bg-[var(--md-surface-high)] px-2 py-1.5 text-[var(--md-on-surface)]" />
                    do
                    <input v-model="(limits[m.id] as any)[row.key + 'To']" type="time" class="rounded-[12px] bg-[var(--md-surface-high)] px-2 py-1.5 text-[var(--md-on-surface)]" />
                  </div>
                  <p v-if="!(limits[m.id] as any)[row.key + 'Blocked'] && !(limits[m.id] as any)[row.key + 'From']" class="text-xs text-[var(--md-on-surface-variant)]">Puste godziny = bez limitu</p>
                </div>
                <button
                  type="button"
                  class="flex h-12 items-center justify-center gap-2 rounded-[20px] bg-[var(--md-primary)] font-bold text-[var(--md-on-primary)] hover:rounded-[26px] md:col-span-2"
                  :class="MOTION.button"
                  @click="saveLimits(m)"
                >
                  <Check class="h-4 w-4" />Zapisz limity {{ m.name }}
                </button>
              </div>
            </Transition>
          </div>

          <!-- dodaj osobe (wlasciciel) -->
          <div v-if="isOwner" class="flex flex-col justify-center gap-3 rounded-[28px] border-2 border-dashed border-[var(--md-outline-variant)] p-4">
            <button
              v-if="!adding"
              type="button"
              class="flex h-14 items-center justify-center gap-2 rounded-[22px] font-bold text-[var(--md-primary)] hover:bg-[var(--md-surface-high)]"
              :class="MOTION.button"
              @click="adding = true"
            >
              <Plus class="h-5 w-5" />Dodaj domownika
            </button>
            <form v-else class="flex flex-col gap-3" @submit.prevent="addPerson">
              <input
                v-model="newName"
                maxlength="60"
                placeholder="Imię"
                class="h-12 rounded-[18px] bg-[var(--md-surface-high)] px-4 text-[var(--md-on-surface)] outline-none ring-2 ring-transparent focus:ring-[var(--md-primary)]"
              />
              <div class="flex flex-wrap gap-1.5">
                <button
                  v-for="r in NEW_ROLES"
                  :key="r.id"
                  type="button"
                  class="h-9 px-3.5 text-sm font-semibold"
                  :class="[MOTION.button, newRole === r.id ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[12px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
                  @click="newRole = r.id"
                >
                  {{ r.label }}
                </button>
              </div>
              <p class="text-xs text-[var(--md-on-surface-variant)]">Po kliknięciu nowa osoba staje sama przed kamerą – zapiszę kilka ujęć twarzy.</p>
              <p v-if="capture" class="flex items-center gap-2 rounded-[16px] bg-[var(--md-primary-container)] px-3 py-2 text-sm font-bold text-[var(--md-on-primary-container)]">
                <ScanFace class="h-4 w-4 animate-pulse" />{{ capture }}
              </p>
              <div class="flex gap-2">
                <button type="button" class="h-11 flex-1 rounded-[16px] bg-[var(--md-surface-high)] text-sm font-bold text-[var(--md-on-surface-variant)]" :class="MOTION.button" @click="adding = false">Anuluj</button>
                <button
                  type="submit"
                  :disabled="!newName.trim() || face.busy"
                  class="h-11 flex-[2] rounded-[16px] bg-[var(--md-primary)] text-sm font-bold text-[var(--md-on-primary)] disabled:opacity-50"
                  :class="MOTION.button"
                >
                  Dodaj i zapisz twarz
                </button>
              </div>
            </form>
          </div>
        </div>

        <!-- Tryb Goscia -->
        <div v-if="canGuest" class="flex items-center gap-4 rounded-[28px] bg-[var(--md-surface-high)] p-4">
          <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]"><UserCheck class="h-5 w-5" /></div>
          <div class="min-w-0 flex-1">
            <p class="font-bold text-[var(--md-on-surface)]">Tryb Gościa</p>
            <p class="text-sm text-[var(--md-on-surface-variant)]">Nieznana twarz odblokuje hub z prawami gościa (światło, muzyka – bez zadań i zamków).</p>
          </div>
          <button
            type="button"
            class="h-11 px-5 text-sm font-bold"
            :class="[MOTION.button, face.guestMode ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'rounded-[16px] bg-[var(--md-surface-container)] text-[var(--md-on-surface)]']"
            @click="toggleGuest"
          >
            {{ face.guestMode ? "Włączony – wyłącz" : "Włącz na 2 godz." }}
          </button>
        </div>
      </div>

      <!-- ============================ MOJ PROFIL ============================ -->
      <div v-else-if="tab === 'me'" key="me" class="grid min-h-0 flex-1 grid-cols-1 gap-4 overflow-y-auto pr-1 lg:grid-cols-2">
        <div v-if="!me" class="text-[var(--md-on-surface-variant)]">Zaloguj się, aby zmienić swój profil.</div>
        <template v-else>
          <!-- PIN: wlasna klawiatura jak na ekranie blokady -->
          <div class="flex flex-col items-center gap-4 rounded-[28px] bg-[var(--md-surface-high)] p-5">
            <div class="flex w-full items-center gap-3">
              <KeyRound class="h-6 w-6 text-[var(--md-primary)]" />
              <div>
                <p class="font-bold text-[var(--md-on-surface)]">Mój PIN {{ myMember?.hasPin ? "(ustawiony)" : "" }}</p>
                <p class="text-xs text-[var(--md-on-surface-variant)]">
                  Logowanie na ekranie blokady{{ face.can("GRANT_OVERRIDE") ? " i zgody dla dzieci" : "" }}
                </p>
              </div>
            </div>
            <div class="flex gap-4">
              <div
                v-for="i in 4"
                :key="i"
                class="h-4 w-4"
                :class="[MOTION.snappy, i <= pin.length ? 'scale-125 rounded-full bg-[var(--md-primary)]' : 'rounded-[6px] bg-[var(--md-surface-container)]']"
              ></div>
            </div>
            <div class="grid w-full max-w-[260px] grid-cols-3 gap-2">
              <button
                v-for="d in ['1', '2', '3', '4', '5', '6', '7', '8', '9', '<', '0', 'ok']"
                :key="d"
                type="button"
                class="flex h-12 items-center justify-center rounded-[20px] text-xl font-bold active:rounded-[28px]"
                :class="[
                  MOTION.button,
                  d === 'ok' ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]' : d === '<' ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'bg-[var(--md-surface-container)] text-[var(--md-on-surface)]',
                ]"
                @click="d === 'ok' ? savePin() : pinDigit(d)"
              >
                <Check v-if="d === 'ok'" class="h-5 w-5" />
                <template v-else>{{ d === "<" ? "⌫" : d }}</template>
              </button>
            </div>
            <p v-if="pinMsg" class="text-sm font-semibold text-[var(--md-on-surface)]">{{ pinMsg }}</p>
            <button v-if="myMember?.hasPin" type="button" class="text-xs text-rose-300" @click="savePin(true)">Usuń mój PIN</button>
          </div>

          <!-- twarz -->
          <div class="flex flex-col gap-4 rounded-[28px] bg-[var(--md-surface-high)] p-5">
            <div class="flex items-center gap-3">
              <ScanFace class="h-6 w-6 text-[var(--md-primary)]" />
              <div>
                <p class="font-bold text-[var(--md-on-surface)]">Face ID</p>
                <p class="text-xs text-[var(--md-on-surface-variant)]">{{ myMember?.faces ?? 0 }} zapisanych ujęć twarzy</p>
              </div>
            </div>
            <p class="text-sm text-[var(--md-on-surface-variant)]">
              Hub gorzej Cię rozpoznaje (okulary, inne światło)? Dodaj kilka ujęć – stań sam przed kamerą.
            </p>
            <p v-if="myFace" class="flex items-center gap-2 rounded-[16px] bg-[var(--md-primary-container)] px-3 py-2 text-sm font-bold text-[var(--md-on-primary-container)]">
              <ScanFace class="h-4 w-4 animate-pulse" />{{ myFace }}
            </p>
            <button
              type="button"
              :disabled="face.busy"
              class="mt-auto flex h-12 items-center justify-center gap-2 rounded-[20px] bg-[var(--md-primary)] font-bold text-[var(--md-on-primary)] disabled:opacity-50"
              :class="MOTION.button"
              @click="addMyFace"
            >
              <Camera class="h-4 w-4" />Dodaj ujęcia mojej twarzy
            </button>
            <button
              type="button"
              class="flex h-12 items-center justify-center gap-2 rounded-[20px] bg-[var(--md-surface-container)] font-bold text-[var(--md-on-surface)]"
              :class="MOTION.button"
              @click="face.lock('Zablokowano ręcznie'); home.enterScreensaver()"
            >
              <Lock class="h-4 w-4" />Wyloguj i zablokuj
            </button>
          </div>
        </template>
      </div>

      <!-- ============================ ASYSTENT ============================ -->
      <div v-else-if="tab === 'assistant'" key="assistant" class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1">
        <div class="flex items-center gap-4 rounded-[28px] bg-[var(--md-surface-high)] p-5">
          <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]"><Mic class="h-5 w-5" /></div>
          <div class="min-w-0 flex-1">
            <p class="font-bold text-[var(--md-on-surface)]">Nasłuch „{{ ai.wakeLabel }}”</p>
            <p class="text-sm text-[var(--md-on-surface-variant)]">
              Powiedz „{{ ai.wakeLabel }}” i polecenie. Działa tylko przy odblokowanym hubie; rozmowy bez słowa-klucza nie opuszczają tabletu.
            </p>
          </div>
          <button
            type="button"
            role="switch"
            :aria-checked="ai.wakeEnabled"
            class="relative h-8 w-14 shrink-0 rounded-full transition-colors duration-200"
            :class="ai.wakeEnabled ? 'bg-[var(--md-primary)]' : 'bg-[var(--md-surface-container)] ring-2 ring-[var(--md-outline-variant)]'"
            @click="ai.setWakeEnabled(!ai.wakeEnabled)"
          >
            <span
              class="absolute top-1/2 -translate-y-1/2 rounded-full transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)]"
              :class="ai.wakeEnabled ? 'left-7 h-6 w-6 bg-[var(--md-on-primary)]' : 'left-2 h-4 w-4 bg-[var(--md-outline-variant)]'"
            ></span>
          </button>
        </div>

        <div class="flex flex-col gap-3 rounded-[28px] bg-[var(--md-surface-high)] p-5">
          <div class="flex items-center gap-3">
            <Volume2 class="h-6 w-6 text-[var(--md-primary)]" />
            <p class="font-bold text-[var(--md-on-surface)]">Głos huba</p>
          </div>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="v in [{ id: '', label: 'Automatycznie' }, ...SERVER_VOICES.map((s) => ({ id: s.id, label: s.label })), ...polishVoices.map((p) => ({ id: p.name, label: p.name }))]"
              :key="v.id"
              type="button"
              class="h-10 px-4 text-sm font-semibold"
              :class="[MOTION.button, (chosenVoiceName ?? '') === v.id ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[14px] bg-[var(--md-surface-container)] text-[var(--md-on-surface-variant)]']"
              style="transition-property: border-radius, background-color, transform"
              @click="chooseVoice(v.id || null); say('Cześć, tak teraz brzmię.')"
            >
              {{ v.label }}
            </button>
          </div>
        </div>
      </div>

      <!-- ============================ TABLET (karty Kazia) ============================ -->
      <div v-else key="tablet" class="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto pr-1">
        <div class="grid grid-cols-1 gap-4 md:grid-cols-3">
          <div class="flex flex-col justify-between rounded-[28px] bg-[var(--md-surface-high)] p-6">
            <div>
              <ShieldAlert v-if="home.systemState.rootStatus === 'denied'" class="h-7 w-7 text-red-400" />
              <ShieldCheck v-else class="h-7 w-7 text-[var(--md-primary)]" />
              <h3 class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Dostęp Root</h3>
              <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">Sterowanie ładowaniem i jasnością ekranu.</p>
            </div>
            <button
              :disabled="home.systemState.rootStatus === 'granted' || home.systemState.rootStatus === 'denied' || home.systemState.rootStatus === 'checking'"
              @click="androidBridge.requestRoot()"
              class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold disabled:active:scale-100"
              :class="[
                MOTION.button,
                MOTION.morphShape(home.systemState.rootStatus === 'granted'),
                home.systemState.rootStatus === 'denied'
                  ? 'cursor-not-allowed bg-red-500/20 text-red-300 ring-1 ring-red-500/30'
                  : home.systemState.rootStatus === 'granted'
                    ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
                    : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
              ]"
            >
              <Check v-if="home.systemState.rootStatus === 'granted'" class="h-4 w-4" />
              <span>
                {{
                  home.systemState.rootStatus === "granted"
                    ? "Root aktywny"
                    : home.systemState.rootStatus === "denied"
                      ? "Odmówiono Roota"
                      : home.systemState.rootStatus === "checking"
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
              <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">Face ID, polecenia głosowe i „{{ ai.wakeLabel }}”.</p>
            </div>
            <button
              :disabled="home.systemState.cameraGranted && home.systemState.micGranted"
              @click="androidBridge.requestAppPermissions()"
              class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold disabled:active:scale-100"
              :class="[
                MOTION.button,
                MOTION.morphShape(home.systemState.cameraGranted && home.systemState.micGranted),
                home.systemState.cameraGranted && home.systemState.micGranted
                  ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
                  : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
              ]"
            >
              <Check v-if="home.systemState.cameraGranted && home.systemState.micGranted" class="h-4 w-4" />
              <span>{{ home.systemState.cameraGranted && home.systemState.micGranted ? "Przyznane" : "Przyznaj uprawnienia" }}</span>
            </button>
          </div>

          <div class="flex flex-col justify-between rounded-[28px] bg-[var(--md-surface-high)] p-6">
            <div>
              <Home class="h-7 w-7 text-[var(--md-primary)]" />
              <h3 class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Domyślny Launcher</h3>
              <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">Uruchamia HomeDock jako ekran główny.</p>
            </div>
            <button
              :disabled="home.systemState.isDefaultLauncher"
              @click="androidBridge.requestLauncherRole()"
              class="mt-6 flex h-12 items-center justify-center gap-2 px-5 text-sm font-bold disabled:active:scale-100"
              :class="[
                MOTION.button,
                MOTION.morphShape(home.systemState.isDefaultLauncher),
                home.systemState.isDefaultLauncher
                  ? 'cursor-default bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
                  : 'bg-[var(--md-primary)] text-[var(--md-on-primary)]',
              ]"
            >
              <Check v-if="home.systemState.isDefaultLauncher" class="h-4 w-4" />
              <span>{{ home.systemState.isDefaultLauncher ? "Aktywny Launcher" : "Ustaw jako Launcher" }}</span>
            </button>
          </div>
        </div>

        <div class="flex justify-end">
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
    </Transition>

    <!-- komunikat (snackbar M3) -->
    <Transition
      enter-active-class="transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
      enter-from-class="translate-y-4 opacity-0"
      leave-active-class="transition-opacity duration-200"
      leave-to-class="opacity-0"
    >
      <div
        v-if="status"
        class="fixed bottom-6 left-1/2 z-[70] -translate-x-1/2 rounded-[16px] px-5 py-3 text-sm font-bold shadow-2xl"
        :class="status.ok ? 'bg-[var(--md-on-surface)] text-[var(--md-surface)]' : 'bg-rose-500 text-white'"
      >
        {{ status.text }}
      </div>
    </Transition>
  </div>
</template>
