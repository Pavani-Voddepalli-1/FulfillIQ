export function MetricSkeleton() {
  return (
    <div className="paper-panel p-5">
      <div className="skeleton-bar h-3 w-24 mb-3" />
      <div className="skeleton-bar h-8 w-20 mb-2" />
      <div className="skeleton-bar h-3 w-36" />
    </div>
  );
}

export function TableSkeleton({ rows = 5, columns = 5 }) {
  return (
    <div className="paper-panel overflow-hidden">
      <div className="border-b border-sand bg-cream/40 px-5 py-3 flex gap-4">
        {Array.from({ length: columns }).map((_, idx) => (
          <div key={idx} className="skeleton-bar h-3 flex-1" />
        ))}
      </div>
      <div className="divide-y divide-sand">
        {Array.from({ length: rows }).map((_, rIdx) => (
          <div key={rIdx} className="px-5 py-4 flex gap-4">
            {Array.from({ length: columns }).map((_, cIdx) => (
              <div key={cIdx} className="skeleton-bar h-4 flex-1" />
            ))}
          </div>
        ))}
      </div>
    </div>
  );
}

export function ChartSkeleton() {
  return (
    <div className="paper-panel p-6">
      <div className="skeleton-bar h-4 w-44 mb-2" />
      <div className="skeleton-bar h-3 w-64 mb-6" />
      <div className="skeleton-bar h-56 w-full" />
    </div>
  );
}
