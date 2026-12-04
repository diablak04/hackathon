import { hhmm, type Rule } from "../api";

interface Props {
  rules: Rule[];
  onCancel: (r: Rule) => void;
}

export function RulesPanel({ rules, onCancel }: Props) {
  const active = rules.filter((r) => r.status === "active");
  const recent = rules.filter((r) => r.status !== "active").slice(0, 4);
  return (
    <div className="card">
      <h2 className="mb-3 text-lg font-semibold">Automatyzacje</h2>
      {active.length === 0 && (
        <p className="text-slate-400">Brak. Powiedz np. „o 19 zgaś światło w salonie”.</p>
      )}
      <ul className="space-y-2">
        {active.map((r) => (
          <li key={r.id} className="flex items-center gap-3 rounded-2xl bg-white/5 p-3">
            <span className="w-16 shrink-0 text-center text-xl font-bold tabular-nums text-sky-300">
              {hhmm(r.nextFire)}
            </span>
            <span className="min-w-0 flex-1">
              <span className="block text-sm leading-snug">{r.summary}</span>
              <span className="block text-xs text-slate-400">
                {r.ownerName ?? "Gość"}
                {r.repeat === "daily" && " · codziennie"}
              </span>
            </span>
            <button
              onClick={() => onCancel(r)}
              className="rounded-xl bg-white/10 px-3 py-2 text-sm hover:bg-rose-500/30"
            >
              Anuluj
            </button>
          </li>
        ))}
        {recent.map((r) => (
          <li key={r.id} className="flex items-center gap-3 rounded-2xl p-3 opacity-50">
            <span className="w-16 shrink-0 text-center tabular-nums">{hhmm(r.lastFiredAt ?? r.nextFire)}</span>
            <span className="flex-1 text-sm">
              {r.status === "done" ? "✓ " : "✕ "}
              {r.summary}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
