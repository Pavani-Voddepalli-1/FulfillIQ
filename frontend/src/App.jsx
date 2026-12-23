import { Routes, Route, Navigate } from 'react-router-dom';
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
    return <Navigate to="/" replace />;
  }
  return <AppShell>{children}</AppShell>;
}

export default function App() {
  const { isAuthenticated, user } = useAuth();
  const homeRoute = getDefaultRouteForRole(user?.role);
  return (
    <Routes>
      <Route path="/login" element={isAuthenticated ? <Navigate to={homeRoute} replace /> : <LoginPage />} />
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
