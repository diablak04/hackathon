<script setup lang="ts">
import { ref, computed } from "vue"
import { useNow } from "@vueuse/core"
import { useHomeStore, type NavSection } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import {
  Sparkles,
  Home,
  Thermometer,
  CheckSquare,
  Layers,
  Mic,
  CloudSun,
  Droplets,
  Check,
  Radio,
  BatteryCharging,
  Sun,
} from "@lucide/vue"

const store = useHomeStore()
const isHoldingMic = ref(false)
const now = useNow()
let voiceTimer: ReturnType<typeof setTimeout> | null = null

const formattedTime = computed(() =>
  now.value.toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
)
const formattedDate = computed(() =>
  now.value.toLocaleDateString("pl-PL", { weekday: "long", day: "numeric", month: "long" })
)

const navItems: { id: NavSection; icon: unknown; label: string }[] = [
  { id: "home", icon: Home, label: "Dom" },
  { id: "climate", icon: Thermometer, label: "Klimat" },
  { id: "tasks", icon: CheckSquare, label: "Taski" },
  { id: "scenes", icon: Layers, label: "Sceny" },
]

function toggleAmbient() {
  store.isAmbient = !store.isAmbient
  androidBridge.setBrightness(store.isAmbient ? 15 : 85)
}

function startHoldVoice() {
  if (voiceTimer) clearTimeout(voiceTimer)
  isHoldingMic.value = true
  store.voiceState = "listening"
  store.voiceHint = "Słucham Cię... mów naturalnie"
}

function stopHoldVoice() {
  if (!isHoldingMic.value) return
  isHoldingMic.value = false
  store.voiceState = "processing"
  store.voiceHint = "Przetwarzam intencję..."
  voiceTimer = setTimeout(() => {
    store.voiceState = "idle"
    store.voiceHint = "Przytrzymaj lub powiedz „Hej Dom”"
  }, 2000)
}

function triggerQuickVoice() {
  if (voiceTimer) clearTimeout(voiceTimer)
  store.voiceState = "listening"
  store.voiceHint = "Nasłuch „Hej Dom” · czekam na koniec wypowiedzi"
  voiceTimer = setTimeout(() => {
    store.voiceState = "processing"
    store.voiceHint = "Rozumiem intencję wypowiedzi..."
    voiceTimer = setTimeout(() => {
      store.voiceState = "idle"
      store.voiceHint = "Przytrzymaj lub powiedz „Hej Dom”"
    }, 2000)
  }, 2200)
}

function getStackOffset(index: number): number {
  const len = store.dailyTasks.length
  return (index - store.frontTaskIndex + len) % len
}

function getFanSlot(index: number): number {
  const len = store.fanScenes.length
  return (index - store.activeFanIndex + len) % len
}
</script>

<template>
  <div class="min-h-screen w-screen bg-zinc-100 p-4 text-zinc-900 lg:h-screen lg:overflow-hidden lg:p-6">
    <Transition
      mode="out-in"
      :enter-active-class="MOTION.viewSwap.enterActive"
      :enter-from-class="MOTION.viewSwap.enterFrom"
      :enter-to-class="MOTION.viewSwap.enterTo"
      :leave-active-class="MOTION.viewSwap.leaveActive"
      :leave-from-class="MOTION.viewSwap.leaveFrom"
      :leave-to-class="MOTION.viewSwap.leaveTo"
    >
      <!-- PASYWNY EKRAN (Ambient Light Mode) -->
      <main
        v-if="store.isAmbient"
        key="ambient"
        @click="toggleAmbient"
        class="flex h-full min-h-[calc(100vh-2rem)] cursor-pointer flex-col items-center justify-between rounded-[36px] bg-white p-10 text-center shadow-sm lg:min-h-0"
      >
        <div class="flex w-full max-w-4xl items-center justify-between text-sm text-zinc-400">
          <span class="rounded-full bg-zinc-100 px-4 py-1.5 font-medium text-zinc-600">
            {{ store.activeProfile.name }} · Tryb pasywny
          </span>
          <span class="flex items-center gap-1.5 rounded-full bg-zinc-100 px-4 py-1.5 font-medium text-zinc-600">
            <BatteryCharging class="h-4 w-4 text-emerald-600" />
            80%
          </span>
        </div>

        <div class="flex flex-col items-center">
          <p class="text-xl capitalize text-zinc-400">{{ formattedDate }}</p>
          <h1 class="mt-2 text-8xl font-semibold tracking-tight text-zinc-900 sm:text-9xl">
            {{ formattedTime }}
          </h1>
          <div class="mt-8 flex flex-wrap items-center justify-center gap-6 text-lg text-zinc-500">
            <span class="flex items-center gap-2">
              <CloudSun class="h-5 w-5 text-amber-500" />
              {{ store.weather.outdoorTemp }}°C / {{ store.weather.indoorTemp }}°C
            </span>
            <span class="flex items-center gap-2">
              <Droplets class="h-5 w-5 text-sky-500" />
              {{ store.weather.humidity }}%
            </span>
            <span class="flex items-center gap-2">
              <CheckSquare class="h-5 w-5 text-zinc-700" />
              {{ store.dailyTasks.filter((t) => !t.done).length }} taski na dziś
            </span>
          </div>
        </div>

        <div class="flex items-center gap-3 rounded-full bg-zinc-100 px-6 py-3 text-sm text-zinc-500">
          <span class="relative flex h-2.5 w-2.5">
            <span class="absolute inline-flex h-full w-full animate-ping rounded-full bg-zinc-900 opacity-40"></span>
            <span class="relative inline-flex h-2.5 w-2.5 rounded-full bg-zinc-900"></span>
          </span>
          <span>Dotknij ekran lub powiedz „Hej Dom”</span>
        </div>
      </main>

      <!-- GLOWNY PRZESTRZENNY EKRAN HOME (1:1 z makieta) -->
      <main
        v-else
        key="dashboard"
        class="mx-auto flex h-full max-w-[1440px] flex-col gap-4 lg:flex-row lg:gap-5"
      >
        <!-- 1. LEWY PIONOWY DOK -->
        <aside class="flex shrink-0 items-center justify-between gap-4 lg:w-20 lg:flex-col lg:py-1">
          <!-- Gorne kolko: Logo / Tryb Pasywny -->
          <button
            @click="toggleAmbient"
            title="Przełącz tryb pasywny"
            class="flex h-16 w-16 items-center justify-center rounded-full bg-white text-zinc-900 shadow-sm ring-1 ring-zinc-200/80"
            :class="[MOTION.snappy, MOTION.press]"
          >
            <Sparkles class="h-6 w-6" />
          </button>

          <!-- Pionowa kapsula nawigacji -->
          <div class="flex items-center gap-2 rounded-full bg-white/90 p-2 shadow-sm ring-1 ring-zinc-200/70 lg:flex-1 lg:flex-col lg:justify-between lg:py-5">
            <div class="flex items-center gap-2 lg:flex-col lg:gap-3">
              <button
                v-for="item in navItems"
                :key="item.id"
                @click="store.activeNav = item.id"
                :title="item.label"
                class="flex h-12 w-12 items-center justify-center rounded-full"
                :class="[
                  MOTION.snappy,
                  MOTION.press,
                  store.activeNav === item.id
                    ? 'bg-zinc-900 text-white shadow-sm'
                    : 'text-zinc-400 hover:bg-zinc-100 hover:text-zinc-800',
                ]"
              >
                <component :is="item.icon" class="h-5 w-5" />
              </button>
            </div>

            <div class="hidden h-px w-6 bg-zinc-200 lg:block"></div>

            <div class="flex items-center gap-2 lg:flex-col lg:gap-3">
              <!-- Maly status Docka (bateria) -->
              <div
                title="Bateria Docka: 80%"
                class="flex h-10 w-10 items-center justify-center rounded-full bg-zinc-100 text-emerald-600"
              >
                <BatteryCharging class="h-4 w-4" />
              </div>

              <!-- Dolne kolko: Domownik -->
              <button
                @click="store.cycleProfile"
                :title="store.activeProfile.name"
                class="flex h-12 w-12 items-center justify-center rounded-full bg-zinc-900 text-base font-semibold text-white shadow-sm"
                :class="[MOTION.snappy, MOTION.press]"
              >
                {{ store.activeProfile.short }}
              </button>
            </div>
          </div>
        </aside>

        <!-- 2. SRODKOWA STREFA (Ksztalt L + Wciete kolko + Dolno-srodkowa karta) -->
        <section class="relative flex min-h-[520px] flex-1 flex-col lg:min-h-0">
          <!-- Wciete kolko na lewej krawedzi glownej karty (szybki trigger mowy) -->
          <button
            @click="triggerQuickVoice"
            title="Szybka komenda głosowa"
            class="hidden lg:flex absolute -left-6 top-1/2 z-40 h-14 w-14 -translate-y-1/2 items-center justify-center rounded-full bg-white text-zinc-900 shadow-sm ring-[10px] ring-zinc-100"
            :class="[MOTION.snappy, MOTION.press]"
          >
            <Radio v-if="store.voiceState === 'listening'" class="h-5 w-5 animate-pulse text-zinc-900" />
            <Mic v-else class="h-5 w-5" />
          </button>

          <!-- Glowna biala karta (stanowi baze ksztaltu L) -->
          <div class="relative flex h-full w-full flex-col justify-between rounded-[34px] bg-white p-7 shadow-sm ring-1 ring-zinc-200/70 lg:p-10">
            <!-- Gorna/Centralna przestrzen (duzo powietrza, plynne przejscie Summary <-> Mowa) -->
            <div class="flex flex-1 items-center justify-center lg:pb-[18%]">
              <Transition
                mode="out-in"
                :enter-active-class="MOTION.heroContent.enterActive"
                :enter-from-class="MOTION.heroContent.enterFrom"
                :enter-to-class="MOTION.heroContent.enterTo"
                :leave-active-class="MOTION.heroContent.leaveActive"
                :leave-from-class="MOTION.heroContent.leaveFrom"
                :leave-to-class="MOTION.heroContent.leaveTo"
              >
                <!-- Widok abstrakcyjnej mowy podczas sluchania -->
                <div
                  v-if="store.voiceState !== 'idle'"
                  key="voice-active"
                  class="flex flex-col items-center text-center"
                >
                  <div class="relative flex h-32 w-32 items-center justify-center">
                    <span class="absolute h-full w-full animate-ping rounded-full bg-zinc-900/10"></span>
                    <span class="absolute h-24 w-24 animate-pulse rounded-full bg-zinc-900/15"></span>
                    <div class="relative flex h-16 w-16 items-center justify-center rounded-full bg-zinc-900 text-white shadow-lg">
                      <Sparkles class="h-7 w-7" />
                    </div>
                  </div>
                  <p class="mt-6 text-2xl font-medium tracking-tight text-zinc-900">
                    {{ store.voiceHint }}
                  </p>
                </div>

                <!-- Spokojne Summary Dnia w pustej przestrzeni -->
                <div
                  v-else
                  key="summary-calm"
                  class="flex flex-col items-center text-center"
                >
                  <p class="text-sm font-medium uppercase tracking-widest text-zinc-400">
                    {{ store.activeProfile.name }} · {{ formattedDate }}
                  </p>
                  <h2 class="mt-2 text-7xl font-semibold tracking-tight text-zinc-900 sm:text-8xl">
                    {{ formattedTime }}
                  </h2>

                  <div class="mt-8 flex flex-wrap items-center justify-center gap-4">
                    <div class="flex items-center gap-2.5 rounded-full bg-zinc-100/90 px-5 py-2.5 text-base font-medium text-zinc-700">
                      <CloudSun class="h-5 w-5 text-amber-500" />
                      <span>{{ store.weather.condition }}</span>
                    </div>
                    <div class="flex items-center gap-2 rounded-full bg-zinc-100/90 px-5 py-2.5 text-base font-medium text-zinc-700">
                      <Sun class="h-5 w-5 text-orange-500" />
                      <span>{{ store.weather.outdoorTemp }}° / {{ store.weather.indoorTemp }}°C</span>
                    </div>
                    <div class="flex items-center gap-2 rounded-full bg-zinc-100/90 px-5 py-2.5 text-base font-medium text-zinc-700">
                      <Droplets class="h-5 w-5 text-sky-500" />
                      <span>{{ store.weather.humidity }}%</span>
                    </div>
                  </div>
                </div>
              </Transition>
            </div>

            <!-- Dolna-lewa kapsula Abstrakcyjnej Mowy (dokladnie jak na makiecie) -->
            <div class="mt-6 flex items-center lg:mt-0 lg:w-[44%]">
              <button
                @pointerdown="startHoldVoice"
                @pointerup="stopHoldVoice"
                @pointercancel="stopHoldVoice"
                @pointerleave="isHoldingMic && stopHoldVoice()"
                class="flex h-16 w-full select-none items-center gap-3.5 rounded-full px-3 pr-6 text-left touch-none"
                :class="[
                  MOTION.snappy,
                  MOTION.press,
                  isHoldingMic || store.voiceState === 'listening'
                    ? 'bg-zinc-900 text-white shadow-md'
                    : 'bg-zinc-100 text-zinc-700 hover:bg-zinc-200/70',
                ]"
              >
                <span
                  class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full"
                  :class="isHoldingMic || store.voiceState === 'listening' ? 'bg-white text-zinc-900' : 'bg-zinc-900 text-white'"
                >
                  <Sparkles class="h-4 w-4" />
                </span>
                <span class="truncate text-sm font-medium">
                  {{ isHoldingMic ? "Słucham... puść aby wysłać" : store.voiceHint }}
                </span>
              </button>
            </div>

            <!-- Wciecie w prawym dolnym rogu glownej karty: Karta Siatki 3x3 -->
            <div class="mt-4 lg:mt-0 lg:absolute lg:bottom-0 lg:right-0 lg:h-[39%] lg:w-[54%] lg:rounded-tl-[34px] lg:bg-zinc-100 lg:pl-4 lg:pt-4">
              <div class="flex h-full w-full flex-col justify-between rounded-[28px] bg-white p-5 shadow-sm ring-1 ring-zinc-200/70">
                <div class="flex items-center justify-between">
                  <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
                    Sterowanie
                  </span>
                  <span class="text-xs font-medium text-zinc-400">
                    Aktywne: {{ store.activeControlsCount }}
                  </span>
                </div>

                <!-- Siatka 3x3 pigulek ze szkicu -->
                <div class="my-3 grid grid-cols-3 gap-2">
                  <button
                    v-for="ctrl in store.quickControls"
                    :key="ctrl.id"
                    @click="store.toggleQuickControl(ctrl.id)"
                    class="h-10 rounded-full px-3 text-xs font-medium truncate"
                    :class="[
                      MOTION.snappy,
                      MOTION.press,
                      ctrl.isOn
                        ? 'bg-zinc-900 text-white shadow-sm'
                        : 'bg-zinc-100 text-zinc-500 hover:bg-zinc-200/70',
                    ]"
                  >
                    {{ ctrl.label }}
                  </button>
                </div>

                <!-- Minimalistyczny segmentowy pasek na dole karty -->
                <div class="flex items-center gap-1.5">
                  <div
                    v-for="n in 6"
                    :key="n"
                    class="h-1 flex-1 rounded-full"
                    :class="[MOTION.snappy, n <= store.activeControlsCount ? 'bg-zinc-900' : 'bg-zinc-200']"
                  ></div>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- 3. PRAWA KOLUMNA (3 bloki dokladnie jak na makiecie) -->
        <aside class="flex shrink-0 flex-col gap-4 lg:w-80 lg:gap-5">
          <!-- Prawy gorny pasek: Status dnia -->
          <div class="flex h-16 items-center justify-between rounded-full bg-white px-6 shadow-sm ring-1 ring-zinc-200/70">
            <span class="text-sm font-semibold text-zinc-800">Summary dnia</span>
            <span class="rounded-full bg-zinc-100 px-3 py-1 text-xs font-medium text-zinc-600">
              {{ store.weather.indoorTemp }}°C · {{ store.weather.humidity }}%
            </span>
          </div>

          <!-- Prawy srodek: Stos 3 nakladajacych sie kart (Taski na dzis) -->
          <div class="relative h-64 pt-8 lg:flex-1 lg:min-h-[220px]">
            <div
              v-for="(task, idx) in store.dailyTasks"
              :key="task.id"
              @click="store.focusTask(idx)"
              class="absolute inset-x-0 bottom-0 flex h-[82%] cursor-pointer flex-col justify-between rounded-[28px] bg-white p-5 ring-1 ring-zinc-200/80"
              :class="[MOTION.spring, MOTION.stackCard(getStackOffset(idx))]"
            >
              <div class="flex items-start justify-between gap-3">
                <button
                  @click.stop="store.toggleTaskDone(task.id)"
                  class="flex h-11 w-8 shrink-0 items-center justify-center rounded-full ring-1 ring-zinc-200"
                  :class="[
                    MOTION.snappy,
                    MOTION.press,
                    task.done ? 'bg-zinc-900 text-white' : 'bg-zinc-100 text-zinc-400 hover:bg-zinc-200',
                  ]"
                >
                  <Check class="h-4 w-4" />
                </button>
                <span class="rounded-full bg-zinc-100 px-3 py-1 text-xs font-medium text-zinc-500">
                  {{ task.owner }}
                </span>
              </div>

              <div>
                <p class="text-xs font-medium text-zinc-400">{{ task.time }}</p>
                <h3
                  class="mt-1 text-lg font-semibold leading-snug text-zinc-900"
                  :class="task.done ? 'line-through text-zinc-400' : ''"
                >
                  {{ task.title }}
                </h3>
              </div>
            </div>
          </div>

          <!-- Prawy dol: Karta z wachlarzem 3 ukosnych kart (Sceny / Atmosfera) -->
          <div
            @click="store.cycleFanScene"
            class="relative flex h-60 cursor-pointer flex-col justify-between overflow-hidden rounded-[30px] bg-white p-5 shadow-sm ring-1 ring-zinc-200/70"
            :class="MOTION.press"
          >
            <div class="flex items-center justify-between">
              <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
                Sceny
              </span>
              <span class="h-7 w-7 rounded-full ring-1 ring-zinc-200"></span>
            </div>

            <!-- Wachlarz 3 kart -->
            <div class="relative mt-4 h-36 w-full">
              <div
                v-for="(scene, idx) in store.fanScenes"
                :key="scene.id"
                class="absolute bottom-0 right-0 flex h-32 w-48 origin-bottom-left flex-col justify-between rounded-2xl p-4 ring-1 ring-black/5"
                :class="[MOTION.spring, MOTION.fanCard(getFanSlot(idx)), scene.tone]"
              >
                <span class="text-xs opacity-70">Atmosfera</span>
                <div>
                  <p class="text-base font-semibold leading-tight">{{ scene.title }}</p>
                  <p class="mt-0.5 text-xs opacity-75">{{ scene.subtitle }}</p>
                </div>
              </div>
            </div>
          </div>
        </aside>
      </main>
    </Transition>
  </div>
</template>
