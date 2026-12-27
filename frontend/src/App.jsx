import { Routes, Route, Navigate, Link } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { useAuth } from './context/AuthContext';
import { getDefaultRouteForRole } from './utils/formatters';
import AppShell from './components/AppShell';
import LoginPage from './pages/LoginPage';
import DashboardPage from './pages/DashboardPage';
import WarehousesPage from './pages/WarehousesPage';
import InventoryPage from './pages/InventoryPage';
import TransfersPage from './pages/TransfersPage';
import AllocationEnginePage from './pages/AllocationEnginePage';
import ShopPage from './pages/ShopPage';
import CreateOrderPage from './pages/CreateOrderPage';
import OrdersPage from './pages/OrdersPage';
import ShipmentsPage from './pages/ShipmentsPage';
import AnalyticsPage from './pages/AnalyticsPage';
import AdminPage from './pages/AdminPage';
import ProfilePage from './pages/ProfilePage';

function ProtectedRoute({ children, roles }) {
  const { isAuthenticated, initializing, user } = useAuth();
  if (initializing) {
    return (
      <div className="min-h-screen bg-ivory flex items-center justify-center">
        <p className="text-sm text-ink-secondary tracking-[0.06em] uppercase">Loading workspace…</p>
      </div>
    );
  }
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  if (roles && !roles.includes(user.role)) {
    return (
      <AppShell>
        <div className="max-w-lg mx-auto my-12 paper-panel border-l-4 border-l-burgundy p-8 space-y-4">
          <div className="flex items-center gap-3 text-burgundy">
            <ShieldAlert className="h-6 w-6 shrink-0" />
            <div>
              <p className="text-[11px] uppercase tracking-[0.12em] font-semibold">Authorization Required · 403</p>
              <h1 className="text-2xl font-bold text-ink">Access Denied</h1>
            </div>
          </div>
          <p className="text-sm text-ink-secondary leading-relaxed">
            Your current role does not have permission to view this section or perform operations outside your assigned scope.
          </p>
          <div className="pt-2">
            <Link to={getDefaultRouteForRole(user.role)} className="btn-primary text-sm">
              Return to Authorized Workspace
            </Link>
          </div>
        </div>
      </AppShell>
    );
  }
  return <AppShell>{children}</AppShell>;
}

export default function App() {
  const { isAuthenticated, user } = useAuth();
  const homeRoute = getDefaultRouteForRole(user?.role);
  return (
    <Routes>
      <Route path="/login" element={isAuthenticated ? <Navigate to={homeRoute} replace /> : <LoginPage initialMode="login" />} />
      <Route path="/register" element={isAuthenticated ? <Navigate to={homeRoute} replace /> : <LoginPage initialMode="register" />} />
      <Route path="/" element={<ProtectedRoute><DashboardPage /></ProtectedRoute>} />
      <Route
        path="/shop"
        element={<ProtectedRoute roles={['CUSTOMER']}><ShopPage /></ProtectedRoute>}
      />
      <Route
        path="/warehouses"
        element={<ProtectedRoute roles={['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST']}><WarehousesPage /></ProtectedRoute>}
      />
      <Route
        path="/inventory"
        element={<ProtectedRoute roles={['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'FULFILMENT_OPERATOR', 'ANALYST']}><InventoryPage /></ProtectedRoute>}
      />
      <Route
        path="/transfers"
        element={<ProtectedRoute roles={['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'ANALYST']}><TransfersPage /></ProtectedRoute>}
      />
      <Route
        path="/allocation"
        element={<ProtectedRoute roles={['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'ANALYST']}><AllocationEnginePage /></ProtectedRoute>}
      />
      <Route
        path="/orders/new"
        element={<ProtectedRoute roles={['CUSTOMER']}><CreateOrderPage /></ProtectedRoute>}
      />
      <Route path="/orders" element={<ProtectedRoute><OrdersPage /></ProtectedRoute>} />
      <Route path="/shipments" element={<ProtectedRoute><ShipmentsPage /></ProtectedRoute>} />
      <Route
        path="/analytics"
        element={<ProtectedRoute roles={['SUPER_ADMIN', 'OPERATIONS_MANAGER', 'WAREHOUSE_MANAGER', 'INVENTORY_MANAGER', 'ANALYST']}><AnalyticsPage /></ProtectedRoute>}
      />
      <Route
        path="/admin"
        element={<ProtectedRoute roles={['SUPER_ADMIN', 'OPERATIONS_MANAGER']}><AdminPage /></ProtectedRoute>}
      />
      <Route path="/profile" element={<ProtectedRoute><ProfilePage /></ProtectedRoute>} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
