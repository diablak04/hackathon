<script setup lang="ts">
import { ref, computed } from "vue"
import { useNow } from "@vueuse/core"
import { useHomeStore } from "@/stores/homeStore"
import { androidBridge } from "@/services/androidBridge"
import { useHubAi } from "@/ai/useHubAi"
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card"
import { Button } from "@/components/ui/button"
import { Switch } from "@/components/ui/switch"
import { Slider } from "@/components/ui/slider"
import { Badge } from "@/components/ui/badge"
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs"
import {
  Lightbulb,
  Thermometer,
  Lock,
  Tv,
  Mic,
  BatteryCharging,
  Sparkles,
  Eye,
  Wifi,
  Moon,
  Sun,
} from "@lucide/vue"

const store = useHomeStore()
const activeRoom = ref("Wszystkie")

// --- Asystent AI: glos -> automatyzacje, rozpoznawanie twarzy ---
const cam = ref<HTMLVideoElement | null>(null)
const ai = useHubAi(store, cam, { room: "Salon" })
const typed = ref("")
const aiPhaseLabel = computed(() => {
  switch (ai.phase.value) {
    case "listening": return "Słucham…"
    case "transcribing": return "Rozpoznaję mowę…"
    case "thinking": return "Myślę…"
    case "speaking": return "Mówię…"
    default: return "Przytrzymaj i mów"
  }
})
const presenceLabel = computed(() => {
  const p = ai.presence.value
  if (ai.cameraError.value) return "brak kamery: " + ai.cameraError.value
  if (!ai.faceModelsReady.value) return "ładuję rozpoznawanie twarzy…"
  if (p.kind === "member") return `${p.match.name} (${Math.round(p.match.similarity * 100)}%)`
  return p.kind === "guest" ? "gość" : "nikogo"
})
function sendTyped() {
  ai.sendText(typed.value)
  typed.value = ""
}
function fmtTime(iso: string) {
  return iso ? iso.slice(11, 16) : ""
}
const now = useNow()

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
</script>

<template>
  <!-- Kamera do rozpoznawania twarzy: zawsze zamontowana (tez w trybie ambient), zeby wykryc podchodzaca osobe -->
  <video
    ref="cam"
    muted
    playsinline
    class="pointer-events-none fixed bottom-3 right-3 z-10 h-14 w-14 rounded-lg object-cover -scale-x-100 transition-opacity"
    :class="store.presenceMode === 'ambient' ? 'opacity-0' : 'opacity-80'"
  />

  <!-- TRYB AMBIENT (gdy nikogo nie ma przed kamerka) -->
  <main
    v-if="store.presenceMode === 'ambient'"
    @click="toggleAmbient"
    class="flex min-h-screen flex-col items-center justify-center bg-black p-8 text-center cursor-pointer"
  >
    <p class="text-xl capitalize text-zinc-400">{{ formattedDate }}</p>
    <h1 class="mt-2 text-8xl font-bold tracking-tight text-white md:text-9xl">
      {{ formattedTime }}
    </h1>
    <div class="mt-8 flex items-center gap-3 text-zinc-400">
      <Badge variant="outline" class="border-zinc-700 text-zinc-300">
        Salon 22°C
      </Badge>
      <Badge variant="outline" class="border-zinc-700 text-zinc-300">
        Dock {{ store.dockBattery }}% (Limit 80%)
      </Badge>
    </div>
    <p class="mt-12 text-xs text-zinc-600">Dotknij ekran lub podejdź do tabletu, aby wybudzić</p>
  </main>

  <!-- TRYB DASHBOARD (gdy ktos podejdzie do tabletu) -->
  <main v-else class="mx-auto flex min-h-screen max-w-6xl flex-col gap-5 p-6">
    <header class="flex flex-wrap items-center justify-between gap-4">
      <div>
        <div class="flex items-center gap-2">
          <h1 class="text-2xl font-bold tracking-tight">HomeDock OS</h1>
          <Badge :variant="store.wsConnected ? 'default' : 'secondary'">
            <Wifi class="mr-1 h-3 w-3" />
            {{ store.wsConnected ? "Backend Live" : "Tryb Mock" }}
          </Badge>
        </div>
        <p class="text-sm text-zinc-400">
          Cześć, {{ store.activeUser }} · {{ formattedTime }}
        </p>
      </div>

      <div class="flex items-center gap-2">
        <Button variant="outline" size="sm" @click="toggleBatteryGuard(!store.chargeLimitEnabled)">
          <BatteryCharging class="mr-1.5 h-4 w-4 text-emerald-400" />
          Dock {{ store.dockBattery }}% ({{ store.chargeLimitEnabled ? "Limit 80%" : "100%" }})
        </Button>

        <Button variant="outline" size="sm" @click="toggleAmbient">
          <Moon class="mr-1.5 h-4 w-4" />
          Tryb Ambient
        </Button>

        <Button
          size="sm"
          class="touch-none select-none"
          :class="ai.phase.value === 'listening' ? 'animate-pulse' : ''"
          @pointerdown="(e: PointerEvent) => { (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId); ai.startListening() }"
          @pointerup="ai.stopListening()"
          @pointercancel="ai.stopListening()"
          @contextmenu.prevent
        >
          <Mic class="mr-1.5 h-4 w-4" />
          {{ aiPhaseLabel }}
        </Button>
      </div>
    </header>

    <Card v-if="store.aiSuggestion" class="border-amber-500/30 bg-amber-500/10">
      <CardContent class="flex flex-wrap items-center justify-between gap-3 py-3">
        <div class="flex items-center gap-2.5 text-sm text-amber-200">
          <Sparkles class="h-4 w-4 shrink-0 text-amber-400" />
          <span>{{ store.aiSuggestion }}</span>
        </div>
        <div class="flex gap-2">
          <Button size="sm" variant="secondary" @click="store.dismissAiSuggestion()">
            Wykonaj (AI)
          </Button>
          <Button size="sm" variant="ghost" @click="store.dismissAiSuggestion()">
            Ignoruj
          </Button>
        </div>
      </CardContent>
    </Card>

    <!-- ASYSTENT AI: co uslyszal, co odpowiedzial, zaplanowane automatyzacje -->
    <Card class="border-primary/20 bg-zinc-900/60">
      <CardContent class="flex flex-col gap-3 py-4">
        <div class="flex items-start gap-3">
          <Sparkles class="mt-0.5 h-5 w-5 shrink-0 text-primary" />
          <div class="min-w-0 flex-1">
            <p v-if="ai.heard.value" class="text-xs text-zinc-400">„{{ ai.heard.value }}”</p>
            <p v-if="ai.error.value" class="text-sm text-amber-300">{{ ai.error.value }}</p>
            <p v-else-if="ai.reply.value" class="text-base text-zinc-100">{{ ai.reply.value }}</p>
            <p v-else class="text-sm text-zinc-400">
              Przytrzymaj „{{ aiPhaseLabel }}” i powiedz np. „o 19 zgaś światło” albo „ustaw termostat w sypialni na 21 stopni”.
            </p>
          </div>
        </div>
        <form class="flex gap-2" @submit.prevent="sendTyped">
          <input
            v-model="typed"
            placeholder="…albo wpisz polecenie"
            class="min-w-0 flex-1 rounded-md border border-zinc-800 bg-zinc-950 px-3 py-2 text-sm outline-none focus:border-primary"
          />
          <Button size="sm" variant="secondary" type="submit">Wyślij</Button>
        </form>
        <div v-if="ai.automations.value.some((a) => a.status === 'active')" class="flex flex-col gap-1.5">
          <p class="text-xs font-medium uppercase tracking-wide text-zinc-500">Automatyzacje</p>
          <div
            v-for="a in ai.automations.value.filter((x) => x.status === 'active')"
            :key="a.id"
            class="flex items-center gap-3 rounded-md bg-zinc-950/60 px-3 py-2 text-sm"
          >
            <span class="w-12 shrink-0 font-semibold tabular-nums text-primary">{{ fmtTime(a.nextFire) }}</span>
            <span class="min-w-0 flex-1 truncate">{{ a.summary }}</span>
            <span class="text-xs text-zinc-500">{{ a.ownerName ?? "gość" }}{{ a.repeat === "daily" ? " · codziennie" : "" }}</span>
            <Button size="sm" variant="ghost" @click="ai.cancelAutomation(a.id)">Anuluj</Button>
          </div>
        </div>
      </CardContent>
    </Card>

    <Tabs v-model="activeRoom" class="w-full">
      <TabsList>
        <TabsTrigger v-for="room in store.rooms" :key="room" :value="room">
          {{ room }}
        </TabsTrigger>
      </TabsList>
    </Tabs>

    <section class="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
      <Card
        v-for="device in filteredDevices"
        :key="device.id"
        :class="device.isOn ? 'border-zinc-700 bg-zinc-900/90' : 'border-zinc-800/70 bg-zinc-950/60 opacity-80'"
      >
        <CardHeader class="flex flex-row items-center justify-between pb-2">
          <div class="flex items-center gap-2.5">
            <div
              class="flex h-9 w-9 items-center justify-center rounded-lg"
              :class="device.isOn ? 'bg-primary/15 text-primary' : 'bg-zinc-800 text-zinc-400'"
            >
              <component :is="iconFor(device.type)" class="h-5 w-5" />
            </div>
            <div>
              <CardTitle class="text-base">{{ device.name }}</CardTitle>
              <p class="text-xs text-zinc-400">{{ device.room }}</p>
            </div>
          </div>
          <Switch
            :model-value="device.isOn"
            @update:model-value="(v) => store.toggleDevice(device.id, Boolean(v))"
          />
        </CardHeader>

        <CardContent v-if="device.value !== undefined" class="pt-2">
          <div class="mb-2 flex justify-between text-xs text-zinc-400">
            <span>{{ device.type === 'thermostat' ? 'Temperatura' : 'Jasność' }}</span>
            <span class="font-medium text-zinc-200">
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
    </section>

    <footer class="mt-auto flex items-center justify-between pt-4 text-xs text-zinc-500">
      <span class="flex items-center gap-1.5">
        <Eye class="h-3.5 w-3.5" />
        Kamera: {{ presenceLabel }} · {{ store.presenceMode }}
      </span>
      <span class="flex items-center gap-1.5">
        <Sun class="h-3.5 w-3.5" />
        {{ androidBridge.isNative() ? "Xiaomi Pad Pro (Root)" : "Podgląd przeglądarkowy" }}
      </span>
    </footer>
  </main>
</template>
