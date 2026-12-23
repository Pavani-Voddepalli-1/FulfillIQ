import { useCallback, useEffect, useState } from 'react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
} from 'recharts';
import { Download, TrendingUp, RefreshCw, AlertTriangle } from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import MetricCard from '../components/MetricCard';
import StatusBadge from '../components/StatusBadge';
import ErrorBanner from '../components/ErrorBanner';
import { ChartSkeleton, MetricSkeleton, TableSkeleton } from '../components/Skeletons';
import { formatCurrency, formatNumber } from '../utils/formatters';

function RiskBadge({ level }) {
  const tone =
    level === 'CRITICAL' ? 'danger' : level === 'HIGH' ? 'warning' : level === 'MEDIUM' ? 'info' : 'success';
  return <StatusBadge tone={tone}>{level}</StatusBadge>;
}

export default function AnalyticsPage() {
  const { hasRole } = useAuth();
  const toast = useToast();
  const [summary, setSummary] = useState(null);
  const [forecasts, setForecasts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [exporting, setExporting] = useState(false);

  const canExport = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'ANALYST');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [sumRes, fcRes] = await Promise.all([
        fulfillIqApi.getAnalyticsSummary(),
        fulfillIqApi.getForecasts(),
      ]);
      setSummary(sumRes);
      setForecasts(fcRes || []);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleExport = async () => {
    setExporting(true);
    try {
      await fulfillIqApi.downloadOrdersCsv();
      toast.success('Report exported', 'Orders CSV download started.');
    } catch (err) {
      toast.error('Export failed', extractApiError(err).message);
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className="space-y-8">
      <PageHeader
        eyebrow="Operational Intelligence"
        title="Analytics & Demand Forecasting"
        description="Management performance metrics, warehouse utilisation comparisons, and replenishment recommendations calculated directly from live operational records."
        actions={
          <>
            <button type="button" onClick={loadData} className="btn-secondary" disabled={loading}>
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
            </button>
            {canExport && (
              <button type="button" onClick={handleExport} className="btn-primary" disabled={exporting}>
                <Download className="h-4 w-4" /> Export Orders CSV
              </button>
            )}
          </>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadData} />}

      {loading ? (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <MetricSkeleton /><MetricSkeleton /><MetricSkeleton /><MetricSkeleton />
        </div>
      ) : summary && (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <MetricCard
              label="Fulfilment Rate"
              value={Math.round(Number(summary.fulfilmentRatePercent || 0))}
              suffix="%"
              caption={`${summary.fulfilledOrders} fulfilled of ${Math.max(0, summary.totalOrders - summary.cancelledOrders)} active order(s)`}
              accent="botanical"
            />
            <MetricCard
              label="Cancellation Rate"
              value={Math.round(Number(summary.cancellationRatePercent || 0))}
              suffix="%"
              caption={`${summary.cancelledOrders} cancelled order(s)`}
              accent="ochre"
            />
            <MetricCard
              label="Total Order Value"
              value={Math.round(Number(summary.totalRevenue || 0))}
              caption={`Avg order value: ${formatCurrency(summary.avgOrderValue)}`}
              accent="steel"
            />
            <MetricCard
              label="Delayed Shipments"
              value={summary.delayedShipments}
              caption={`${summary.activeShipments} active · ${summary.pendingTransfers} transfer(s) pending`}
              accent={summary.delayedShipments > 0 ? 'ochre' : 'teal'}
            />
          </div>

          <div className="grid grid-cols-1 gap-6 xl:grid-cols-2">
            <div className="paper-panel p-6">
              <p className="section-eyebrow mb-1">Capacity Utilisation</p>
              <h2 className="text-xl font-bold text-ink mb-5">Warehouse Performance Comparison</h2>
              <div className="h-[260px] w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={summary.warehousePerformance} margin={{ top: 4, right: 12, left: -12, bottom: 4 }} barSize={34}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#EAE4DA" vertical={false} />
                    <XAxis dataKey="code" tick={{ fill: '#52606D', fontSize: 13 }} axisLine={{ stroke: '#D7CFC2' }} tickLine={false} />
                    <YAxis tick={{ fill: '#7B8794', fontSize: 12 }} axisLine={false} tickLine={false} unit="%" />
                    <Tooltip cursor={{ fill: '#F4F1EA' }} />
                    <Bar dataKey="utilisationPercent" name="Utilisation (%)" fill="#2C5270" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="paper-panel p-6">
              <p className="section-eyebrow mb-1">Stock By Category</p>
              <h2 className="text-xl font-bold text-ink mb-5">Category Inventory Distribution</h2>
              <div className="h-[260px] w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={summary.categoryBreakdown} margin={{ top: 4, right: 12, left: -12, bottom: 4 }} barSize={34}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#EAE4DA" vertical={false} />
                    <XAxis dataKey="category" tick={{ fill: '#52606D', fontSize: 12 }} axisLine={{ stroke: '#D7CFC2' }} tickLine={false} />
                    <YAxis tick={{ fill: '#7B8794', fontSize: 12 }} axisLine={false} tickLine={false} allowDecimals={false} />
                    <Tooltip cursor={{ fill: '#F4F1EA' }} />
                    <Bar dataKey="availableUnits" name="Available" stackId="c" fill="#2F6F6B" />
                    <Bar dataKey="reservedUnits" name="Reserved" stackId="c" fill="#9A6B2F" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          </div>

          <section className="space-y-4">
            <div className="flex flex-col gap-1 sm:flex-row sm:items-end sm:justify-between">
              <div>
                <p className="section-eyebrow mb-1 inline-flex items-center gap-1.5">
                  <TrendingUp className="h-3.5 w-3.5 text-teal" /> Inventory Intelligence
                </p>
                <h2 className="text-2xl font-bold text-ink">Demand Forecast &amp; Replenishment Guidance</h2>
              </div>
              <p className="text-xs text-ink-muted inline-flex items-center gap-1.5">
                <AlertTriangle className="h-3.5 w-3.5 text-ochre" />
                Forecast basis explicitly distinguishes recorded order history from baseline policy.
              </p>
            </div>

            <div className="paper-panel overflow-x-auto">
              <table className="w-full text-left border-collapse min-w-[920px]">
                <thead>
                  <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.08em] text-ink-secondary">
                    <th className="py-3 px-5 font-semibold">Product</th>
                    <th className="py-3 px-4 font-semibold text-right">Available / Incoming</th>
                    <th className="py-3 px-4 font-semibold text-right">Sold / Avg Daily</th>
                    <th className="py-3 px-4 font-semibold text-right">Reorder Pt</th>
                    <th className="py-3 px-4 font-semibold text-right">Suggested Order</th>
                    <th className="py-3 px-4 font-semibold">Risk</th>
                    <th className="py-3 px-4 font-semibold">Transfer Option</th>
                    <th className="py-3 px-5 font-semibold">Data Basis</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-sand text-sm">
                  {forecasts.map((f) => (
                    <tr key={f.productId} className="hover:bg-cream/30 transition-colors">
                      <td className="py-3.5 px-5">
                        <p className="font-bold text-ink">{f.productName}</p>
                        <p className="text-xs text-ink-muted">{f.sku} · {f.category}</p>
                      </td>
                      <td className="py-3.5 px-4 text-right tabular-nums">
                        <span className="font-semibold text-ink">{formatNumber(f.totalAvailable)}</span>
                        <span className="text-xs text-ink-muted"> / +{formatNumber(f.totalIncoming)}</span>
                      </td>
                      <td className="py-3.5 px-4 text-right tabular-nums text-ink-secondary">
                        {formatNumber(f.historicalUnitsSold)} / {f.avgDailyDemand}
                      </td>
                      <td className="py-3.5 px-4 text-right tabular-nums text-ink-secondary">
                        {formatNumber(f.reorderPoint)}
                      </td>
                      <td className="py-3.5 px-4 text-right font-bold tabular-nums text-steel">
                        {f.recommendedReplenishmentQty > 0 ? `+${formatNumber(f.recommendedReplenishmentQty)}` : '0'}
                      </td>
                      <td className="py-3.5 px-4"><RiskBadge level={f.riskLevel} /></td>
                      <td className="py-3.5 px-4 text-xs text-teal font-semibold">
                        {f.suggestedTransfer || <span className="text-ink-muted font-normal">—</span>}
                      </td>
                      <td className="py-3.5 px-5 max-w-[240px]">
                        <p className="text-xs text-ink-secondary leading-snug">{f.dataBasis}</p>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </div>
  );
}
