<script setup lang="ts">
import { ref, computed } from "vue"
import { useNow } from "@vueuse/core"
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card"
import { Button } from "@/components/ui/button"
import { Switch } from "@/components/ui/switch"
import { Slider } from "@/components/ui/slider"
import { Badge } from "@/components/ui/badge"
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs"
import {
  CloudSun,
  Droplets,
  Thermometer,
  Check,
  Circle,
  Lightbulb,
  Lock,
  Tv,
  Mic,
  Sparkles,
  Moon,
  Sun,
  BatteryCharging,
  Users,
  Wifi,
  Radio,
} from "@lucide/vue"

const store = useHomeStore()
const activeRoom = ref("Wszystkie")
const isHoldingMic = ref(false)
const now = useNow()

let voiceTimer: ReturnType<typeof setTimeout> | null = null

const formattedTime = computed(() =>
  now.value.toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
)
const formattedDate = computed(() =>
  now.value.toLocaleDateString("pl-PL", { weekday: "long", day: "numeric", month: "long" })
)

const filteredDevices = computed(() =>
  activeRoom.value === "Wszystkie"
    ? store.devices
    : store.devices.filter((d) => d.room === activeRoom.value)
)

function iconFor(type: string) {
  if (type === "light") return Lightbulb
  if (type === "thermostat") return Thermometer
  if (type === "lock") return Lock
  return Tv
}

function toggleAmbient() {
  const next = store.presenceMode === "ambient" ? "dashboard" : "ambient"
  store.presenceMode = next
  androidBridge.setBrightness(next === "ambient" ? 10 : 80)
}

function toggleBatteryGuard(enabled: boolean) {
  store.chargeLimitEnabled = enabled
  androidBridge.setChargeLimit(enabled ? 80 : 100)
}

function startHoldVoice() {
  if (voiceTimer) clearTimeout(voiceTimer)
  isHoldingMic.value = true
  store.voiceState = "listening"
  store.lastVoiceIntent = "Słucham Cię... mów naturalnie (puść, gdy skończysz)"
}

function stopHoldVoice() {
  if (!isHoldingMic.value) return
  isHoldingMic.value = false
  simulateProcessing("Przetwarzam intencję wypowiedzi...")
}

function simulateKeywordTrigger() {
  if (voiceTimer) clearTimeout(voiceTimer)
  store.voiceState = "listening"
  store.lastVoiceIntent = "Wykryto „Hej Dom” · czekam aż dokończysz wypowiedź..."
  voiceTimer = setTimeout(() => {
    simulateProcessing("Intencja: „Zrób przytulniejszy klimat i sprawdź zadania”")
  }, 2200)
}

function simulateProcessing(message: string) {
  store.voiceState = "processing"
  store.lastVoiceIntent = message
  voiceTimer = setTimeout(() => {
    store.voiceState = "idle"
    store.lastVoiceIntent = "Gotowe! Powiedz „Hej Dom” lub przytrzymaj mikrofon"
  }, 2400)
}
</script>

<template>
  <!-- 1. PASYWNY EKRAN (Tryb Ambient / StandBy) -->
  <main
    v-if="store.presenceMode === 'ambient'"
    @click="toggleAmbient"
    class="flex min-h-screen cursor-pointer flex-col items-center justify-between bg-background p-10 text-center"
  >
    <div class="flex w-full max-w-4xl items-center justify-between text-muted-foreground">
      <Badge variant="outline" class="px-4 py-1.5 text-sm">
        <Wifi class="mr-2 h-4 w-4" />
        HomeDock · Tryb pasywny
      </Badge>
      <Badge variant="outline" class="px-4 py-1.5 text-sm">
        <BatteryCharging class="mr-2 h-4 w-4 text-emerald-400" />
        Dock {{ store.dockBattery }}%
      </Badge>
    </div>

    <div class="flex flex-col items-center">
      <p class="text-2xl capitalize text-muted-foreground">{{ formattedDate }}</p>
      <h1 class="mt-3 text-8xl font-bold tracking-tight sm:text-9xl">
        {{ formattedTime }}
      </h1>

      <div class="mt-10 grid grid-cols-3 gap-4 sm:gap-6">
        <Card class="px-6 py-4">
          <div class="flex items-center justify-center gap-2 text-muted-foreground">
            <CloudSun class="h-5 w-5 text-amber-400" />
            <span class="text-sm">Pogoda / Temp</span>
          </div>
          <p class="mt-1 text-2xl font-semibold">
            {{ store.weatherSummary.outdoorTemp }}°C / {{ store.weatherSummary.indoorTemp }}°C
          </p>
        </Card>

        <Card class="px-6 py-4">
          <div class="flex items-center justify-center gap-2 text-muted-foreground">
            <Droplets class="h-5 w-5 text-sky-400" />
            <span class="text-sm">Wilgotność</span>
          </div>
          <p class="mt-1 text-2xl font-semibold">
            {{ store.weatherSummary.indoorHumidity }}%
          </p>
        </Card>

        <Card class="px-6 py-4">
          <div class="flex items-center justify-center gap-2 text-muted-foreground">
            <Check class="h-5 w-5 text-emerald-400" />
            <span class="text-sm">Taski na dziś</span>
          </div>
          <p class="mt-1 text-2xl font-semibold">
            {{ store.pendingTasksCount }} do zrobienia
          </p>
        </Card>
      </div>
    </div>

    <div class="flex items-center gap-3 rounded-full border bg-card px-6 py-3">
      <span class="relative flex h-3 w-3">
        <span class="absolute inline-flex h-full w-full animate-ping rounded-full bg-primary opacity-75"></span>
        <span class="relative inline-flex h-3 w-3 rounded-full bg-primary"></span>
      </span>
      <span class="text-sm text-muted-foreground">
        Powiedz „Hej Dom” lub dotknij ekranu, aby otworzyć Hub
      </span>
    </div>
  </main>

  <!-- 2. GLOWNY EKRAN HOME (Hub Domowy dla Domownikow) -->
  <main v-else class="mx-auto flex min-h-screen max-w-7xl flex-col gap-6 p-6 lg:p-8">
    <header class="flex flex-wrap items-center justify-between gap-4">
      <div class="flex items-center gap-4">
        <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-primary/15 text-primary">
          <Sparkles class="h-6 w-6" />
        </div>
        <div>
          <h1 class="text-2xl font-bold tracking-tight sm:text-3xl">HomeDock</h1>
          <p class="text-sm text-muted-foreground capitalize">
            {{ formattedDate }} · {{ formattedTime }}
          </p>
        </div>
      </div>

      <div class="flex flex-wrap items-center gap-2 rounded-2xl border bg-card p-1.5">
        <Users class="mx-2 h-5 w-5 text-muted-foreground" />
        <Button
          v-for="person in store.profiles"
          :key="person"
          :variant="store.activeProfile === person ? 'default' : 'ghost'"
          class="h-11 rounded-xl px-4 text-base"
          @click="store.activeProfile = person"
        >
          {{ person }}
        </Button>
      </div>

      <div class="flex items-center gap-3">
        <Button
          variant="outline"
          class="h-12 rounded-2xl px-4 text-base"
          @click="toggleBatteryGuard(!store.chargeLimitEnabled)"
        >
          <BatteryCharging class="mr-2 h-5 w-5 text-emerald-400" />
          {{ store.dockBattery }}%
          <Badge variant="secondary" class="ml-2">
            {{ store.chargeLimitEnabled ? "80%" : "100%" }}
          </Badge>
        </Button>

        <Button
          variant="secondary"
          class="h-12 rounded-2xl px-5 text-base"
          @click="toggleAmbient"
        >
          <Moon class="mr-2 h-5 w-5" />
          Pasywny ekran
        </Button>
      </div>
    </header>

    <section class="grid flex-1 grid-cols-1 gap-6 lg:grid-cols-12">
      <div class="flex flex-col gap-6 lg:col-span-5">
        <Card class="rounded-3xl">
          <CardHeader class="pb-3">
            <div class="flex items-center justify-between">
              <div>
                <CardDescription class="text-sm">Summary dnia · Klimat</CardDescription>
                <CardTitle class="mt-1 text-xl">{{ store.weatherSummary.condition }}</CardTitle>
              </div>
              <CloudSun class="h-10 w-10 text-amber-400" />
            </div>
          </CardHeader>
          <CardContent class="grid grid-cols-3 gap-3">
            <div class="rounded-2xl border bg-background p-4 text-center">
              <div class="flex items-center justify-center gap-1.5 text-xs text-muted-foreground">
                <Sun class="h-4 w-4 text-amber-400" />
                <span>Zewnątrz</span>
              </div>
              <p class="mt-1.5 text-3xl font-bold">{{ store.weatherSummary.outdoorTemp }}°C</p>
            </div>

            <div class="rounded-2xl border bg-background p-4 text-center">
              <div class="flex items-center justify-center gap-1.5 text-xs text-muted-foreground">
                <Thermometer class="h-4 w-4 text-orange-400" />
                <span>W domu</span>
              </div>
              <p class="mt-1.5 text-3xl font-bold">{{ store.weatherSummary.indoorTemp }}°C</p>
            </div>

            <div class="rounded-2xl border bg-background p-4 text-center">
              <div class="flex items-center justify-center gap-1.5 text-xs text-muted-foreground">
                <Droplets class="h-4 w-4 text-sky-400" />
                <span>Wilgoć</span>
              </div>
              <p class="mt-1.5 text-3xl font-bold">{{ store.weatherSummary.indoorHumidity }}%</p>
            </div>
          </CardContent>
        </Card>

        <Card class="flex flex-1 flex-col rounded-3xl">
          <CardHeader class="pb-3">
            <div class="flex items-center justify-between">
              <div>
                <CardTitle class="text-xl">Taski na dziś</CardTitle>
                <CardDescription class="text-sm">
                  Dotknij zadanie, aby oznaczyć jako zrobione
                </CardDescription>
              </div>
              <Badge variant="secondary" class="px-3 py-1 text-base">
                {{ store.completedTasksCount }} / {{ store.dailyTasks.length }}
              </Badge>
            </div>
          </CardHeader>
          <CardContent class="flex flex-col gap-3">
            <Button
              v-for="task in store.dailyTasks"
              :key="task.id"
              :variant="task.done ? 'secondary' : 'outline'"
              class="h-auto min-h-16 w-full justify-between rounded-2xl px-4 py-3 text-left"
              @click="store.toggleTask(task.id)"
            >
              <div class="flex items-center gap-3.5">
                <div
                  class="flex h-8 w-8 shrink-0 items-center justify-center rounded-full"
                  :class="task.done ? 'bg-emerald-500/20 text-emerald-400' : 'bg-muted text-muted-foreground'"
                >
                  <Check v-if="task.done" class="h-5 w-5" />
                  <Circle v-else class="h-5 w-5" />
                </div>
                <span
                  class="text-base font-medium whitespace-normal"
                  :class="task.done ? 'line-through text-muted-foreground' : ''"
                >
                  {{ task.title }}
                </span>
              </div>
              <Badge variant="outline" class="ml-2 shrink-0">
                {{ task.owner }}
              </Badge>
            </Button>
          </CardContent>
        </Card>
      </div>

      <div class="flex flex-col gap-6 lg:col-span-7">
        <div class="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <Button
            v-for="scene in store.scenes"
            :key="scene.id"
            :variant="store.activeScene === scene.id ? 'default' : 'secondary'"
            class="flex h-20 flex-col items-start justify-center rounded-2xl px-4 text-left"
            @click="store.activeScene = scene.id"
          >
            <span class="text-base font-semibold">{{ scene.label }}</span>
            <span class="text-xs opacity-75">{{ scene.hint }}</span>
          </Button>
        </div>

        <Tabs v-model="activeRoom" class="w-full">
          <TabsList class="h-12 rounded-2xl p-1">
            <TabsTrigger
              v-for="room in store.rooms"
              :key="room"
              :value="room"
              class="h-10 rounded-xl px-5 text-base"
            >
              {{ room }}
            </TabsTrigger>
          </TabsList>
        </Tabs>

        <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <Card
            v-for="device in filteredDevices"
            :key="device.id"
            class="rounded-3xl transition-opacity"
            :class="device.isOn ? 'border-primary/40' : 'opacity-75'"
          >
            <CardHeader class="flex flex-row items-center justify-between pb-3">
              <div
                class="flex flex-1 cursor-pointer items-center gap-3.5"
                @click="store.toggleDevice(device.id)"
              >
                <div
                  class="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl"
                  :class="device.isOn ? 'bg-primary/20 text-primary' : 'bg-muted text-muted-foreground'"
                >
                  <component :is="iconFor(device.type)" class="h-6 w-6" />
                </div>
                <div>
                  <CardTitle class="text-lg">{{ device.name }}</CardTitle>
                  <CardDescription class="text-sm">{{ device.room }}</CardDescription>
                </div>
              </div>
              <Switch
                :model-value="device.isOn"
                class="scale-125"
                @update:model-value="(v) => store.toggleDevice(device.id, Boolean(v))"
              />
            </CardHeader>

            <CardContent v-if="device.value !== undefined" class="pt-1">
              <div class="mb-3 flex justify-between text-sm text-muted-foreground">
                <span>{{ device.type === 'thermostat' ? 'Temperatura' : 'Poziom' }}</span>
                <span class="text-base font-semibold text-foreground">
                  {{ device.value }}{{ device.type === 'thermostat' ? '°C' : '%' }}
                </span>
              </div>
              <Slider
                :model-value="[device.value]"
                :min="device.type === 'thermostat' ? 16 : 0"
                :max="device.type === 'thermostat' ? 28 : 100"
                :step="1"
                @update:model-value="(arr) => arr && arr[0] !== undefined && store.setDeviceValue(device.id, arr[0])"
              />
            </CardContent>
          </Card>
        </div>
      </div>
    </section>

    <Card class="rounded-3xl border-primary/20 bg-card/90 backdrop-blur-xl">
      <CardContent class="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-6">
        <div class="flex items-center gap-4">
          <div class="relative flex h-14 w-14 shrink-0 items-center justify-center">
            <span
              v-if="store.voiceState !== 'idle'"
              class="absolute inline-flex h-full w-full animate-ping rounded-full bg-primary/50"
            ></span>
            <div
              class="relative flex h-12 w-12 items-center justify-center rounded-full transition-transform"
              :class="store.voiceState === 'listening' ? 'scale-110 bg-primary text-primary-foreground animate-pulse' : store.voiceState === 'processing' ? 'bg-amber-500 text-black animate-pulse' : 'bg-primary/15 text-primary'"
            >
              <Radio v-if="store.voiceState === 'listening'" class="h-6 w-6" />
              <Sparkles v-else-if="store.voiceState === 'processing'" class="h-6 w-6" />
              <Mic v-else class="h-6 w-6" />
            </div>
          </div>

          <div>
            <div class="flex items-center gap-2">
              <Badge :variant="store.voiceState === 'listening' ? 'default' : 'secondary'">
                {{
                  store.voiceState === "listening"
                    ? "Słucham..."
                    : store.voiceState === "processing"
                    ? "Przetwarzam..."
                    : store.wakeWordEnabled
                    ? "Nasłuch: „Hej Dom”"
                    : "Tylko przycisk"
                }}
              </Badge>
            </div>
            <p class="mt-1 text-base font-medium sm:text-lg">
              {{ store.lastVoiceIntent }}
            </p>
          </div>
        </div>

        <div class="flex flex-wrap items-center gap-3">
          <Button
            variant="outline"
            class="h-14 rounded-2xl px-5 text-base"
            @click="simulateKeywordTrigger"
          >
            Symuluj „Hej Dom”
          </Button>

          <Button
            size="lg"
            class="h-14 rounded-2xl px-7 text-base font-semibold select-none touch-none"
            :variant="isHoldingMic ? 'destructive' : 'default'"
            @pointerdown="startHoldVoice"
            @pointerup="stopHoldVoice"
            @pointercancel="stopHoldVoice"
            @pointerleave="isHoldingMic && stopHoldVoice()"
          >
            <Mic class="mr-2 h-5 w-5" />
            {{ isHoldingMic ? "Słucham... puść aby zakończyć" : "Przytrzymaj i mów" }}
          </Button>
        </div>
      </CardContent>
    </Card>
  </main>
</template>
