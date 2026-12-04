// Sterowanie urzadzeniem z panelu (przelacznik/suwak) -> backend. Stan wraca przez WebSocket (DEVICE_STATE).
import { BACKEND_URL } from "./config"

export const deviceApi = {
  set(id: string, change: { isOn?: boolean; value?: number }) {
    return fetch(`${BACKEND_URL}/api/v1/devices/${id}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(change),
    }).catch(() => undefined)
  },
}
