// Typy i wywolania API serwera huba (backend w Javie, /api/*).

export type DeviceType = "light" | "plug" | "blinds" | "heating" | "lock";

export interface Device {
  id: string;
  type: DeviceType;
  name: string;
  room: string;
  on: boolean;
  brightness: number | null;
  restricted: boolean;
  driver: "sim" | "tuya";
}

export interface MemberInfo {
  id: string;
  name: string;
  role: "dorosly" | "dziecko";
  faceCount: number;
}

export interface Rule {
  id: string;
  ownerName: string | null;
  command: string;
  summary: string;
  triggerType: "at" | "in";
  time: string | null;
  repeat: "once" | "daily";
  status: "active" | "done" | "cancelled";
  nextFire: string;
  lastFiredAt: string | null;
}

export interface LogEntry {
  time: string;
  kind: "command" | "rule" | "device" | "system";
  text: string;
}

export interface HubState {
  devices: Device[];
  members: MemberInfo[];
  rules: Rule[];
  log: LogEntry[];
  clock: { now: string; speed: number };
  status?: { ai: boolean; aiError: string | null; stt: boolean; realBulb: boolean };
}

export interface FaceRecord {
  memberId: string;
  name: string;
  faces: number[][];
}

export interface CommandResult {
  ok: boolean;
  reply: string;
  text?: string;
  source?: "claude" | "regex";
  ruleId?: string;
}

async function json<T>(res: Response): Promise<T> {
  const body = await res.json().catch(() => ({}));
  if (!res.ok && !("reply" in body) && !("error" in body)) throw new Error(`HTTP ${res.status}`);
  return body as T;
}

const post = (url: string, body: unknown) =>
  fetch(url, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });

export const api = {
  state: () => fetch("/api/state").then((r) => json<HubState>(r)),
  faces: () => fetch("/api/faces").then((r) => json<FaceRecord[]>(r)),
  setDevice: (id: string, on: boolean, brightness: number | null, memberId: string | null) =>
    post(`/api/devices/${id}`, { on, brightness, memberId }).then((r) => json<{ ok: boolean; error?: string }>(r)),
  command: (text: string, memberId: string | null) =>
    post("/api/command", { text, memberId }).then((r) => json<CommandResult>(r)),
  voice: (audio: Blob, memberId: string | null, durationMs: number) => {
    const form = new FormData();
    form.append("audio", audio, audio.type.includes("mp4") ? "nagranie.mp4" : "nagranie.webm");
    if (memberId) form.append("memberId", memberId);
    form.append("durationMs", String(Math.round(durationMs)));
    return fetch("/api/voice", { method: "POST", body: form }).then((r) => json<CommandResult>(r));
  },
  cancelRule: (id: string) => fetch(`/api/rules/${id}`, { method: "DELETE" }).then((r) => json<{ ok: boolean }>(r)),
  addMember: (name: string, role: string) =>
    post("/api/members", { name, role }).then((r) => json<{ id: string; name: string }>(r)),
  removeMember: (id: string) => fetch(`/api/members/${id}`, { method: "DELETE" }).then((r) => json<{ ok: boolean }>(r)),
  addFace: (id: string, embedding: number[]) =>
    post(`/api/members/${id}/faces`, { embedding }).then((r) => json<{ ok: boolean }>(r)),
  setClock: (time: string | null, speed: number | null) =>
    post("/api/clock", { time, speed }).then((r) => json<{ now: string }>(r)),
  resetClock: () => post("/api/clock", { reset: true }).then((r) => json<{ now: string }>(r)),
  resetDemo: () => post("/api/demo/reset", {}).then((r) => json<{ ok: boolean }>(r)),
};

/** "2026-12-04T19:00:05" -> "19:00" */
export const hhmm = (iso: string | null | undefined) => (iso ? iso.slice(11, 16) : "");
