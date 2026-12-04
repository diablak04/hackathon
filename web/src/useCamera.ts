import { useEffect, useRef, useState } from "react";
import type { FaceRecord } from "./api";
import { faceEmbedding, loadFaceModels, matchFace, type Match } from "./face";

export type Presence =
  | { kind: "nobody" }
  | { kind: "guest" }
  | { kind: "member"; match: Match };

/**
 * Kamera + petla rozpoznawania. Zmieniamy osobe dopiero, gdy ten sam wynik powtorzy sie 2 razy z rzedu,
 * a "nikogo" dopiero po kilku sekundach bez twarzy - zeby powitanie nie migalo.
 */
export function useCamera(faces: FaceRecord[]) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const [presence, setPresence] = useState<Presence>({ kind: "nobody" });
  const [error, setError] = useState<string | null>(null);
  const [modelsReady, setModelsReady] = useState(false);
  const facesRef = useRef(faces);
  facesRef.current = faces;
  const paused = useRef(false);

  useEffect(() => {
    let stopped = false;
    let stream: MediaStream | null = null;
    let candidate = "";
    let streak = 0;
    let lastSeen = 0;

    async function start() {
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: "user", width: { ideal: 640 }, height: { ideal: 480 } },
          audio: false,
        });
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          await videoRef.current.play().catch(() => {});
        }
        await loadFaceModels();
        setModelsReady(true);
        loop();
      } catch (e) {
        setError(
          window.isSecureContext
            ? "Brak dostępu do kamery: " + (e as Error).message
            : "Kamera wymaga HTTPS (otwórz stronę przez https:// albo localhost).",
        );
      }
    }

    async function loop() {
      while (!stopped) {
        const video = videoRef.current;
        if (video && !paused.current) {
          try {
            const emb = await faceEmbedding(video);
            const now = Date.now();
            if (emb) {
              lastSeen = now;
              const m = matchFace(emb, facesRef.current);
              const key = m ? m.memberId : "guest";
              streak = key === candidate ? streak + 1 : 1;
              candidate = key;
              if (streak >= 2) setPresence(m ? { kind: "member", match: m } : { kind: "guest" });
            } else if (now - lastSeen > 4000) {
              candidate = "";
              streak = 0;
              setPresence({ kind: "nobody" });
            }
          } catch {
            /* pojedyncza nieudana klatka - ignorujemy */
          }
        }
        await new Promise((r) => setTimeout(r, 600));
      }
    }

    start();
    return () => {
      stopped = true;
      stream?.getTracks().forEach((t) => t.stop());
    };
  }, []);

  /** Kilka probek twarzy do rejestracji domownika. */
  async function captureSamples(count: number, onProgress: (n: number) => void): Promise<number[][]> {
    const samples: number[][] = [];
    paused.current = true;
    try {
      for (let tries = 0; samples.length < count && tries < count * 6; tries++) {
        const video = videoRef.current;
        const emb = video ? await faceEmbedding(video) : null;
        if (emb) {
          samples.push(emb);
          onProgress(samples.length);
        }
        await new Promise((r) => setTimeout(r, 350));
      }
    } finally {
      paused.current = false;
    }
    return samples;
  }

  return { videoRef, presence, error, modelsReady, captureSamples };
}
