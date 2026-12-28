import { useCallback, useEffect, useMemo, useState } from 'react';
import { Plus, Pencil, Search, Package, Boxes, SlidersHorizontal, History } from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import ProductImage from '../components/ProductImage';
import StatusBadge from '../components/StatusBadge';
import Modal from '../components/Modal';
import ErrorBanner from '../components/ErrorBanner';
import EmptyState from '../components/EmptyState';
import { TableSkeleton } from '../components/Skeletons';
import { formatCurrency, formatDateTime, formatNumber, getStockState } from '../utils/formatters';

const EMPTY_PRODUCT = {
  sku: '', name: '', description: '', unitPrice: '', category: 'Peripherals',
  reorderPoint: 10, safetyStock: 5, leadTimeDays: 5, active: true,
};

export default function InventoryPage() {
  const { hasRole } = useAuth();
  const toast = useToast();
  const canManageProducts = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'INVENTORY_MANAGER');
  const canAdjustStock = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER');

  const [tab, setTab] = useState('inventory'); // inventory | products | movements
  const [warehouses, setWarehouses] = useState([]);
  const [products, setProducts] = useState([]);
  const [inventory, setInventory] = useState([]);
  const [movements, setMovements] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [search, setSearch] = useState('');
  const [warehouseFilter, setWarehouseFilter] = useState('ALL');
  const [stockFilter, setStockFilter] = useState('ALL');

  const [productModalOpen, setProductModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [productForm, setProductForm] = useState(EMPTY_PRODUCT);
  const [savingProduct, setSavingProduct] = useState(false);

  const [adjustModalOpen, setAdjustModalOpen] = useState(false);
  const [adjustForm, setAdjustForm] = useState({
    warehouseId: '', productId: '', movementType: 'RECEIPT', quantityDelta: 5, reason: '', batchNumber: '', expiryDate: '',
  });
  const [savingAdjust, setSavingAdjust] = useState(false);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const promises = [
        fulfillIqApi.getWarehouses(),
        fulfillIqApi.getProducts(),
        fulfillIqApi.getInventory(),
      ];
      if (!hasRole('FULFILMENT_OPERATOR')) {
        promises.push(fulfillIqApi.getInventoryMovements());
      }
      const [whRes, prodRes, invRes, movRes] = await Promise.all(promises);
      setWarehouses(whRes || []);
      setProducts(prodRes || []);
      setInventory(invRes || []);
      setMovements(movRes || []);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [hasRole]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const filteredInventory = useMemo(() => {
    const term = search.trim().toLowerCase();
    return inventory.filter((item) => {
      if (warehouseFilter !== 'ALL' && String(item.warehouseId) !== warehouseFilter) return false;
      const state = getStockState(item.quantityAvailable);
      if (stockFilter === 'LOW' && state.key !== 'low') return false;
      if (stockFilter === 'OUT' && state.key !== 'out') return false;
      if (stockFilter === 'HEALTHY' && state.key !== 'healthy') return false;
      if (!term) return true;
      return (
        item.productName.toLowerCase().includes(term) ||
        item.productSku.toLowerCase().includes(term) ||
        item.warehouseCode.toLowerCase().includes(term)
      );
    });
  }, [inventory, search, warehouseFilter, stockFilter]);

  const filteredProducts = useMemo(() => {
    const term = search.trim().toLowerCase();
    if (!term) return products;
    return products.filter(
      (p) =>
        p.sku.toLowerCase().includes(term) ||
        p.name.toLowerCase().includes(term) ||
        (p.category || '').toLowerCase().includes(term)
    );
  }, [products, search]);

  const openAdjust = (item = null) => {
    setAdjustForm({
      warehouseId: item ? String(item.warehouseId) : warehouses[0] ? String(warehouses[0].id) : '',
      productId: item ? String(item.productId) : products[0] ? String(products[0].id) : '',
      movementType: 'RECEIPT',
      quantityDelta: 5,
      reason: 'Scheduled stock receipt',
      batchNumber: item?.batchNumber || '',
      expiryDate: item?.expiryDate || '',
    });
    setAdjustModalOpen(true);
  };

  const handleSaveAdjust = async (e) => {
    e.preventDefault();
    setSavingAdjust(true);
    try {
      await fulfillIqApi.adjustInventory({
        warehouseId: Number(adjustForm.warehouseId),
        productId: Number(adjustForm.productId),
        movementType: adjustForm.movementType,
        quantityDelta: Number(adjustForm.quantityDelta),
        reason: adjustForm.reason.trim(),
        batchNumber: adjustForm.batchNumber.trim() || null,
        expiryDate: adjustForm.expiryDate || null,
      });
      toast.success('Inventory adjusted', 'Movement recorded in the immutable ledger.');
      setAdjustModalOpen(false);
      await loadAll();
    } catch (err) {
      toast.error('Adjustment failed', extractApiError(err).message);
    } finally {
      setSavingAdjust(false);
    }
  };

  const openEditProduct = (p) => {
    setEditingProduct(p);
    setProductForm({
      sku: p.sku, name: p.name, description: p.description || '', unitPrice: String(p.unitPrice),
      category: p.category || 'General', reorderPoint: p.reorderPoint || 10,
      safetyStock: p.safetyStock || 5, leadTimeDays: p.leadTimeDays || 5, active: p.active,
    });
    setProductModalOpen(true);
  };

  const handleSaveProduct = async (e) => {
    e.preventDefault();
    setSavingProduct(true);
    try {
      const payload = {
        sku: productForm.sku.trim().toUpperCase(),
        name: productForm.name.trim(),
        description: productForm.description.trim() || null,
        unitPrice: Number(productForm.unitPrice),
        category: productForm.category.trim() || 'General',
        reorderPoint: Number(productForm.reorderPoint),
        safetyStock: Number(productForm.safetyStock),
        leadTimeDays: Number(productForm.leadTimeDays),
        active: Boolean(productForm.active),
      };
      if (editingProduct) {
        await fulfillIqApi.updateProduct(editingProduct.id, payload);
        toast.success('Product updated', `${payload.sku} saved.`);
      } else {
        await fulfillIqApi.createProduct(payload);
        toast.success('Product created', `${payload.sku} added.`);
      }
      setProductModalOpen(false);
      await loadAll();
    } catch (err) {
      toast.error('Save failed', extractApiError(err).message);
    } finally {
      setSavingProduct(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Catalogue & Stock Control"
        title="Products & Inventory"
        description="Monitor available, reserved, damaged, and incoming inventory across warehouses, adjust counts with auditable reasons, and inspect movement history."
        actions={
          <>
            {canAdjustStock && (
              <button type="button" onClick={() => openAdjust()} className="btn-secondary">
                <SlidersHorizontal className="h-4 w-4" /> Adjust Stock
              </button>
            )}
            {canManageProducts && (
              <button type="button" onClick={() => { setEditingProduct(null); setProductForm(EMPTY_PRODUCT); setProductModalOpen(true); }} className="btn-primary">
                <Plus className="h-4 w-4" /> Add Product
              </button>
            )}
          </>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadAll} />}

      <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between border-b border-sand pb-4">
        <div className="inline-flex flex-wrap rounded-md border border-divider bg-cream/60 p-1 self-start gap-1">
          <button type="button" onClick={() => setTab('inventory')} className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-sm font-semibold ${tab === 'inventory' ? 'bg-paper text-steel border border-sand shadow-sm' : 'text-ink-secondary'}`}>
            <Boxes className="h-4 w-4" /> Stock Ledger ({inventory.length})
          </button>
          <button type="button" onClick={() => setTab('products')} className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-sm font-semibold ${tab === 'products' ? 'bg-paper text-steel border border-sand shadow-sm' : 'text-ink-secondary'}`}>
            <Package className="h-4 w-4" /> Catalogue ({products.length})
          </button>
          {!hasRole('FULFILMENT_OPERATOR') && (
            <button type="button" onClick={() => setTab('movements')} className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-sm font-semibold ${tab === 'movements' ? 'bg-paper text-steel border border-sand shadow-sm' : 'text-ink-secondary'}`}>
              <History className="h-4 w-4" /> Movement History ({movements.length})
            </button>
          )}
        </div>

        {tab !== 'movements' && (
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative w-full sm:w-56">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
              <input type="search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search…" className="field-input pl-9 py-1.5 text-sm" />
            </div>
            {tab === 'inventory' && (
              <>
                <select value={warehouseFilter} onChange={(e) => setWarehouseFilter(e.target.value)} className="field-input w-auto py-1.5 text-sm">
                  <option value="ALL">All Hubs</option>
                  {warehouses.map((w) => <option key={w.id} value={String(w.id)}>{w.code}</option>)}
                </select>
                <select value={stockFilter} onChange={(e) => setStockFilter(e.target.value)} className="field-input w-auto py-1.5 text-sm">
                  <option value="ALL">All Levels</option>
                  <option value="HEALTHY">In Stock</option>
                  <option value="LOW">Low Stock</option>
                  <option value="OUT">Out of Stock</option>
                </select>
              </>
            )}
          </div>
        )}
      </div>

      {loading ? (
        <TableSkeleton rows={6} columns={6} />
      ) : tab === 'inventory' ? (
        <div className="paper-panel overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[900px]">
            <thead>
              <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                <th className="py-3 px-5 font-semibold">Product</th>
                <th className="py-3 px-4 font-semibold">Hub</th>
                <th className="py-3 px-4 font-semibold text-right">Available</th>
                <th className="py-3 px-4 font-semibold text-right">Reserved</th>
                <th className="py-3 px-4 font-semibold text-right">Incoming</th>
                <th className="py-3 px-4 font-semibold text-right">Damaged</th>
                <th className="py-3 px-4 font-semibold">Health</th>
                {canAdjustStock && <th className="py-3 px-5 font-semibold text-right">Action</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-sand text-sm">
              {filteredInventory.map((item) => {
                const state = getStockState(item.quantityAvailable);
                return (
                  <tr key={item.id} className="hover:bg-cream/30">
                    <td className="py-3 px-5">
                      <p className="font-semibold text-ink">{item.productName}</p>
                      <p className="text-xs text-ink-muted">{item.productSku}{item.batchNumber ? ` · Batch ${item.batchNumber}` : ''}</p>
                    </td>
                    <td className="py-3 px-4 font-semibold text-steel">{item.warehouseCode}</td>
                    <td className="py-3 px-4 text-right font-bold tabular-nums">{formatNumber(item.quantityAvailable)}</td>
                    <td className="py-3 px-4 text-right tabular-nums text-ink-secondary">{formatNumber(item.quantityReserved)}</td>
                    <td className="py-3 px-4 text-right tabular-nums text-teal">{formatNumber(item.quantityIncoming)}</td>
                    <td className="py-3 px-4 text-right tabular-nums text-burgundy">{formatNumber(item.quantityDamaged)}</td>
                    <td className="py-3 px-4"><StatusBadge tone={state.tone}>{state.label}</StatusBadge></td>
                    {canAdjustStock && (
                      <td className="py-3 px-5 text-right">
                        <button type="button" onClick={() => openAdjust(item)} className="btn-ghost text-xs font-semibold text-steel">
                          <SlidersHorizontal className="h-3.5 w-3.5" /> Adjust
                        </button>
                      </td>
                    )}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : tab === 'products' ? (
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {filteredProducts.map((p) => (
            <article key={p.id} className="paper-panel overflow-hidden flex flex-col">
              <div className="aspect-[16/10] bg-ivory border-b border-sand overflow-hidden">
                <ProductImage src={p.imageUrl} alt={p.name} className="h-full w-full object-cover" />
              </div>
              <div className="p-5 flex-1 flex flex-col justify-between space-y-3">
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] uppercase tracking-[0.08em] text-ink-muted font-semibold">{p.category}</span>
                    <StatusBadge tone={p.active ? 'success' : 'neutral'}>{p.active ? 'Active' : 'Inactive'}</StatusBadge>
                  </div>
                  <h3 className="text-lg font-bold text-ink mt-1">{p.name}</h3>
                  <p className="text-xs font-semibold text-steel">{p.sku}</p>
                  {p.description && <p className="mt-1.5 text-xs text-ink-secondary leading-relaxed">{p.description}</p>}
                </div>
                <div className="border-t border-sand pt-3 flex items-center justify-between">
                  <div>
                    <p className="text-lg font-bold text-ink tabular-nums">{formatCurrency(p.unitPrice)}</p>
                    <p className="text-[11px] text-ink-muted">Reorder at {p.reorderPoint} · Safety {p.safetyStock}</p>
                  </div>
                  {canManageProducts && (
                    <button type="button" onClick={() => openEditProduct(p)} className="btn-secondary text-xs py-1.5 px-3">
                      <Pencil className="h-3.5 w-3.5" /> Edit
                    </button>
                  )}
                </div>
              </div>
            </article>
          ))}
        </div>
      ) : movements.length === 0 ? (
        <EmptyState icon={History} title="No inventory movements recorded yet" description="Stock receipts, adjustments, reservations, transfers, and dispatches are logged here automatically." />
      ) : (
        <div className="paper-panel overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[860px]">
            <thead>
              <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                <th className="py-3 px-5 font-semibold">Time</th>
                <th className="py-3 px-4 font-semibold">Type</th>
                <th className="py-3 px-4 font-semibold">Hub / SKU</th>
                <th className="py-3 px-4 font-semibold text-right">Change</th>
                <th className="py-3 px-4 font-semibold">Before → After</th>
                <th className="py-3 px-5 font-semibold">Reason &amp; Actor</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-sand text-sm">
              {movements.map((m) => (
                <tr key={m.id} className="hover:bg-cream/30">
                  <td className="py-3 px-5 text-xs text-ink-muted whitespace-nowrap">{formatDateTime(m.createdAt)}</td>
                  <td className="py-3 px-4"><StatusBadge tone="info" dot={false}>{m.movementType}</StatusBadge></td>
                  <td className="py-3 px-4 text-xs"><span className="font-bold text-steel">{m.warehouseCode}</span> · {m.productSku}</td>
                  <td className={`py-3 px-4 text-right font-bold tabular-nums ${m.quantityChange >= 0 ? 'text-botanical' : 'text-burgundy'}`}>
                    {m.quantityChange >= 0 ? `+${m.quantityChange}` : m.quantityChange}
                  </td>
                  <td className="py-3 px-4 text-xs tabular-nums text-ink-secondary">{m.availableBefore} → <strong>{m.availableAfter}</strong></td>
                  <td className="py-3 px-5 text-xs text-ink-secondary">
                    <p>{m.reason}</p>
                    <p className="text-[10px] text-ink-muted">{m.actorEmail}</p>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Adjust Stock Modal */}
      <Modal open={adjustModalOpen} onClose={() => setAdjustModalOpen(false)} title="Record Stock Adjustment" subtitle="Every change appends an immutable entry to the inventory movement ledger.">
        <form onSubmit={handleSaveAdjust} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="field-label">Warehouse</label>
              <select value={adjustForm.warehouseId} onChange={(e) => setAdjustForm({ ...adjustForm, warehouseId: e.target.value })} className="field-input" required>
                {warehouses.map((w) => <option key={w.id} value={String(w.id)}>{w.code} — {w.city}</option>)}
              </select>
            </div>
            <div>
              <label className="field-label">Product</label>
              <select value={adjustForm.productId} onChange={(e) => setAdjustForm({ ...adjustForm, productId: e.target.value })} className="field-input" required>
                {products.map((p) => <option key={p.id} value={String(p.id)}>{p.sku} — {p.name}</option>)}
              </select>
            </div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="field-label">Movement Type</label>
              <select value={adjustForm.movementType} onChange={(e) => setAdjustForm({ ...adjustForm, movementType: e.target.value })} className="field-input">
                <option value="RECEIPT">Stock Receipt (+)</option>
                <option value="ADJUSTMENT">Manual Adjustment (+/-)</option>
                <option value="RECONCILIATION">Audit Reconciliation (+/-)</option>
                <option value="DAMAGE">Mark Damaged (-)</option>
              </select>
            </div>
            <div>
              <label className="field-label">Quantity Delta</label>
              <input type="number" step="1" value={adjustForm.quantityDelta} onChange={(e) => setAdjustForm({ ...adjustForm, quantityDelta: e.target.value })} className="field-input tabular-nums" required />
            </div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div><label className="field-label">Batch Number (optional)</label><input type="text" value={adjustForm.batchNumber} onChange={(e) => setAdjustForm({ ...adjustForm, batchNumber: e.target.value })} className="field-input" /></div>
            <div><label className="field-label">Expiry Date (optional)</label><input type="date" value={adjustForm.expiryDate} onChange={(e) => setAdjustForm({ ...adjustForm, expiryDate: e.target.value })} className="field-input" /></div>
          </div>
          <div>
            <label className="field-label">Reason (Required)</label>
            <textarea rows={2} value={adjustForm.reason} onChange={(e) => setAdjustForm({ ...adjustForm, reason: e.target.value })} className="field-input resize-none" required />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setAdjustModalOpen(false)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={savingAdjust} className="btn-primary">{savingAdjust ? 'Recording…' : 'Record Adjustment'}</button>
          </div>
        </form>
      </Modal>

      {/* Product Modal */}
      <Modal open={productModalOpen} onClose={() => setProductModalOpen(false)} title={editingProduct ? `Edit ${editingProduct.sku}` : 'Add Catalogue Product'}>
        <form onSubmit={handleSaveProduct} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div><label className="field-label">SKU</label><input type="text" value={productForm.sku} onChange={(e) => setProductForm({ ...productForm, sku: e.target.value })} className="field-input uppercase" required /></div>
            <div><label className="field-label">Category</label><input type="text" value={productForm.category} onChange={(e) => setProductForm({ ...productForm, category: e.target.value })} className="field-input" required /></div>
          </div>
          <div><label className="field-label">Product Name</label><input type="text" value={productForm.name} onChange={(e) => setProductForm({ ...productForm, name: e.target.value })} className="field-input" required /></div>
          <div><label className="field-label">Description</label><textarea rows={2} value={productForm.description} onChange={(e) => setProductForm({ ...productForm, description: e.target.value })} className="field-input resize-none" /></div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <div><label className="field-label">Price (₹)</label><input type="number" step="0.01" min="0.01" value={productForm.unitPrice} onChange={(e) => setProductForm({ ...productForm, unitPrice: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Reorder Pt</label><input type="number" min="0" value={productForm.reorderPoint} onChange={(e) => setProductForm({ ...productForm, reorderPoint: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Safety</label><input type="number" min="0" value={productForm.safetyStock} onChange={(e) => setProductForm({ ...productForm, safetyStock: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Lead (days)</label><input type="number" min="1" value={productForm.leadTimeDays} onChange={(e) => setProductForm({ ...productForm, leadTimeDays: e.target.value })} className="field-input" required /></div>
          </div>
          <label className="flex items-center gap-2 text-sm cursor-pointer">
            <input type="checkbox" checked={productForm.active} onChange={(e) => setProductForm({ ...productForm, active: e.target.checked })} className="h-4 w-4" /> Active in catalogue
          </label>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setProductModalOpen(false)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={savingProduct} className="btn-primary">{savingProduct ? 'Saving…' : 'Save Product'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
