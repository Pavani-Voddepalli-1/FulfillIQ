import { apiClient } from './client';

export const fulfillIqApi = {
  // Service Status
  getHealth: async () => (await apiClient.get('/health')).data,

  // Auth & Profile
  getProviders: async () => (await apiClient.get('/auth/providers')).data,
  getRegistrationOptions: async () => (await apiClient.get('/auth/registration-options')).data,
  login: async (payload) => (await apiClient.post('/auth/login', payload)).data,
  googleLogin: async (idToken) => (await apiClient.post('/auth/google', { idToken })).data,
  register: async (payload) => (await apiClient.post('/auth/register', payload)).data,
  getMe: async () => (await apiClient.get('/auth/me')).data,
  updateProfile: async (payload) => (await apiClient.put('/auth/profile', payload)).data,
  changePassword: async (payload) => (await apiClient.post('/auth/change-password', payload)).data,
  forgotPassword: async (email) => (await apiClient.post('/auth/forgot-password', { email })).data,
  resetPassword: async (payload) => (await apiClient.post('/auth/reset-password', payload)).data,

  // Admin User Management
  listUsers: async (params = {}) => {
    const clean = {};
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null && String(v).trim() !== '' && v !== 'ALL') {
        clean[k] = v;
      }
    });
    return (await apiClient.get('/admin/users', { params: clean })).data;
  },
  getAdminUserSummary: async () => (await apiClient.get('/admin/users/summary')).data,
  getAdminUserDetail: async (id) => (await apiClient.get(`/admin/users/${id}/detail`)).data,
  createUser: async (payload) => (await apiClient.post('/admin/users', payload)).data,
  approveUser: async (id, warehouseIds = null) =>
    (await apiClient.post(`/admin/users/${id}/approve`, warehouseIds ? { warehouseIds } : {})).data,
  rejectUser: async (id, reason) => (await apiClient.post(`/admin/users/${id}/reject`, { reason })).data,
  updateUserStatus: async (id, status) => (await apiClient.put(`/admin/users/${id}/status`, { status })).data,
  updateUserRole: async (id, role) => (await apiClient.put(`/admin/users/${id}/role`, { role })).data,
  updateUserWarehouses: async (id, warehouseIds) =>
    (await apiClient.put(`/admin/users/${id}/warehouses`, { warehouseIds })).data,

  // Audit & Notifications
  getAuditLogs: async (params = {}) => (await apiClient.get('/audit-logs', { params })).data,
  getNotifications: async () => (await apiClient.get('/notifications')).data,
  markNotificationRead: async (id) => (await apiClient.post(`/notifications/${id}/read`)).data,
  markAllNotificationsRead: async () => (await apiClient.post('/notifications/read-all')).data,
  getEmailStatus: async () => (await apiClient.get('/notifications/email-status')).data,

  // Warehouses
  getWarehouses: async () => (await apiClient.get('/warehouses')).data,
  getWarehouse: async (id) => (await apiClient.get(`/warehouses/${id}`)).data,
  getWarehouseStaff: async (id) => (await apiClient.get(`/warehouses/${id}/staff`)).data,
  createWarehouse: async (payload) => (await apiClient.post('/warehouses', payload)).data,
  updateWarehouse: async (id, payload) => (await apiClient.put(`/warehouses/${id}`, payload)).data,

  // Products
  getProducts: async () => (await apiClient.get('/products')).data,
  createProduct: async (payload) => (await apiClient.post('/products', payload)).data,
  updateProduct: async (id, payload) => (await apiClient.put(`/products/${id}`, payload)).data,

  // Inventory & Movements
  getInventory: async (params = {}) => (await apiClient.get('/inventory', { params })).data,
  upsertInventory: async (payload) => (await apiClient.put('/inventory', payload)).data,
  adjustInventory: async (payload) => (await apiClient.post('/inventory/adjust', payload)).data,
  getInventoryMovements: async (params = {}) => (await apiClient.get('/inventory/movements', { params })).data,

  // Transfers
  getTransfers: async (params = {}) => (await apiClient.get('/transfers', { params })).data,
  getTransferHubOptions: async () => (await apiClient.get('/transfers/hub-options')).data,
  createTransfer: async (payload) => (await apiClient.post('/transfers', payload)).data,
  approveTransfer: async (id) => (await apiClient.post(`/transfers/${id}/approve`)).data,
  rejectTransfer: async (id, reason) => (await apiClient.post(`/transfers/${id}/reject`, { reason })).data,
  dispatchTransfer: async (id) => (await apiClient.post(`/transfers/${id}/dispatch`)).data,
  receiveTransfer: async (id) => (await apiClient.post(`/transfers/${id}/receive`)).data,

  // Allocation Engine
  previewAllocation: async (items) => (await apiClient.post('/allocation/preview', { items })).data,

  // Orders & Lifecycle
  getOrders: async (params = {}) => {
    const clean = {};
    if (params.customerEmail) clean.customerEmail = params.customerEmail;
    if (params.status && params.status !== 'ALL') clean.status = params.status;
    return (await apiClient.get('/orders', { params: clean })).data;
  },
  getOrderById: async (id) => (await apiClient.get(`/orders/${id}`)).data,
  placeOrder: async (payload) => (await apiClient.post('/orders', payload)).data,
  startPicking: async (id) => (await apiClient.post(`/orders/${id}/start-picking`)).data,
  packOrder: async (id) => (await apiClient.post(`/orders/${id}/pack`)).data,
  dispatchOrder: async (id, payload) => (await apiClient.post(`/orders/${id}/dispatch`, payload)).data,
  cancelOrder: async (id, reason) => (await apiClient.post(`/orders/${id}/cancel`, { reason })).data,
  requestReturn: async (id, reason) => (await apiClient.post(`/orders/${id}/request-return`, { reason })).data,
  processReturn: async (id, payload) => (await apiClient.post(`/orders/${id}/process-return`, payload)).data,

  // Shipments
  getShipments: async (params = {}) => {
    const clean = {};
    if (params.status && params.status !== 'ALL') clean.status = params.status;
    return (await apiClient.get('/shipments', { params: clean })).data;
  },
  trackShipment: async (ref) => (await apiClient.get(`/shipments/track/${encodeURIComponent(ref)}`)).data,
  updateShipmentStatus: async (id, payload) => (await apiClient.post(`/shipments/${id}/status`, payload)).data,

  // Analytics & Forecasting
  getAnalyticsSummary: async () => (await apiClient.get('/analytics/summary')).data,
  getForecasts: async () => (await apiClient.get('/analytics/forecasts')).data,
  downloadOrdersCsv: async () => {
    const response = await apiClient.get('/analytics/export/orders.csv', { responseType: 'blob' });
    const url = window.URL.createObjectURL(new Blob([response.data], { type: 'text/csv' }));
    const link = document.createElement('a');
    link.href = url;
    link.setAttribute('download', 'fulfilliq-orders-report.csv');
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
  },
};
