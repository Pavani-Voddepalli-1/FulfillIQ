import { useEffect, useState, useCallback, useMemo } from 'react';
import { NavLink, Link, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  Warehouse,
  Boxes,
  ArrowLeftRight,
  Compass,
  PlusCircle,
  ShoppingBag,
  ClipboardList,
  Truck,
  BarChart3,
  ShieldCheck,
  Bell,
  UserCircle,
  LogOut,
  PanelLeftClose,
  PanelLeftOpen,
  Menu,
  X,
  CheckCheck,
  RefreshCw,
} from 'lucide-react';
import BrandMark from './BrandMark';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { ROLE_LABELS, useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { formatDateTime } from '../utils/formatters';

const ALL_NAV_ITEMS = [
  { to: '/', label: 'Overview', icon: LayoutDashboard, end: true, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST', 'CUSTOMER'] },
  { to: '/shop', label: 'Shop & Cart', icon: ShoppingBag, roles: ['CUSTOMER'] },
  { to: '/warehouses', label: 'Warehouse Network', icon: Warehouse, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST'] },
  { to: '/inventory', label: 'Products & Inventory', icon: Boxes, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST'] },
  { to: '/transfers', label: 'Stock Transfers', icon: ArrowLeftRight, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'ANALYST'] },
  { to: '/allocation', label: 'Allocation Engine', icon: Compass, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'ANALYST'] },
  { to: '/orders/new', label: 'Place Order', icon: PlusCircle, roles: ['CUSTOMER'] },
  { to: '/orders', label: 'Orders', icon: ClipboardList, end: true, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST', 'CUSTOMER'] },
  { to: '/shipments', label: 'Shipments', icon: Truck, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST', 'CUSTOMER'] },
  { to: '/analytics', label: 'Intelligence & Reports', icon: BarChart3, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'ANALYST'] },
  { to: '/admin', label: 'Platform Administration', icon: ShieldCheck, roles: ['SUPER_ADMIN', 'OPERATIONS_MANAGER'] },
];

function notificationTargetRoute(notification) {
  switch (notification.referenceType) {
    case 'ORDER':
      return '/orders';
    case 'INVENTORY':
      return '/inventory';
    case 'STOCK_TRANSFER':
      return '/transfers';
    case 'SHIPMENT':
      return '/shipments';
    case 'USER':
      return '/admin';
    default:
      return '/';
  }
}

export default function AppShell({ children }) {
  const { user, logout } = useAuth();
  const { totalItems } = useCart();
  const location = useLocation();
  const navigate = useNavigate();

  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [serviceUp, setServiceUp] = useState(null);
  const [checkingHealth, setCheckingHealth] = useState(false);

  const [notifOpen, setNotifOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);

  const navItems = useMemo(
    () => ALL_NAV_ITEMS.filter((item) => user && item.roles.includes(user.role)),
    [user]
  );

  const checkHealth = useCallback(async () => {
    setCheckingHealth(true);
    try {
      const res = await fulfillIqApi.getHealth();
      setServiceUp(res?.status === 'UP' && res?.database === 'UP');
    } catch {
      setServiceUp(false);
    } finally {
      setCheckingHealth(false);
    }
  }, []);

  const loadNotifications = useCallback(async () => {
    if (!user) return;
    try {
      const data = await fulfillIqApi.getNotifications();
      setNotifications(data || []);
    } catch {
      // Quietly fail background notification poll
    }
  }, [user]);

  useEffect(() => {
    checkHealth();
    loadNotifications();
  }, [checkHealth, loadNotifications]);

  useEffect(() => {
    setMobileOpen(false);
    setNotifOpen(false);
  }, [location.pathname]);

  const unreadCount = notifications.filter((n) => !n.read).length;

  const handleMarkRead = async (id) => {
    try {
      await fulfillIqApi.markNotificationRead(id);
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
    } catch {
      // ignore
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await fulfillIqApi.markAllNotificationsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
    } catch {
      // ignore
    }
  };

  const handleSignOut = () => {
    logout();
    navigate('/login');
  };

  const currentNav =
    navItems.find((item) => (item.end ? location.pathname === item.to : location.pathname.startsWith(item.to))) ||
    { label: location.pathname === '/profile' ? 'Account Profile' : 'Overview' };

  const statusTone =
    serviceUp === null
      ? 'bg-cream border-divider text-ink-secondary'
      : serviceUp
      ? 'bg-botanical-soft border-botanical/20 text-botanical'
      : 'bg-burgundy-soft border-burgundy/25 text-burgundy';

  return (
    <div className="min-h-screen bg-ivory text-ink flex">
      {/* Desktop Sidebar */}
      <aside
        className={`hidden lg:flex flex-col shrink-0 border-r border-sand bg-paper transition-[width] duration-250 ease-out sticky top-0 h-screen ${
          collapsed ? 'w-[76px]' : 'w-[260px]'
        }`}
        aria-label="Primary navigation"
      >
        <div
          className={`flex items-center border-b border-sand h-[68px] px-4 ${
            collapsed ? 'justify-center' : 'justify-between'
          }`}
        >
          <NavLink to="/" className="flex items-center gap-3 min-w-0 group">
            <BrandMark className="h-8 w-8 shrink-0" />
            {!collapsed && (
              <div className="min-w-0">
                <p className="text-[19px] font-bold leading-none tracking-[-0.01em] text-ink truncate">
                  FulfillIQ
                </p>
                <p className="mt-1 text-[10px] uppercase tracking-[0.12em] text-ink-muted truncate">
                  {ROLE_LABELS[user?.role] || 'Workspace'}
                </p>
              </div>
            )}
          </NavLink>
        </div>

        <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-1">
          {!collapsed && <p className="section-eyebrow px-3 mb-2">Workspace</p>}
          {navItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                title={collapsed ? item.label : undefined}
                className={({ isActive }) =>
                  `group flex items-center gap-3 rounded-md px-3 py-2 text-[14.5px] transition-all duration-150 ${
                    collapsed ? 'justify-center' : ''
                  } ${
                    isActive
                      ? 'bg-steel-soft text-steel font-semibold border border-steel/15'
                      : 'text-ink-secondary hover:bg-cream hover:text-ink border border-transparent'
                  }`
                }
              >
                {({ isActive }) => (
                  <>
                    <Icon
                      className={`h-[17px] w-[17px] shrink-0 ${
                        isActive ? 'text-steel' : 'text-ink-muted group-hover:text-ink-secondary'
                      }`}
                      strokeWidth={isActive ? 1.9 : 1.65}
                    />
                    {!collapsed && (
                      <span className="flex-1 flex items-center justify-between truncate">
                        <span className="truncate">{item.label}</span>
                        {item.to === '/shop' && totalItems > 0 && (
                          <span className="ml-2 rounded-full bg-steel text-white text-[10px] font-bold px-1.5 py-0.5 tabular-nums">
                            {totalItems}
                          </span>
                        )}
                      </span>
                    )}
                  </>
                )}
              </NavLink>
            );
          })}
        </nav>

        <div className="border-t border-sand p-3 space-y-1">
          <NavLink
            to="/profile"
            className={({ isActive }) =>
              `flex items-center gap-2.5 rounded-md px-3 py-2 text-sm transition-colors ${
                collapsed ? 'justify-center' : ''
              } ${
                isActive ? 'bg-steel-soft text-steel font-semibold' : 'text-ink-secondary hover:bg-cream hover:text-ink'
              }`
            }
            title="Account Profile"
          >
            <UserCircle className="h-4 w-4 shrink-0" />
            {!collapsed && <span className="truncate">{user?.fullName}</span>}
          </NavLink>
          <button
            type="button"
            onClick={() => setCollapsed((c) => !c)}
            className={`w-full flex items-center gap-2.5 rounded-md px-3 py-1.5 text-[11px] font-semibold uppercase tracking-[0.08em] text-ink-muted hover:bg-cream hover:text-ink transition-colors ${
              collapsed ? 'justify-center' : ''
            }`}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? <PanelLeftOpen className="h-4 w-4" /> : <><PanelLeftClose className="h-4 w-4" /><span>Collapse</span></>}
          </button>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div
          className="fixed inset-0 z-50 lg:hidden flex bg-ink/25 backdrop-blur-[1px] animate-fade-in"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget) setMobileOpen(false);
          }}
        >
          <aside className="w-[272px] max-w-[85vw] bg-paper h-full border-r border-sand shadow-elevated flex flex-col">
            <div className="flex items-center justify-between border-b border-sand h-[64px] px-4">
              <div className="flex items-center gap-2.5">
                <BrandMark className="h-7 w-7" />
                <div>
                  <p className="text-lg font-bold leading-none text-ink">FulfillIQ</p>
                  <p className="mt-0.5 text-[10px] uppercase tracking-[0.12em] text-ink-muted">
                    {ROLE_LABELS[user?.role]}
                  </p>
                </div>
              </div>
              <button type="button" onClick={() => setMobileOpen(false)} className="p-1.5 text-ink-muted">
                <X className="h-4 w-4" />
              </button>
            </div>
            <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-1">
              {navItems.map((item) => {
                const Icon = item.icon;
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-md px-3 py-2.5 text-[15px] ${
                        isActive ? 'bg-steel-soft text-steel font-semibold border border-steel/15' : 'text-ink-secondary hover:bg-cream'
                      }`
                    }
                  >
                    <Icon className="h-[18px] w-[18px] shrink-0" />
                    <span>{item.label}</span>
                  </NavLink>
                );
              })}
              <Link to="/profile" className="flex items-center gap-3 rounded-md px-3 py-2.5 text-[15px] text-ink-secondary hover:bg-cream">
                <UserCircle className="h-[18px] w-[18px]" />
                <span>Account Profile</span>
              </Link>
            </nav>
            <div className="border-t border-sand p-3">
              <button type="button" onClick={handleSignOut} className="btn-secondary w-full text-sm">
                <LogOut className="h-4 w-4" /> Sign Out
              </button>
            </div>
          </aside>
        </div>
      )}

      {/* Main Column */}
      <div className="flex-1 min-w-0 flex flex-col">
        <header className="sticky top-0 z-30 h-[64px] lg:h-[68px] border-b border-sand bg-ivory/95 backdrop-blur-sm px-4 sm:px-6 lg:px-8 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden rounded-md border border-divider bg-paper p-2 text-ink-secondary hover:bg-cream"
              aria-label="Open navigation menu"
            >
              <Menu className="h-4 w-4" />
            </button>
            <div className="flex items-center gap-2 min-w-0 text-sm">
              <span className="hidden sm:inline text-ink-muted">FulfillIQ</span>
              <span className="hidden sm:inline text-divider">/</span>
              <span className="font-semibold text-ink truncate">{currentNav.label}</span>
            </div>
          </div>

          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={checkHealth}
              className={`hidden md:inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-xs font-semibold transition-all ${statusTone}`}
              title="Refresh service status"
            >
              <span className={`h-1.5 w-1.5 rounded-full ${serviceUp === null ? 'bg-ink-muted animate-pulse' : serviceUp ? 'bg-botanical' : 'bg-burgundy'}`} />
              {serviceUp === null ? 'Checking…' : serviceUp ? 'Operations active' : 'Service unavailable'}
              <RefreshCw className={`h-3 w-3 opacity-60 ${checkingHealth ? 'animate-spin' : ''}`} />
            </button>

            {/* Notifications Bell */}
            <div className="relative">
              <button
                type="button"
                onClick={() => {
                  setNotifOpen((o) => !o);
                  if (!notifOpen) loadNotifications();
                }}
                className="relative rounded-full border border-divider bg-paper p-2 text-ink-secondary hover:bg-cream hover:text-ink transition-colors"
                aria-label="Open notifications"
              >
                <Bell className="h-4 w-4" />
                {unreadCount > 0 && (
                  <span className="absolute -top-1 -right-1 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-burgundy px-1 text-[10px] font-bold text-white tabular-nums">
                    {unreadCount > 9 ? '9+' : unreadCount}
                  </span>
                )}
              </button>

              {notifOpen && (
                <div className="absolute right-0 mt-2 w-80 sm:w-96 paper-panel shadow-elevated animate-modal-in overflow-hidden z-50">
                  <div className="flex items-center justify-between border-b border-sand bg-cream/45 px-4 py-3">
                    <h3 className="text-sm font-bold text-ink">Notifications</h3>
                    {unreadCount > 0 && (
                      <button
                        type="button"
                        onClick={handleMarkAllRead}
                        className="text-xs font-semibold text-steel hover:underline inline-flex items-center gap-1"
                      >
                        <CheckCheck className="h-3.5 w-3.5" /> Mark all read
                      </button>
                    )}
                  </div>
                  <div className="max-h-80 overflow-y-auto divide-y divide-sand">
                    {notifications.length === 0 ? (
                      <p className="px-4 py-8 text-center text-xs text-ink-muted">No notifications at this time.</p>
                    ) : (
                      notifications.slice(0, 12).map((n) => (
                        <button
                          key={n.id}
                          type="button"
                          onClick={async () => {
                            if (!n.read) await handleMarkRead(n.id);
                            setNotifOpen(false);
                            navigate(notificationTargetRoute(n));
                          }}
                          className={`w-full text-left px-4 py-3 text-xs transition-colors hover:bg-cream/60 ${n.read ? 'bg-paper' : 'bg-steel-soft/40'}`}
                        >
                          <div className="flex items-start justify-between gap-2">
                            <p className={`font-semibold ${n.read ? 'text-ink-secondary' : 'text-ink'}`}>{n.title}</p>
                            {!n.read && (
                              <span className="h-2 w-2 rounded-full bg-steel shrink-0 mt-1" aria-label="Unread" />
                            )}
                          </div>
                          <p className="mt-0.5 text-ink-secondary leading-relaxed">{n.message}</p>
                          <p className="mt-1 text-[10px] text-ink-muted">{formatDateTime(n.createdAt)}</p>
                        </button>
                      ))
                    )}
                  </div>
                </div>
              )}
            </div>

            <button
              type="button"
              onClick={handleSignOut}
              className="hidden sm:inline-flex items-center gap-1.5 rounded-md border border-divider bg-paper px-3 py-1.5 text-xs font-semibold text-ink-secondary hover:bg-cream hover:text-ink transition-colors"
            >
              <LogOut className="h-3.5 w-3.5" /> Sign Out
            </button>
          </div>
        </header>

        <main className="flex-1 px-4 py-6 sm:px-6 sm:py-8 lg:px-10 max-w-[1440px] w-full mx-auto">
          <div key={location.pathname} className="animate-fade-up">
            {children}
          </div>
        </main>

        <footer className="border-t border-sand px-4 py-4 sm:px-6 lg:px-10 text-xs text-ink-muted">
          <div className="max-w-[1440px] mx-auto flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
            <span>FulfillIQ — Enterprise Fulfilment &amp; Supply Chain Operations</span>
            <span>Inventory synchronised · Order services available</span>
          </div>
        </footer>
      </div>
    </div>
  );
}
