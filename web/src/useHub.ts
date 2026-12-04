import { useCallback, useEffect, useState } from "react";
import { api, type FaceRecord, type HubState } from "./api";

/** Stan domu z serwera: pierwsze pobranie + aktualizacje na zywo (SSE). */
export function useHub(onRuleFired: (summary: string) => void) {
  const [state, setState] = useState<HubState | null>(null);
  const [faces, setFaces] = useState<FaceRecord[]>([]);
  const [connected, setConnected] = useState(false);

  const refreshStatus = useCallback(() => {
    api.state().then(setState).catch(() => setConnected(false));
  }, []);

  const refreshFaces = useCallback(() => {
    api.faces().then(setFaces).catch(() => {});
  }, []);

  useEffect(() => {
    refreshStatus();
    refreshFaces();
    const es = new EventSource("/api/events");
    es.onopen = () => setConnected(true);
    es.onerror = () => setConnected(false);
    es.addEventListener("state", (e) => {
      const next = JSON.parse((e as MessageEvent).data) as HubState;
      setState((prev) => ({ ...next, status: prev?.status }));
      setConnected(true);
    });
    es.addEventListener("faces", () => refreshFaces());
    es.addEventListener("rule-fired", (e) => onRuleFired(JSON.parse((e as MessageEvent).data).summary));
    const timer = setInterval(refreshStatus, 15000);
    return () => {
      es.close();
      clearInterval(timer);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return { state, faces, connected, refreshStatus, refreshFaces };
}
