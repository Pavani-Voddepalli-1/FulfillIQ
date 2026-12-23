import { useCallback, useEffect, useState } from 'react';
import { Truck, Search, RefreshCw, AlertTriangle, CheckCircle2 } from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import StatusBadge from '../components/StatusBadge';
import Modal from '../components/Modal';
import ErrorBanner from '../components/ErrorBanner';
import EmptyState from '../components/EmptyState';
import { TableSkeleton } from '../components/Skeletons';
import { formatDateShort, formatDateTime, getShipmentStatusMeta } from '../utils/formatters';

export default function ShipmentsPage() {
  const { hasRole } = useAuth();
  const toast = useToast();

  const [shipments, setShipments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [trackRef, setTrackRef] = useState('');
  const [tracked, setTracked] = useState(null);

  const [updating, setUpdating] = useState(null);
  const [nextStatus, setNextStatus] = useState('IN_TRANSIT');
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  const canUpdate = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR');

  const loadShipments = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fulfillIqApi.getShipments({ status: statusFilter });
      setShipments(data || []);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [statusFilter]);

  useEffect(() => {
    loadShipments();
  }, [loadShipments]);

  const handleTrackLookup = async (e) => {
    e.preventDefault();
    if (!trackRef.trim()) return;
    try {
      const res = await fulfillIqApi.trackShipment(trackRef.trim());
      setTracked(res);
    } catch (err) {
      setTracked(null);
      toast.error('Tracking lookup failed', extractApiError(err).message);
    }
  };

  const handleSaveStatus = async (e) => {
    e.preventDefault();
    if (!updating) return;
    setSaving(true);
    try {
      await fulfillIqApi.updateShipmentStatus(updating.id, {
        status: nextStatus,
        note: note.trim() || undefined,
      });
      toast.success('Shipment updated', `${updating.trackingReference} moved to ${getShipmentStatusMeta(nextStatus).label}.`);
      setUpdating(null);
      setNote('');
      await loadShipments();
    } catch (err) {
      toast.error('Update failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const delayedCount = shipments.filter((s) => s.status === 'DELAYED').length;

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Carrier & Delivery Tracking"
        title="Shipments & Dispatch"
        description="Monitor dispatched consignments, update delivery milestones, and alert operations when shipments experience delays. Status updates are recorded internally by fulfilment teams."
        actions={
          <button type="button" onClick={loadShipments} className="btn-secondary" disabled={loading}>
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
          </button>
        }
      />

      {delayedCount > 0 && (
        <div className="rounded-lg border border-burgundy/25 bg-burgundy-soft px-4 py-3 flex items-center gap-2.5 text-sm text-burgundy">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span><strong>{delayedCount}</strong> shipment(s) currently marked as delayed and require attention.</span>
        </div>
      )}

      {error && <ErrorBanner message={error} onRetry={loadShipments} />}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <form onSubmit={handleTrackLookup} className="flex gap-2 w-full sm:max-w-md">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
            <input
              type="text"
              value={trackRef}
              onChange={(e) => setTrackRef(e.target.value)}
              placeholder="Lookup tracking reference…"
              className="field-input pl-9 py-1.5 text-sm uppercase"
            />
          </div>
          <button type="submit" className="btn-secondary py-1.5 px-3.5 text-sm shrink-0">Track</button>
        </form>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="field-input w-auto py-1.5 text-sm"
        >
          <option value="ALL">All Statuses</option>
          <option value="DISPATCHED">Dispatched</option>
          <option value="IN_TRANSIT">In Transit</option>
          <option value="OUT_FOR_DELIVERY">Out for Delivery</option>
          <option value="DELAYED">Delayed</option>
          <option value="DELIVERED">Delivered</option>
        </select>
      </div>

      {tracked && (
        <div className="paper-panel border-l-4 border-l-teal p-5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 animate-fade-in">
          <div>
            <p className="section-eyebrow">Tracking Result</p>
            <p className="text-lg font-bold text-ink">{tracked.trackingReference} · {tracked.carrier}</p>
            <p className="text-sm text-ink-secondary">
              Order <strong>{tracked.orderNumber}</strong> from {tracked.warehouseCode} · ETA {formatDateShort(tracked.estimatedDeliveryDate)}
            </p>
            {tracked.lastUpdateNote && <p className="mt-1 text-xs text-ink-muted">{tracked.lastUpdateNote}</p>}
          </div>
          <StatusBadge tone={getShipmentStatusMeta(tracked.status).tone}>
            {getShipmentStatusMeta(tracked.status).label}
          </StatusBadge>
        </div>
      )}

      {loading ? (
        <TableSkeleton rows={4} columns={6} />
      ) : shipments.length === 0 ? (
        <EmptyState
          icon={Truck}
          title="No shipments dispatched yet"
          description="Once an order is packed and dispatched from a fulfilment hub, its tracking reference and delivery timeline appear here."
        />
      ) : (
        <div className="paper-panel overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[840px]">
            <thead>
              <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                <th className="py-3 px-5 font-semibold">Tracking Ref</th>
                <th className="py-3 px-5 font-semibold">Order / Customer</th>
                <th className="py-3 px-5 font-semibold">Carrier &amp; Origin</th>
                <th className="py-3 px-5 font-semibold">ETA / Delivered</th>
                <th className="py-3 px-5 font-semibold">Status</th>
                {canUpdate && <th className="py-3 px-5 font-semibold text-right">Update</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-sand text-sm">
              {shipments.map((s) => {
                const meta = getShipmentStatusMeta(s.status);
                return (
                  <tr key={s.id} className="hover:bg-cream/30 transition-colors">
                    <td className="py-3.5 px-5">
                      <p className="font-bold text-steel tabular-nums">{s.trackingReference}</p>
                      <p className="text-xs text-ink-muted">{formatDateTime(s.dispatchedAt)}</p>
                    </td>
                    <td className="py-3.5 px-5">
                      <p className="font-semibold text-ink">{s.orderNumber}</p>
                      <p className="text-xs text-ink-muted">{s.customerName}</p>
                    </td>
                    <td className="py-3.5 px-5">
                      <p className="font-semibold text-ink">{s.carrier}</p>
                      <p className="text-xs text-ink-muted">From {s.warehouseCode}</p>
                    </td>
                    <td className="py-3.5 px-5 text-xs text-ink-secondary">
                      <p>Est: {formatDateShort(s.estimatedDeliveryDate)}</p>
                      {s.actualDeliveryDate && <p className="text-botanical font-semibold">Delivered: {formatDateShort(s.actualDeliveryDate)}</p>}
                    </td>
                    <td className="py-3.5 px-5">
                      <StatusBadge tone={meta.tone}>{meta.label}</StatusBadge>
                      {s.lastUpdateNote && <p className="mt-1 text-[11px] text-ink-muted max-w-[200px] truncate">{s.lastUpdateNote}</p>}
                    </td>
                    {canUpdate && (
                      <td className="py-3.5 px-5 text-right">
                        {s.status !== 'DELIVERED' ? (
                          <button
                            type="button"
                            onClick={() => { setUpdating(s); setNextStatus('IN_TRANSIT'); setNote(''); }}
                            className="btn-ghost text-xs font-semibold text-steel"
                          >
                            Update Status
                          </button>
                        ) : (
                          <span className="inline-flex items-center gap-1 text-xs text-botanical font-semibold">
                            <CheckCircle2 className="h-3.5 w-3.5" /> Complete
                          </span>
                        )}
                      </td>
                    )}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <Modal
        open={Boolean(updating)}
        onClose={() => setUpdating(null)}
        title="Update Shipment Progress"
        subtitle={updating ? `${updating.trackingReference} · ${updating.orderNumber}` : ''}
        maxWidth="max-w-md"
      >
        <form onSubmit={handleSaveStatus} className="space-y-4">
          <div>
            <label className="field-label" htmlFor="sh-status">New Status</label>
            <select id="sh-status" value={nextStatus} onChange={(e) => setNextStatus(e.target.value)} className="field-input">
              <option value="IN_TRANSIT">In Transit</option>
              <option value="OUT_FOR_DELIVERY">Out for Delivery</option>
              <option value="DELAYED">Delayed</option>
              <option value="DELIVERED">Delivered (Confirms Order Completion)</option>
            </select>
          </div>
          <div>
            <label className="field-label" htmlFor="sh-note">Dispatch / Delivery Note</label>
            <textarea id="sh-note" rows={3} value={note} onChange={(e) => setNote(e.target.value)} placeholder="e.g. Arrived at destination sorting center" className="field-input resize-none" />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setUpdating(null)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={saving} className="btn-primary">{saving ? 'Saving…' : 'Record Update'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
