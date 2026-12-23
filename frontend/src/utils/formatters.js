const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const numberFormatter = new Intl.NumberFormat('en-IN');

export function formatCurrency(value) {
  const num = Number(value);
  if (Number.isNaN(num)) return '₹0.00';
  return inrFormatter.format(num);
}

export function formatNumber(value) {
  const num = Number(value);
  if (Number.isNaN(num)) return '0';
  return numberFormatter.format(num);
}

export function formatDistance(km) {
  const num = Number(km);
  if (Number.isNaN(num)) return '—';
  return `${num.toFixed(1)} km`;
}

export function formatScore(score) {
  if (score === null || score === undefined) return '—';
  const num = Number(score);
  if (Number.isNaN(num)) return '—';
  return num.toFixed(4);
}

export function formatDateTime(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatDateShort(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  });
}

export const LOW_STOCK_THRESHOLD = 5;

export function getStockState(available) {
  if (available <= 0) return { key: 'out', label: 'Out of Stock', tone: 'danger' };
  if (available <= LOW_STOCK_THRESHOLD) return { key: 'low', label: 'Low Stock', tone: 'warning' };
  return { key: 'healthy', label: 'In Stock', tone: 'success' };
}

export function getOrderStatusMeta(status) {
  switch (status) {
    case 'ALLOCATED':
      return { label: 'Allocated', tone: 'info', color: '#2C5270' };
    case 'RESERVED':
      return { label: 'Reserved', tone: 'info', color: '#2C5270' };
    case 'PICKING':
      return { label: 'Picking', tone: 'warning', color: '#9A6B2F' };
    case 'PACKED':
      return { label: 'Packed', tone: 'teal', color: '#2F6F6B' };
    case 'DISPATCHED':
      return { label: 'Dispatched', tone: 'teal', color: '#2F6F6B' };
    case 'IN_TRANSIT':
      return { label: 'In Transit', tone: 'info', color: '#3E6B8A' };
    case 'DELIVERED':
      return { label: 'Delivered', tone: 'success', color: '#3D6B52' };
    case 'RETURN_REQUESTED':
      return { label: 'Return Requested', tone: 'warning', color: '#9A6B2F' };
    case 'RETURNED':
      return { label: 'Returned', tone: 'neutral', color: '#52606D' };
    case 'CANCELLED':
      return { label: 'Cancelled', tone: 'danger', color: '#9B3B3B' };
    default:
      return { label: status || 'Unknown', tone: 'neutral', color: '#7B8794' };
  }
}

export function getTransferStatusMeta(status) {
  switch (status) {
    case 'REQUESTED':
      return { label: 'Pending Approval', tone: 'warning' };
    case 'APPROVED':
      return { label: 'Approved', tone: 'info' };
    case 'DISPATCHED':
      return { label: 'In Transit', tone: 'teal' };
    case 'RECEIVED':
      return { label: 'Received', tone: 'success' };
    case 'REJECTED':
      return { label: 'Rejected', tone: 'danger' };
    default:
      return { label: status || 'Unknown', tone: 'neutral' };
  }
}

export function getShipmentStatusMeta(status) {
  switch (status) {
    case 'DISPATCHED':
      return { label: 'Dispatched', tone: 'info' };
    case 'IN_TRANSIT':
      return { label: 'In Transit', tone: 'teal' };
    case 'OUT_FOR_DELIVERY':
      return { label: 'Out for Delivery', tone: 'warning' };
    case 'DELAYED':
      return { label: 'Delayed', tone: 'danger' };
    case 'DELIVERED':
      return { label: 'Delivered', tone: 'success' };
    default:
      return { label: status || 'Unknown', tone: 'neutral' };
  }
}

export function formatPaymentMethod(method) {
  switch (method) {
    case 'CASH_ON_DELIVERY':
      return 'Cash on Delivery';
    case 'ONLINE_PENDING':
      return 'Online Payment (Pending Setup)';
    default:
      return method ? String(method).replaceAll('_', ' ') : 'Cash on Delivery';
  }
}

export function getPaymentStatusMeta(status) {
  switch (status) {
    case 'CONFIRMED':
      return { label: 'Confirmed', tone: 'success' };
    case 'COD_PENDING':
      return { label: 'COD Pending', tone: 'info' };
    case 'PAYMENT_PENDING':
      return { label: 'Payment Pending', tone: 'warning' };
    case 'FAILED':
      return { label: 'Failed', tone: 'danger' };
    default:
      return { label: status ? String(status).replaceAll('_', ' ') : 'Pending', tone: 'neutral' };
  }
}

export function getDefaultRouteForRole(role) {
  switch (role) {
    case 'CUSTOMER':
      return '/shop';
    case 'ANALYST':
      return '/analytics';
    case 'FULFILMENT_OPERATOR':
      return '/orders';
    case 'INVENTORY_MANAGER':
      return '/inventory';
    default:
      return '/';
  }
}
