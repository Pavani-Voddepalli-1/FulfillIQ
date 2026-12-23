import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ShieldCheck,
  Users,
  UserCog,
  UserCheck,
  History,
  Mail,
  Settings2,
  Plus,
  Search,
  Eye,
  CheckCircle2,
  XCircle,
  Ban,
  RotateCcw,
  Warehouse,
} from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { ROLE_LABELS, useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import PasswordInput from '../components/PasswordInput';
import StatusBadge from '../components/StatusBadge';
import Modal from '../components/Modal';
import Drawer from '../components/Drawer';
import ErrorBanner from '../components/ErrorBanner';
import { TableSkeleton } from '../components/Skeletons';
import { formatCurrency, formatDateTime, getOrderStatusMeta } from '../utils/formatters';

const ALL_ROLES = [
  'SUPER_ADMIN',
  'OPERATIONS_MANAGER',
  'WAREHOUSE_MANAGER',
  'INVENTORY_MANAGER',
  'FULFILMENT_OPERATOR',
  'ANALYST',
  'CUSTOMER',
];

const STAFF_ROLES = [
  'OPERATIONS_MANAGER',
  'WAREHOUSE_MANAGER',
  'INVENTORY_MANAGER',
  'FULFILMENT_OPERATOR',
  'ANALYST',
];

const STATUS_OPTIONS = [
  { value: 'ALL', label: 'All Statuses' },
  { value: 'ACTIVE', label: 'Active' },
  { value: 'PENDING_APPROVAL', label: 'Pending Approval' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'SUSPENDED', label: 'Suspended' },
  { value: 'DEACTIVATED', label: 'Deactivated' },
];

const AUDIT_CATEGORIES = [
  { value: 'ALL', label: 'All Events' },
  { value: 'USER_', label: 'User Management' },
  { value: 'AUTH_', label: 'Authentication' },
  { value: 'PASSWORD_', label: 'Password Events' },
  { value: 'SUPER_ADMIN_', label: 'Privilege Protections' },
  { value: 'ADMIN_ACTION_', label: 'Denied Actions' },
];

function statusTone(status) {
  switch (status) {
    case 'ACTIVE': return 'success';
    case 'PENDING_APPROVAL': return 'warning';
    case 'REJECTED': return 'danger';
    case 'SUSPENDED': return 'danger';
    case 'DEACTIVATED': return 'neutral';
    default: return 'neutral';
  }
}

function formatStatusLabel(status) {
  return String(status || '').replaceAll('_', ' ');
}

export default function AdminPage() {
  const { user: currentUser, hasRole } = useAuth();
  const isSuperAdmin = hasRole('SUPER_ADMIN');
  const toast = useToast();

  const [tab, setTab] = useState(isSuperAdmin ? 'users' : 'audit');
  const [users, setUsers] = useState([]);
  const [summary, setSummary] = useState(null);
  const [warehouses, setWarehouses] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [emailStatus, setEmailStatus] = useState({ smtpConfigured: false, recentLogs: [] });
  const [providers, setProviders] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Filters
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [dateFrom, setDateFrom] = useState('');
  const [dateTo, setDateTo] = useState('');
  const [auditFilter, setAuditFilter] = useState('ALL');

  // Modals & Drawers
  const [createOpen, setCreateOpen] = useState(false);
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    phone: '',
    password: '',
    role: 'WAREHOUSE_MANAGER',
    warehouseIds: [],
  });
  const [saving, setSaving] = useState(false);

  const [whTarget, setWhTarget] = useState(null);
  const [selectedWhIds, setSelectedWhIds] = useState([]);

  const [roleChangeTarget, setRoleChangeTarget] = useState(null); // { user, nextRole }
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');
  const [reviewTarget, setReviewTarget] = useState(null);
  const [reviewWhIds, setReviewWhIds] = useState([]);

  const [detailTarget, setDetailTarget] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const promises = [
        fulfillIqApi.getAuditLogs(),
        fulfillIqApi.getEmailStatus(),
        fulfillIqApi.getProviders(),
      ];
      if (isSuperAdmin) {
        promises.push(
          fulfillIqApi.listUsers(),
          fulfillIqApi.getAdminUserSummary(),
          fulfillIqApi.getWarehouses()
        );
      }
      const [auditRes, emailRes, providerRes, usersRes, summaryRes, whRes] = await Promise.all(promises);
      setAuditLogs(auditRes || []);
      setEmailStatus(emailRes || { smtpConfigured: false, recentLogs: [] });
      setProviders(providerRes || null);
      if (isSuperAdmin) {
        setUsers(usersRes || []);
        setSummary(summaryRes || null);
        setWarehouses(whRes || []);
      }
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [isSuperAdmin]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filteredUsers = useMemo(() => {
    const q = search.trim().toLowerCase();
    const fromMs = dateFrom ? new Date(`${dateFrom}T00:00:00Z`).getTime() : null;
    const toMs = dateTo ? new Date(`${dateTo}T23:59:59Z`).getTime() : null;

    return users.filter((u) => {
      if (tab === 'managers' && !STAFF_ROLES.includes(u.role)) return false;
      if (tab === 'customers' && u.role !== 'CUSTOMER') return false;
      if (tab === 'users' && roleFilter !== 'ALL' && u.role !== roleFilter) return false;
      if (statusFilter !== 'ALL' && u.status !== statusFilter) return false;
      if (q && !u.fullName.toLowerCase().includes(q) && !u.email.toLowerCase().includes(q)) return false;
      if (fromMs !== null && new Date(u.createdAt).getTime() < fromMs) return false;
      if (toMs !== null && new Date(u.createdAt).getTime() > toMs) return false;
      return true;
    });
  }, [users, tab, search, roleFilter, statusFilter, dateFrom, dateTo]);

  const filteredAuditLogs = useMemo(() => {
    if (auditFilter === 'ALL') return auditLogs;
    return auditLogs.filter((l) => String(l.action || '').startsWith(auditFilter));
  }, [auditLogs, auditFilter]);

  const openUserDetail = async (targetUser) => {
    setDetailTarget({ user: targetUser, activity: [], orders: [] });
    setDetailLoading(true);
    try {
      const detail = await fulfillIqApi.getAdminUserDetail(targetUser.id);
      setDetailTarget(detail);
    } catch (err) {
      toast.error('Could not load details', extractApiError(err).message);
    } finally {
      setDetailLoading(false);
    }
  };

  const handleCreateUser = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await fulfillIqApi.createUser({
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        phone: form.phone.trim() || null,
        password: form.password,
        role: form.role,
        warehouseIds: form.warehouseIds.map(Number),
      });
      toast.success('Account created', `${form.email} is active as ${ROLE_LABELS[form.role]}.`);
      setCreateOpen(false);
      setForm({ fullName: '', email: '', phone: '', password: '', role: 'WAREHOUSE_MANAGER', warehouseIds: [] });
      await loadData();
    } catch (err) {
      toast.error('Failed to create user', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const openReviewModal = (u) => {
    setReviewTarget(u);
    if (u.requestedWarehouseCode) {
      const match = warehouses.find((w) => w.code === u.requestedWarehouseCode);
      setReviewWhIds(match ? [match.id] : []);
    } else {
      setReviewWhIds((u.assignedWarehouses || []).map((w) => w.id));
    }
  };

  const handleApprove = async (u, warehouseIds = null) => {
    try {
      await fulfillIqApi.approveUser(u.id, warehouseIds);
      toast.success('Request approved', `${u.email} is now active.`);
      setReviewTarget(null);
      await loadData();
    } catch (err) {
      toast.error('Approval failed', extractApiError(err).message);
    }
  };

  const handleConfirmReject = async (e) => {
    e.preventDefault();
    if (!rejectTarget) return;
    try {
      await fulfillIqApi.rejectUser(rejectTarget.id, rejectReason.trim() || 'Declined by administrator.');
      toast.success('Request rejected', `${rejectTarget.email} has been marked rejected.`);
      setRejectTarget(null);
      setRejectReason('');
      await loadData();
    } catch (err) {
      toast.error('Rejection failed', extractApiError(err).message);
    }
  };

  const handleStatusChange = async (u, status) => {
    try {
      await fulfillIqApi.updateUserStatus(u.id, status);
      toast.success('Account updated', `${u.email} is now ${formatStatusLabel(status)}.`);
      await loadData();
    } catch (err) {
      toast.error('Update failed', extractApiError(err).message);
    }
  };

  const handleConfirmRoleChange = async () => {
    if (!roleChangeTarget) return;
    const { user, nextRole } = roleChangeTarget;
    try {
      await fulfillIqApi.updateUserRole(user.id, nextRole);
      toast.success('Role updated', `${user.email} assigned ${ROLE_LABELS[nextRole]}.`);
      setRoleChangeTarget(null);
      await loadData();
    } catch (err) {
      toast.error('Role update denied', extractApiError(err).message);
      setRoleChangeTarget(null);
    }
  };

  const handleSaveWarehouses = async (e) => {
    e.preventDefault();
    try {
      await fulfillIqApi.updateUserWarehouses(whTarget.id, selectedWhIds.map(Number));
      toast.success('Assignments saved', `Updated warehouse access for ${whTarget.email}.`);
      setWhTarget(null);
      await loadData();
    } catch (err) {
      toast.error('Assignment failed', extractApiError(err).message);
    }
  };

  const toggleWhSelection = (id, list, setter) => {
    setter(list.includes(id) ? list.filter((x) => x !== id) : [...list, id]);
  };

  const showUserControls = isSuperAdmin && ['users', 'managers', 'customers'].includes(tab);

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Central Governance & Security"
        title="Platform Administration"
        description={
          isSuperAdmin
            ? 'Oversee user accounts, staff approvals, manager assignments, customer status, audit activity, and platform configuration.'
            : 'Review operational audit history and outbound email service status.'
        }
        actions={
          isSuperAdmin && (
            <button type="button" onClick={() => setCreateOpen(true)} className="btn-primary">
              <Plus className="h-4 w-4" /> Create Staff Account
            </button>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadData} />}

      {/* KPI Strip for Super Admin */}
      {isSuperAdmin && summary && (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          {[
            { label: 'Total Users', value: summary.totalUsers, note: `${summary.activeUsers} active` },
            { label: 'Pending Approvals', value: summary.pendingApprovals, note: 'Staff requests' },
            { label: 'Managers & Staff', value: summary.managersAndStaff, note: `${summary.superAdmins} admin(s)` },
            { label: 'Customers', value: summary.customers, note: 'Registered buyers' },
            { label: 'Restricted Accounts', value: summary.suspendedUsers + summary.rejectedUsers + summary.deactivatedUsers, note: `${summary.rejectedUsers} rejected · ${summary.suspendedUsers} suspended` },
          ].map((stat) => (
            <div key={stat.label} className="paper-panel p-4">
              <p className="text-[10px] uppercase tracking-[0.1em] font-semibold text-ink-muted">{stat.label}</p>
              <p className="mt-1.5 text-2xl font-bold text-ink tabular-nums">{stat.value}</p>
              <p className="mt-0.5 text-[11px] text-ink-secondary">{stat.note}</p>
            </div>
          ))}
        </div>
      )}

      {/* Navigation Tabs */}
      <div className="flex flex-wrap gap-1.5 rounded-md border border-divider bg-cream/60 p-1 w-fit max-w-full">
        {isSuperAdmin && (
          <>
            <button
              type="button"
              onClick={() => { setTab('users'); setRoleFilter('ALL'); }}
              className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs sm:text-sm font-semibold ${
                tab === 'users' ? 'bg-paper text-steel shadow-sm border border-sand' : 'text-ink-secondary hover:text-ink'
              }`}
            >
              <Users className="h-4 w-4" /> All Users ({users.length})
            </button>
            <button
              type="button"
              onClick={() => setTab('managers')}
              className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs sm:text-sm font-semibold ${
                tab === 'managers' ? 'bg-paper text-steel shadow-sm border border-sand' : 'text-ink-secondary hover:text-ink'
              }`}
            >
              <UserCog className="h-4 w-4" /> Managers &amp; Staff
            </button>
            <button
              type="button"
              onClick={() => setTab('customers')}
              className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs sm:text-sm font-semibold ${
                tab === 'customers' ? 'bg-paper text-steel shadow-sm border border-sand' : 'text-ink-secondary hover:text-ink'
              }`}
            >
              <UserCheck className="h-4 w-4" /> Customers
            </button>
          </>
        )}
        <button
          type="button"
          onClick={() => setTab('audit')}
          className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs sm:text-sm font-semibold ${
            tab === 'audit' ? 'bg-paper text-steel shadow-sm border border-sand' : 'text-ink-secondary hover:text-ink'
          }`}
        >
          <History className="h-4 w-4" /> Audit &amp; Security ({auditLogs.length})
        </button>
        <button
          type="button"
          onClick={() => setTab('email')}
          className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs sm:text-sm font-semibold ${
            tab === 'email' ? 'bg-paper text-steel shadow-sm border border-sand' : 'text-ink-secondary hover:text-ink'
          }`}
        >
          <Mail className="h-4 w-4" /> Email Status ({emailStatus.recentLogs?.length || 0})
        </button>
        {isSuperAdmin && (
          <button
            type="button"
            onClick={() => setTab('settings')}
            className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs sm:text-sm font-semibold ${
              tab === 'settings' ? 'bg-paper text-steel shadow-sm border border-sand' : 'text-ink-secondary hover:text-ink'
            }`}
          >
            <Settings2 className="h-4 w-4" /> Platform Settings
          </button>
        )}
      </div>

      {/* Filters for User/Manager/Customer Tabs */}
      {showUserControls && (
        <div className="paper-panel p-4 flex flex-wrap items-end gap-3">
          <div className="flex-1 min-w-[200px]">
            <label htmlFor="admin-search" className="field-label mb-1">Search Name or Email</label>
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
              <input
                id="admin-search"
                type="search"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search users…"
                className="field-input pl-9 py-1.5 text-sm"
              />
            </div>
          </div>

          {tab === 'users' && (
            <div>
              <label htmlFor="admin-role-filter" className="field-label mb-1">Role</label>
              <select id="admin-role-filter" value={roleFilter} onChange={(e) => setRoleFilter(e.target.value)} className="field-input py-1.5 text-sm w-auto">
                <option value="ALL">All Roles</option>
                {ALL_ROLES.map((r) => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}
              </select>
            </div>
          )}

          <div>
            <label htmlFor="admin-status-filter" className="field-label mb-1">Status</label>
            <select id="admin-status-filter" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="field-input py-1.5 text-sm w-auto">
              {STATUS_OPTIONS.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
            </select>
          </div>

          <div>
            <label htmlFor="admin-from" className="field-label mb-1">Registered From</label>
            <input id="admin-from" type="date" value={dateFrom} onChange={(e) => setDateFrom(e.target.value)} className="field-input py-1.5 text-sm w-auto" />
          </div>

          <div>
            <label htmlFor="admin-to" className="field-label mb-1">To</label>
            <input id="admin-to" type="date" value={dateTo} onChange={(e) => setDateTo(e.target.value)} className="field-input py-1.5 text-sm w-auto" />
          </div>

          {(search || roleFilter !== 'ALL' || statusFilter !== 'ALL' || dateFrom || dateTo) && (
            <button
              type="button"
              onClick={() => { setSearch(''); setRoleFilter('ALL'); setStatusFilter('ALL'); setDateFrom(''); setDateTo(''); }}
              className="btn-ghost text-xs font-semibold text-steel py-1.5"
            >
              Reset
            </button>
          )}
        </div>
      )}

      {loading ? (
        <TableSkeleton rows={5} columns={5} />
      ) : showUserControls ? (
        <div className="paper-panel overflow-x-auto">
          <table className="w-full text-left border-collapse table-auto">
            <thead>
              <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                <th className="py-3 px-3 xl:px-4 font-semibold">User</th>
                <th className="py-3 px-3 xl:px-4 font-semibold">Role</th>
                <th className="py-3 px-3 xl:px-4 font-semibold">Status</th>
                {tab !== 'customers' && <th className="py-3 px-3 xl:px-4 font-semibold">Assigned Hubs</th>}
                <th className="py-3 px-3 xl:px-4 font-semibold text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-sand text-xs lg:text-sm">
              {filteredUsers.length === 0 ? (
                <tr>
                  <td colSpan={tab === 'customers' ? 4 : 5} className="py-8 px-5 text-center text-ink-muted">
                    No matching accounts found.
                  </td>
                </tr>
              ) : (
                filteredUsers.map((u) => {
                  const isSelf = currentUser?.id === u.id;
                  return (
                    <tr key={u.id} className="hover:bg-cream/30 transition-colors">
                      <td className="py-3 px-3 xl:px-4 min-w-0">
                        <p className="font-bold text-ink">
                          {u.fullName} {isSelf && <span className="text-[10px] uppercase tracking-wide text-steel font-semibold">(You)</span>}
                        </p>
                        <p className="text-[11px] text-ink-muted break-all">{u.email}</p>
                        <p className="text-[10px] text-ink-muted">Joined {formatDateTime(u.createdAt)} · {u.authProvider || 'LOCAL'}</p>
                      </td>
                      <td className="py-3 px-3 xl:px-4">
                        <select
                          value={u.role}
                          disabled={isSelf}
                          title={isSelf ? 'You cannot modify your own role' : 'Change role (confirmation required)'}
                          onChange={(e) => {
                            if (e.target.value !== u.role) {
                              setRoleChangeTarget({ user: u, nextRole: e.target.value });
                            }
                          }}
                          className="field-input py-1 text-xs w-auto disabled:opacity-60 disabled:cursor-not-allowed"
                        >
                          {ALL_ROLES.map((r) => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}
                        </select>
                      </td>
                      <td className="py-3 px-3 xl:px-4 whitespace-nowrap">
                        <StatusBadge tone={statusTone(u.status)}>{formatStatusLabel(u.status)}</StatusBadge>
                      </td>
                      {tab !== 'customers' && (
                        <td className="py-3 px-3 xl:px-4">
                          <div className="flex flex-wrap items-center gap-1">
                            {(u.assignedWarehouses || []).length === 0 ? (
                              <span className="text-[11px] text-ink-muted">Global / None</span>
                            ) : (
                              u.assignedWarehouses.map((w) => (
                                <span key={w.id} className="rounded bg-steel-soft px-2 py-0.5 text-[10px] font-semibold text-steel">
                                  {w.code}
                                </span>
                              ))
                            )}
                            <button
                              type="button"
                              onClick={() => {
                                setWhTarget(u);
                                setSelectedWhIds((u.assignedWarehouses || []).map((w) => w.id));
                              }}
                              className="text-[11px] font-semibold text-steel hover:underline ml-1"
                            >
                              Edit
                            </button>
                          </div>
                        </td>
                      )}
                      <td className="py-3 px-3 xl:px-4 text-right whitespace-nowrap">
                        <div className="inline-flex flex-wrap justify-end items-center gap-1">
                          <button
                            type="button"
                            onClick={() => openUserDetail(u)}
                            className="btn-ghost text-xs font-semibold text-steel px-2 py-1"
                            title="View profile & activity"
                          >
                            <Eye className="h-3.5 w-3.5" /> View
                          </button>
                          {u.status === 'PENDING_APPROVAL' && (
                            <button
                              type="button"
                              onClick={() => openReviewModal(u)}
                              className="btn-ghost text-xs font-semibold text-botanical hover:bg-botanical-soft px-2 py-1"
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" /> Review
                            </button>
                          )}
                          {u.status !== 'ACTIVE' && u.status !== 'PENDING_APPROVAL' && (
                            <button
                              type="button"
                              onClick={() => handleStatusChange(u, 'ACTIVE')}
                              className="btn-ghost text-xs font-semibold text-botanical hover:bg-botanical-soft px-2 py-1"
                            >
                              <RotateCcw className="h-3.5 w-3.5" /> Reactivate
                            </button>
                          )}
                          {u.status === 'ACTIVE' && !isSelf && (
                            <button
                              type="button"
                              onClick={() => handleStatusChange(u, 'SUSPENDED')}
                              className="btn-ghost text-xs font-semibold text-burgundy hover:bg-burgundy-soft px-2 py-1"
                            >
                              <Ban className="h-3.5 w-3.5" /> Suspend
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      ) : tab === 'email' ? (
        <div className="space-y-4">
          <div className="paper-panel p-5 flex items-center justify-between flex-wrap gap-3">
            <div>
              <h2 className="text-lg font-bold text-ink">Outbound Email Service</h2>
              <p className="text-xs text-ink-secondary mt-0.5">
                {emailStatus.smtpConfigured
                  ? 'Mail delivery is configured and sending messages normally.'
                  : 'Mail delivery is awaiting configuration. Messages are recorded below as pending configuration.'}
              </p>
            </div>
            <StatusBadge tone={emailStatus.smtpConfigured ? 'success' : 'warning'}>
              {emailStatus.smtpConfigured ? 'Configured' : 'Awaiting Setup'}
            </StatusBadge>
          </div>
          <div className="paper-panel overflow-x-auto">
            <table className="w-full text-left border-collapse table-fixed">
              <thead>
                <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                  <th className="py-3 px-2.5 xl:px-4 font-semibold w-[19%]">Timestamp</th>
                  <th className="py-3 px-2.5 xl:px-4 font-semibold w-[22%]">Recipient</th>
                  <th className="py-3 px-2.5 xl:px-4 font-semibold w-[20%]">Template</th>
                  <th className="py-3 px-2.5 xl:px-4 font-semibold w-[18%]">Status</th>
                  <th className="py-3 px-2.5 xl:px-4 font-semibold w-[21%]">Detail</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-sand text-xs">
                {(emailStatus.recentLogs || []).length === 0 ? (
                  <tr>
                    <td colSpan={5} className="py-8 px-5 text-center text-ink-muted">No outbound email events recorded yet.</td>
                  </tr>
                ) : (
                  emailStatus.recentLogs.map((l) => (
                    <tr key={l.id} className="hover:bg-cream/30 align-top">
                      <td className="py-3 px-2.5 xl:px-4 text-ink-muted [overflow-wrap:anywhere]">{formatDateTime(l.createdAt)}</td>
                      <td className="py-3 px-2.5 xl:px-4 font-semibold text-ink [overflow-wrap:anywhere]">{l.recipientEmail}</td>
                      <td className="py-3 px-2.5 xl:px-4 text-ink-secondary [overflow-wrap:anywhere]">{l.templateType}</td>
                      <td className="py-3 px-2.5 xl:px-4">
                        <StatusBadge tone={l.status === 'SENT' ? 'success' : l.status === 'FAILED' ? 'danger' : 'warning'} dot={false}>
                          {l.status === 'PENDING_CONFIGURATION' ? 'PENDING SETUP' : l.status}
                        </StatusBadge>
                      </td>
                      <td className="py-3 px-2.5 xl:px-4 text-ink-secondary [overflow-wrap:anywhere] leading-relaxed">{l.detail}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      ) : tab === 'settings' && isSuperAdmin ? (
        <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
          <div className="paper-panel p-6 space-y-4">
            <h2 className="text-lg font-bold text-ink">Connected Service Status</h2>
            <p className="text-xs text-ink-secondary leading-relaxed">
              Live operational status of optional external services. Unconfigured services operate safely in deferred mode without fake confirmations.
            </p>
            <dl className="divide-y divide-sand text-sm">
              {[
                { label: 'Google Sign-In', active: providers?.googleEnabled },
                { label: 'Outbound Email Service', active: providers?.smtpConfigured },
                { label: 'Online Payment Gateway', active: providers?.livePaymentGatewayConfigured },
                { label: 'External Carrier Tracking', active: providers?.liveCarrierTrackingConfigured },
              ].map((item) => (
                <div key={item.label} className="py-3 flex items-center justify-between gap-2">
                  <dt className="font-semibold text-ink">{item.label}</dt>
                  <dd>
                    <StatusBadge tone={item.active ? 'success' : 'warning'}>
                      {item.active ? 'Active' : 'Awaiting Setup'}
                    </StatusBadge>
                  </dd>
                </div>
              ))}
            </dl>
          </div>
          <div className="paper-panel p-6 space-y-4">
            <h2 className="text-lg font-bold text-ink">Network &amp; Governance Controls</h2>
            <p className="text-xs text-ink-secondary leading-relaxed">
              Manage regional warehouses, hub capacities, operational hours, and platform-wide inventory policies.
            </p>
            <div className="flex flex-wrap gap-2.5 pt-1">
              <Link to="/warehouses" className="btn-primary text-xs">
                <Warehouse className="h-4 w-4" /> Manage Warehouses
              </Link>
              <Link to="/inventory" className="btn-secondary text-xs">
                Review Inventory
              </Link>
            </div>
            <div className="rounded-md border border-sand bg-cream/40 p-3.5 text-xs text-ink-secondary space-y-1">
              <p className="font-bold text-ink">Active Security Policies</p>
              <p>· Only Admins can create, approve, or promote administrator accounts.</p>
              <p>· Self-demotion, self-suspension, and removing the last active Admin are blocked.</p>
              <p>· Warehouse Managers and Operators are restricted to their assigned hubs.</p>
            </div>
          </div>
        </div>
      ) : (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <label htmlFor="audit-category" className="text-xs font-semibold text-ink-secondary">Filter Events:</label>
              <select
                id="audit-category"
                value={auditFilter}
                onChange={(e) => setAuditFilter(e.target.value)}
                className="field-input py-1 text-xs w-auto"
              >
                {AUDIT_CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
              </select>
            </div>
            <p className="text-xs text-ink-muted tabular-nums">{filteredAuditLogs.length} record(s)</p>
          </div>
          <div className="paper-panel overflow-x-auto">
            <table className="w-full text-left border-collapse table-auto">
              <thead>
                <tr className="border-b border-sand bg-cream/45 text-[11px] uppercase tracking-[0.09em] text-ink-secondary">
                  <th className="py-3 px-3 xl:px-4 font-semibold">Timestamp</th>
                  <th className="py-3 px-3 xl:px-4 font-semibold">Actor</th>
                  <th className="py-3 px-3 xl:px-4 font-semibold">Action</th>
                  <th className="py-3 px-3 xl:px-4 font-semibold">Target</th>
                  <th className="py-3 px-3 xl:px-4 font-semibold">Outcome &amp; Summary</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-sand text-xs">
                {filteredAuditLogs.map((log) => (
                  <tr key={log.id} className="hover:bg-cream/30 align-top">
                    <td className="py-3 px-3 xl:px-4 text-ink-muted whitespace-nowrap">{formatDateTime(log.createdAt)}</td>
                    <td className="py-3 px-3 xl:px-4">
                      <p className="font-semibold text-ink [overflow-wrap:anywhere]">{log.actorEmail}</p>
                      <p className="text-[10px] text-ink-muted">{log.actorRole}</p>
                    </td>
                    <td className="py-3 px-3 xl:px-4"><StatusBadge tone={log.action?.includes('DENIED') || log.action?.includes('PROTECTED') ? 'danger' : 'info'} dot={false}>{log.action}</StatusBadge></td>
                    <td className="py-3 px-3 xl:px-4 text-ink-secondary whitespace-nowrap">{log.entityType} {log.entityId ? `#${log.entityId}` : ''}</td>
                    <td className="py-3 px-3 xl:px-4 text-ink-secondary leading-relaxed [overflow-wrap:anywhere]">{log.summary}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Create Staff Account Modal */}
      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create Staff Account">
        <form onSubmit={handleCreateUser} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="create-name" className="field-label">Full Name</label>
              <input id="create-name" type="text" value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} className="field-input" required />
            </div>
            <div>
              <label htmlFor="create-phone" className="field-label">Phone (optional)</label>
              <input id="create-phone" type="text" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className="field-input" />
            </div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="create-email" className="field-label">Email</label>
              <input id="create-email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className="field-input" required />
            </div>
            <div>
              <label htmlFor="create-password" className="field-label">Temporary Password (8+)</label>
              <PasswordInput
                id="create-password"
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                placeholder="Minimum 8 characters"
                autoComplete="new-password"
                required
                minLength={8}
              />
            </div>
          </div>
          <div>
            <label htmlFor="create-role" className="field-label">Role</label>
            <select id="create-role" value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })} className="field-input">
              {ALL_ROLES.map((r) => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}
            </select>
          </div>
          <div>
            <p className="field-label">Assigned Warehouses (optional)</p>
            <div className="flex flex-wrap gap-2">
              {warehouses.map((w) => {
                const active = form.warehouseIds.includes(w.id);
                return (
                  <button
                    key={w.id}
                    type="button"
                    onClick={() => toggleWhSelection(w.id, form.warehouseIds, (ids) => setForm({ ...form, warehouseIds: ids }))}
                    className={`rounded-md border px-3 py-1.5 text-xs font-semibold transition-colors ${
                      active ? 'bg-steel text-white border-steel' : 'bg-paper text-ink-secondary border-divider hover:bg-cream'
                    }`}
                  >
                    {w.code} — {w.city}
                  </button>
                );
              })}
            </div>
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setCreateOpen(false)} className="btn-secondary">Cancel</button>
            <button type="submit" disabled={saving} className="btn-primary">{saving ? 'Creating…' : 'Create Account'}</button>
          </div>
        </form>
      </Modal>

      {/* Role Change Confirmation Modal */}
      <Modal
        open={Boolean(roleChangeTarget)}
        onClose={() => setRoleChangeTarget(null)}
        title="Confirm Role Change"
        subtitle={roleChangeTarget?.user?.email}
        maxWidth="max-w-md"
      >
        {roleChangeTarget && (
          <div className="space-y-4 text-sm text-ink-secondary">
            <p>
              Change <strong className="text-ink">{roleChangeTarget.user.fullName}</strong> from{' '}
              <strong className="text-ink">{ROLE_LABELS[roleChangeTarget.user.role]}</strong> to{' '}
              <strong className="text-steel">{ROLE_LABELS[roleChangeTarget.nextRole]}</strong>?
            </p>
            {roleChangeTarget.nextRole === 'SUPER_ADMIN' && (
              <p className="rounded-md border border-ochre/30 bg-ochre-soft px-3.5 py-2.5 text-xs text-ochre">
                Admin accounts have full platform control, including user, role, and security management.
              </p>
            )}
            <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
              <button type="button" onClick={() => setRoleChangeTarget(null)} className="btn-secondary">Cancel</button>
              <button type="button" onClick={handleConfirmRoleChange} className="btn-primary">Confirm Change</button>
            </div>
          </div>
        )}
      </Modal>

      {/* Staff Approval Review Modal */}
      <Modal
        open={Boolean(reviewTarget)}
        onClose={() => setReviewTarget(null)}
        title="Review Staff Access Request"
        subtitle={reviewTarget?.email}
        maxWidth="max-w-lg"
      >
        {reviewTarget && (
          <div className="space-y-4 text-sm">
            <dl className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Applicant</dt>
                <dd className="mt-1 font-bold text-ink">{reviewTarget.fullName}</dd>
                <dd className="text-ink-secondary">{reviewTarget.phone || 'No phone provided'}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Requested Role</dt>
                <dd className="mt-1 font-bold text-steel">{ROLE_LABELS[reviewTarget.role]}</dd>
                <dd className="text-ink-muted">Submitted {formatDateTime(reviewTarget.createdAt)}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Business / Department</dt>
                <dd className="mt-1 font-semibold text-ink">{reviewTarget.businessUnit || 'Not specified'}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Requested Warehouse</dt>
                <dd className="mt-1 font-semibold text-ink">{reviewTarget.requestedWarehouseCode || 'None requested'}</dd>
              </div>
            </dl>

            <div>
              <p className="field-label">Assign Warehouse Access on Approval</p>
              <div className="space-y-1.5">
                {warehouses.map((w) => (
                  <label key={w.id} className="flex items-center gap-2.5 rounded-md border border-sand bg-cream/35 px-3 py-2 text-xs cursor-pointer">
                    <input
                      type="checkbox"
                      checked={reviewWhIds.includes(w.id)}
                      onChange={() => toggleWhSelection(w.id, reviewWhIds, setReviewWhIds)}
                      className="h-4 w-4 rounded border-divider text-steel"
                    />
                    <span><strong>{w.code}</strong> — {w.name} ({w.city})</span>
                  </label>
                ))}
              </div>
            </div>

            <div className="flex flex-wrap justify-between gap-2.5 border-t border-sand pt-4">
              <button
                type="button"
                onClick={() => { const t = reviewTarget; setReviewTarget(null); setRejectTarget(t); setRejectReason(''); }}
                className="btn-danger text-xs"
              >
                <XCircle className="h-4 w-4" /> Reject Request
              </button>
              <div className="flex gap-2">
                <button type="button" onClick={() => setReviewTarget(null)} className="btn-secondary text-xs">Cancel</button>
                <button type="button" onClick={() => handleApprove(reviewTarget, reviewWhIds)} className="btn-primary text-xs">
                  <CheckCircle2 className="h-4 w-4" /> Approve &amp; Activate
                </button>
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* Reject Request Modal */}
      <Modal
        open={Boolean(rejectTarget)}
        onClose={() => setRejectTarget(null)}
        title="Reject Staff Request"
        subtitle={rejectTarget?.email}
        maxWidth="max-w-md"
      >
        <form onSubmit={handleConfirmReject} className="space-y-4">
          <div>
            <label htmlFor="reject-reason" className="field-label">Reason (optional, recorded in audit trail)</label>
            <textarea
              id="reject-reason"
              rows={3}
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
              placeholder="Explain why this access request was declined…"
              className="field-input resize-none"
            />
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setRejectTarget(null)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-danger">Confirm Rejection</button>
          </div>
        </form>
      </Modal>

      {/* Assign Warehouses Modal */}
      <Modal open={Boolean(whTarget)} onClose={() => setWhTarget(null)} title="Assign Warehouses" subtitle={whTarget?.email} maxWidth="max-w-md">
        <form onSubmit={handleSaveWarehouses} className="space-y-4">
          <div className="space-y-2">
            {warehouses.map((w) => (
              <label key={w.id} className="flex items-center gap-2.5 rounded-md border border-sand bg-cream/35 p-3 text-sm cursor-pointer">
                <input
                  type="checkbox"
                  checked={selectedWhIds.includes(w.id)}
                  onChange={() => toggleWhSelection(w.id, selectedWhIds, setSelectedWhIds)}
                  className="h-4 w-4 rounded border-divider text-steel"
                />
                <span><strong>{w.code}</strong> — {w.name} ({w.city})</span>
              </label>
            ))}
          </div>
          <div className="flex justify-end gap-2.5 border-t border-sand pt-4">
            <button type="button" onClick={() => setWhTarget(null)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-primary"><ShieldCheck className="h-4 w-4" /> Save Assignments</button>
          </div>
        </form>
      </Modal>

      {/* User Profile, Activity & Customer Order History Drawer */}
      <Drawer
        open={Boolean(detailTarget)}
        onClose={() => setDetailTarget(null)}
        title={detailTarget?.user?.fullName || ''}
        subtitle={detailTarget?.user?.email || ''}
      >
        {detailTarget && (
          <div className="space-y-6">
            <dl className="grid grid-cols-2 gap-3 text-xs">
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Role</dt>
                <dd className="mt-1 font-bold text-ink">{ROLE_LABELS[detailTarget.user.role]}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Status</dt>
                <dd className="mt-1"><StatusBadge tone={statusTone(detailTarget.user.status)}>{formatStatusLabel(detailTarget.user.status)}</StatusBadge></dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Sign-In Method</dt>
                <dd className="mt-1 font-semibold text-ink">{detailTarget.user.authProvider || 'LOCAL'}</dd>
              </div>
              <div className="rounded-md border border-sand bg-cream/35 p-3">
                <dt className="section-eyebrow">Last Sign-In</dt>
                <dd className="mt-1 text-ink-secondary">{formatDateTime(detailTarget.user.lastLoginAt)}</dd>
              </div>
            </dl>

            {detailTarget.user.status === 'ACTIVE' && currentUser?.id !== detailTarget.user.id && (
              <div className="flex flex-wrap gap-2 border-y border-sand py-3">
                <button
                  type="button"
                  onClick={async () => { await handleStatusChange(detailTarget.user, 'SUSPENDED'); setDetailTarget(null); }}
                  className="btn-danger text-xs py-1.5 px-3"
                >
                  <Ban className="h-3.5 w-3.5" /> Suspend Account
                </button>
                <button
                  type="button"
                  onClick={async () => { await handleStatusChange(detailTarget.user, 'DEACTIVATED'); setDetailTarget(null); }}
                  className="btn-secondary text-xs py-1.5 px-3"
                >
                  Deactivate Account
                </button>
              </div>
            )}

            {detailLoading ? (
              <p className="text-xs text-ink-muted">Loading account history…</p>
            ) : (
              <>
                {(detailTarget.orders || []).length > 0 && (
                  <div>
                    <h3 className="text-base font-bold text-ink mb-2">Order History ({detailTarget.orders.length})</h3>
                    <div className="rounded border border-sand divide-y divide-sand text-xs">
                      {detailTarget.orders.slice(0, 15).map((o) => (
                        <div key={o.id} className="px-3.5 py-2.5 flex items-center justify-between gap-2 bg-paper">
                          <div>
                            <p className="font-bold text-steel">{o.orderNumber}</p>
                            <p className="text-[11px] text-ink-muted">{formatDateTime(o.createdAt)}</p>
                          </div>
                          <div className="text-right">
                            <p className="font-bold tabular-nums">{formatCurrency(o.totalAmount)}</p>
                            <StatusBadge tone={getOrderStatusMeta(o.status).tone}>{getOrderStatusMeta(o.status).label}</StatusBadge>
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                )}

                <div>
                  <h3 className="text-base font-bold text-ink mb-2">Recent Account Activity ({(detailTarget.activity || []).length})</h3>
                  {(detailTarget.activity || []).length === 0 ? (
                    <p className="text-xs text-ink-muted">No recorded account events yet.</p>
                  ) : (
                    <div className="rounded border border-sand divide-y divide-sand text-xs max-h-72 overflow-y-auto">
                      {detailTarget.activity.map((ev) => (
                        <div key={ev.id} className="px-3.5 py-2.5 bg-paper">
                          <div className="flex justify-between gap-2">
                            <span className="font-bold text-ink">{ev.action}</span>
                            <span className="text-[10px] text-ink-muted whitespace-nowrap">{formatDateTime(ev.createdAt)}</span>
                          </div>
                          <p className="mt-0.5 text-ink-secondary leading-relaxed">{ev.summary}</p>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </>
            )}
          </div>
        )}
      </Drawer>
    </div>
  );
}
