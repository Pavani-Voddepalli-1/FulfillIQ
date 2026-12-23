import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ClipboardList,
  PlusCircle,
  Search,
  Eye,
  Ban,
  AlertTriangle,
  RefreshCw,
  Play,
  PackageCheck,
  Truck,
  RotateCcw,
  CheckCircle2,
  XCircle,
} from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import StatusBadge from '../components/StatusBadge';
import Drawer from '../components/Drawer';
import Modal from '../components/Modal';
import OrderTimeline from '../components/OrderTimeline';
import ErrorBanner from '../components/ErrorBanner';
import EmptyState from '../components/EmptyState';
import { TableSkeleton } from '../components/Skeletons';
import {
  formatCurrency,
  formatDateTime,
  formatNumber,
  formatPaymentMethod,
  formatScore,
  getOrderStatusMeta,
  getPaymentStatusMeta,
} from '../utils/formatters';

const STATUS_OPTIONS = ['ALL', 'ALLOCATED', 'PICKING', 'PACKED', 'DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'RETURN_REQUESTED', 'RETURNED', 'CANCELLED'];

export default function OrdersPage() {
  const { user, hasRole } = useAuth();
  const toast = useToast();

  const canPlace = hasRole('CUSTOMER');
  const canFulfil = hasRole('WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR');
  const canCancelRole = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'CUSTOMER');
  const canRequestReturn = hasRole('CUSTOMER');
  const canProcessReturn = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER');

  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [emailFilter, setEmailFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [selectedOrder, setSelectedOrder] = useState(null);

  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelReason, setCancelReason] = useState('');
  const [cancelling, setCancelling] = useState(false);

  const [dispatchTarget, setDispatchTarget] = useState(null);
  const [dispatchForm, setDispatchForm] = useState({ carrier: 'BlueDart Express', trackingReference: '', note: '' });
  const [dispatching, setDispatching] = useState(false);

  const [returnTarget, setReturnTarget] = useState(null);
  const [returnReason, setReturnReason] = useState('');

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fulfillIqApi.getOrders({
        customerEmail: user?.role === 'CUSTOMER' ? '' : emailFilter.trim(),
        status: statusFilter,
      });
      setOrders(data || []);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [emailFilter, statusFilter, user?.role]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  const runTransition = async (fn, successTitle, successMsg) => {
    try {
      const updated = await fn();
      toast.success(successTitle, successMsg);
      if (selectedOrder?.id === updated.id) setSelectedOrder(updated);
      await loadOrders();
    } catch (err) {
      toast.error('Operation failed', extractApiError(err).message);
    }
  };

  const handleConfirmCancel = async (e) => {
    e.preventDefault();
    if (!cancelTarget) return;
    setCancelling(true);
    try {
      const updated = await fulfillIqApi.cancelOrder(cancelTarget.id, cancelReason.trim() || 'Cancelled by request');
      toast.success(`Order ${updated.orderNumber} cancelled`, `Reserved stock restored to ${updated.allocatedWarehouseCode}.`);
      setCancelTarget(null);
      if (selectedOrder?.id === updated.id) setSelectedOrder(updated);
      await loadOrders();
    } catch (err) {
      toast.error('Cancellation failed', extractApiError(err).message);
    } finally {
      setCancelling(false);
    }
  };

  const handleConfirmDispatch = async (e) => {
    e.preventDefault();
    if (!dispatchTarget) return;
    setDispatching(true);
    try {
      const updated = await fulfillIqApi.dispatchOrder(dispatchTarget.id, {
        carrier: dispatchForm.carrier.trim(),
        trackingReference: dispatchForm.trackingReference.trim() || undefined,
        note: dispatchForm.note.trim() || undefined,
      });
      toast.success(`Order ${updated.orderNumber} dispatched`, `Handed over to ${dispatchForm.carrier}.`);
      setDispatchTarget(null);
      setDispatchForm({ carrier: 'BlueDart Express', trackingReference: '', note: '' });
      if (selectedOrder?.id === updated.id) setSelectedOrder(updated);
      await loadOrders();
    } catch (err) {
      toast.error('Dispatch failed', extractApiError(err).message);
    } finally {
      setDispatching(false);
    }
  };

  const handleSubmitReturn = async (e) => {
    e.preventDefault();
    if (!returnTarget) return;
    try {
      const updated = await fulfillIqApi.requestReturn(returnTarget.id, returnReason.trim());
      toast.success('Return requested', 'Submitted for operations review.');
      setReturnTarget(null);
      setReturnReason('');
      if (selectedOrder?.id === updated.id) setSelectedOrder(updated);
      await loadOrders();
    } catch (err) {
      toast.error('Return request failed', extractApiError(err).message);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow={user?.role === 'CUSTOMER' ? 'Personal History' : 'Fulfilment Pipeline'}
        title={user?.role === 'CUSTOMER' ? 'My Orders' : 'Order Ledger & Operations'}
        description={
          user?.role === 'CUSTOMER'
            ? 'Review your past orders, follow delivery progress, cancel eligible orders, or request a return.'
            : 'Progress orders through allocation, picking, packing, dispatch, delivery tracking, cancellation, and returns.'
        }
        actions={
          <>
            <button type="button" onClick={loadOrders} className="btn-secondary" disabled={loading}>
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
            </button>
            {canPlace && (
              <Link to="/orders/new" className="btn-primary">
                <PlusCircle className="h-4 w-4" /> Place Order
              </Link>
            )}
          </>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadOrders} />}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap items-center gap-2.5">
          {user?.role !== 'CUSTOMER' && (
            <div className="relative w-full sm:w-64">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
              <input
                type="search"
                value={emailFilter}
                onChange={(e) => setEmailFilter(e.target.value)}
                placeholder="Filter by customer email…"
                className="field-input pl-9 py-1.5 text-sm"
              />
            </div>
          )}

          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="field-input w-auto py-1.5 text-sm"
          >
            {STATUS_OPTIONS.map((st) => (
              <option key={st} value={st}>{st === 'ALL' ? 'All Statuses' : getOrderStatusMeta(st).label}</option>
            ))}
          </select>
        </div>
        <p className="text-sm text-ink-secondary tabular-nums">{orders.length} order(s)</p>
      </div>

      {loading ? (
        <TableSkeleton rows={5} columns={6} />
      ) : orders.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title="No orders found"
          description="Orders placed will appear here with full lifecycle timelines and warehouse allocation reasoning."
          action={canPlace && <Link to="/orders/new" className="btn-primary"><PlusCircle className="h-4 w-4" /> Place First Order</Link>}
        />
      ) : (
        <div className="paper-panel overflow-x-auto">
          <table className="w-full text-left border-collapse table-auto">
            <thead>
              <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                <th className="py-3 px-3 xl:px-5 font-semibold">Order No.</th>
                <th className="py-3 px-3 xl:px-4 font-semibold">Customer</th>
                <th className="py-3 px-3 xl:px-4 font-semibold">Hub</th>
                <th className="py-3 px-3 xl:px-4 font-semibold text-right">Total</th>
                <th className="py-3 px-3 xl:px-4 font-semibold">Status</th>
                <th className="py-3 px-3 xl:px-5 font-semibold text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-sand text-xs lg:text-sm">
              {orders.map((order) => {
                const meta = getOrderStatusMeta(order.status);
                return (
                  <tr key={order.id} className="hover:bg-cream/30 transition-colors">
                    <td className="py-3 px-3 xl:px-5">
                      <p className="font-bold text-steel tabular-nums break-words">{order.orderNumber}</p>
                      <p className="text-[11px] text-ink-muted">{formatDateTime(order.createdAt)}</p>
                    </td>
                    <td className="py-3 px-3 xl:px-4 min-w-0">
                      <p className="font-semibold text-ink">{order.customerName}</p>
                      <p className="text-[11px] text-ink-muted break-all">{order.customerEmail}</p>
                    </td>
                    <td className="py-3 px-3 xl:px-4">
                      <p className="font-semibold text-ink whitespace-nowrap">
                        {order.allocatedWarehouseCode}{order.splitFulfilment ? ' · Split' : ''}
                      </p>
                      {user?.role !== 'CUSTOMER' && order.allocationScore !== null && order.allocationScore !== undefined && (
                        <p className="text-[11px] text-ink-muted tabular-nums">Score {formatScore(order.allocationScore)}</p>
                      )}
                    </td>
                    <td className="py-3 px-3 xl:px-4 text-right whitespace-nowrap">
                      <p className="font-bold tabular-nums">{formatCurrency(order.totalAmount)}</p>
                      <p className="text-[11px] text-ink-muted">{getPaymentStatusMeta(order.paymentStatus).label}</p>
                    </td>
                    <td className="py-3 px-3 xl:px-4 whitespace-nowrap"><StatusBadge tone={meta.tone}>{meta.label}</StatusBadge></td>
                    <td className="py-3 px-3 xl:px-5 text-right whitespace-nowrap">
                      <div className="inline-flex items-center gap-1">
                        <button type="button" onClick={() => setSelectedOrder(order)} className="btn-ghost text-xs font-semibold text-steel px-2 py-1">
                          <Eye className="h-4 w-4" /> View
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Rich Order Detail Drawer with Lifecycle Timeline & Actions */}
      <Drawer
        open={Boolean(selectedOrder)}
        onClose={() => setSelectedOrder(null)}
        title={selectedOrder?.orderNumber || ''}
        subtitle={selectedOrder ? `Placed ${formatDateTime(selectedOrder.createdAt)}` : ''}
      >
        {selectedOrder && (
          <div className="space-y-6">
            <OrderTimeline status={selectedOrder.status} />

            {/* Action Bar */}
            <div className="flex flex-wrap gap-2 border-y border-sand py-3.5">
              {canFulfil && (selectedOrder.status === 'ALLOCATED' || selectedOrder.status === 'RESERVED') && (
                <button
                  type="button"
                  onClick={() => runTransition(() => fulfillIqApi.startPicking(selectedOrder.id), 'Picking started', `${selectedOrder.orderNumber} is now in picking.`)}
                  className="btn-primary text-xs py-1.5 px-3"
                >
                  <Play className="h-3.5 w-3.5" /> Start Picking
                </button>
              )}
              {canFulfil && selectedOrder.status === 'PICKING' && (
                <button
                  type="button"
                  onClick={() => runTransition(() => fulfillIqApi.packOrder(selectedOrder.id), 'Order packed', `${selectedOrder.orderNumber} is ready for carrier dispatch.`)}
                  className="btn-primary text-xs py-1.5 px-3"
                >
                  <PackageCheck className="h-3.5 w-3.5" /> Confirm Packing
                </button>
              )}
              {canFulfil && selectedOrder.status === 'PACKED' && (
                <button
                  type="button"
                  onClick={() => setDispatchTarget(selectedOrder)}
                  className="btn-primary text-xs py-1.5 px-3"
                >
                  <Truck className="h-3.5 w-3.5" /> Dispatch Shipment
                </button>
              )}
              {canCancelRole && ['ALLOCATED', 'RESERVED', 'PICKING'].includes(selectedOrder.status) && (
                <button
                  type="button"
                  onClick={() => { setCancelTarget(selectedOrder); setCancelReason(''); }}
                  className="btn-danger text-xs py-1.5 px-3"
                >
                  <Ban className="h-3.5 w-3.5" /> Cancel Order
                </button>
              )}
              {canRequestReturn && selectedOrder.status === 'DELIVERED' && (
                <button
                  type="button"
                  onClick={() => { setReturnTarget(selectedOrder); setReturnReason(''); }}
                  className="btn-secondary text-xs py-1.5 px-3"
                >
                  <RotateCcw className="h-3.5 w-3.5" /> Request Return
                </button>
              )}
              {canProcessReturn && selectedOrder.status === 'RETURN_REQUESTED' && (
                <>
                  <button
                    type="button"
                    onClick={() => runTransition(() => fulfillIqApi.processReturn(selectedOrder.id, { approve: true, note: 'Restocked' }), 'Return approved', 'Inventory restocked and refund marked processed.')}
                    className="btn-primary text-xs py-1.5 px-3"
                  >
                    <CheckCircle2 className="h-3.5 w-3.5" /> Approve Return
                  </button>
                  <button
                    type="button"
                    onClick={() => runTransition(() => fulfillIqApi.processReturn(selectedOrder.id, { approve: false, note: 'Declined' }), 'Return declined', 'Order restored to delivered status.')}
                    className="btn-secondary text-xs py-1.5 px-3"
                  >
                    <XCircle className="h-3.5 w-3.5" /> Reject Return
                  </button>
                </>
              )}
            </div>

            {selectedOrder.returnReason && (
              <div className="rounded-md border border-ochre/25 bg-ochre-soft px-4 py-3 text-xs text-ochre leading-relaxed">
                <p className="font-bold">Return Status: {selectedOrder.returnStatus} · Refund: {selectedOrder.refundStatus}</p>
                <p className="mt-0.5">Reason: {selectedOrder.returnReason}</p>
              </div>
            )}

            <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 text-sm">
              <div className="rounded-md border border-sand bg-cream/35 p-3.5">
                <dt className="section-eyebrow">Customer</dt>
                <dd className="mt-1 font-bold text-ink">{selectedOrder.customerName}</dd>
                <dd className="text-xs text-ink-secondary">{selectedOrder.customerEmail}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3.5">
                <dt className="section-eyebrow">Primary Hub</dt>
                <dd className="mt-1 font-bold text-steel">{selectedOrder.allocatedWarehouseCode}</dd>
                <dd className="text-xs text-ink-secondary">{selectedOrder.allocatedWarehouseName}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3.5 sm:col-span-2 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <dt className="section-eyebrow">Payment</dt>
                  <dd className="mt-1 font-semibold text-ink">{formatPaymentMethod(selectedOrder.paymentMethod)}</dd>
                  {selectedOrder.paymentReference && (
                    <dd className="text-xs text-ink-muted tabular-nums">Ref: {selectedOrder.paymentReference}</dd>
                  )}
                </div>
                <StatusBadge tone={getPaymentStatusMeta(selectedOrder.paymentStatus).tone}>
                  {getPaymentStatusMeta(selectedOrder.paymentStatus).label}
                </StatusBadge>
              </div>
            </dl>

            {user?.role !== 'CUSTOMER' && (
              <div className="rounded-md border border-sand bg-ivory p-4">
                <div className="flex justify-between mb-1">
                  <p className="section-eyebrow">Allocation Reasoning</p>
                  <span className="text-xs font-bold text-steel tabular-nums">Score {formatScore(selectedOrder.allocationScore)}</span>
                </div>
                <p className="text-sm text-ink-secondary leading-relaxed">{selectedOrder.allocationReasoning}</p>
              </div>
            )}

            {(selectedOrder.allocations || []).length > 0 && (
              <div>
                <h3 className="text-base font-bold text-ink mb-2">Warehouse Allocation Breakdown</h3>
                <div className="rounded border border-sand divide-y divide-sand text-xs">
                  {selectedOrder.allocations.map((a, idx) => (
                    <div key={idx} className="px-3.5 py-2.5 flex justify-between items-center bg-paper">
                      <span><strong className="text-steel">{a.warehouseCode}</strong> · {a.productSku}</span>
                      <span className="font-bold tabular-nums">{a.quantity} unit(s)</span>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <div>
              <h3 className="text-base font-bold text-ink mb-2">Order Items</h3>
              <div className="rounded border border-sand overflow-hidden">
                <div className="divide-y divide-sand bg-paper">
                  {(selectedOrder.items || []).map((item, idx) => (
                    <div key={idx} className="flex justify-between px-4 py-3 text-sm">
                      <div>
                        <p className="font-semibold text-ink">{item.productName}</p>
                        <p className="text-xs text-ink-muted tabular-nums">{item.sku} · {formatNumber(item.quantity)} × {formatCurrency(item.unitPrice)}</p>
                      </div>
                      <p className="font-bold tabular-nums">{formatCurrency(item.lineTotal)}</p>
                    </div>
                  ))}
                </div>
                <div className="border-t border-sand bg-cream/35 px-4 py-3 space-y-1 text-sm">
                  <div className="flex justify-between text-ink-secondary"><span>Subtotal</span><span className="tabular-nums">{formatCurrency(selectedOrder.itemsTotal)}</span></div>
                  <div className="flex justify-between text-ink-secondary"><span>Fulfilment Handling</span><span className="tabular-nums">{formatCurrency(selectedOrder.fulfilmentCost)}</span></div>
                  <div className="flex justify-between pt-1.5 border-t border-sand font-bold text-ink"><span>Total</span><span className="tabular-nums">{formatCurrency(selectedOrder.totalAmount)}</span></div>
                </div>
              </div>
            </div>
          </div>
        )}
      </Drawer>

      {/* Dispatch Modal */}
      <Modal open={Boolean(dispatchTarget)} onClose={() => setDispatchTarget(null)} title="Dispatch Shipment" subtitle={dispatchTarget?.orderNumber} maxWidth="max-w-md">
        <form onSubmit={handleConfirmDispatch} className="space-y-4">
          <div>
            <label className="field-label">Carrier Name</label>
            <input type="text" value={dispatchForm.carrier} onChange={(e) => setDispatchForm({ ...dispatchForm, carrier: e.target.value })} className="field-input" required />
          </div>
          <div>
            <label className="field-label">Tracking Reference (auto-generated if blank)</label>
            <input type="text" value={dispatchForm.trackingReference} onChange={(e) => setDispatchForm({ ...dispatchForm, trackingReference: e.target.value })} placeholder="TRK-..." className="field-input uppercase" />
          </div>
          <div>
            <label className="field-label">Dispatch Note</label>
            <textarea rows={2} value={dispatchForm.note} onChange={(e) => setDispatchForm({ ...dispatchForm, note: e.target.value })} className="field-input resize-none" />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setDispatchTarget(null)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={dispatching} className="btn-primary">{dispatching ? 'Dispatching…' : 'Confirm Dispatch'}</button>
          </div>
        </form>
      </Modal>

      {/* Cancel Modal */}
      <Modal open={Boolean(cancelTarget)} onClose={() => setCancelTarget(null)} title="Cancel Order & Restore Stock" subtitle={cancelTarget?.orderNumber} maxWidth="max-w-md">
        <form onSubmit={handleConfirmCancel} className="space-y-4">
          <div className="rounded-md border border-ochre/25 bg-ochre-soft p-3.5 flex items-start gap-2 text-xs text-ochre leading-relaxed">
            <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" />
            <p>This order will be marked cancelled and all reserved stock restored to the fulfilling warehouse(s).</p>
          </div>
          <div>
            <label className="field-label">Reason (optional)</label>
            <textarea rows={2} value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} className="field-input resize-none" />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setCancelTarget(null)} className="btn-secondary">Keep Order</button>
            <button type="submit" disabled={cancelling} className="btn-danger">{cancelling ? 'Cancelling…' : 'Confirm Cancellation'}</button>
          </div>
        </form>
      </Modal>

      {/* Return Modal */}
      <Modal open={Boolean(returnTarget)} onClose={() => setReturnTarget(null)} title="Request Order Return" subtitle={returnTarget?.orderNumber} maxWidth="max-w-md">
        <form onSubmit={handleSubmitReturn} className="space-y-4">
          <div>
            <label className="field-label">Reason for Return</label>
            <textarea rows={3} value={returnReason} onChange={(e) => setReturnReason(e.target.value)} className="field-input resize-none" required placeholder="Describe why you are returning this order" />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setReturnTarget(null)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-primary">Submit Return Request</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
