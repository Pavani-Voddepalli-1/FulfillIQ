import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
} from 'recharts';
import {
  Compass,
  Plus,
  Trash2,
  Award,
  ArrowRight,
  AlertCircle,
  CheckCircle2,
  XCircle,
} from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import PageHeader from '../components/PageHeader';
import StatusBadge from '../components/StatusBadge';
import ErrorBanner from '../components/ErrorBanner';
import EmptyState from '../components/EmptyState';
import { formatCurrency, formatDistance, formatScore } from '../utils/formatters';

function ScoreTooltip({ active, payload, label }) {
  if (!active || !payload?.length) return null;
  const total = payload.reduce((s, p) => s + Number(p.value || 0), 0);
  return (
    <div className="paper-panel px-3.5 py-2.5 shadow-elevated text-xs">
      <p className="font-bold text-ink border-b border-sand pb-1 mb-1.5">{label}</p>
      {payload.map((entry) => (
        <div key={entry.name} className="flex items-center justify-between gap-4">
          <span className="flex items-center gap-1.5 text-ink-secondary">
            <span className="h-2 w-2 rounded-full" style={{ backgroundColor: entry.color }} />
            {entry.name}
          </span>
          <span className="font-semibold text-ink tabular-nums">{formatScore(entry.value)}</span>
        </div>
      ))}
      <div className="mt-1.5 pt-1 border-t border-sand flex items-center justify-between font-bold text-ink">
        <span>Total Score</span>
        <span className="tabular-nums">{formatScore(total)}</span>
      </div>
    </div>
  );
}

export default function AllocationEnginePage() {
  const navigate = useNavigate();
  const [products, setProducts] = useState([]);
  const [inventory, setInventory] = useState([]);
  const [loadingCatalog, setLoadingCatalog] = useState(true);
  const [catalogError, setCatalogError] = useState('');

  const [lines, setLines] = useState([{ productId: '', quantity: 1 }]);
  const [result, setResult] = useState(null);
  const [allocationError, setAllocationError] = useState('');
  const [running, setRunning] = useState(false);

  const loadCatalog = useCallback(async () => {
    setLoadingCatalog(true);
    setCatalogError('');
    try {
      const [prodRes, invRes] = await Promise.all([
        fulfillIqApi.getProducts(),
        fulfillIqApi.getInventory(),
      ]);
      const activeProds = (prodRes || []).filter((p) => p.active);
      setProducts(activeProds);
      setInventory(invRes || []);
      if (activeProds.length > 0) {
        setLines([{ productId: String(activeProds[0].id), quantity: 2 }]);
      }
    } catch (err) {
      setCatalogError(extractApiError(err).message);
    } finally {
      setLoadingCatalog(false);
    }
  }, []);

  useEffect(() => {
    loadCatalog();
  }, [loadCatalog]);

  const updateLine = (idx, field, value) => {
    setLines((prev) => prev.map((line, i) => (i === idx ? { ...line, [field]: value } : line)));
  };

  const addLine = () => {
    const defaultProd = products[0] ? String(products[0].id) : '';
    setLines((prev) => [...prev, { productId: defaultProd, quantity: 1 }]);
  };

  const removeLine = (idx) => {
    setLines((prev) => (prev.length === 1 ? prev : prev.filter((_, i) => i !== idx)));
  };

  const handlePreview = async (e) => {
    if (e) e.preventDefault();
    const validItems = lines
      .filter((l) => l.productId && Number(l.quantity) >= 1)
      .map((l) => ({ productId: Number(l.productId), quantity: Number(l.quantity) }));

    if (validItems.length === 0) {
      setAllocationError('Select at least one product with quantity 1 or greater.');
      return;
    }

    setRunning(true);
    setAllocationError('');
    setResult(null);
    try {
      const data = await fulfillIqApi.previewAllocation(validItems);
      setResult(data);
    } catch (err) {
      setAllocationError(extractApiError(err).message);
    } finally {
      setRunning(false);
    }
  };

  const chartData = useMemo(() => {
    if (!result?.candidates) return [];
    const dw = Number(result.distanceWeight || 0);
    const cw = Number(result.costWeight || 0);
    const wSum = dw + cw || 1;
    return result.candidates
      .filter((c) => c.eligible)
      .map((c) => ({
        warehouse: c.warehouseCode,
        'Distance Contribution': Number(((dw * Number(c.normalizedDistance || 0)) / wSum).toFixed(4)),
        'Cost Contribution': Number(((cw * Number(c.normalizedCost || 0)) / wSum).toFixed(4)),
      }));
  }, [result]);

  const maxStockForProduct = (productId) => {
    if (!productId) return null;
    const records = inventory.filter((i) => String(i.productId) === String(productId));
    if (records.length === 0) return 0;
    return Math.max(...records.map((r) => r.quantityAvailable || 0));
  };

  const selectedCandidate = useMemo(() => {
    if (!result?.candidates) return null;
    return result.candidates.find((c) => c.warehouseCode === result.selectedWarehouseCode) || null;
  }, [result]);

  const handleViewOrders = () => {
    navigate('/orders');
  };

  return (
    <div className="space-y-8">
      <PageHeader
        eyebrow="Decision Intelligence"
        title="Allocation Engine"
        description="Simulate how FulfillIQ evaluates active warehouses using stock eligibility, normalized delivery distance, and fulfilment cost — without reserving any inventory."
      />

      {catalogError && <ErrorBanner message={catalogError} onRetry={loadCatalog} />}

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
        {/* Left: Basket Builder */}
        <form onSubmit={handlePreview} className="xl:col-span-5 paper-panel p-6 h-fit space-y-5">
          <div>
            <p className="section-eyebrow mb-1">Dry-Run Simulation</p>
            <h2 className="text-xl font-bold text-ink">Order Basket</h2>
            <p className="mt-1 text-xs leading-relaxed text-ink-secondary">
              Add one or more products to inspect eligible warehouses, weighted scores, and exclusion
              reasons.
            </p>
          </div>

          {loadingCatalog ? (
            <div className="space-y-3">
              <div className="skeleton-bar h-11 w-full" />
              <div className="skeleton-bar h-11 w-full" />
            </div>
          ) : products.length === 0 ? (
            <EmptyState
              icon={Compass}
              title="No active products"
              description="Create an active product with warehouse stock to test allocation scoring."
            />
          ) : (
            <div className="space-y-3">
              {lines.map((line, idx) => {
                const maxSingleHub = maxStockForProduct(line.productId);
                return (
                  <div
                    key={idx}
                    className="rounded-md border border-sand bg-cream/35 p-3.5 space-y-2.5 transition-colors hover:border-divider"
                  >
                    <div className="flex items-start gap-2.5">
                      <div className="flex-1 min-w-0">
                        <label htmlFor={`alloc-prod-${idx}`} className="field-label">
                          Product
                        </label>
                        <select
                          id={`alloc-prod-${idx}`}
                          value={line.productId}
                          onChange={(e) => updateLine(idx, 'productId', e.target.value)}
                          className="field-input py-1.5 text-sm"
                        >
                          <option value="">Select product…</option>
                          {products.map((p) => (
                            <option key={p.id} value={String(p.id)}>
                              {p.sku} — {p.name}
                            </option>
                          ))}
                        </select>
                      </div>
                      <div className="w-24 shrink-0">
                        <label htmlFor={`alloc-qty-${idx}`} className="field-label">
                          Qty
                        </label>
                        <input
                          id={`alloc-qty-${idx}`}
                          type="number"
                          min="1"
                          step="1"
                          value={line.quantity}
                          onChange={(e) => updateLine(idx, 'quantity', e.target.value)}
                          className="field-input py-1.5 text-sm tabular-nums"
                        />
                      </div>
                      {lines.length > 1 && (
                        <button
                          type="button"
                          onClick={() => removeLine(idx)}
                          className="mt-6 rounded-md p-2 text-ink-muted hover:bg-burgundy-soft hover:text-burgundy transition-colors"
                          aria-label="Remove item"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                    {maxSingleHub !== null && (
                      <p className="text-[11px] text-ink-muted">
                        Highest stock at any single hub:{' '}
                        <span className="font-semibold text-ink-secondary tabular-nums">
                          {maxSingleHub} unit(s)
                        </span>
                      </p>
                    )}
                  </div>
                );
              })}

              <button
                type="button"
                onClick={addLine}
                className="w-full flex items-center justify-center gap-1.5 rounded-md border border-dashed border-divider py-2 text-sm font-medium text-ink-secondary hover:bg-cream hover:text-ink transition-colors"
              >
                <Plus className="h-4 w-4" /> Add Another Product
              </button>
            </div>
          )}

          <div className="pt-2 border-t border-sand flex flex-col gap-2.5">
            <button type="submit" className="btn-primary w-full py-2.5" disabled={running || products.length === 0}>
              <Compass className={`h-4 w-4 ${running ? 'animate-spin' : ''}`} />
              {running ? 'Evaluating Warehouses…' : 'Preview Optimal Allocation'}
            </button>
          </div>
        </form>

        {/* Right: Results & Explanation */}
        <div className="xl:col-span-7 space-y-6">
          {allocationError && (
            <div className="paper-panel border-l-4 border-l-burgundy p-5 flex items-start gap-3 bg-burgundy-soft/50">
              <AlertCircle className="h-5 w-5 text-burgundy shrink-0 mt-0.5" />
              <div>
                <h3 className="text-base font-bold text-burgundy">No Eligible Warehouse Found</h3>
                <p className="mt-1 text-sm text-ink-secondary leading-relaxed">{allocationError}</p>
              </div>
            </div>
          )}

          {!result && !allocationError && (
            <div className="paper-panel p-10 flex flex-col items-center justify-center text-center min-h-[360px]">
              <div className="mb-4 flex h-14 w-14 items-center justify-center rounded-full border border-sand bg-cream text-steel">
                <Compass className="h-6 w-6" strokeWidth={1.5} />
              </div>
              <h3 className="text-xl font-bold text-ink">Ready to Evaluate</h3>
              <p className="mt-1.5 max-w-md text-sm leading-relaxed text-ink-secondary">
                Select products and quantities, then preview the allocation to compare eligible
                warehouses, fulfilment costs and distances.
              </p>
            </div>
          )}

          {result && (
            <div className="space-y-6 animate-fade-up">
              {/* Winner Highlight */}
              <div className="paper-panel border-l-4 border-l-steel p-6">
                <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                  <div>
                    <p className="inline-flex items-center gap-1.5 text-[11px] uppercase tracking-[0.11em] font-semibold text-steel mb-1.5">
                      <Award className="h-3.5 w-3.5" /> {result.splitFulfilment ? 'Split Fulfilment Plan' : 'Recommended Warehouse'}
                    </p>
                    <h2 className="text-2xl font-bold text-ink">
                      {result.selectedWarehouseName}{' '}
                      <span className="text-steel font-semibold">({result.selectedWarehouseCode})</span>
                    </h2>
                  </div>
                  <div className="sm:text-right rounded-md border border-sand bg-cream/45 px-4 py-2 shrink-0">
                    <p className="text-[10px] uppercase tracking-[0.1em] text-ink-muted font-semibold">
                      Composite Score
                    </p>
                    <p className="text-2xl font-bold text-steel tabular-nums">
                      {formatScore(result.selectedScore)}
                    </p>
                  </div>
                </div>

                {selectedCandidate && (
                  <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-3 text-sm">
                    <div className="rounded-md border border-sand bg-cream/40 px-3.5 py-2.5">
                      <p className="text-[10px] uppercase tracking-[0.1em] text-ink-muted font-semibold">Distance</p>
                      <p className="mt-0.5 font-bold text-ink tabular-nums">{formatDistance(selectedCandidate.distanceKm)}</p>
                    </div>
                    <div className="rounded-md border border-sand bg-cream/40 px-3.5 py-2.5">
                      <p className="text-[10px] uppercase tracking-[0.1em] text-ink-muted font-semibold">Estimated Cost</p>
                      <p className="mt-0.5 font-bold text-ink tabular-nums">{formatCurrency(selectedCandidate.fulfilmentCost)}</p>
                    </div>
                    <div className="rounded-md border border-sand bg-cream/40 px-3.5 py-2.5">
                      <p className="text-[10px] uppercase tracking-[0.1em] text-ink-muted font-semibold">Stock Availability</p>
                      <p className="mt-0.5 font-bold text-botanical">
                        {selectedCandidate.eligible ? 'Sufficient stock' : result.splitFulfilment ? 'Covered via split hubs' : 'Insufficient'}
                      </p>
                    </div>
                  </div>
                )}

                <div className="mt-4 rounded-md border border-sand bg-ivory p-4 space-y-1">
                  <p className="text-[10px] uppercase tracking-[0.1em] text-ink-muted font-semibold">Allocation Explanation</p>
                  <p className="text-[14.5px] leading-relaxed text-ink-secondary">{result.reasoning}</p>
                </div>

                {result.splitFulfilment && (result.splitPlan || []).length > 0 && (
                  <div className="mt-4 rounded-md border border-teal/25 bg-teal-soft/45 p-4">
                    <p className="section-eyebrow text-teal mb-2">Multi-Hub Allocation Lines</p>
                    <div className="space-y-1.5 text-sm">
                      {result.splitPlan.map((line, i) => (
                        <div key={i} className="flex justify-between">
                          <span><strong className="text-steel">{line.warehouseCode}</strong> — {line.productSku}</span>
                          <span className="font-bold tabular-nums">{line.quantity} unit(s)</span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}

                <div className="mt-4 flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-sand text-xs text-ink-secondary">
                  <div className="flex flex-wrap items-center gap-3 tabular-nums">
                    <span>Distance: <strong className="text-ink">{result.distanceWeight}</strong></span>
                    <span>Cost: <strong className="text-ink">{result.costWeight}</strong></span>
                    <span>Capacity: <strong className="text-ink">{result.capacityWeight ?? 0}</strong></span>
                    <span>Time: <strong className="text-ink">{result.timeWeight ?? 0}</strong></span>
                  </div>
                  <button type="button" onClick={handleViewOrders} className="btn-secondary text-xs py-1.5 px-3.5">
                    View Orders <ArrowRight className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>

              {/* Score Decomposition Chart */}
              {chartData.length > 0 && (
                <div className="paper-panel p-6">
                  <div className="flex flex-col gap-1 sm:flex-row sm:items-end sm:justify-between mb-4">
                    <div>
                      <p className="section-eyebrow mb-1">Weighted Factor Breakdown</p>
                      <h3 className="text-lg font-bold text-ink">Score Contribution Comparison</h3>
                    </div>
                    <div className="flex items-center gap-4 text-xs text-ink-secondary">
                      <span className="flex items-center gap-1.5">
                        <span className="h-2.5 w-2.5 rounded-sm bg-steel" /> Distance
                      </span>
                      <span className="flex items-center gap-1.5">
                        <span className="h-2.5 w-2.5 rounded-sm bg-teal" /> Fulfilment Cost
                      </span>
                    </div>
                  </div>
                  <div className="h-[220px] w-full">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart
                        data={chartData}
                        layout="vertical"
                        margin={{ top: 4, right: 20, left: 10, bottom: 4 }}
                        barSize={26}
                      >
                        <CartesianGrid strokeDasharray="3 3" stroke="#EAE4DA" horizontal={false} />
                        <XAxis
                          type="number"
                          domain={[0, 1]}
                          tick={{ fill: '#7B8794', fontSize: 12 }}
                          axisLine={{ stroke: '#D7CFC2' }}
                          tickLine={false}
                        />
                        <YAxis
                          type="category"
                          dataKey="warehouse"
                          tick={{ fill: '#1F2933', fontSize: 13, fontWeight: 600 }}
                          axisLine={false}
                          tickLine={false}
                          width={72}
                        />
                        <Tooltip content={<ScoreTooltip />} cursor={{ fill: '#F4F1EA' }} />
                        <Bar
                          dataKey="Distance Contribution"
                          stackId="score"
                          fill="#2C5270"
                          animationDuration={550}
                        />
                        <Bar
                          dataKey="Cost Contribution"
                          stackId="score"
                          fill="#2F6F6B"
                          radius={[0, 4, 4, 0]}
                          animationDuration={550}
                        />
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                </div>
              )}

              {/* Candidate Comparison Ledger */}
              <div className="paper-panel overflow-x-auto">
                <div className="px-5 py-4 border-b border-sand bg-cream/35">
                  <h3 className="text-lg font-bold text-ink">All Evaluated Warehouses</h3>
                </div>
                <table className="w-full text-left border-collapse min-w-[700px]">
                  <thead>
                    <tr className="border-b border-sand bg-cream/25 text-[11px] uppercase tracking-[0.08em] text-ink-secondary">
                      <th className="py-2.5 px-5 font-semibold">Warehouse</th>
                      <th className="py-2.5 px-4 font-semibold text-right">Distance</th>
                      <th className="py-2.5 px-4 font-semibold text-right">Cost</th>
                      <th className="py-2.5 px-4 font-semibold text-right">Norm. Dist / Cost</th>
                      <th className="py-2.5 px-4 font-semibold text-right">Score</th>
                      <th className="py-2.5 px-5 font-semibold">Eligibility</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-sand text-sm">
                    {result.candidates.map((c) => {
                      const isWinner = c.warehouseCode === result.selectedWarehouseCode;
                      return (
                        <tr
                          key={c.warehouseId}
                          className={isWinner ? 'bg-steel-soft/50' : 'hover:bg-cream/30 transition-colors'}
                        >
                          <td className="py-3.5 px-5">
                            <p className="font-bold text-ink flex items-center gap-2">
                              {c.warehouseCode}
                              {isWinner && <StatusBadge tone="info" dot={false}>Selected</StatusBadge>}
                            </p>
                            <p className="text-xs text-ink-muted">{c.warehouseName} · {c.city}</p>
                          </td>
                          <td className="py-3.5 px-4 text-right tabular-nums text-ink-secondary">
                            {formatDistance(c.distanceKm)}
                          </td>
                          <td className="py-3.5 px-4 text-right tabular-nums text-ink-secondary">
                            {formatCurrency(c.fulfilmentCost)}
                          </td>
                          <td className="py-3.5 px-4 text-right tabular-nums text-xs text-ink-muted">
                            {c.eligible
                              ? `${formatScore(c.normalizedDistance)} / ${formatScore(c.normalizedCost)}`
                              : '—'}
                          </td>
                          <td className="py-3.5 px-4 text-right font-bold tabular-nums text-ink">
                            {c.eligible ? formatScore(c.score) : '—'}
                          </td>
                          <td className="py-3.5 px-5 max-w-[230px]">
                            {c.eligible ? (
                              <span className="inline-flex items-start gap-1.5 text-xs text-botanical">
                                <CheckCircle2 className="h-3.5 w-3.5 shrink-0 mt-0.5" />
                                Sufficient stock
                              </span>
                            ) : (
                              <span className="inline-flex items-start gap-1.5 text-xs text-burgundy leading-snug">
                                <XCircle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
                                {c.note}
                              </span>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
