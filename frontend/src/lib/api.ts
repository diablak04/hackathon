export function getBackendHttpUrl(): string {
  const host = typeof window !== "undefined" ? window.location.hostname : "localhost"
  return `http://${host}:8080`
}

export function getBackendWsUrl(): string {
  const host = typeof window !== "undefined" ? window.location.hostname : "localhost"
  return `ws://${host}:8080/ws/hub`
}
