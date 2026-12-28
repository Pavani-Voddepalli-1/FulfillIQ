import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import {
  Plus,
  Trash2,
  CheckCircle2,
  Compass,
  ClipboardList,
  AlertCircle,
  ArrowRight,
  RotateCcw,
} from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import StatusBadge from '../components/StatusBadge';
import ErrorBanner from '../components/ErrorBanner';
import { formatCurrency, formatNumber, formatScore } from '../utils/formatters';

export default function CreateOrderPage() {
  const { user, hasRole } = useAuth();
  const isCustomer = user?.role === 'CUSTOMER';
  const canPreviewAllocation = hasRole(
    'SUPER_ADMIN',
    'OPERATIONS_MANAGER',
    'WAREHOUSE_MANAGER',
    'INVENTORY_MANAGER',
    'ANALYST'
  );
  const toast = useToast();
  const { items: cartItems, clearCart } = useCart();
  const location = useLocation();
  const prefillItems = location.state?.prefillItems;

  const [products, setProducts] = useState([]);
  const [inventory, setInventory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');

  const [customerName, setCustomerName] = useState(isCustomer ? user?.fullName || '' : '');
  const [customerEmail, setCustomerEmail] = useState(isCustomer ? user?.email || '' : '');
  const [shippingAddress, setShippingAddress] = useState('');
  const [items, setItems] = useState([{ productId: '', quantity: 1 }]);
  const [paymentMethod, setPaymentMethod] = useState('CASH_ON_DELIVERY');
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const [preview, setPreview] = useState(null);
  const [previewError, setPreviewError] = useState('');
  const [previewLoading, setPreviewLoading] = useState(false);

  const [createdOrder, setCreatedOrder] = useState(null);
  const initializedItemsRef = useRef(false);
  const prefillItemsRef = useRef(prefillItems);
  const cartItemsRef = useRef(cartItems);

  useEffect(() => {
    cartItemsRef.current = cartItems;
  }, [cartItems]);

  useEffect(() => {
    if (isCustomer && user) {
      setCustomerName((prev) => prev || user.fullName || '');
      setCustomerEmail((prev) => prev || user.email || '');
    }
  }, [isCustomer, user]);

  const loadCatalog = useCallback(async (seedItems = false) => {
    setLoading(true);
    setLoadError('');
    try {
      const prodRes = await fulfillIqApi.getProducts();
      const invRes = isCustomer ? [] : await fulfillIqApi.getInventory();
      const activeProds = (prodRes || []).filter((p) => p.active);
      setProducts(activeProds);
      setInventory(invRes || []);

      if (seedItems || !initializedItemsRef.current) {
        const prefill = prefillItemsRef.current;
        const cart = cartItemsRef.current;
        if (prefill && prefill.length > 0) {
          setItems(prefill);
        } else if (cart && cart.length > 0) {
          setItems(cart.map((c) => ({ productId: String(c.productId), quantity: c.quantity })));
        } else if (activeProds.length > 0) {
          setItems([{ productId: String(activeProds[0].id), quantity: 1 }]);
        }
        initializedItemsRef.current = true;
      }
    } catch (err) {
      setLoadError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [isCustomer]);

  useEffect(() => {
    loadCatalog(false);
  }, [loadCatalog]);

  const productMap = useMemo(() => {
    const map = {};
    for (const p of products) map[String(p.id)] = p;
    return map;
  }, [products]);

  const estimatedItemsTotal = useMemo(() => {
    return items.reduce((sum, line) => {
      const prod = productMap[String(line.productId)];
      const qty = Math.max(0, Number(line.quantity) || 0);
      return sum + (prod ? Number(prod.unitPrice) * qty : 0);
    }, 0);
  }, [items, productMap]);

  const stockNoteForProduct = (productId) => {
    const records = inventory.filter((i) => String(i.productId) === String(productId));
    if (records.length === 0) return 'No warehouse stock recorded';
    return records.map((r) => `${r.warehouseCode}: ${r.quantityAvailable}`).join(' · ');
  };

  const updateItem = (idx, field, value) => {
    setItems((prev) => prev.map((it, i) => (i === idx ? { ...it, [field]: value } : it)));
    setPreview(null);
    setPreviewError('');
  };

  const addItem = () => {
    setItems((prev) => [
      ...prev,
      { productId: products[0] ? String(products[0].id) : '', quantity: 1 },
    ]);
    setPreview(null);
  };

  const removeItem = (idx) => {
    setItems((prev) => (prev.length === 1 ? prev : prev.filter((_, i) => i !== idx)));
    setPreview(null);
  };

  const handleRunPreview = async () => {
    const validItems = items
      .filter((i) => i.productId && Number(i.quantity) >= 1)
      .map((i) => ({ productId: Number(i.productId), quantity: Number(i.quantity) }));
    if (validItems.length === 0) {
      setPreviewError('Add at least one valid product and quantity to preview allocation.');
      return;
    }
    setPreviewLoading(true);
    setPreviewError('');
    setPreview(null);
    try {
      const data = await fulfillIqApi.previewAllocation(validItems);
      setPreview(data);
    } catch (err) {
      setPreviewError(extractApiError(err).message);
    } finally {
      setPreviewLoading(false);
    }
  };

  const validate = () => {
    const errs = {};
    let firstFieldId = null;
    if (!customerName.trim()) {
      errs.customerName = 'Customer name is required.';
      firstFieldId = firstFieldId || 'ord-name';
    }
    if (!customerEmail.trim()) {
      errs.customerEmail = 'Customer email is required.';
      firstFieldId = firstFieldId || 'ord-email';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(customerEmail.trim())) {
      errs.customerEmail = 'Enter a valid email address.';
      firstFieldId = firstFieldId || 'ord-email';
    }
    if (!shippingAddress.trim()) {
      errs.shippingAddress = 'Shipping address is required.';
      firstFieldId = firstFieldId || 'ord-addr';
    }
    const validItems = items.filter((i) => i.productId && Number(i.quantity) >= 1);
    if (validItems.length === 0) {
      errs.items = 'Include at least one product with quantity ≥ 1.';
      firstFieldId = firstFieldId || 'ord-prod-0';
    }
    setFieldErrors(errs);
    return { valid: Object.keys(errs).length === 0, errors: errs, firstFieldId };
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSubmitError('');
    const result = validate();
    if (!result.valid) {
      const summary = Object.values(result.errors).join(' ');
      setSubmitError(summary);
      toast.error('Please complete required order details', summary);
      if (result.firstFieldId) {
        const el = document.getElementById(result.firstFieldId);
        if (el) {
          el.scrollIntoView({ behavior: 'smooth', block: 'center' });
          el.focus({ preventScroll: true });
        }
      }
      return;
    }

    const payload = {
      customerName: customerName.trim(),
      customerEmail: customerEmail.trim(),
      shippingAddress: shippingAddress.trim(),
      paymentMethod,
      items: items
        .filter((i) => i.productId && Number(i.quantity) >= 1)
        .map((i) => ({ productId: Number(i.productId), quantity: Number(i.quantity) })),
    };

    setSubmitting(true);
    try {
      const order = await fulfillIqApi.placeOrder(payload);
      setCreatedOrder(order);
      clearCart();
      toast.success(
        `Order ${order.orderNumber} allocated`,
        `Assigned to ${order.allocatedWarehouseCode} and inventory reserved.`
      );
      // Refresh catalog stock snapshot so subsequent orders see updated levels
      loadCatalog(false);
    } catch (err) {
      const parsed = extractApiError(err);
      if (parsed.fieldErrors) setFieldErrors(parsed.fieldErrors);
      setSubmitError(parsed.message);
      toast.error('Order could not be placed', parsed.message);
    } finally {
      setSubmitting(false);
    }
  };

  const resetForNewOrder = () => {
    setCreatedOrder(null);
    setCustomerName(isCustomer ? user?.fullName || '' : '');
    setCustomerEmail(isCustomer ? user?.email || '' : '');
    setShippingAddress('');
    setPreview(null);
    setPreviewError('');
    setSubmitError('');
    setFieldErrors({});
    setItems(products[0] ? [{ productId: String(products[0].id), quantity: 1 }] : [{ productId: '', quantity: 1 }]);
  };

  if (createdOrder) {
    return (
      <div className="space-y-6 max-w-3xl mx-auto animate-fade-up">
        <PageHeader
          eyebrow="Order Confirmation"
          title={`Order ${createdOrder.orderNumber}`}
          description="Your order has been saved, inventory has been locked and reserved atomically, and the optimal warehouse has been assigned."
        />

        <div className="paper-panel border-t-4 border-t-botanical p-6 sm:p-8 space-y-6">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between border-b border-sand pb-5">
            <div className="flex items-center gap-3">
              <div className="flex h-11 w-11 items-center justify-center rounded-full bg-botanical-soft border border-botanical/20 text-botanical">
                <CheckCircle2 className="h-5 w-5" />
              </div>
              <div>
                <p className="text-lg font-bold text-ink">Warehouse Allocated &amp; Stock Reserved</p>
                <p className="text-sm text-ink-secondary">
                  {createdOrder.allocatedWarehouseName} ({createdOrder.allocatedWarehouseCode})
                </p>
              </div>
            </div>
            <StatusBadge tone="info">{createdOrder.status}</StatusBadge>
          </div>

          <dl className="grid grid-cols-1 gap-4 sm:grid-cols-3 text-sm">
            <div>
              <dt className="section-eyebrow">Customer</dt>
              <dd className="mt-1 font-semibold text-ink">{createdOrder.customerName}</dd>
              <dd className="text-xs text-ink-muted">{createdOrder.customerEmail}</dd>
            </div>
            <div>
              <dt className="section-eyebrow">Shipping Destination</dt>
              <dd className="mt-1 text-ink-secondary leading-snug">{createdOrder.shippingAddress}</dd>
            </div>
            <div className="sm:text-right">
              <dt className="section-eyebrow">Payment Status</dt>
              <dd className="mt-1">
                <StatusBadge tone="warning" dot={false}>
                  {(createdOrder.paymentStatus || 'COD_PENDING').replace('_', ' ')}
                </StatusBadge>
              </dd>
              {!isCustomer && createdOrder.allocationScore !== null && createdOrder.allocationScore !== undefined && (
                <dd className="mt-1 text-xs font-semibold text-steel tabular-nums">
                  Score {formatScore(createdOrder.allocationScore)}
                </dd>
              )}
            </div>
          </dl>

          <div className="rounded-md border border-sand bg-ivory p-4">
            <p className="section-eyebrow mb-1">Allocation Reasoning</p>
            <p className="text-sm leading-relaxed text-ink-secondary">
              {createdOrder.allocationReasoning}
            </p>
          </div>

          <div className="rounded-md border border-sand overflow-hidden">
            <table className="w-full text-left border-collapse text-sm">
              <thead className="bg-cream/50 border-b border-sand text-[11px] uppercase tracking-[0.08em] text-ink-secondary">
                <tr>
                  <th className="py-2.5 px-4 font-semibold">Product</th>
                  <th className="py-2.5 px-4 font-semibold text-right">Qty</th>
                  <th className="py-2.5 px-4 font-semibold text-right">Unit Price</th>
                  <th className="py-2.5 px-4 font-semibold text-right">Line Total</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-sand">
                {(createdOrder.items || []).map((item, idx) => (
                  <tr key={idx}>
                    <td className="py-3 px-4">
                      <p className="font-semibold text-ink">{item.productName}</p>
                      <p className="text-xs text-ink-muted">{item.sku}</p>
                    </td>
                    <td className="py-3 px-4 text-right tabular-nums">{formatNumber(item.quantity)}</td>
                    <td className="py-3 px-4 text-right tabular-nums text-ink-secondary">
                      {formatCurrency(item.unitPrice)}
                    </td>
                    <td className="py-3 px-4 text-right font-semibold tabular-nums">
                      {formatCurrency(item.lineTotal)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            <div className="border-t border-sand bg-cream/30 px-4 py-3 space-y-1 text-sm">
              <div className="flex justify-between text-ink-secondary">
                <span>Items Subtotal</span>
                <span className="tabular-nums">{formatCurrency(createdOrder.itemsTotal)}</span>
              </div>
              <div className="flex justify-between text-ink-secondary">
                <span>Fulfilment Handling ({createdOrder.allocatedWarehouseCode})</span>
                <span className="tabular-nums">{formatCurrency(createdOrder.fulfilmentCost)}</span>
              </div>
              <div className="flex justify-between pt-2 border-t border-sand text-base font-bold text-ink">
                <span>Total Amount</span>
                <span className="tabular-nums">{formatCurrency(createdOrder.totalAmount)}</span>
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-end gap-3 pt-2">
            <button type="button" onClick={resetForNewOrder} className="btn-secondary">
              <RotateCcw className="h-4 w-4" /> Place Another Order
            </button>
            <Link to="/orders" className="btn-primary">
              <ClipboardList className="h-4 w-4" /> {isCustomer ? 'View My Orders' : 'View Order Ledger'}
            </Link>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Order Desk"
        title="Place Customer Order"
        description="Submit an order to automatically assign the best fulfilment hub (or split across hubs if needed) and reserve stock immediately."
      />

      {loadError && <ErrorBanner message={loadError} onRetry={() => loadCatalog(false)} />}

      {submitError && (
        <div
          role="alert"
          className="paper-panel border-l-4 border-l-burgundy bg-burgundy-soft/50 p-4 flex items-start gap-3"
        >
          <AlertCircle className="h-5 w-5 text-burgundy shrink-0 mt-0.5" />
          <div>
            <p className="font-bold text-burgundy text-sm">Order could not be placed</p>
            <p className="text-sm text-ink-secondary mt-0.5 leading-relaxed">{submitError}</p>
          </div>
        </div>
      )}

      <form onSubmit={handleSubmit} className="grid grid-cols-1 gap-6 xl:grid-cols-12" noValidate>
        {/* Left: Customer & Items */}
        <div className="xl:col-span-7 space-y-6">
          <div className="paper-panel p-6 space-y-4">
            <div className="border-b border-sand pb-3">
              <p className="section-eyebrow mb-0.5">Step 1</p>
              <h2 className="text-xl font-bold text-ink">Customer &amp; Delivery Details</h2>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label htmlFor="ord-name" className="field-label">Customer Name</label>
                <input
                  id="ord-name"
                  type="text"
                  value={customerName}
                  onChange={(e) => {
                    setCustomerName(e.target.value);
                    if (fieldErrors.customerName) setFieldErrors((prev) => ({ ...prev, customerName: '' }));
                  }}
                  placeholder="Priya Nair"
                  className="field-input"
                />
                {fieldErrors.customerName && <p className="field-error">{fieldErrors.customerName}</p>}
              </div>
              <div>
                <label htmlFor="ord-email" className="field-label">Email Address</label>
                <input
                  id="ord-email"
                  type="email"
                  value={customerEmail}
                  onChange={(e) => {
                    setCustomerEmail(e.target.value);
                    if (fieldErrors.customerEmail) setFieldErrors((prev) => ({ ...prev, customerEmail: '' }));
                  }}
                  placeholder="priya@example.com"
                  className="field-input"
                />
                {fieldErrors.customerEmail && <p className="field-error">{fieldErrors.customerEmail}</p>}
              </div>
            </div>

            <div>
              <label htmlFor="ord-addr" className="field-label">Shipping Address</label>
              <textarea
                id="ord-addr"
                rows={2}
                value={shippingAddress}
                onChange={(e) => {
                  setShippingAddress(e.target.value);
                  if (fieldErrors.shippingAddress) setFieldErrors((prev) => ({ ...prev, shippingAddress: '' }));
                }}
                placeholder="44 Bandra West, Mumbai, Maharashtra 400050"
                className="field-input resize-none"
              />
              {fieldErrors.shippingAddress && <p className="field-error">{fieldErrors.shippingAddress}</p>}
            </div>
          </div>

          <div className="paper-panel p-6 space-y-4">
            <div className="border-b border-sand pb-3 flex items-end justify-between">
              <div>
                <p className="section-eyebrow mb-0.5">Step 2</p>
                <h2 className="text-xl font-bold text-ink">Order Line Items</h2>
              </div>
              <button type="button" onClick={addItem} className="btn-ghost text-xs font-semibold text-steel">
                <Plus className="h-3.5 w-3.5" /> Add Line
              </button>
            </div>

            {fieldErrors.items && <p className="field-error">{fieldErrors.items}</p>}

            {loading ? (
              <div className="space-y-3">
                <div className="skeleton-bar h-14 w-full" />
              </div>
            ) : (
              <div className="space-y-3">
                {items.map((line, idx) => {
                  const prod = productMap[String(line.productId)];
                  const lineTotal = prod ? Number(prod.unitPrice) * (Number(line.quantity) || 0) : 0;
                  return (
                    <div
                      key={idx}
                      className="rounded-md border border-sand bg-cream/30 p-4 space-y-2 transition-colors hover:border-divider"
                    >
                      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
                        <div className="flex-1 min-w-0">
                          <label htmlFor={`ord-prod-${idx}`} className="field-label">Product</label>
                          <select
                            id={`ord-prod-${idx}`}
                            value={line.productId}
                            onChange={(e) => updateItem(idx, 'productId', e.target.value)}
                            className="field-input py-1.5 text-sm"
                          >
                            <option value="">Select product…</option>
                            {products.map((p) => (
                              <option key={p.id} value={String(p.id)}>
                                {p.sku} — {p.name} ({formatCurrency(p.unitPrice)})
                              </option>
                            ))}
                          </select>
                        </div>
                        <div className="w-full sm:w-24 shrink-0">
                          <label htmlFor={`ord-qty-${idx}`} className="field-label">Qty</label>
                          <input
                            id={`ord-qty-${idx}`}
                            type="number"
                            min="1"
                            step="1"
                            value={line.quantity}
                            onChange={(e) => updateItem(idx, 'quantity', e.target.value)}
                            className="field-input py-1.5 text-sm tabular-nums"
                          />
                        </div>
                        <div className="flex items-center justify-between sm:block sm:w-28 sm:text-right shrink-0 pb-1">
                          <span className="text-xs text-ink-muted sm:hidden">Line Total</span>
                          <span className="font-bold text-ink tabular-nums">
                            {formatCurrency(lineTotal)}
                          </span>
                        </div>
                        {items.length > 1 && (
                          <button
                            type="button"
                            onClick={() => removeItem(idx)}
                            className="rounded-md p-2 text-ink-muted hover:bg-burgundy-soft hover:text-burgundy transition-colors self-end"
                            aria-label="Remove order line"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        )}
                      </div>
                      {!isCustomer && line.productId && (
                        <p className="text-[11px] text-ink-muted">
                          Available by hub: {stockNoteForProduct(line.productId)}
                        </p>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>

        {/* Right: Summary & Live Preview */}
        <div className="xl:col-span-5 space-y-5">
          <div className="paper-panel p-6 sticky top-[88px] space-y-5">
            <div className="border-b border-sand pb-3">
              <p className="section-eyebrow mb-0.5">Summary &amp; Allocation</p>
              <h2 className="text-xl font-bold text-ink">Order Total Estimate</h2>
            </div>

            <dl className="space-y-2.5 text-sm">
              <div className="flex justify-between text-ink-secondary">
                <dt>Estimated Merchandise Subtotal</dt>
                <dd className="font-semibold text-ink tabular-nums">
                  {formatCurrency(estimatedItemsTotal)}
                </dd>
              </div>
              <div className="flex justify-between text-ink-secondary">
                <dt>Fulfilment Handling Fee</dt>
                <dd className="text-ink-muted text-xs">
                  {preview
                    ? formatCurrency(
                        preview.candidates.find((c) => c.warehouseCode === preview.selectedWarehouseCode)
                          ?.fulfilmentCost || 0
                      )
                    : 'Determined upon allocation'}
                </dd>
              </div>
            </dl>

            {canPreviewAllocation && (
              <>
                <button
                  type="button"
                  onClick={handleRunPreview}
                  disabled={previewLoading || products.length === 0}
                  className="btn-secondary w-full"
                >
                  <Compass className={`h-4 w-4 ${previewLoading ? 'animate-spin' : ''}`} />
                  {previewLoading ? 'Checking Warehouses…' : 'Preview Warehouse Assignment'}
                </button>

                {previewError && (
                  <div className="rounded-md border border-burgundy/25 bg-burgundy-soft p-3 text-xs text-burgundy leading-relaxed">
                    {previewError}
                  </div>
                )}

                {preview && (
                  <div className="rounded-md border border-steel/20 bg-steel-soft/55 p-4 space-y-2 animate-fade-in">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-[11px] uppercase tracking-[0.09em] font-semibold text-steel">
                        Will Fulfil From
                      </span>
                      <span className="text-xs font-bold text-steel tabular-nums">
                        Score {formatScore(preview.selectedScore)}
                      </span>
                    </div>
                    <p className="text-base font-bold text-ink">
                      {preview.selectedWarehouseName} ({preview.selectedWarehouseCode})
                    </p>
                    <p className="text-xs text-ink-secondary leading-relaxed">{preview.reasoning}</p>
                  </div>
                )}
              </>
            )}

            <div className="pt-3 border-t border-sand space-y-3">
              <div>
                <p className="field-label">Payment Method</p>
                <div className="space-y-2">
                  <label className="flex items-start gap-2.5 rounded-md border border-sand bg-cream/35 p-3 text-xs cursor-pointer hover:border-divider">
                    <input
                      type="radio"
                      name="paymentMethod"
                      value="CASH_ON_DELIVERY"
                      checked={paymentMethod === 'CASH_ON_DELIVERY'}
                      onChange={(e) => setPaymentMethod(e.target.value)}
                      className="mt-0.5"
                    />
                    <span>
                      <strong className="text-ink block">Cash on Delivery</strong>
                      <span className="text-ink-muted">Pay when your order arrives. Recorded as payment due on delivery.</span>
                    </span>
                  </label>
                  <label className="flex items-start gap-2.5 rounded-md border border-sand bg-cream/35 p-3 text-xs cursor-pointer hover:border-divider">
                    <input
                      type="radio"
                      name="paymentMethod"
                      value="ONLINE_PENDING"
                      checked={paymentMethod === 'ONLINE_PENDING'}
                      onChange={(e) => setPaymentMethod(e.target.value)}
                      className="mt-0.5"
                    />
                    <span>
                      <strong className="text-ink block">Online Payment (Pending Setup)</strong>
                      <span className="text-ink-muted">No charge is taken now. Order remains marked payment pending until confirmed.</span>
                    </span>
                  </label>
                </div>
              </div>

              {submitError && (
                <div
                  role="alert"
                  className="rounded-md border border-burgundy/30 bg-burgundy-soft/70 p-3 text-xs text-burgundy leading-relaxed flex items-start gap-2"
                >
                  <AlertCircle className="h-4 w-4 shrink-0 mt-0.5" />
                  <span>{submitError}</span>
                </div>
              )}

              <button
                type="submit"
                disabled={submitting || loading || products.length === 0}
                className="btn-primary w-full py-2.5 text-[15px]"
              >
                {submitting ? 'Allocating & Reserving Stock…' : 'Place Order & Reserve Stock'}
                {!submitting && <ArrowRight className="h-4 w-4" />}
              </button>
              {!submitting && loading && (
                <p className="text-[11px] text-ink-muted text-center">Loading product catalogue…</p>
              )}
              {!submitting && !loading && products.length === 0 && (
                <p className="text-[11px] text-burgundy text-center">
                  No active products loaded. Refresh the catalogue to place an order.
                </p>
              )}
              <p className="text-[11px] text-ink-muted leading-relaxed text-center">
                Orders reserve available stock immediately with built-in protection against overselling.
              </p>
            </div>
          </div>
        </div>
      </form>
    </div>
  );
}
