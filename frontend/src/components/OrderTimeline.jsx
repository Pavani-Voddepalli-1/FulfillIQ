import { Check } from 'lucide-react';

const STEPS = [
  { key: 'ALLOCATED', label: 'Allocated' },
  { key: 'PICKING', label: 'Picking' },
  { key: 'PACKED', label: 'Packed' },
  { key: 'DISPATCHED', label: 'Dispatched' },
  { key: 'IN_TRANSIT', label: 'In Transit' },
  { key: 'DELIVERED', label: 'Delivered' },
];

const ORDER_INDEX = {
  ALLOCATED: 0,
  RESERVED: 0,
  PICKING: 1,
  PACKED: 2,
  DISPATCHED: 3,
  IN_TRANSIT: 4,
  DELIVERED: 5,
  RETURN_REQUESTED: 5,
  RETURNED: 5,
};

export default function OrderTimeline({ status }) {
  if (status === 'CANCELLED') {
    return (
      <div className="rounded-md border border-burgundy/25 bg-burgundy-soft px-4 py-3 text-sm text-burgundy font-semibold">
        Order Cancelled — Reserved inventory restored to the originating fulfilment hub.
      </div>
    );
  }

  const currentIdx = ORDER_INDEX[status] ?? 0;

  return (
    <div className="w-full">
      <div className="flex items-center justify-between gap-1 overflow-x-auto pb-1">
        {STEPS.map((step, idx) => {
          const done = idx < currentIdx || status === 'DELIVERED' || status === 'RETURN_REQUESTED' || status === 'RETURNED';
          const active = idx === currentIdx && status !== 'DELIVERED';
          return (
            <div key={step.key} className="flex-1 min-w-[78px] flex flex-col items-center relative">
              {idx > 0 && (
                <div
                  className={`absolute top-3.5 right-1/2 w-full h-[2px] -z-0 transition-colors duration-300 ${
                    done || active ? 'bg-steel' : 'bg-sand'
                  }`}
                />
              )}
              <div
                className={`relative z-10 flex h-7 w-7 items-center justify-center rounded-full border-2 text-xs font-bold transition-all duration-300 ${
                  done
                    ? 'bg-botanical border-botanical text-white'
                    : active
                    ? 'bg-steel-soft border-steel text-steel'
                    : 'bg-paper border-divider text-ink-muted'
                }`}
              >
                {done ? <Check className="h-3.5 w-3.5" strokeWidth={2.4} /> : idx + 1}
              </div>
              <span
                className={`mt-1.5 text-[11px] font-semibold tracking-[0.02em] text-center whitespace-nowrap ${
                  active ? 'text-steel' : done ? 'text-botanical' : 'text-ink-muted'
                }`}
              >
                {step.label}
              </span>
            </div>
          );
        })}
      </div>
      {(status === 'RETURN_REQUESTED' || status === 'RETURNED') && (
        <p className="mt-2.5 text-xs font-semibold text-ochre text-center rounded border border-ochre/25 bg-ochre-soft py-1.5">
          {status === 'RETURN_REQUESTED'
            ? 'Return Request Under Review'
            : 'Return Approved — Inventory Restocked & Refund Processed'}
        </p>
      )}
    </div>
  );
}
