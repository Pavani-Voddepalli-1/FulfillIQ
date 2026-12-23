import { useCountUp } from '../hooks/useCountUp';
import { formatNumber } from '../utils/formatters';

export default function MetricCard({ label, value, caption, icon: Icon, accent = 'steel', suffix = '' }) {
  const animated = useCountUp(value);

  const iconTone =
    accent === 'teal'
      ? 'bg-teal-soft text-teal border-teal/15'
      : accent === 'botanical'
      ? 'bg-botanical-soft text-botanical border-botanical/15'
      : accent === 'ochre'
      ? 'bg-ochre-soft text-ochre border-ochre/20'
      : 'bg-steel-soft text-steel border-steel/15';

  return (
    <div className="paper-panel p-5 transition-all duration-200 hover:border-divider hover:shadow-elevated/40">
      <div className="flex items-start justify-between gap-3">
        <p className="section-eyebrow">{label}</p>
        {Icon && (
          <span
            className={`inline-flex h-8 w-8 items-center justify-center rounded-md border shrink-0 ${iconTone}`}
            aria-hidden="true"
          >
            <Icon className="h-4 w-4" strokeWidth={1.65} />
          </span>
        )}
      </div>
      <p className="mt-3 text-[32px] font-bold leading-none tracking-[-0.02em] text-ink tabular-nums">
        {formatNumber(animated)}
        {suffix}
      </p>
      {caption && <p className="mt-2.5 text-xs text-ink-secondary leading-snug">{caption}</p>}
    </div>
  );
}
