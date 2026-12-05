import type {
  ServerClient,
  ServerStatus,
  FaceService,
  FaceRecognitionEvent,
  LauncherBridge,
  LauncherAppItem,
  MediaService,
  MediaTrackState,
  TasksService,
  TaskRecord,
  DeviceBridge,
} from "./contracts"
import { androidBridge } from "./androidBridge"

const APP_CATEGORIES: LauncherAppItem["category"][] = ["Ulubione", "Media", "Narzędzia", "Inne"]
const APP_COLORS = ["#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#06B6D4"]

const MOCK_APPS: LauncherAppItem[] = Array.from({ length: 40 }, (_, i) => ({
  packageName: "com.homedock.mock.app" + (i + 1),
  label: [
    "Metrolist", "YouTube", "Spotify", "Netflix", "Galeria", "Pogoda", "Kalendarz", "Notatki",
    "Home Assistant", "Kalkulator", "Zegar", "Kamera", "Ustawienia", "Pliki", "Chrome", "Mapy",
    "Telegram", "WhatsApp", "Messenger", "Discord", "Radio", "Książki", "Przepisy", "Trening",
    "Kamera drzwi", "Alarm", "Termostat", "Energia", "Oświetlenie", "Rolety", "TV Pilot", "Podcasty",
    "Dyktafon", "Skaner QR", "Lista zakupów", "Kuchnia", "Salon", "Ogród", "System", "Pomoc",
  ][i]!,
  category: APP_CATEGORIES[i % APP_CATEGORIES.length]!,
  accentHex: APP_COLORS[i % APP_COLORS.length]!,
}))

class MockServerClient implements ServerClient {
  private status: ServerStatus = {
    status: "online",
    latencyMs: 14,
    address: "127.0.0.1:8080",
    apiVersion: "1.0.0",
    lastSyncAt: new Date().toLocaleTimeString("pl-PL"),
  }
  private listeners = new Set<(s: ServerStatus) => void>()

  getStatus(): ServerStatus {
    return this.status
  }
  async ping(): Promise<ServerStatus> {
    this.status = { ...this.status, lastSyncAt: new Date().toLocaleTimeString("pl-PL") }
    this.emit()
    return this.status
  }
  setMockStatus(next: ServerStatus["status"], latencyMs = 18) {
    this.status = {
      ...this.status,
      status: next,
      latencyMs: next === "offline" ? 0 : latencyMs,
      lastSyncAt: new Date().toLocaleTimeString("pl-PL"),
    }
    this.emit()
  }
  onStatusChange(cb: (status: ServerStatus) => void) {
    this.listeners.add(cb)
    return () => this.listeners.delete(cb)
  }
  async connect(address: string) {
    this.status = { ...this.status, address, status: "online", latencyMs: 12 }
    this.emit()
  }
  disconnect() {
    this.setMockStatus("offline")
  }
  async sendCommand() {}
  private emit() {
    this.listeners.forEach((cb) => cb(this.status))
  }
}

class MockFaceService implements FaceService {
  private status: "disabled" | "idle" | "detecting" | "recognized" = "idle"
  private recListeners = new Set<(ev: FaceRecognitionEvent) => void>()
  private unknownListeners = new Set<() => void>()
  private lostListeners = new Set<() => void>()

  getStatus() {
    return this.status
  }
  async startEnrollment() {}
  onEnrollmentProgress() {
    return () => {}
  }
  onRecognized(cb: (ev: FaceRecognitionEvent) => void) {
    this.recListeners.add(cb)
    return () => this.recListeners.delete(cb)
  }
  onUnknownFace(cb: () => void) {
    this.unknownListeners.add(cb)
    return () => this.unknownListeners.delete(cb)
  }
  onFaceLost(cb: () => void) {
    this.lostListeners.add(cb)
    return () => this.lostListeners.delete(cb)
  }
  emitRecognized(profileId: string, confidence = 0.96) {
    this.status = "recognized"
    this.recListeners.forEach((cb) => cb({ profileId, confidence }))
  }
  emitUnknown() {
    this.status = "detecting"
    this.unknownListeners.forEach((cb) => cb())
  }
  emitLost() {
    this.status = "idle"
    this.lostListeners.forEach((cb) => cb())
  }
  async deleteTemplate() {}
}

class MockLauncherBridge implements LauncherBridge {
  private brightness = 85
  async listApps() {
    return MOCK_APPS
  }
  async launch() {
    return true
  }
  onPackagesChanged() {
    return () => {}
  }
  openSystemSettings() {
    androidBridge.requestLauncherRole()
  }
  setImmersive() {}
  keepScreenOn() {}
  getBrightness() {
    return this.brightness
  }
  setBrightness(percent: number) {
    this.brightness = percent
    androidBridge.setBrightness(percent)
  }
  sleepScreen() {
    this.setBrightness(10)
  }
  wake() {
    androidBridge.wakeScreen()
  }
}

class MockMediaService implements MediaService {
  private state: MediaTrackState = {
    playing: false,
    title: "SomaFM Groove Salad",
    artist: "Comfy Radio",
    source: "Radio",
    durationSec: 240,
    positionSec: 65,
    volume: 70,
  }
  private listeners = new Set<(s: MediaTrackState) => void>()

  getState() {
    return this.state
  }
  async play() {
    this.state = { ...this.state, playing: true }
    this.emit()
  }
  async pause() {
    this.state = { ...this.state, playing: false }
    this.emit()
  }
  async next() {
    this.state = { ...this.state, title: "Nightwave Plaza", positionSec: 0, playing: true }
    this.emit()
  }
  async prev() {
    this.state = { ...this.state, title: "SomaFM Lush", positionSec: 0, playing: true }
    this.emit()
  }
  async seek(sec: number) {
    this.state = { ...this.state, positionSec: sec }
    this.emit()
  }
  async setVolume(percent: number) {
    this.state = { ...this.state, volume: percent }
    this.emit()
  }
  onStateChange(cb: (state: MediaTrackState) => void) {
    this.listeners.add(cb)
    return () => this.listeners.delete(cb)
  }
  private emit() {
    this.listeners.forEach((cb) => cb(this.state))
  }
}

class MockTasksService implements TasksService {
  private items: TaskRecord[] = [
    { id: "t1", title: "Odebrać paczkę z paczkomatu", owner: "Michał", timeLabel: "Do 18:00", done: false },
    { id: "t2", title: "Kupić mleko i kawę", owner: "Ania", timeLabel: "Popołudnie", done: false },
  ]
  private listeners = new Set<(t: TaskRecord[]) => void>()

  async list() {
    return this.items
  }
  async create(title: string, owner: string, timeLabel: string) {
    const rec: TaskRecord = { id: "t-" + Date.now(), title, owner, timeLabel, done: false }
    this.items = [rec, ...this.items]
    this.listeners.forEach((cb) => cb(this.items))
    return rec
  }
  async toggle(id: string) {
    const found = this.items.find((t) => t.id === id)
    if (!found) return null
    found.done = !found.done
    this.listeners.forEach((cb) => cb(this.items))
    return found
  }
  async remove(id: string) {
    this.items = this.items.filter((t) => t.id !== id)
    this.listeners.forEach((cb) => cb(this.items))
    return true
  }
  onChange(cb: (tasks: TaskRecord[]) => void) {
    this.listeners.add(cb)
    return () => this.listeners.delete(cb)
  }
}

class MockDeviceBridge implements DeviceBridge {
  private brightness = 85
  getBrightness() {
    return this.brightness
  }
  setBrightness(percent: number) {
    this.brightness = percent
    androidBridge.setBrightness(percent)
  }
  getAmbientLux() {
    return 180
  }
  setImmersive() {}
  keepScreenOn() {}
  haptic() {}
  wake() {
    androidBridge.wakeScreen()
  }
  sleep() {
    this.setBrightness(10)
  }
  getCameraAvailable() {
    return true
  }
}

export const mockServerClient = new MockServerClient()
export const mockFaceService = new MockFaceService()
export const mockLauncherBridge = new MockLauncherBridge()
export const mockMediaService = new MockMediaService()
export const mockTasksService = new MockTasksService()
export const mockDeviceBridge = new MockDeviceBridge()
