import type { Device } from "../api";

const ICON: Record<Device["type"], string> = {
  light: "💡",
  plug: "🔌",
  blinds: "🪟",
  heating: "🔥",
  lock: "🔒",
};

function stateLabel(d: Device) {
  switch (d.type) {
    case "lock":
      return d.on ? "Zamknięte" : "Otwarte";
    case "blinds":
      return d.on ? "Odsłonięte" : "Zasłonięte";
    case "light":
      return d.on ? `Włączone · ${d.brightness ?? 100}%` : "Wyłączone";
    default:
      return d.on ? "Włączone" : "Wyłączone";
  }
}

interface Props {
  devices: Device[];
  onToggle: (d: Device) => void;
  onBrightness: (d: Device, value: number) => void;
}

export function DeviceGrid({ devices, onToggle, onBrightness }: Props) {
  return (
    <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
      {devices.map((d) => {
        const active = d.type === "lock" ? !d.on : d.on;
        return (
          <div
            key={d.id}
            className={`rounded-3xl border p-4 transition-colors duration-300 ${
              d.on && d.type === "light"
                ? "border-amber-300/40 bg-amber-300/15"
                : active
                  ? "border-sky-300/30 bg-sky-300/10"
                  : "border-white/10 bg-white/[0.04]"
            }`}
          >
            <button className="flex w-full items-start gap-3 text-left" onClick={() => onToggle(d)}>
              <span
                className={`text-3xl transition ${d.type === "light" && !d.on ? "opacity-40 grayscale" : ""}`}
                aria-hidden
              >
                {d.type === "lock" && !d.on ? "🔓" : ICON[d.type]}
              </span>
              <span className="min-w-0 flex-1">
                <span className="block truncate text-base font-semibold">{d.name}</span>
                <span className="block text-sm text-slate-400">
                  {stateLabel(d)}
                  {d.driver === "tuya" && " · prawdziwa"}
                  {d.restricted && " · dorośli"}
                </span>
              </span>
            </button>
            {d.type === "light" && d.on && (
              <input
                type="range"
                min={1}
                max={100}
                defaultValue={d.brightness ?? 100}
                key={d.brightness}
                onPointerUp={(e) => onBrightness(d, Number((e.target as HTMLInputElement).value))}
                className="mt-3 w-full accent-amber-300"
                aria-label={`Jasność: ${d.name}`}
              />
            )}
          </div>
        );
      })}
    </div>
  );
}
