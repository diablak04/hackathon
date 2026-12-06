import { defineStore } from "pinia"
import { computed, ref, shallowRef } from "vue"
import type { Human } from "@vladmandic/human"
import { apiFetch, setHubSession } from "@/lib/hubSession"
import { getBackendHttpUrl } from "@/lib/api"
import { say } from "@/lib/voice"

/**
 * Face ID huba. Kto jest kim, rozstrzyga SERWER: przegladarka liczy wektory twarzy z kamery (@vladmandic/human),
 * wysyla je do /api/v1/household/identify i dostaje bilet sesji. Brak twarzy = blokada (nie gosc).
 * Kilka osob w kadrze = czesc wspolna ich uprawnien (liczy serwer).
 */

export type Role = "OWNER" | "ADMIN" | "USER" | "CHILD" | "GUEST"

export interface Member {
  id: string
  name: string
  role: Role
  roleLabel: string
  system: boolean
  faces: number
  hasPin: boolean
}

interface IdentifyResult {
  locked: boolean
  reason: string | null
  primary: Member | null
  present: Member[]
  faces: { memberId: string | null; similarity: number }[]
  unknownFaces: number
  guestMode: boolean
  permissions: string[]
  session: string | null
}

interface DetectedFace {
  emb: number[]
  real?: number
  live?: number
}

export type LockPhase = "loading" | "setup" | "idle" | "seen" | "bad" | "ok" | "nocam"

const HUMAN_VERSION = "3.3.6"
const params = typeof window !== "undefined" ? new URLSearchParams(window.location.search) : new URLSearchParams()
/** ?liveness=0 wylacza test "zywej twarzy"; ?live=0.2 zmienia prog (srednia z kilku klatek). */
const LIVENESS = params.get("liveness") !== "0"
const LIVE_MIN = Number(params.get("live") ?? 0.3)
const UNLOCK_FRAMES = 3 // tyle kolejnych rozpoznan tej samej osoby do odblokowania
const SWITCH_FRAMES = 3 // zmiana osoby po odblokowaniu
const STRANGER_FRAMES = 6 // ok. 4-5 s samej obcej twarzy przy odblokowanym hubie -> blokada
const LOCK_AFTER_MS = 60_000 // auto-blokada, gdy nie widac nikogo znanego
const GREET_AGAIN_MS = 30_000 // ponowne "Hej" po tylu sekundach nieobecnosci

export const ROLE_LABEL: Record<Role, string> = {
  OWNER: "właściciel",
  ADMIN: "rodzic",
  USER: "dorosły",
  CHILD: "dziecko",
  GUEST: "gość",
}

export const useFaceIdStore = defineStore("faceId", () => {
  const locked = ref(true)
  const phase = ref<LockPhase>("loading")
  const title = ref("Uruchamiam Face ID…")
  const info = ref("")
  const current = ref<Member | null>(null)
  const present = ref<Member[]>([])
  const permissions = ref<string[]>([])
  const members = ref<Member[]>([])
  const guestMode = ref(false)
  const greeting = ref<string | null>(null)
  const stream = shallowRef<MediaStream | null>(null)
  const busy = ref(false)
  /** Kiedy ostatnio kamera rozpoznala domownika (ekran blokady czeka na rozpoznanie PO swoim otwarciu). */
  const seenAt = ref(0)
  /** Kofeina: bez auto-blokady z braku aktywnosci (obca twarz w kadrze i tak blokuje). */
  const keepAwake = ref(false)

  const hasPeople = computed(() => members.value.some((m) => m.role !== "GUEST"))
  /** Zarzadzanie (osoby, limity, PIN, Tryb Goscia) tylko gdy przy hubie sa sami dorosli. */
  const onlyAdults = computed(() => present.value.length > 0 && present.value.every((m) => m.role !== "CHILD" && m.role !== "GUEST"))
  const can = (p: string) => permissions.value.includes(p)

  let human: Human | null = null
  let video: HTMLVideoElement | null = null
  let paused = false
  let running = false
  let liveAvg: number | null = null
  let lastSeenKnown = 0
  const lastSeenById: Record<string, number> = {}
  let greetPending = false
  /** Odblokowano PIN-em: hub trzyma sesje, dopoki ktos dotyka ekranu (kamera nikogo nie musi widziec). */
  let byPin = false
  let lastTouch = 0
  if (typeof window !== "undefined") {
    window.addEventListener("pointerdown", () => (lastTouch = Date.now()), { capture: true, passive: true })
    setInterval(() => {
      if (locked.value) return
      if (byPin && !keepAwake.value && Date.now() - Math.max(lastSeenKnown, lastTouch) > LOCK_AFTER_MS) {
        return lock("Zablokowano – brak aktywności")
      }
      // bez twarzy w kadrze bilet nie odswieza sie przez /identify - przedluzamy go recznie (PIN, kofeina)
      if ((byPin || keepAwake.value) && Date.now() - lastSeenKnown > 20_000) {
        apiFetch("/api/v1/household/session/refresh", { method: "POST" }).catch(() => {})
      }
    }, 20_000)
  }
  let greetTimer: ReturnType<typeof setTimeout> | undefined

  // ---------------------------------------------------------------- API domownikow

  async function household<T>(path: string, init: RequestInit & { body?: unknown } = {}): Promise<T> {
    const { body, ...rest } = init
    const res = await apiFetch(`/api/v1/household${path}`, {
      ...rest,
      headers: { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    const data = res.status === 204 ? null : await res.json().catch(() => null)
    if (!res.ok) throw new Error(data?.error ?? `Błąd ${res.status}`)
    return data as T
  }

  async function loadMembers() {
    try {
      members.value = await household<Member[]>("/members")
      const g = await household<{ active: boolean }>("/guest-mode")
      guestMode.value = g.active
      if (locked.value && phase.value !== "seen" && phase.value !== "nocam") showLocked()
    } catch {
      if (locked.value) setPhase("bad", "Brak połączenia z hubem", "Sprawdź, czy backend działa (port 8080)")
    }
  }

  // ---------------------------------------------------------------- kamera i twarze

  /** Start kamery i petli rozpoznawania (raz na aplikacje). Wideo do analizy jest poza DOM-em -
   *  ekran blokady pokazuje ten sam strumien we wlasnym <video>. */
  /** Kamera z ponawianiem: na tablecie pierwsza proba bywa przed nadaniem uprawnienia (kreator Androida)
   *  albo gdy kamere trzyma inna aplikacja - wtedy probujemy co 3 s, zamiast zostac bez Face ID. */
  async function openCamera(): Promise<MediaStream> {
    for (let attempt = 1; ; attempt++) {
      try {
        return await navigator.mediaDevices.getUserMedia({ video: { facingMode: "user", width: 640, height: 480 } })
      } catch (e) {
        setPhase("nocam", "Kamera niedostępna", `${(e as Error).message} – ponawiam… (próba ${attempt}). Możesz wpisać PIN.`)
        await new Promise((r) => setTimeout(r, 3000))
      }
    }
  }

  /**
   * Android odbiera kamere, gdy aplikacja choc na chwile zejdzie z ekranu (ustawienia, okno uprawnien).
   * Strumien sie wtedy konczy - otwieramy kamere od nowa, zamiast zostac z czarnym polem.
   */
  let reopening = false
  function cameraDead() {
    const t = stream.value?.getVideoTracks()[0]
    return !t || t.readyState === "ended" || t.muted
  }
  async function reopenCamera() {
    if (reopening) return
    reopening = true
    try {
      stream.value?.getTracks().forEach((t) => t.stop())
      stream.value = await openCamera()
      if (video) {
        video.srcObject = stream.value
        await video.play().catch(() => {})
      }
      if (phase.value === "nocam") setPhase("idle", "Spójrz w kamerę", "Odblokuję, gdy rozpoznam domownika")
    } finally {
      reopening = false
    }
  }
  function keepCameraAlive() {
    setInterval(() => {
      if (document.visibilityState === "visible" && cameraDead()) void reopenCamera()
    }, 3000)
    document.addEventListener("visibilitychange", () => {
      if (document.visibilityState === "visible" && cameraDead()) void reopenCamera()
    })
  }

  async function start() {
    if (running) return
    running = true
    video = document.createElement("video")
    video.muted = true
    video.playsInline = true
    await loadMembers()
    setInterval(loadMembers, 5000)
    try {
      stream.value = await openCamera()
      video.srcObject = stream.value
      await video.play().catch(() => {})
      keepCameraAlive()
      setPhase("loading", "Uruchamiam Face ID…", "Wczytuję modele rozpoznawania twarzy")
      const { Human } = await import("@vladmandic/human")
      human = new Human({
        modelBasePath: `https://cdn.jsdelivr.net/npm/@vladmandic/human@${HUMAN_VERSION}/models/`,
        backend: hasWebGL() ? "webgl" : "wasm",
        wasmPath: "https://cdn.jsdelivr.net/npm/@tensorflow/tfjs-backend-wasm@4.22.0/dist/",
        debug: false,
        cacheSensitivity: 0,
        face: {
          enabled: true,
          detector: { rotation: false, maxDetected: 3, minConfidence: 0.5 },
          mesh: { enabled: true },
          iris: { enabled: false },
          description: { enabled: true },
          emotion: { enabled: false },
          antispoof: { enabled: LIVENESS },
          liveness: { enabled: LIVENESS },
        },
        body: { enabled: false },
        hand: { enabled: false },
        object: { enabled: false },
        gesture: { enabled: false },
        segmentation: { enabled: false },
      })
      await human.load()
      await human.warmup()
      showLocked()
      void loop()
    } catch (e) {
      setPhase("nocam", "Brak kamery", (e as Error).message + " – bez kamery nie da się odblokować huba")
    }
  }

  function hasWebGL() {
    try {
      const c = document.createElement("canvas")
      return !!(c.getContext("webgl2") || c.getContext("webgl"))
    } catch {
      return false
    }
  }

  /** Wszystkie twarze z kadru, od najwiekszej (najblizszej). */
  async function detectFaces(): Promise<DetectedFace[]> {
    if (!human || !video || video.readyState < 2) return []
    const r = await human.detect(video)
    return r.face
      .filter((f) => f.embedding?.length)
      .sort((a, b) => b.box[2] * b.box[3] - a.box[2] * a.box[3])
      .map((f) => ({ emb: Array.from(f.embedding as number[]), real: f.real, live: f.live }))
  }

  const liveScore = (f: DetectedFace) => Math.min(f.real ?? 1, f.live ?? 1)
  function trackLive(faces: DetectedFace[]) {
    if (!faces.length) {
      liveAvg = null
      return
    }
    const s = liveScore(faces[0]!)
    liveAvg = liveAvg == null ? s : 0.7 * liveAvg + 0.3 * s
  }
  const isLive = (f: DetectedFace, i: number) => !LIVENESS || (i === 0 && liveAvg != null ? liveAvg : liveScore(f)) >= LIVE_MIN
  const livePct = () => (liveAvg == null || !LIVENESS ? "" : ` · żywość ${Math.round(liveAvg * 100)}%`)

  async function loop() {
    let cand = ""
    let streak = 0
    let strangers = 0 // kolejne klatki z sama obca twarza przy odblokowanym hubie
    for (;;) {
      if (!paused) {
        try {
          const all = await detectFaces()
          trackLive(all)
          const live = all.filter(isLive)
          if (!hasPeople.value) {
            if (locked.value && all.length && phase.value === "setup") {
              info.value = (live.length ? "Widzę Cię – wpisz imię i zapisz twarz" : "Podejdź bliżej, do światła") + livePct()
            }
          } else if (all.length && !live.length) {
            cand = ""
            streak = 0
            if (locked.value) setPhase("bad", "To nie wygląda na żywą twarz", "Zdjęcie lub ekran nie odblokuje huba" + livePct())
          } else if (!live.length) {
            // nikogo w kadrze: nie pytamy serwera; bilet wygasa sam, a po LOCK_AFTER_MS hub sie blokuje
            cand = ""
            streak = 0
            if (locked.value) setPhase("idle", "Spójrz w kamerę", "Odblokuję, gdy rozpoznam domownika")
          } else {
            const r = await household<IdentifyResult>("/identify", {
              method: "POST",
              body: { faces: live.map((f) => f.emb), session: sessionToken() },
            })
            const best = r.faces.length ? Math.round(Math.max(...r.faces.map((f) => f.similarity)) * 100) : 0
            const key = r.locked ? "" : r.present.map((m) => m.id).join(",")
            streak = key && key === cand ? streak + 1 : 1
            cand = key
            if (r.locked || !r.primary) {
              if (locked.value) {
                setPhase("bad", "Nie rozpoznaję tej twarzy", `${r.reason ?? ""} (${best}%)${livePct()}`)
              } else if (!byPin && !keepAwake.value && ++strangers >= STRANGER_FRAMES) {
                // (po PIN-ie / z kofeina nie: twarz zalogowanej osoby moze byc po prostu nierozpoznana)
                // przy hubie stoi juz tylko ktos obcy - nie zostawiamy mu cudzej sesji
                strangers = 0
                lock("Zablokowano – przy hubie jest ktoś nierozpoznany")
              }
            } else {
              strangers = 0
              const pid = r.primary.id
              if (streak === 1 && Date.now() - (lastSeenById[pid] ?? 0) > GREET_AGAIN_MS) greetPending = true
              lastSeenById[pid] = lastSeenKnown = seenAt.value = Date.now()
              if (locked.value) {
                setPhase("seen", `${r.primary.name}?`, `Rozpoznaję… ${best}%${livePct()}`)
                if (streak >= UNLOCK_FRAMES) unlock(r)
              } else {
                currentToken = r.session // odswiezony bilet
                setHubSession(r.session)
                const samePeople = key === present.value.map((m) => m.id).join(",")
                if (streak >= SWITCH_FRAMES && (!samePeople || greetPending)) apply(r)
              }
            }
          }
          if (!locked.value && !byPin && !keepAwake.value && Date.now() - lastSeenKnown > LOCK_AFTER_MS) {
            lock("Zablokowano – nikogo nie było przy hubie")
          }
        } catch (e) {
          if (locked.value) info.value = "Błąd: " + (e as Error).message
        }
      }
      await new Promise((r) => setTimeout(r, locked.value ? 300 : 700))
    }
  }

  function sessionToken() {
    return locked.value ? null : currentToken
  }
  let currentToken: string | null = null

  // ---------------------------------------------------------------- blokada i powitanie

  function setPhase(p: LockPhase, t: string, i: string) {
    phase.value = p
    title.value = t
    info.value = i
  }

  function showLocked(reason?: string) {
    if (!human && phase.value !== "nocam") return // jeszcze wczytywanie
    setPhase(hasPeople.value ? "idle" : "setup", hasPeople.value ? "Spójrz w kamerę" : "Witaj w hubie",
      reason ?? (hasPeople.value ? "Odblokuję, gdy rozpoznam domownika" : "Dodaj właściciela domu, żeby używać Face ID"))
  }

  function unlock(r: IdentifyResult, pin = false) {
    byPin = pin
    lastTouch = Date.now()
    locked.value = false
    lastSeenKnown = Date.now()
    setPhase("ok", `Hej, ${r.primary!.name}!`, "Odblokowano")
    apply(r, true)
  }

  function apply(r: IdentifyResult, fresh = false) {
    currentToken = r.session
    setHubSession(r.session)
    present.value = r.present
    permissions.value = r.permissions
    guestMode.value = r.guestMode
    const changed = current.value?.id !== r.primary!.id
    current.value = r.primary
    if (fresh || changed || greetPending) greet(r.primary!.name)
  }

  function greet(name: string) {
    greetPending = false
    greeting.value = `Hej, ${name}!`
    clearTimeout(greetTimer)
    greetTimer = setTimeout(() => (greeting.value = null), 3000)
    say(`Hej, ${name}!`)
  }

  function lock(reason?: string) {
    if (currentToken) apiFetch("/api/v1/household/session", { method: "DELETE" }).catch(() => {})
    locked.value = true
    byPin = false
    currentToken = null
    setHubSession(null)
    current.value = null
    present.value = []
    permissions.value = []
    lastSeenKnown = 0
    showLocked(reason)
  }

  // ---------------------------------------------------------------- twarze i zarzadzanie

  /** Zapisuje 6 ujec twarzy osoby stojacej przed kamera (rozpoznawanie wstrzymane na ten czas). */
  /**
   * Zapisuje do 6 ujec twarzy osoby przed kamera (rozpoznawanie wstrzymane na ten czas).
   * Zabezpieczenia (blad z 05.12: konto dziecka dostalo twarz rodzica, ktory jeszcze stal przed kamera):
   * - odliczanie "teraz przed kamera tylko {imie}",
   * - zbieramy kilka ujec, pomijamy duplikaty (ta sama klatka), zapisujemy tylko ujecia JEDNEJ osoby
   *   (najwieksza grupa podobnych twarzy),
   * - jesli to twarz kogos innego z domownikow - przerywamy.
   */
  async function captureFaces(memberId: string, progress: (t: string) => void, who?: string): Promise<number> {
    paused = true
    try {
      if (who) {
        for (let i = 3; i > 0; i--) {
          progress(`Teraz przed kamerą tylko ${who} – ${i}…`)
          await new Promise((r) => setTimeout(r, 1000))
        }
      }
      const shots: number[][] = []
      for (let t = 0; shots.length < 10 && t < 45; t++) {
        const faces = await detectFaces()
        trackLive(faces)
        const f = faces[0]
        if (f && isLive(f, 0) && !shots.some((x) => faceSimilarity(x, f.emb) >= 0.97)) {
          shots.push(f.emb)
          progress(`Zbieram ujęcia ${shots.length}/10 – patrz w kamerę, lekko obracaj głowę…`)
        }
        await new Promise((r) => setTimeout(r, 350))
      }
      const same = largestGroup(shots)
      if (same.length < 4) {
        throw new Error(shots.length < 4
          ? "Za mało ujęć – podejdź bliżej, do światła, i spróbuj jeszcze raz."
          : "W kadrze były różne osoby – niech przed kamerą stoi tylko jedna osoba i spróbuj jeszcze raz.")
      }
      const r = await household<IdentifyResult>("/identify", { method: "POST", body: { faces: [same[0]], session: sessionToken() } })
      if (r.primary && r.primary.id !== memberId && r.primary.role !== "GUEST") {
        throw new Error(`To wygląda na twarz osoby ${r.primary.name}` + (who ? ` – przed kamerą musi stać ${who}.` : "."))
      }
      const toSave = same.slice(0, 6)
      for (let i = 0; i < toSave.length; i++) {
        await household(`/members/${memberId}/faces`, { method: "POST", body: { embedding: toSave[i] } })
        progress(`Zapisuję twarz ${i + 1}/${toSave.length}…`)
      }
      return toSave.length
    } finally {
      paused = false
    }
  }

  /** Pierwsze uruchomienie: pusty dom -> wlasciciel. */
  async function setupOwner(name: string) {
    busy.value = true
    try {
      setPhase("seen", `Cześć, ${name}!`, "Patrz w kamerę…")
      const r = await household<{ member: Member; session: string }>("/setup", { method: "POST", body: { name } })
      currentToken = r.session
      setHubSession(r.session)
      const n = await captureFaces(r.member.id, (t) => (info.value = t)).catch((e: Error) => {
        info.value = e.message
        return 0
      })
      currentToken = null
      setHubSession(null)
      await loadMembers()
      showLocked(n ? `Zapisano twarz – spójrz w kamerę, ${name}` : "Nie widzę twarzy – stań bliżej i dodaj ujęcia po odblokowaniu")
    } catch (e) {
      showLocked((e as Error).message)
    } finally {
      busy.value = false
    }
  }

  async function addMember(name: string, role: Role, progress: (t: string) => void) {
    const m = await household<Member>("/members", { method: "POST", body: { name, role } })
    try {
      return await captureFaces(m.id, progress, name)
    } catch (e) {
      // bez twarzy ta osoba i tak nie odblokuje huba - usuwamy, zeby mozna bylo sprobowac od nowa
      await household(`/members/${m.id}`, { method: "DELETE" }).catch(() => {})
      throw e
    } finally {
      await loadMembers()
    }
  }

  async function addMyFace(progress: (t: string) => void) {
    if (!current.value) return 0
    const n = await captureFaces(current.value.id, progress)
    await loadMembers()
    return n
  }

  async function removeMember(id: string) {
    await household(`/members/${id}`, { method: "DELETE" })
    await loadMembers()
  }

  async function setGuestMode(minutes: number) {
    const g = await household<{ active: boolean }>("/guest-mode", { method: "POST", body: { minutes } })
    guestMode.value = g.active
  }

  /** Zasady osoby (limity godzin, blokady) - do ustawien rodzica. */
  async function getRules(memberId: string): Promise<Record<string, string>> {
    const r = await household<{ rules: Record<string, string> }>(`/members/${memberId}/access`)
    return r.rules ?? {}
  }

  async function setRole(memberId: string, role: Role) {
    await household(`/members/${memberId}/role`, { method: "PUT", body: { role } })
    await loadMembers()
  }

  async function setRule(memberId: string, key: string, value: string) {
    return household<Record<string, string>>(`/members/${memberId}/rules`, { method: "PUT", body: { key, value } })
  }

  /**
   * Logowanie PIN-em na ekranie blokady. Zwraca null albo komunikat bledu ("Zły PIN.", blokada po 5 probach).
   * Zwykly fetch (nie apiFetch) - zly PIN to nie "odmowa uprawnien", nie pokazujemy okna odmowy.
   */
  async function loginWithPin(pin: string): Promise<string | null> {
    try {
      const res = await fetch(`${getBackendHttpUrl()}/api/v1/household/pin-login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ pin }),
      })
      const data = await res.json().catch(() => null)
      if (!res.ok || !data?.session) return data?.error ?? "Zły PIN."
      unlock(data as IdentifyResult, true)
      return null
    } catch {
      return "Brak połączenia z hubem"
    }
  }

  async function setPin(pin: string) {
    if (!current.value) return false
    const r = await household<{ hasPin: boolean }>(`/members/${current.value.id}/pin`, { method: "PUT", body: { pin } })
    await loadMembers()
    return r.hasPin
  }

  /** Rodzic wpisuje PIN na hubie, przy ktorym stoi dziecko -> zgoda dla osob przed hubem. */
  async function approveWithPin(pin: string, permission: string, minutes: number) {
    return household<{ approvedBy: string; validUntil: string | null; grantedTo: string[] }>("/pin-approval", {
      method: "POST",
      body: { pin, permission, minutes },
    })
  }

  return {
    // stan
    locked, phase, title, info, current, present, permissions, members, guestMode, greeting, stream, busy, seenAt, keepAwake,
    hasPeople, onlyAdults, can,
    // akcje
    start, lock, loginWithPin, setupOwner, addMember, addMyFace, removeMember, setGuestMode, setRule, getRules, setRole, setPin, approveWithPin,
    loadMembers,
  }
})

/** Podobienstwo twarzy 0..1 - ta sama skala co serwer (FaceMatcher) i human.match.similarity. */
function faceSimilarity(a: number[], b: number[]): number {
  if (a.length !== b.length) return 0
  let sum = 0
  for (let i = 0; i < a.length; i++) sum += (a[i]! - b[i]!) ** 2
  const dist = Math.round(100 * 25 * sum) / 100
  if (dist === 0) return 1
  const norm = (1 - Math.sqrt(dist) / 100 - 0.2) / 0.6
  return Math.round(100 * Math.max(Math.min(norm, 1), 0)) / 100
}

/** Najwieksza grupa ujec tej samej osoby (podobienstwo >= 0.6 do "srodka" grupy); srodek pierwszy. */
function largestGroup(shots: number[][]): number[][] {
  let best: number[][] = []
  for (const center of shots) {
    const group = [center, ...shots.filter((x) => x !== center && faceSimilarity(center, x) >= 0.6)]
    if (group.length > best.length) best = group
  }
  return best
}
