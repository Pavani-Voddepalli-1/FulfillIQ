import { useCallback, useEffect, useState } from 'react';
import { ArrowLeftRight, Plus, CheckCircle2, XCircle, Truck, PackageCheck } from 'lucide-react';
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
import { formatDateTime, formatNumber, getTransferStatusMeta } from '../utils/formatters';

export default function TransfersPage() {
  const { hasRole } = useAuth();
  const toast = useToast();

  const [transfers, setTransfers] = useState([]);
  const [warehouses, setWarehouses] = useState([]);
  const [hubOptions, setHubOptions] = useState([]);
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState({ sourceWarehouseId: '', destinationWarehouseId: '', productId: '', quantity: 5, reason: '' });
  const [submitting, setSubmitting] = useState(false);

  const canCreate = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'INVENTORY_MANAGER', 'WAREHOUSE_MANAGER');
  const canApprove = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER');
  const canDispatch = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER');
  const canReceive = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [trRes, whRes, hubRes, prodRes] = await Promise.all([
        fulfillIqApi.getTransfers(statusFilter !== 'ALL' ? { status: statusFilter } : {}),
        fulfillIqApi.getWarehouses(),
        fulfillIqApi.getTransferHubOptions().catch(() => []),
        fulfillIqApi.getProducts(),
      ]);
      setTransfers(trRes || []);
      setWarehouses(whRes || []);
      setHubOptions(hubRes && hubRes.length > 0 ? hubRes : whRes || []);
      setProducts(prodRes || []);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [statusFilter]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const openModal = () => {
    const defaultSrc = warehouses[0] ? String(warehouses[0].id) : '';
    const altDst = hubOptions.find((h) => String(h.id) !== defaultSrc) || hubOptions[0];
    setForm({
      sourceWarehouseId: defaultSrc,
      destinationWarehouseId: altDst ? String(altDst.id) : '',
      productId: products[0] ? String(products[0].id) : '',
      quantity: 5,
      reason: 'Regional inventory rebalancing',
    });
    setModalOpen(true);
  };

  const handleCreate = async (e) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      await fulfillIqApi.createTransfer({
        sourceWarehouseId: Number(form.sourceWarehouseId),
        destinationWarehouseId: Number(form.destinationWarehouseId),
        productId: Number(form.productId),
        quantity: Number(form.quantity),
        reason: form.reason.trim(),
      });
      toast.success('Transfer requested', 'Submitted for operations approval.');
      setModalOpen(false);
      await loadData();
    } catch (err) {
      toast.error('Request failed', extractApiError(err).message);
    } finally {
      setSubmitting(false);
    }
  };

  const runAction = async (fn, successTitle, successMsg) => {
    try {
      await fn();
      toast.success(successTitle, successMsg);
      await loadData();
    } catch (err) {
      toast.error('Action failed', extractApiError(err).message);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Inter-Hub Balancing"
        title="Stock Transfers"
        description="Coordinate inventory transfers between fulfilment hubs with approval controls, in-transit tracking, and confirmed receipt."
        actions={
          canCreate && (
            <button type="button" onClick={openModal} className="btn-primary">
              <Plus className="h-4 w-4" /> Request Transfer
            </button>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadData} />}

      <div className="flex items-center justify-between gap-3 flex-wrap">
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="field-input w-auto py-1.5 text-sm"
          aria-label="Filter transfers by status"
        >
          <option value="ALL">All Transfer Statuses</option>
          <option value="REQUESTED">Pending Approval</option>
          <option value="APPROVED">Approved</option>
          <option value="DISPATCHED">In Transit</option>
          <option value="RECEIVED">Received</option>
          <option value="REJECTED">Rejected</option>
        </select>
        <p className="text-sm text-ink-secondary tabular-nums">{transfers.length} transfer(s)</p>
      </div>

      {loading ? (
        <TableSkeleton rows={4} columns={6} />
      ) : transfers.length === 0 ? (
        <EmptyState
          icon={ArrowLeftRight}
          title="No stock transfers recorded"
          description="Request a transfer to rebalance available units from well-stocked hubs to regions experiencing higher demand."
          action={
            canCreate && (
              <button type="button" onClick={openModal} className="btn-primary">
                <Plus className="h-4 w-4" /> Request First Transfer
              </button>
            )
          }
        />
      ) : (
        <div className="paper-panel overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[880px]">
            <thead>
              <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                <th className="py-3 px-5 font-semibold">Transfer No.</th>
                <th className="py-3 px-5 font-semibold">Route</th>
                <th className="py-3 px-5 font-semibold">Product</th>
                <th className="py-3 px-5 font-semibold text-right">Qty</th>
                <th className="py-3 px-5 font-semibold">Status</th>
                <th className="py-3 px-5 font-semibold text-right">Workflow</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-sand text-sm">
              {transfers.map((t) => {
                const meta = getTransferStatusMeta(t.status);
                return (
                  <tr key={t.id} className="hover:bg-cream/30 transition-colors">
                    <td className="py-3.5 px-5">
                      <p className="font-bold text-steel tabular-nums">{t.transferNumber}</p>
                      <p className="text-xs text-ink-muted">{formatDateTime(t.createdAt)}</p>
                    </td>
                    <td className="py-3.5 px-5">
                      <p className="font-semibold text-ink">
                        {t.sourceWarehouseCode} <span className="text-ink-muted mx-1">→</span> {t.destinationWarehouseCode}
                      </p>
                      <p className="text-xs text-ink-muted">{t.reason}</p>
                    </td>
                    <td className="py-3.5 px-5">
                      <p className="font-semibold text-ink">{t.productName}</p>
                      <p className="text-xs text-ink-muted">{t.productSku}</p>
                    </td>
                    <td className="py-3.5 px-5 text-right font-bold tabular-nums">{formatNumber(t.quantity)}</td>
                    <td className="py-3.5 px-5"><StatusBadge tone={meta.tone}>{meta.label}</StatusBadge></td>
                    <td className="py-3.5 px-5 text-right">
                      <div className="inline-flex items-center gap-1.5">
                        {t.status === 'REQUESTED' && canApprove && (
                          <>
                            <button
                              type="button"
                              onClick={() => runAction(() => fulfillIqApi.approveTransfer(t.id), 'Transfer approved', `${t.transferNumber} is ready to dispatch.`)}
                              className="btn-ghost text-xs font-semibold text-botanical hover:bg-botanical-soft"
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                            </button>
                            <button
                              type="button"
                              onClick={() => runAction(() => fulfillIqApi.rejectTransfer(t.id, 'Rejected by operations'), 'Transfer rejected', `${t.transferNumber} was declined.`)}
                              className="btn-ghost text-xs font-semibold text-burgundy hover:bg-burgundy-soft"
                            >
                              <XCircle className="h-3.5 w-3.5" /> Reject
                            </button>
                          </>
                        )}
                        {t.status === 'APPROVED' && canDispatch && (
                          <button
                            type="button"
                            onClick={() => runAction(() => fulfillIqApi.dispatchTransfer(t.id), 'Transfer dispatched', `${t.transferNumber} is now in transit.`)}
                            className="btn-ghost text-xs font-semibold text-steel hover:bg-steel-soft"
                          >
                            <Truck className="h-3.5 w-3.5" /> Dispatch
                          </button>
                        )}
                        {t.status === 'DISPATCHED' && canReceive && (
                          <button
                            type="button"
                            onClick={() => runAction(() => fulfillIqApi.receiveTransfer(t.id), 'Receipt confirmed', `Stock added to ${t.destinationWarehouseCode}.`)}
                            className="btn-ghost text-xs font-semibold text-botanical hover:bg-botanical-soft"
                          >
                            <PackageCheck className="h-3.5 w-3.5" /> Confirm Receipt
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title="Request Stock Transfer"
        subtitle="Moves stock safely through approval, dispatch, and receiving stages."
      >
        <form onSubmit={handleCreate} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="field-label" htmlFor="tr-src">Source Hub</label>
              <select id="tr-src" value={form.sourceWarehouseId} onChange={(e) => setForm({ ...form, sourceWarehouseId: e.target.value })} className="field-input" required>
                {hubOptions.map((w) => <option key={w.id} value={String(w.id)}>{w.code} — {w.city}</option>)}
              </select>
            </div>
            <div>
              <label className="field-label" htmlFor="tr-dst">Destination Hub</label>
              <select id="tr-dst" value={form.destinationWarehouseId} onChange={(e) => setForm({ ...form, destinationWarehouseId: e.target.value })} className="field-input" required>
                {hubOptions.map((w) => <option key={w.id} value={String(w.id)}>{w.code} — {w.city}</option>)}
              </select>
            </div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="sm:col-span-2">
              <label className="field-label" htmlFor="tr-prod">Product</label>
              <select id="tr-prod" value={form.productId} onChange={(e) => setForm({ ...form, productId: e.target.value })} className="field-input" required>
                {products.map((p) => <option key={p.id} value={String(p.id)}>{p.sku} — {p.name}</option>)}
              </select>
            </div>
            <div>
              <label className="field-label" htmlFor="tr-qty">Quantity</label>
              <input id="tr-qty" type="number" min="1" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} className="field-input tabular-nums" required />
            </div>
          </div>
          <div>
            <label className="field-label" htmlFor="tr-reason">Operational Reason</label>
            <textarea id="tr-reason" rows={2} value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} className="field-input resize-none" />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setModalOpen(false)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={submitting} className="btn-primary">{submitting ? 'Submitting…' : 'Submit Request'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
