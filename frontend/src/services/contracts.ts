export type ConnectionStatus = "online" | "connecting" | "offline"

export interface ServerStatus {
  status: ConnectionStatus
  latencyMs: number
  address: string
  apiVersion: string
  lastSyncAt: string
}

export interface ServerClient {
  getStatus(): ServerStatus
  ping(): Promise<ServerStatus>
  onStatusChange(cb: (status: ServerStatus) => void): () => void
  connect(address: string): Promise<void>
  disconnect(): void
  sendCommand(type: string, payload: Record<string, unknown>): Promise<void>
}

export interface FaceRecognitionEvent {
  profileId: string
  confidence: number
}

export interface FaceService {
  getStatus(): "disabled" | "idle" | "detecting" | "recognized"
  startEnrollment(profileId: string): Promise<void>
  onEnrollmentProgress(cb: (progress: number, hint: string) => void): () => void
  onRecognized(cb: (ev: FaceRecognitionEvent) => void): () => void
  onUnknownFace(cb: () => void): () => void
  onFaceLost(cb: () => void): () => void
  deleteTemplate(profileId: string): Promise<void>
}

export interface LauncherAppItem {
  packageName: string
  label: string
  category: "Ulubione" | "Media" | "Narzędzia" | "Inne"
  accentHex: string
  hidden?: boolean
}

export interface LauncherBridge {
  listApps(): Promise<LauncherAppItem[]>
  launch(pkg: string): Promise<boolean>
  onPackagesChanged(cb: () => void): () => void
  openSystemSettings(): void
  setImmersive(enabled: boolean): void
  keepScreenOn(enabled: boolean): void
  getBrightness(): number
  setBrightness(percent: number): void
  sleepScreen(): void
  wake(): void
}

export interface MediaTrackState {
  playing: boolean
  title: string
  artist: string
  source: string
  durationSec: number
  positionSec: number
  volume: number
}

export interface MediaService {
  getState(): MediaTrackState
  play(id?: string): Promise<void>
  pause(): Promise<void>
  next(): Promise<void>
  prev(): Promise<void>
  seek(sec: number): Promise<void>
  setVolume(percent: number): Promise<void>
  onStateChange(cb: (state: MediaTrackState) => void): () => void
}

export interface TaskRecord {
  id: string
  title: string
  owner: string
  timeLabel: string
  done: boolean
  overdue?: boolean
}

export interface TasksService {
  list(): Promise<TaskRecord[]>
  create(title: string, owner: string, timeLabel: string): Promise<TaskRecord>
  toggle(id: string): Promise<TaskRecord | null>
  remove(id: string): Promise<boolean>
  onChange(cb: (tasks: TaskRecord[]) => void): () => void
}

export interface DeviceBridge {
  getBrightness(): number
  setBrightness(percent: number): void
  getAmbientLux(): number
  setImmersive(enabled: boolean): void
  keepScreenOn(enabled: boolean): void
  haptic(kind: "tap" | "confirm" | "error"): void
  wake(): void
  sleep(): void
  getCameraAvailable(): boolean
}
