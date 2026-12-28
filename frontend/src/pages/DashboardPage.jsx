import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
  PieChart,
  Pie,
  Cell,
} from 'recharts';
import {
  Warehouse as WarehouseIcon,
  Package,
  Boxes,
  ClipboardList,
  ArrowRight,
  PlusCircle,
  Truck,
  RefreshCw,
  ShoppingBag,
  BarChart3,
  ArrowLeftRight,
} from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { ROLE_LABELS, useAuth } from '../context/AuthContext';
import PageHeader from '../components/PageHeader';
import ProductImage from '../components/ProductImage';
import MetricCard from '../components/MetricCard';
import StatusBadge from '../components/StatusBadge';
import ErrorBanner from '../components/ErrorBanner';
import EmptyState from '../components/EmptyState';
import { ChartSkeleton, MetricSkeleton, TableSkeleton } from '../components/Skeletons';
import {
  formatCurrency,
  formatDateShort,
  formatNumber,
  getOrderStatusMeta,
  LOW_STOCK_THRESHOLD,
} from '../utils/formatters';

function EditorialTooltip({ active, payload, label }) {
  if (!active || !payload?.length) return null;
  return (
    <div className="paper-panel px-3.5 py-2.5 shadow-elevated text-xs">
      {label && <p className="font-bold text-ink mb-1.5 border-b border-sand pb-1">{label}</p>}
      <div className="space-y-1">
        {payload.map((entry) => (
          <div key={entry.name} className="flex items-center justify-between gap-4">
            <span className="flex items-center gap-1.5 text-ink-secondary">
              <span className="h-2 w-2 rounded-full" style={{ backgroundColor: entry.color || entry.payload?.color }} />
              {entry.name}
            </span>
            <span className="font-semibold text-ink tabular-nums">{formatNumber(entry.value)}</span>
          </div>
        ))}
      </div>
    </div>
  );
}

export default function DashboardPage() {
  const { user, hasRole } = useAuth();
  const isCustomer = user?.role === 'CUSTOMER';
  const isOperator = user?.role === 'FULFILMENT_OPERATOR';

  const [warehouses, setWarehouses] = useState([]);
  const [products, setProducts] = useState([]);
  const [inventory, setInventory] = useState([]);
  const [orders, setOrders] = useState([]);
  const [shipments, setShipments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (isCustomer) {
        const [prodRes, ordRes, shipRes] = await Promise.all([
          fulfillIqApi.getProducts(),
          fulfillIqApi.getOrders(),
          fulfillIqApi.getShipments(),
        ]);
        setProducts(prodRes || []);
        setOrders(ordRes || []);
        setShipments(shipRes || []);
      } else {
        const [whRes, prodRes, invRes, ordRes, shipRes] = await Promise.all([
          fulfillIqApi.getWarehouses(),
          fulfillIqApi.getProducts(),
          fulfillIqApi.getInventory(),
          fulfillIqApi.getOrders(),
          fulfillIqApi.getShipments(),
        ]);
        setWarehouses(whRes || []);
        setProducts(prodRes || []);
        setInventory(invRes || []);
        setOrders(ordRes || []);
        setShipments(shipRes || []);
      }
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [isCustomer]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  // Customer-specific storefront & order overview
  if (isCustomer) {
    const activeOrders = orders.filter((o) => !['DELIVERED', 'CANCELLED', 'RETURNED'].includes(o.status)).length;
    const deliveredOrders = orders.filter((o) => o.status === 'DELIVERED').length;

    return (
      <div className="space-y-8">
        <PageHeader
          eyebrow={`Welcome, ${user?.fullName}`}
          title="Customer Portal"
          description="Browse available catalogue products, place new orders, and follow every shipment from allocation through doorstep delivery."
          actions={
            <Link to="/orders/new" className="btn-primary">
              <ShoppingBag className="h-4 w-4" /> Browse &amp; Order
            </Link>
          }
        />

        {error && <ErrorBanner message={error} onRetry={loadDashboard} />}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <MetricCard label="Open Orders" value={activeOrders} caption="Orders currently in fulfilment or transit" icon={ClipboardList} accent="steel" />
          <MetricCard label="Delivered Orders" value={deliveredOrders} caption="Completed deliveries in your history" icon={Truck} accent="botanical" />
          <MetricCard label="Catalogue Items" value={products.filter((p) => p.active).length} caption="Available for immediate ordering" icon={Package} accent="teal" />
        </div>

        <section>
          <div className="flex items-end justify-between mb-4">
            <div>
              <p className="section-eyebrow mb-1">Catalogue Spotlight</p>
              <h2 className="text-xl font-bold text-ink">Featured Products</h2>
            </div>
            <Link to="/orders/new" className="text-sm font-semibold text-steel hover:underline inline-flex items-center gap-1">
              Start an Order <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-5">
            {products.filter((p) => p.active).slice(0, 5).map((p) => (
              <Link
                key={p.id}
                to="/orders/new"
                className="paper-panel overflow-hidden group transition-all duration-200 hover:border-divider hover:shadow-elevated/40"
              >
                <div className="aspect-[4/3] bg-ivory overflow-hidden border-b border-sand">
                  <ProductImage
                    src={p.imageUrl}
                    alt={p.name}
                    className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.04]"
                  />
                </div>
                <div className="p-3.5">
                  <p className="text-[11px] text-ink-muted uppercase tracking-[0.06em]">{p.category}</p>
                  <p className="font-bold text-ink text-sm mt-0.5 line-clamp-1">{p.name}</p>
                  <p className="mt-1.5 text-sm font-semibold text-steel tabular-nums">{formatCurrency(p.unitPrice)}</p>
                </div>
              </Link>
            ))}
          </div>
        </section>

        <section>
          <div className="flex items-end justify-between mb-4">
            <h2 className="text-xl font-bold text-ink">Your Recent Orders</h2>
            <Link to="/orders" className="text-sm font-semibold text-steel hover:underline inline-flex items-center gap-1">
              All Orders <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
          {loading ? (
            <TableSkeleton rows={3} columns={5} />
          ) : orders.length === 0 ? (
            <EmptyState
              icon={ShoppingBag}
              title="No orders yet"
              description="Place your first order to track live picking, dispatch, and delivery milestones."
              action={<Link to="/orders/new" className="btn-primary">Place First Order</Link>}
            />
          ) : (
            <div className="paper-panel overflow-x-auto">
              <table className="w-full text-left border-collapse min-w-[640px]">
                <thead>
                  <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                    <th className="py-3 px-5 font-semibold">Order No.</th>
                    <th className="py-3 px-5 font-semibold">Date</th>
                    <th className="py-3 px-5 font-semibold">Origin Hub</th>
                    <th className="py-3 px-5 font-semibold text-right">Total</th>
                    <th className="py-3 px-5 font-semibold text-right">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-sand text-sm">
                  {orders.slice(0, 5).map((o) => {
                    const meta = getOrderStatusMeta(o.status);
                    return (
                      <tr key={o.id} className="hover:bg-cream/30">
                        <td className="py-3 px-5 font-bold text-steel tabular-nums">{o.orderNumber}</td>
                        <td className="py-3 px-5 text-ink-secondary">{formatDateShort(o.createdAt)}</td>
                        <td className="py-3 px-5 text-ink-secondary">{o.allocatedWarehouseCode}</td>
                        <td className="py-3 px-5 text-right font-semibold tabular-nums">{formatCurrency(o.totalAmount)}</td>
                        <td className="py-3 px-5 text-right"><StatusBadge tone={meta.tone}>{meta.label}</StatusBadge></td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    );
  }

  const summary = useMemo(() => {
    const totalAvailable = inventory.reduce((s, i) => s + (i.quantityAvailable || 0), 0);
    const totalReserved = inventory.reduce((s, i) => s + (i.quantityReserved || 0), 0);
    const lowStock = inventory.filter((i) => i.quantityAvailable <= LOW_STOCK_THRESHOLD).length;
    const readyToPick = orders.filter((o) => o.status === 'ALLOCATED' || o.status === 'RESERVED').length;
    const inPicking = orders.filter((o) => o.status === 'PICKING').length;
    const readyToDispatch = orders.filter((o) => o.status === 'PACKED').length;

    const byWarehouse = warehouses.map((wh) => {
      const items = inventory.filter((i) => i.warehouseId === wh.id);
      return {
        code: wh.code,
        Available: items.reduce((s, i) => s + (i.quantityAvailable || 0), 0),
        Reserved: items.reduce((s, i) => s + (i.quantityReserved || 0), 0),
      };
    });

    const statusCounts = ['ALLOCATED', 'PICKING', 'PACKED', 'DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'CANCELLED']
      .map((status) => {
        const meta = getOrderStatusMeta(status);
        return { name: meta.label, value: orders.filter((o) => o.status === status).length, color: meta.color };
      })
      .filter((e) => e.value > 0);

    return { totalAvailable, totalReserved, lowStock, readyToPick, inPicking, readyToDispatch, byWarehouse, statusCounts };
  }, [warehouses, inventory, orders]);

  return (
    <div className="space-y-8">
      <PageHeader
        eyebrow={`${ROLE_LABELS[user?.role] || 'Operations'} Workspace`}
        title={isOperator ? 'Fulfilment Floor Queue' : 'Operations Overview'}
        description={
          isOperator
            ? 'Live picking, packing, and dispatch queue across your assigned fulfilment hub(s).'
            : 'Real-time visibility into fulfilment hubs, stock positions, active orders, and delivery progress.'
        }
        actions={
          <>
            <button type="button" onClick={loadDashboard} className="btn-secondary" disabled={loading}>
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
            </button>
            {hasRole('CUSTOMER') && (
              <Link to="/orders/new" className="btn-primary">
                <PlusCircle className="h-4 w-4" /> Place Order
              </Link>
            )}
            {hasRole('ANALYST') && (
              <Link to="/analytics" className="btn-primary">
                <BarChart3 className="h-4 w-4" /> Open Reports
              </Link>
            )}
            {hasRole('INVENTORY_MANAGER') && (
              <Link to="/transfers" className="btn-primary">
                <ArrowLeftRight className="h-4 w-4" /> Stock Transfers
              </Link>
            )}
          </>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadDashboard} />}

      {/* Role-aware KPIs */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {loading ? (
          <><MetricSkeleton /><MetricSkeleton /><MetricSkeleton /><MetricSkeleton /></>
        ) : isOperator ? (
          <>
            <MetricCard label="Ready to Pick" value={summary.readyToPick} caption="Allocated orders awaiting pick list" icon={ClipboardList} accent="steel" />
            <MetricCard label="Picking in Progress" value={summary.inPicking} caption="Orders currently being picked" icon={Boxes} accent="ochre" />
            <MetricCard label="Ready for Dispatch" value={summary.readyToDispatch} caption="Packed and awaiting carrier handover" icon={Truck} accent="teal" />
            <MetricCard label="Active Shipments" value={shipments.filter((s) => s.status !== 'DELIVERED').length} caption="Currently in transit to recipients" icon={Package} accent="botanical" />
          </>
        ) : (
          <>
            <MetricCard label="Fulfilment Hubs" value={warehouses.length} caption={`${warehouses.filter((w) => w.status === 'ACTIVE').length} operational hubs`} icon={WarehouseIcon} accent="steel" />
            <MetricCard label="Catalogue Products" value={products.length} caption={`${products.filter((p) => p.active).length} active items`} icon={Package} accent="teal" />
            <MetricCard label="Available Units" value={summary.totalAvailable} caption={`${formatNumber(summary.totalReserved)} reserved in orders`} icon={Boxes} accent="botanical" />
            <MetricCard label="Recorded Orders" value={orders.length} caption={summary.lowStock > 0 ? `${summary.lowStock} SKU location(s) low on stock` : 'Healthy stock coverage'} icon={ClipboardList} accent={summary.lowStock > 0 ? 'ochre' : 'steel'} />
          </>
        )}
      </section>

      {/* Editorial Facility Banner Strip */}
      <section className="paper-panel overflow-hidden grid grid-cols-1 lg:grid-cols-12">
        <div className="lg:col-span-5 relative min-h-[190px] bg-cream">
          <img
            src="/assets/fulfilment-aisle.jpg"
            alt="Organized fulfilment shelving aisle"
            className="absolute inset-0 h-full w-full object-cover"
          />
        </div>
        <div className="lg:col-span-7 p-6 sm:p-8 flex flex-col justify-center gap-3">
          <p className="section-eyebrow">Active Network Snapshot</p>
          <h2 className="text-2xl font-bold text-ink leading-snug">
            Coordinated across {warehouses.map((w) => w.city).filter(Boolean).join(', ') || 'your active hubs'}.
          </h2>
          <p className="text-sm text-ink-secondary leading-relaxed max-w-xl">
            Every order evaluates availability, distance, handling cost, capacity utilisation, and
            fulfilment speed — supporting split shipments automatically when a single hub lacks full stock.
          </p>
          <div className="flex flex-wrap gap-2.5 pt-1">
            <Link to="/warehouses" className="btn-secondary text-xs py-1.5 px-3">View Hub Map</Link>
            <Link to="/orders" className="btn-secondary text-xs py-1.5 px-3">Order Operations</Link>
            {hasRole('SUPER_ADMIN', 'OPERATIONS_MANAGER', 'INVENTORY_MANAGER', 'ANALYST') && (
              <Link to="/analytics" className="btn-secondary text-xs py-1.5 px-3">Forecasts &amp; Reports</Link>
            )}
          </div>
        </div>
      </section>

      {/* Charts */}
      <section className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        <div className="xl:col-span-2">
          {loading ? (
            <ChartSkeleton />
          ) : (
            <div className="paper-panel p-6 h-full">
              <div className="flex flex-col gap-1 sm:flex-row sm:items-end sm:justify-between mb-5">
                <div>
                  <p className="section-eyebrow mb-1">Stock Ledger</p>
                  <h2 className="text-xl font-bold text-ink">Warehouse Stock Distribution</h2>
                </div>
                <div className="flex items-center gap-4 text-xs text-ink-secondary">
                  <span className="flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-sm bg-steel" /> Available</span>
                  <span className="flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-sm bg-teal" /> Reserved</span>
                </div>
              </div>
              <div className="h-[260px] w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={summary.byWarehouse} margin={{ top: 6, right: 12, left: -12, bottom: 4 }} barSize={38}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#EAE4DA" vertical={false} />
                    <XAxis dataKey="code" tick={{ fill: '#52606D', fontSize: 13 }} axisLine={{ stroke: '#D7CFC2' }} tickLine={false} />
                    <YAxis tick={{ fill: '#7B8794', fontSize: 12 }} axisLine={false} tickLine={false} allowDecimals={false} />
                    <Tooltip content={<EditorialTooltip />} cursor={{ fill: '#F4F1EA' }} />
                    <Bar dataKey="Available" stackId="stock" fill="#2C5270" radius={[0, 0, 2, 2]} />
                    <Bar dataKey="Reserved" stackId="stock" fill="#2F6F6B" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          )}
        </div>

        <div>
          {loading ? (
            <ChartSkeleton />
          ) : (
            <div className="paper-panel p-6 h-full flex flex-col">
              <p className="section-eyebrow mb-1">Fulfilment Pipeline</p>
              <h2 className="text-xl font-bold text-ink mb-5">Order Status Summary</h2>
              {orders.length === 0 ? (
                <div className="flex-1 flex flex-col items-center justify-center text-center rounded-md border border-dashed border-divider bg-cream/35 px-5 py-8">
                  <ClipboardList className="h-6 w-6 text-steel mb-2.5" strokeWidth={1.6} />
                  <p className="text-base font-bold text-ink">No orders recorded yet</p>
                  <p className="mt-1 text-xs leading-relaxed text-ink-secondary">
                    New customer orders will populate this status summary automatically.
                  </p>
                </div>
              ) : (
                <div className="flex-1 flex flex-col justify-between">
                  <div className="h-[185px] w-full">
                    <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie data={summary.statusCounts} dataKey="value" nameKey="name" cx="50%" cy="50%" innerRadius={50} outerRadius={76} paddingAngle={2}>
                          {summary.statusCounts.map((e) => <Cell key={e.name} fill={e.color} stroke="#FFFFFF" strokeWidth={2} />)}
                        </Pie>
                        <Tooltip content={<EditorialTooltip />} />
                      </PieChart>
                    </ResponsiveContainer>
                  </div>
                  <div className="space-y-1.5 border-t border-sand pt-3">
                    {summary.statusCounts.map((e) => (
                      <div key={e.name} className="flex justify-between text-xs">
                        <span className="flex items-center gap-2 text-ink-secondary">
                          <span className="h-2 w-2 rounded-full" style={{ backgroundColor: e.color }} /> {e.name}
                        </span>
                        <span className="font-bold text-ink tabular-nums">{formatNumber(e.value)}</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </section>

      {/* Recent Orders */}
      <section>
        <div className="flex items-end justify-between mb-4">
          <h2 className="text-xl font-bold text-ink">Recent Orders</h2>
          <Link to="/orders" className="text-sm font-semibold text-steel hover:underline inline-flex items-center gap-1">
            Open Order Ledger <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>
        {loading ? (
          <TableSkeleton rows={4} columns={5} />
        ) : orders.length === 0 ? (
          <EmptyState
            icon={ClipboardList}
            title="No orders yet"
            description="Orders placed by customers or operations staff will appear here immediately."
          />
        ) : (
          <div className="paper-panel overflow-x-auto">
            <table className="w-full text-left border-collapse min-w-[700px]">
              <thead>
                <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                  <th className="py-3 px-5 font-semibold">Order No.</th>
                  <th className="py-3 px-5 font-semibold">Customer</th>
                  <th className="py-3 px-5 font-semibold">Hub</th>
                  <th className="py-3 px-5 font-semibold text-right">Total</th>
                  <th className="py-3 px-5 font-semibold text-right">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-sand text-sm">
                {orders.slice(0, 6).map((o) => {
                  const meta = getOrderStatusMeta(o.status);
                  return (
                    <tr key={o.id} className="hover:bg-cream/30">
                      <td className="py-3.5 px-5 font-bold text-steel tabular-nums">{o.orderNumber}</td>
                      <td className="py-3.5 px-5">
                        <p className="font-semibold text-ink">{o.customerName}</p>
                        <p className="text-xs text-ink-muted">{formatDateShort(o.createdAt)}</p>
                      </td>
                      <td className="py-3.5 px-5 font-semibold text-ink">
                        {o.allocatedWarehouseCode}{o.splitFulfilment ? ' (Split)' : ''}
                      </td>
                      <td className="py-3.5 px-5 text-right font-semibold tabular-nums">{formatCurrency(o.totalAmount)}</td>
                      <td className="py-3.5 px-5 text-right"><StatusBadge tone={meta.tone}>{meta.label}</StatusBadge></td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
