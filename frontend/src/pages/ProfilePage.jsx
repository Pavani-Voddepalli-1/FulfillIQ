import { useState } from 'react';
import { UserCircle, Lock, MapPin, ShieldCheck } from 'lucide-react';
import { ROLE_LABELS, useAuth } from '../context/AuthContext';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import PasswordInput from '../components/PasswordInput';
import StatusBadge from '../components/StatusBadge';
import { formatDateTime } from '../utils/formatters';

export default function ProfilePage() {
  const { user, setUser } = useAuth();
  const toast = useToast();

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [phone, setPhone] = useState(user?.phone || '');
  const [savingProfile, setSavingProfile] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      const updated = await fulfillIqApi.updateProfile({ fullName: fullName.trim(), phone: phone.trim() || null });
      setUser(updated);
      toast.success('Profile updated', 'Your contact details have been saved.');
    } catch (err) {
      toast.error('Update failed', extractApiError(err).message);
    } finally {
      setSavingProfile(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (newPassword.length < 8) {
      toast.error('Weak password', 'New password must be at least 8 characters.');
      return;
    }
    if (newPassword !== confirmPassword) {
      toast.error('Password mismatch', 'New password and confirmation must match.');
      return;
    }
    setSavingPassword(true);
    try {
      await fulfillIqApi.changePassword({ currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      toast.success('Password changed', 'Your account password has been updated securely.');
    } catch (err) {
      toast.error('Could not change password', extractApiError(err).message);
    } finally {
      setSavingPassword(false);
    }
  };

  return (
    <div className="space-y-6 max-w-4xl">
      <PageHeader
        eyebrow="Account Settings"
        title="Profile & Security"
        description="Manage your contact details, review your assigned role and warehouse access, and update your password."
      />

      <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
        <div className="paper-panel p-6 space-y-5">
          <div className="flex items-center gap-3 border-b border-sand pb-4">
            <div className="flex h-11 w-11 items-center justify-center rounded-full bg-steel-soft border border-steel/15 text-steel">
              <UserCircle className="h-6 w-6" />
            </div>
            <div>
              <h2 className="text-lg font-bold text-ink">{user?.fullName}</h2>
              <p className="text-xs text-ink-muted">{user?.email}</p>
            </div>
          </div>

          <form onSubmit={handleSaveProfile} className="space-y-4">
            <div>
              <label htmlFor="prof-name" className="field-label">Full Name</label>
              <input id="prof-name" type="text" value={fullName} onChange={(e) => setFullName(e.target.value)} className="field-input" required />
            </div>
            <div>
              <label htmlFor="prof-phone" className="field-label">Phone Number</label>
              <input id="prof-phone" type="text" value={phone} onChange={(e) => setPhone(e.target.value)} className="field-input" />
            </div>
            <button type="submit" disabled={savingProfile} className="btn-primary">
              {savingProfile ? 'Saving…' : 'Save Profile'}
            </button>
          </form>
        </div>

        <div className="space-y-6">
          <div className="paper-panel p-6 space-y-4">
            <div className="flex items-center gap-2 text-steel font-bold text-base border-b border-sand pb-3">
              <ShieldCheck className="h-4 w-4" /> Access Summary
            </div>
            <dl className="space-y-2.5 text-sm">
              <div className="flex justify-between">
                <dt className="text-ink-secondary">Assigned Role</dt>
                <dd><StatusBadge tone="info">{ROLE_LABELS[user?.role]}</StatusBadge></dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-ink-secondary">Account Status</dt>
                <dd><StatusBadge tone="success">{user?.status}</StatusBadge></dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-ink-secondary">Last Sign-In</dt>
                <dd className="text-ink-secondary text-xs">{formatDateTime(user?.lastLoginAt)}</dd>
              </div>
            </dl>
            {(user?.assignedWarehouses || []).length > 0 && (
              <div className="pt-3 border-t border-sand">
                <p className="section-eyebrow mb-2">Assigned Warehouses</p>
                <div className="flex flex-wrap gap-2">
                  {user.assignedWarehouses.map((w) => (
                    <span key={w.id} className="inline-flex items-center gap-1.5 rounded border border-sand bg-cream/60 px-2.5 py-1 text-xs font-semibold text-ink">
                      <MapPin className="h-3 w-3 text-steel" /> {w.code} — {w.city}
                    </span>
                  ))}
                </div>
              </div>
            )}
          </div>

          <div className="paper-panel p-6 space-y-4">
            <div className="flex items-center gap-2 text-ink font-bold text-base border-b border-sand pb-3">
              <Lock className="h-4 w-4 text-steel" /> Change Password
            </div>
            <form onSubmit={handleChangePassword} className="space-y-3">
              <div>
                <label htmlFor="pw-current" className="field-label">Current Password</label>
                <PasswordInput id="pw-current" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} autoComplete="current-password" required />
              </div>
              <div>
                <label htmlFor="pw-new" className="field-label">New Password</label>
                <PasswordInput id="pw-new" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} autoComplete="new-password" required minLength={8} />
              </div>
              <div>
                <label htmlFor="pw-confirm" className="field-label">Confirm New Password</label>
                <PasswordInput id="pw-confirm" value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} autoComplete="new-password" required />
              </div>
              <button type="submit" disabled={savingPassword} className="btn-secondary">
                {savingPassword ? 'Updating…' : 'Update Password'}
              </button>
            </form>
          </div>
        </div>
      </div>
    </div>
  );
}
