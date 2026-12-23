const TONE_MAP = {
  success: 'bg-botanical-soft text-botanical border-botanical/20',
  warning: 'bg-ochre-soft text-ochre border-ochre/25',
  danger: 'bg-burgundy-soft text-burgundy border-burgundy/20',
  info: 'bg-steel-soft text-steel border-steel/20',
  teal: 'bg-teal-soft text-teal border-teal/20',
  neutral: 'bg-cream text-ink-secondary border-divider',
};

export default function StatusBadge({ tone = 'neutral', dot = true, children, className = '' }) {
  const styles = TONE_MAP[tone] || TONE_MAP.neutral;
  const dotColor =
    tone === 'success'
      ? 'bg-botanical'
      : tone === 'warning'
      ? 'bg-ochre'
      : tone === 'danger'
      ? 'bg-burgundy'
      : tone === 'info'
      ? 'bg-steel'
      : tone === 'teal'
      ? 'bg-teal'
      : 'bg-ink-muted';

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-semibold tracking-[0.02em] whitespace-nowrap ${styles} ${className}`}
    >
      {dot && <span className={`h-1.5 w-1.5 rounded-full ${dotColor}`} aria-hidden="true" />}
      {children}
    </span>
  );
}
