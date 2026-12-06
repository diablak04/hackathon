<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { useClock } from "@/composables/useClock"
import { MOTION } from "@/lib/motion"
import { EXPRESSIVE_SHAPES, CIRCLE_SHAPE } from "@/lib/expressiveShapes"
import { Camera, Check, Delete, ShieldAlert, ScanFace, Server } from "@lucide/vue"
import { getSavedServer, setSavedServer } from "@/lib/api"

/**
 * Ekran blokady (projekt Kazia): kamera w ksztalcie M3 Expressive + PIN pad.
 * Odblokowuje: rozpoznanie twarzy przez serwer (Face ID huba) PO otwarciu tego ekranu albo PIN domownika.
 * Kamera to ten sam strumien, ktory analizuje Face ID - na tablecie z Androidem jedna kamera, jeden strumien.
 */
const store = useHomeStore()
const face = useFaceIdStore()
const { formattedTime, formattedDate } = useClock()

const shapePath = ref<string>(EXPRESSIVE_SHAPES[0]!)
const pin = ref("")
const pinError = ref<string | null>(null)
const checking = ref(false)
const success = ref<string | null>(null)
const ownerName = ref("")
const videoRef = ref<HTMLVideoElement | null>(null)
const openedAt = Date.now()

// Brak polaczenia z hubem -> mozna wpisac adres serwera (np. aplikacja pobrana z wydania na GitHubie).
const offline = computed(() => face.phase === "bad" && face.title === "Brak połączenia z hubem")
const serverAddress = ref((getSavedServer() ?? "").replace(/^http:\/\//, ""))

const digits = ["1", "2", "3", "4", "5", "6", "7", "8", "9"]
const hasCamera = computed(() => !!face.stream && face.phase !== "nocam")
const setupMode = computed(() => face.phase === "setup")

/** Kolor pierscienia wokol kamery = stan rozpoznawania. */
const ringClass = computed(() => {
  if (success.value) return "fill-emerald-400"
  switch (face.phase) {
    case "seen":
      return "fill-amber-400"
    case "bad":
    case "nocam":
      return "fill-rose-500"
    default:
      return "fill-[var(--md-primary)]"
  }
})

const statusTitle = computed(() => {
  if (success.value) return `Hej, ${success.value}!`
  if (setupMode.value) return face.title
  if (face.phase === "seen") return face.title
  if (face.phase === "bad") return face.title
  if (face.phase === "nocam") return "Kamera niedostępna"
  if (face.phase === "loading") return "Uruchamiam Face ID…"
  return "Spójrz w kamerę"
})
const statusInfo = computed(() => {
  if (success.value) return "Odblokowano"
  if (face.phase === "nocam" || face.phase === "loading") return face.info
  if (setupMode.value) return face.info
  return face.phase === "idle" ? "albo wpisz swój PIN" : face.info
})

function pickRandomShape() {
  const idx = Math.floor(Math.random() * EXPRESSIVE_SHAPES.length)
  shapePath.value = EXPRESSIVE_SHAPES[idx] ?? EXPRESSIVE_SHAPES[0]!
}

function attachStream() {
  const v = videoRef.value
  if (v && face.stream && v.srcObject !== face.stream) {
    v.srcObject = face.stream
    v.play().catch(() => {})
  }
}
watch(() => face.stream, attachStream)
watch(videoRef, attachStream)

/**
 * Podglad kamery rysowany na <canvas> przycietym do ksztaltu Expressive. Android WebView wyswietla <video>
 * na osobnej warstwie sprzetowej i ignoruje clip-path z SVG (czarne pole) - canvas dziala wszedzie.
 */
const canvasRef = ref<HTMLCanvasElement | null>(null)
let raf = 0
function drawCamera() {
  raf = requestAnimationFrame(drawCamera)
  const c = canvasRef.value
  const v = videoRef.value
  if (!c || !v || v.readyState < 2 || !v.videoWidth) return
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const w = Math.round(c.clientWidth * dpr)
  const h = Math.round(c.clientHeight * dpr)
  if (!w || !h) return
  if (c.width !== w || c.height !== h) {
    c.width = w
    c.height = h
  }
  const ctx = c.getContext("2d")
  if (!ctx) return
  ctx.setTransform(1, 0, 0, 1, 0, 0)
  ctx.clearRect(0, 0, w, h)
  ctx.save()
  ctx.scale(w / 100, h / 100)
  ctx.clip(new Path2D(shapePath.value))
  ctx.setTransform(-1, 0, 0, 1, w, 0) // lustro, jak w selfie
  const s = Math.max(w / v.videoWidth, h / v.videoHeight) // object-fit: cover
  const dw = v.videoWidth * s
  const dh = v.videoHeight * s
  ctx.drawImage(v, (w - dw) / 2, (h - dh) / 2, dw, dh)
  ctx.restore()
}

/** Sukces: kamera morfuje do kola, zielony pierscien, "Hej, Wiktor!" - i pulpit. */
function done(name: string) {
  if (success.value) return
  success.value = name
  shapePath.value = CIRCLE_SHAPE
  setTimeout(() => store.finishUnlock(), 900)
}

// Twarz rozpoznana po otwarciu ekranu (swieze rozpoznanie - nie stara sesja sprzed wygaszacza).
watch(
  () => [face.locked, face.seenAt] as const,
  ([locked, seenAt]) => {
    if (!locked && seenAt > openedAt && face.current) done(face.current.name)
  },
)

async function pressDigit(d: string) {
  if (pinError.value || checking.value || success.value || pin.value.length >= 4) return
  pin.value += d
  if (pin.value.length < 4) return
  checking.value = true
  const err = await face.loginWithPin(pin.value)
  checking.value = false
  if (err) {
    pinError.value = err
    setTimeout(() => {
      pin.value = ""
      pinError.value = null
    }, 1400)
  } else {
    pin.value = ""
    if (face.current) done(face.current.name)
  }
}

function backspace() {
  if (pinError.value || checking.value || pin.value.length === 0) return
  pin.value = pin.value.slice(0, -1)
}

function setupOwner() {
  const n = ownerName.value.trim()
  if (n) void face.setupOwner(n)
}

let shapeTimer: ReturnType<typeof setInterval> | undefined
onMounted(() => {
  pickRandomShape()
  attachStream()
  void face.start()
  // co kilka sekund nowy ksztalt Expressive, dopoki czekamy na twarz
  shapeTimer = setInterval(() => !success.value && face.phase !== "seen" && pickRandomShape(), 6000)
})
onMounted(() => (raf = requestAnimationFrame(drawCamera)))
onUnmounted(() => {
  clearInterval(shapeTimer)
  cancelAnimationFrame(raf)
})
</script>

<template>
  <main class="relative flex h-full w-full select-none flex-col items-center justify-center gap-5 bg-[var(--md-surface)] p-4">
    <!-- Maska clip-path z ksztaltem Expressive (ten sam ksztalt co pierscien) -->
    <svg width="0" height="0" class="pointer-events-none absolute">
      <defs>
        <clipPath id="lockCamClip" clipPathUnits="objectBoundingBox">
          <g transform="scale(0.01, 0.01)">
            <path :d="shapePath" />
          </g>
        </clipPath>
      </defs>
    </svg>

    <div class="flex flex-col items-center">
      <p class="text-sm font-medium capitalize text-[var(--md-on-surface-variant)]">{{ formattedDate }}</p>
      <p class="text-5xl font-black tabular-nums tracking-tighter text-[var(--md-on-surface)]">{{ formattedTime }}</p>
    </div>

    <!-- Kamera w ksztalcie Expressive: obracajacy sie pierscien w kolorze stanu + obraz z kamery tabletu -->
    <div
      class="relative flex h-56 w-56 items-center justify-center sm:h-60 sm:w-60"
      :class="[MOTION.cardSpatial, success ? 'scale-105' : face.phase === 'seen' ? 'scale-[1.03]' : 'scale-100']"
    >
      <svg
        viewBox="0 0 100 100"
        class="pointer-events-none absolute -inset-3 h-[calc(100%+1.5rem)] w-[calc(100%+1.5rem)] transition-[fill] duration-500"
        :class="[ringClass, face.phase === 'seen' ? 'animate-[spin_3s_linear_infinite]' : 'animate-[spin_24s_linear_infinite]']"
      >
        <path :d="shapePath" class="opacity-90" />
      </svg>
      <svg viewBox="0 0 100 100" class="pointer-events-none absolute inset-0 h-full w-full">
        <path :d="shapePath" fill="var(--md-surface-container)" />
      </svg>

      <div v-show="hasCamera" class="relative z-10 h-full w-full">
        <canvas ref="canvasRef" class="h-full w-full"></canvas>
        <!-- zrodlo klatek dla canvasa; niewidoczne, ale musi grac -->
        <video ref="videoRef" autoplay playsinline muted class="pointer-events-none absolute left-0 top-0 h-2 w-2 opacity-0"></video>
      </div>

      <div v-if="!hasCamera" class="pointer-events-none relative z-10 flex items-center justify-center text-[var(--md-on-surface-variant)]">
        <Camera v-if="face.phase === 'nocam'" class="h-14 w-14" />
        <ScanFace v-else class="h-14 w-14 animate-pulse" />
      </div>

      <Transition
        enter-active-class="transition-[transform,opacity] duration-350 ease-[cubic-bezier(0.2,0,0,1)]"
        enter-from-class="scale-50 opacity-0"
      >
        <div v-if="success" class="absolute inset-0 z-20 flex items-center justify-center">
          <div class="flex h-20 w-20 items-center justify-center rounded-full bg-emerald-400 text-white shadow-xl">
            <Check class="h-11 w-11" stroke-width="3" />
          </div>
        </div>
      </Transition>
    </div>

    <!-- Status rozpoznawania -->
    <div class="flex min-h-[3.5rem] flex-col items-center text-center">
      <Transition
        mode="out-in"
        :enter-active-class="MOTION.heroContent.enterActive"
        :enter-from-class="MOTION.heroContent.enterFrom"
        :enter-to-class="MOTION.heroContent.enterTo"
        :leave-active-class="MOTION.heroContent.leaveActive"
        :leave-from-class="MOTION.heroContent.leaveFrom"
        :leave-to-class="MOTION.heroContent.leaveTo"
      >
        <h1 :key="statusTitle" class="text-2xl font-bold text-[var(--md-on-surface)]">{{ statusTitle }}</h1>
      </Transition>
      <p class="text-sm text-[var(--md-on-surface-variant)]">{{ statusInfo }}</p>
    </div>

    <form v-if="offline" class="flex items-center gap-2" @submit.prevent="setSavedServer(serverAddress)">
      <Server class="h-5 w-5 text-[var(--md-on-surface-variant)]" />
      <input
        v-model="serverAddress"
        placeholder="192.168.1.20:8080"
        inputmode="url"
        autocapitalize="off"
        spellcheck="false"
        aria-label="Adres serwera HomeDock"
        class="w-64 rounded-[20px] bg-[var(--md-surface-container)] px-5 py-3 text-center outline-none ring-1 ring-[var(--md-outline-variant)] focus:ring-[var(--md-primary)]"
      />
      <button
        type="submit"
        :disabled="!serverAddress.trim()"
        class="rounded-[24px] bg-[var(--md-primary)] px-5 py-3 font-bold text-[var(--md-on-primary)] disabled:opacity-50"
        :class="MOTION.button"
      >
        Połącz
      </button>
    </form>

    <!-- Pierwsze uruchomienie: jeszcze nie ma domownikow - wlasciciel zapisuje twarz -->
    <form v-if="setupMode" class="flex flex-col items-center gap-3" @submit.prevent="setupOwner">
      <input
        v-model="ownerName"
        placeholder="Twoje imię"
        maxlength="60"
        class="w-64 rounded-[20px] bg-[var(--md-surface-container)] px-5 py-3 text-center text-lg outline-none ring-1 ring-[var(--md-outline-variant)] focus:ring-[var(--md-primary)]"
      />
      <button
        type="submit"
        :disabled="face.busy || !ownerName.trim()"
        class="rounded-[24px] bg-[var(--md-primary)] px-6 py-3 font-bold text-[var(--md-on-primary)] disabled:opacity-50"
        :class="MOTION.button"
      >
        Jestem właścicielem – zapisz moją twarz
      </button>
    </form>

    <template v-else>
      <!-- Kropki PIN (morfujace ksztalty Expressive) -->
      <div class="flex items-center gap-4" :class="pinError ? 'lock-shake' : ''">
        <div
          v-for="i in 4"
          :key="i"
          class="h-4 w-4"
          :class="[
            MOTION.snappy,
            pinError
              ? 'rounded-[5px] bg-rose-400 scale-110'
              : success
                ? 'rounded-full bg-emerald-400 scale-125'
                : i <= pin.length
                  ? 'rounded-full bg-[var(--md-primary)] scale-125'
                  : 'rounded-[6px] bg-[var(--md-surface-high)]',
            checking && i <= pin.length ? 'animate-pulse' : '',
          ]"
        ></div>
      </div>

      <p v-if="pinError" class="flex items-center gap-1.5 text-sm font-semibold text-rose-400">
        <ShieldAlert class="h-4 w-4" />
        <span>{{ pinError }}</span>
      </p>
      <p v-else class="text-sm font-medium text-[var(--md-on-surface-variant)]">Wpisz PIN domownika</p>

      <div class="grid w-full max-w-[300px] grid-cols-3 gap-3">
        <button
          v-for="d in digits"
          :key="d"
          type="button"
          @click="pressDigit(d)"
          class="flex h-14 items-center justify-center rounded-[24px] bg-[var(--md-surface-container)] text-2xl font-bold text-[var(--md-on-surface)] hover:bg-[var(--md-surface-high)] focus-visible:outline-none active:rounded-[32px] active:bg-[var(--md-primary-container)]"
          :class="MOTION.button"
        >
          {{ d }}
        </button>

        <div class="h-14"></div>

        <button
          type="button"
          @click="pressDigit('0')"
          class="flex h-14 items-center justify-center rounded-[24px] bg-[var(--md-surface-container)] text-2xl font-bold text-[var(--md-on-surface)] hover:bg-[var(--md-surface-high)] focus-visible:outline-none active:rounded-[32px] active:bg-[var(--md-primary-container)]"
          :class="MOTION.button"
        >
          0
        </button>

        <button
          type="button"
          @click="backspace"
          aria-label="Usuń cyfrę"
          class="flex h-14 items-center justify-center rounded-[24px] bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)] focus-visible:outline-none"
          :class="MOTION.button"
        >
          <Delete class="h-6 w-6" />
        </button>
      </div>
    </template>
  </main>
</template>

<style scoped>
.lock-shake {
  animation: lock-shake 0.42s cubic-bezier(0.36, 0.07, 0.19, 0.97);
}
@keyframes lock-shake {
  10%, 90% { transform: translateX(-2px); }
  20%, 80% { transform: translateX(4px); }
  30%, 50%, 70% { transform: translateX(-8px); }
  40%, 60% { transform: translateX(8px); }
}
</style>
