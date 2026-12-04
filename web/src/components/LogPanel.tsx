import { hhmm, type LogEntry } from "../api";

const DOT: Record<LogEntry["kind"], string> = {
  command: "bg-sky-400",
  rule: "bg-violet-400",
  device: "bg-amber-300",
  system: "bg-slate-500",
};

export function LogPanel({ log }: { log: LogEntry[] }) {
  return (
    <div className="card">
      <h2 className="mb-3 text-lg font-semibold">Co się działo</h2>
      <ul className="max-h-64 space-y-2 overflow-y-auto pr-1">
        {log.slice(0, 15).map((e, i) => (
          <li key={i} className="flex items-start gap-3 text-sm">
            <span className="w-11 shrink-0 tabular-nums text-slate-400">{hhmm(e.time)}</span>
            <span className={`mt-1.5 h-2 w-2 shrink-0 rounded-full ${DOT[e.kind]}`} />
            <span className="text-slate-200">{e.text}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
