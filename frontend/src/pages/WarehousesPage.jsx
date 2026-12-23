import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Plus,
  Pencil,
  Eye,
  MapPin,
  Clock,
  Users,
  Search,
  ChevronLeft,
  ChevronRight,
  Map,
  LayoutGrid,
} from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { ROLE_LABELS, useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import StatusBadge from '../components/StatusBadge';
import Modal from '../components/Modal';
import Drawer from '../components/Drawer';
import ErrorBanner from '../components/ErrorBanner';
import WarehouseMap from '../components/WarehouseMap';
import { TableSkeleton } from '../components/Skeletons';
import { formatCurrency, formatDistance, formatNumber } from '../utils/formatters';

const EMPTY_FORM = {
  code: '',
  name: '',
  city: '',
  state: '',
  country: 'India',
  address: '',
  latitude: '',
  longitude: '',
  distanceKm: '',
  fulfilmentCost: '',
  capacityUnits: 500,
  status: 'ACTIVE',
  operatingHours: 'Mon–Sat, 07:00–21:00 IST',
  serviceAreas: '',
  avgFulfilmentHours: '24',
};

export default function WarehousesPage() {
  const { hasRole } = useAuth();
  const toast = useToast();
  const canCreate = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER');
  const canEdit = hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER');

  const [warehouses, setWarehouses] = useState([]);
  const [inventory, setInventory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [viewMode, setViewMode] = useState('gallery'); // gallery | map

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [submitting, setSubmitting] = useState(false);

  const [selected, setSelected] = useState(null);
  const [staff, setStaff] = useState([]);
  const [galleryIdx, setGalleryIdx] = useState(0);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [whRes, invRes] = await Promise.all([
        fulfillIqApi.getWarehouses(),
        fulfillIqApi.getInventory(),
      ]);
      setWarehouses(whRes || []);
      setInventory(invRes || []);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const stockByWarehouse = useMemo(() => {
    const map = {};
    for (const inv of inventory) {
      if (!map[inv.warehouseId]) map[inv.warehouseId] = { available: 0, reserved: 0, items: [] };
      map[inv.warehouseId].available += inv.quantityAvailable || 0;
      map[inv.warehouseId].reserved += inv.quantityReserved || 0;
      map[inv.warehouseId].items.push(inv);
    }
    return map;
  }, [inventory]);

  const filtered = useMemo(() => {
    const term = query.trim().toLowerCase();
    if (!term) return warehouses;
    return warehouses.filter(
      (w) =>
        w.code.toLowerCase().includes(term) ||
        w.name.toLowerCase().includes(term) ||
        w.city.toLowerCase().includes(term)
    );
  }, [warehouses, query]);

  const openDetails = async (wh) => {
    setSelected(wh);
    setGalleryIdx(0);
    setStaff([]);
    if (hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER')) {
      try {
        const assigned = await fulfillIqApi.getWarehouseStaff(wh.id);
        setStaff(assigned || []);
      } catch {
        setStaff([]);
      }
    }
  };

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setModalOpen(true);
  };

  const openEdit = (w) => {
    setEditing(w);
    setForm({
      code: w.code,
      name: w.name,
      city: w.city,
      state: w.state,
      country: w.country,
      address: w.address || '',
      latitude: w.latitude ?? '',
      longitude: w.longitude ?? '',
      distanceKm: String(w.distanceKm),
      fulfilmentCost: String(w.fulfilmentCost),
      capacityUnits: w.capacityUnits || 500,
      status: w.status || (w.active ? 'ACTIVE' : 'INACTIVE'),
      operatingHours: w.operatingHours || '',
      serviceAreas: w.serviceAreas || '',
      avgFulfilmentHours: String(w.avgFulfilmentHours || 24),
    });
    setModalOpen(true);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      const payload = {
        code: form.code.trim().toUpperCase(),
        name: form.name.trim(),
        city: form.city.trim(),
        state: form.state.trim(),
        country: form.country.trim(),
        address: form.address.trim() || null,
        latitude: form.latitude !== '' ? Number(form.latitude) : null,
        longitude: form.longitude !== '' ? Number(form.longitude) : null,
        distanceKm: Number(form.distanceKm),
        fulfilmentCost: Number(form.fulfilmentCost),
        capacityUnits: Number(form.capacityUnits),
        status: form.status,
        active: form.status === 'ACTIVE',
        operatingHours: form.operatingHours.trim() || null,
        serviceAreas: form.serviceAreas.trim() || null,
        avgFulfilmentHours: Number(form.avgFulfilmentHours || 24),
      };
      if (editing) {
        await fulfillIqApi.updateWarehouse(editing.id, payload);
        toast.success('Warehouse updated', `${payload.code} profile saved.`);
      } else {
        await fulfillIqApi.createWarehouse(payload);
        toast.success('Warehouse registered', `${payload.code} added to network.`);
      }
      setModalOpen(false);
      await loadData();
    } catch (err) {
      toast.error('Save failed', extractApiError(err).message);
    } finally {
      setSubmitting(false);
    }
  };

  const statusTone = (status) =>
    status === 'ACTIVE' ? 'success' : status === 'MAINTENANCE' ? 'warning' : 'neutral';

  const gallery = selected?.galleryUrls?.length
    ? selected.galleryUrls
    : selected?.imageUrl
    ? [selected.imageUrl]
    : ['/assets/fulfilment-aisle.jpg'];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Distribution Network"
        title="Warehouse Network"
        description="Explore regional fulfilment hubs, geographical coverage, storage capacity utilisation, operating hours, and assigned teams."
        actions={
          canCreate && (
            <button type="button" onClick={openCreate} className="btn-primary">
              <Plus className="h-4 w-4" /> Register Hub
            </button>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadData} />}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="relative w-full max-w-sm">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter by code, name, or city…"
            className="field-input pl-9 py-1.5 text-sm"
          />
        </div>

        <div className="inline-flex rounded-md border border-divider bg-cream/60 p-1 self-start">
          <button
            type="button"
            onClick={() => setViewMode('gallery')}
            className={`inline-flex items-center gap-1.5 rounded px-3 py-1 text-xs font-semibold ${
              viewMode === 'gallery' ? 'bg-paper text-steel border border-sand shadow-sm' : 'text-ink-secondary'
            }`}
          >
            <LayoutGrid className="h-3.5 w-3.5" /> Facilities
          </button>
          <button
            type="button"
            onClick={() => setViewMode('map')}
            className={`inline-flex items-center gap-1.5 rounded px-3 py-1 text-xs font-semibold ${
              viewMode === 'map' ? 'bg-paper text-steel border border-sand shadow-sm' : 'text-ink-secondary'
            }`}
          >
            <Map className="h-3.5 w-3.5" /> Network Map
          </button>
        </div>
      </div>

      {loading ? (
        <TableSkeleton rows={4} columns={5} />
      ) : viewMode === 'map' ? (
        <div className="paper-panel p-5 space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-ink">Regional Hub Coverage</h2>
              <p className="text-xs text-ink-secondary">Click any hub marker to inspect inventory, capacity, and operating details.</p>
            </div>
            <div className="flex items-center gap-3 text-xs text-ink-secondary">
              <span className="flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-full bg-steel" /> Active</span>
              <span className="flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-full bg-ochre" /> Maintenance</span>
            </div>
          </div>
          <WarehouseMap warehouses={filtered} onSelectWarehouse={openDetails} height="440px" />
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-6 md:grid-cols-2 xl:grid-cols-3">
          {filtered.map((wh) => {
            const stats = stockByWarehouse[wh.id] || { available: 0, reserved: 0, items: [] };
            const totalUnits = stats.available + stats.reserved;
            const utilPct = Math.min(100, Math.round((totalUnits / Math.max(1, wh.capacityUnits)) * 100));
            return (
              <article key={wh.id} className="paper-panel overflow-hidden flex flex-col transition-all duration-200 hover:border-divider hover:shadow-elevated/40">
                <div className="relative h-44 bg-cream overflow-hidden border-b border-sand">
                  <img
                    src={wh.imageUrl || '/assets/fulfilment-aisle.jpg'}
                    alt={wh.name}
                    className="h-full w-full object-cover"
                  />
                  <div className="absolute top-3 right-3">
                    <StatusBadge tone={statusTone(wh.status)}>{wh.status}</StatusBadge>
                  </div>
                </div>

                <div className="p-5 flex-1 flex flex-col justify-between space-y-4">
                  <div>
                    <p className="text-xs font-semibold text-steel tracking-[0.06em]">{wh.code}</p>
                    <h2 className="text-xl font-bold text-ink mt-0.5">{wh.name}</h2>
                    <p className="mt-1 text-xs text-ink-secondary inline-flex items-center gap-1">
                      <MapPin className="h-3.5 w-3.5 text-ink-muted" /> {wh.city}, {wh.state}
                    </p>
                    {wh.operatingHours && (
                      <p className="mt-1 text-xs text-ink-muted inline-flex items-center gap-1 block">
                        <Clock className="h-3.5 w-3.5 inline mr-1" /> {wh.operatingHours}
                      </p>
                    )}
                  </div>

                  <div className="space-y-3 border-t border-sand pt-3.5">
                    <div className="grid grid-cols-3 gap-2 text-center text-xs">
                      <div className="rounded bg-cream/60 py-2">
                        <p className="text-ink-muted">Distance</p>
                        <p className="font-bold text-ink tabular-nums mt-0.5">{formatDistance(wh.distanceKm)}</p>
                      </div>
                      <div className="rounded bg-cream/60 py-2">
                        <p className="text-ink-muted">Handling</p>
                        <p className="font-bold text-ink tabular-nums mt-0.5">{formatCurrency(wh.fulfilmentCost)}</p>
                      </div>
                      <div className="rounded bg-cream/60 py-2">
                        <p className="text-ink-muted">Avg Time</p>
                        <p className="font-bold text-ink tabular-nums mt-0.5">{Number(wh.avgFulfilmentHours || 24).toFixed(0)}h</p>
                      </div>
                    </div>

                    <div>
                      <div className="flex justify-between text-xs mb-1">
                        <span className="text-ink-secondary">Capacity Utilisation</span>
                        <span className="font-bold text-ink tabular-nums">{totalUnits} / {wh.capacityUnits} ({utilPct}%)</span>
                      </div>
                      <div className="h-2 w-full rounded-full bg-cream overflow-hidden">
                        <div className="h-full rounded-full bg-steel transition-all duration-500" style={{ width: `${utilPct}%` }} />
                      </div>
                    </div>

                    <div className="flex items-center justify-between pt-1">
                      <button type="button" onClick={() => openDetails(wh)} className="btn-secondary text-xs py-1.5 px-3">
                        <Eye className="h-3.5 w-3.5" /> Inspect Facility
                      </button>
                      {canEdit && (
                        <button type="button" onClick={() => openEdit(wh)} className="btn-ghost text-xs font-semibold text-steel">
                          <Pencil className="h-3.5 w-3.5" /> Edit
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}

      {/* Create / Edit Modal */}
      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? `Edit ${editing.code}` : 'Register Fulfilment Hub'}
        maxWidth="max-w-xl"
      >
        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="field-label">Hub Code</label>
              <input type="text" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} className="field-input uppercase" required />
            </div>
            <div>
              <label className="field-label">Facility Name</label>
              <input type="text" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="field-input" required />
            </div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div><label className="field-label">City</label><input type="text" value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">State</label><input type="text" value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Country</label><input type="text" value={form.country} onChange={(e) => setForm({ ...form, country: e.target.value })} className="field-input" required /></div>
          </div>
          <div><label className="field-label">Street Address</label><input type="text" value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} className="field-input" /></div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div><label className="field-label">Distance (km)</label><input type="number" step="0.01" min="0" value={form.distanceKm} onChange={(e) => setForm({ ...form, distanceKm: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Handling Cost (₹)</label><input type="number" step="0.01" min="0" value={form.fulfilmentCost} onChange={(e) => setForm({ ...form, fulfilmentCost: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Avg Fulfilment (hrs)</label><input type="number" step="0.5" min="1" value={form.avgFulfilmentHours} onChange={(e) => setForm({ ...form, avgFulfilmentHours: e.target.value })} className="field-input" required /></div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div><label className="field-label">Capacity (units)</label><input type="number" min="1" value={form.capacityUnits} onChange={(e) => setForm({ ...form, capacityUnits: e.target.value })} className="field-input" required /></div>
            <div><label className="field-label">Latitude</label><input type="number" step="0.000001" value={form.latitude} onChange={(e) => setForm({ ...form, latitude: e.target.value })} className="field-input" /></div>
            <div><label className="field-label">Longitude</label><input type="number" step="0.000001" value={form.longitude} onChange={(e) => setForm({ ...form, longitude: e.target.value })} className="field-input" /></div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="field-label">Operational Status</label>
              <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })} className="field-input">
                <option value="ACTIVE">Active (Operational)</option>
                <option value="MAINTENANCE">Maintenance (Paused)</option>
                <option value="INACTIVE">Inactive</option>
              </select>
            </div>
            <div><label className="field-label">Operating Hours</label><input type="text" value={form.operatingHours} onChange={(e) => setForm({ ...form, operatingHours: e.target.value })} className="field-input" /></div>
          </div>
          <div><label className="field-label">Service Areas</label><input type="text" value={form.serviceAreas} onChange={(e) => setForm({ ...form, serviceAreas: e.target.value })} placeholder="e.g. Pune, Nashik, Western Maharashtra" className="field-input" /></div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setModalOpen(false)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={submitting} className="btn-primary">{submitting ? 'Saving…' : editing ? 'Save Changes' : 'Register Hub'}</button>
          </div>
        </form>
      </Modal>

      {/* Facility Detail Drawer with Gallery Carousel & Assigned Staff */}
      <Drawer
        open={Boolean(selected)}
        onClose={() => setSelected(null)}
        title={selected?.name || ''}
        subtitle={selected ? `${selected.code} · ${selected.city}, ${selected.state}` : ''}
      >
        {selected && (
          <div className="space-y-6">
            <div className="relative rounded-lg overflow-hidden border border-sand bg-cream h-52">
              <img src={gallery[galleryIdx]} alt={selected.name} className="h-full w-full object-cover" />
              {gallery.length > 1 && (
                <div className="absolute inset-x-3 bottom-3 flex items-center justify-between">
                  <button
                    type="button"
                    onClick={() => setGalleryIdx((i) => (i - 1 + gallery.length) % gallery.length)}
                    className="rounded-full bg-paper/90 p-1.5 text-ink shadow hover:bg-paper"
                    aria-label="Previous image"
                  >
                    <ChevronLeft className="h-4 w-4" />
                  </button>
                  <span className="rounded-full bg-paper/90 px-2.5 py-0.5 text-[11px] font-semibold text-ink">
                    {galleryIdx + 1} / {gallery.length}
                  </span>
                  <button
                    type="button"
                    onClick={() => setGalleryIdx((i) => (i + 1) % gallery.length)}
                    className="rounded-full bg-paper/90 p-1.5 text-ink shadow hover:bg-paper"
                    aria-label="Next image"
                  >
                    <ChevronRight className="h-4 w-4" />
                  </button>
                </div>
              )}
            </div>

            <div className="flex items-center justify-between">
              <StatusBadge tone={statusTone(selected.status)}>{selected.status}</StatusBadge>
              {canEdit && (
                <button type="button" onClick={() => { const w = selected; setSelected(null); openEdit(w); }} className="btn-secondary text-xs py-1.5 px-3">
                  <Pencil className="h-3.5 w-3.5" /> Edit Profile
                </button>
              )}
            </div>

            <dl className="space-y-2 text-sm border-y border-sand py-4">
              {selected.address && <div className="flex justify-between gap-4"><dt className="text-ink-muted">Address</dt><dd className="text-right text-ink">{selected.address}</dd></div>}
              {selected.operatingHours && <div className="flex justify-between gap-4"><dt className="text-ink-muted">Hours</dt><dd className="text-right text-ink">{selected.operatingHours}</dd></div>}
              {selected.serviceAreas && <div className="flex justify-between gap-4"><dt className="text-ink-muted">Service Areas</dt><dd className="text-right text-ink">{selected.serviceAreas}</dd></div>}
              <div className="flex justify-between"><dt className="text-ink-muted">Capacity</dt><dd className="font-bold tabular-nums">{formatNumber(selected.capacityUnits)} units</dd></div>
            </dl>

            {staff.length > 0 && (
              <div>
                <h3 className="text-base font-bold text-ink mb-2.5 flex items-center gap-1.5">
                  <Users className="h-4 w-4 text-steel" /> Assigned Team
                </h3>
                <div className="space-y-2">
                  {staff.map((m) => (
                    <div key={m.id} className="rounded border border-sand bg-cream/40 px-3.5 py-2.5 flex justify-between items-center text-sm">
                      <div>
                        <p className="font-semibold text-ink">{m.fullName}</p>
                        <p className="text-xs text-ink-muted">{m.email}</p>
                      </div>
                      <StatusBadge tone="info" dot={false}>{ROLE_LABELS[m.role]}</StatusBadge>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <div>
              <h3 className="text-base font-bold text-ink mb-2.5">Stocked Items</h3>
              <div className="rounded border border-sand divide-y divide-sand">
                {(stockByWarehouse[selected.id]?.items || []).map((item) => (
                  <div key={item.id} className="flex items-center justify-between px-3.5 py-2.5 text-sm bg-paper">
                    <div>
                      <p className="font-semibold text-ink">{item.productName}</p>
                      <p className="text-xs text-ink-muted">{item.productSku}</p>
                    </div>
                    <div className="text-right tabular-nums text-xs">
                      <p className="font-bold text-ink">{item.quantityAvailable} avail.</p>
                      <p className="text-ink-muted">{item.quantityReserved} res · {item.quantityIncoming} in</p>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </Drawer>
    </div>
  );
}
