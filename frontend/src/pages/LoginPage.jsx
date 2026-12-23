import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Mail, User, Phone, ArrowRight, ShieldCheck } from 'lucide-react';
import BrandMark from '../components/BrandMark';
import PasswordInput from '../components/PasswordInput';
import { useAuth } from '../context/AuthContext';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useToast } from '../context/ToastContext';
import { getDefaultRouteForRole } from '../utils/formatters';

const REGISTER_ROLES = [
  { value: 'CUSTOMER', label: 'Customer Account (Immediate Access)' },
  { value: 'FULFILMENT_OPERATOR', label: 'Fulfilment Operator (Requires Approval)' },
  { value: 'INVENTORY_MANAGER', label: 'Inventory Manager (Requires Approval)' },
  { value: 'WAREHOUSE_MANAGER', label: 'Warehouse Manager (Requires Approval)' },
  { value: 'ANALYST', label: 'Business Analyst (Requires Approval)' },
];

export default function LoginPage() {
  const { login, googleLogin, register } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const googleBtnRef = useRef(null);

  const [mode, setMode] = useState('login'); // login | register | forgot
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [requestedRole, setRequestedRole] = useState('CUSTOMER');
  const [businessUnit, setBusinessUnit] = useState('');
  const [requestedWarehouseCode, setRequestedWarehouseCode] = useState('');
  const [warehouseOptions, setWarehouseOptions] = useState([]);
  const [resetToken, setResetToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [resetStage, setResetStage] = useState('request'); // request | confirm

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [infoMsg, setInfoMsg] = useState('');
  const [googleConfig, setGoogleConfig] = useState({ enabled: false, clientId: '' });
  const [googleReady, setGoogleReady] = useState(false);

  useEffect(() => {
    fulfillIqApi
      .getProviders()
      .then((res) => {
        const clientId = (import.meta.env.VITE_GOOGLE_CLIENT_ID || res?.googleClientId || '').trim();
        setGoogleConfig({ enabled: Boolean(res?.googleEnabled && clientId), clientId });
      })
      .catch(() => setGoogleConfig({ enabled: false, clientId: '' }));
    fulfillIqApi
      .getRegistrationOptions()
      .then((opts) => setWarehouseOptions(opts || []))
      .catch(() => setWarehouseOptions([]));
  }, []);

  useEffect(() => {
    if (mode !== 'login' || !googleConfig.enabled || !googleConfig.clientId) {
      setGoogleReady(false);
      return;
    }

    let cancelled = false;
    let attempts = 0;

    const initGoogleButton = () => {
      if (cancelled) return;
      if (window.google?.accounts?.id && googleBtnRef.current) {
        try {
          window.google.accounts.id.initialize({
            client_id: googleConfig.clientId,
            callback: async (response) => {
              if (!response?.credential) return;
              setError('');
              setSubmitting(true);
              try {
                const data = await googleLogin(response.credential);
                toast.success('Welcome', `Signed in as ${data.user.fullName}.`);
                navigate(getDefaultRouteForRole(data.user.role), { replace: true });
              } catch (err) {
                setError(extractApiError(err).message);
              } finally {
                setSubmitting(false);
              }
            },
          });
          googleBtnRef.current.innerHTML = '';
          window.google.accounts.id.renderButton(googleBtnRef.current, {
            theme: 'outline',
            size: 'large',
            width: Math.min(380, googleBtnRef.current.offsetWidth || 360),
            text: 'continue_with',
            shape: 'rectangular',
          });
          setGoogleReady(true);
        } catch {
          setGoogleReady(false);
        }
      } else if (attempts < 12) {
        attempts += 1;
        window.setTimeout(initGoogleButton, 250);
      }
    };

    initGoogleButton();
    return () => {
      cancelled = true;
    };
  }, [mode, googleConfig, googleLogin, navigate, toast]);

  const handleLogin = async (e) => {
    e.preventDefault();
    setError('');
    setInfoMsg('');
    if (!email.trim() || !password) {
      setError('Please enter both your email address and password.');
      return;
    }
    setSubmitting(true);
    try {
      const data = await login(email.trim(), password);
      toast.success('Welcome back', `Signed in as ${data.user.fullName}.`);
      navigate(getDefaultRouteForRole(data.user.role), { replace: true });
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleRegister = async (e) => {
    e.preventDefault();
    setError('');
    setInfoMsg('');
    if (!fullName.trim() || !email.trim() || password.length < 8) {
      setError('Provide your full name, a valid email, and a password of at least 8 characters.');
      return;
    }
    setSubmitting(true);
    try {
      const data = await register({
        fullName: fullName.trim(),
        email: email.trim(),
        password,
        phone: phone.trim() || null,
        requestedRole,
        businessUnit: requestedRole === 'CUSTOMER' ? null : businessUnit.trim() || null,
        requestedWarehouseCode: requestedRole === 'CUSTOMER' ? null : requestedWarehouseCode || null,
      });
      if (data.accessToken) {
        toast.success('Account created', 'Welcome to FulfillIQ.');
        navigate(getDefaultRouteForRole(data.user.role), { replace: true });
      } else {
        setInfoMsg(data.message);
        setMode('login');
      }
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleForgot = async (e) => {
    e.preventDefault();
    setError('');
    setInfoMsg('');
    setSubmitting(true);
    try {
      if (resetStage === 'request') {
        const res = await fulfillIqApi.forgotPassword(email.trim());
        setInfoMsg(
          res.resetToken
            ? `${res.message} One-time verification code: ${res.resetToken}`
            : res.message
        );
        if (res.resetToken) setResetToken(res.resetToken);
        setResetStage('confirm');
      } else {
        await fulfillIqApi.resetPassword({ token: resetToken.trim(), newPassword });
        toast.success('Password updated', 'Please sign in with your new password.');
        setMode('login');
        setResetStage('request');
        setPassword('');
        setNewPassword('');
      }
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-ivory flex flex-col lg:flex-row">
      {/* Left: Refined Auth Form */}
      <div className="flex-1 flex flex-col justify-center px-6 py-10 sm:px-12 lg:px-16 xl:px-24">
        <div className="w-full max-w-md mx-auto space-y-8 animate-fade-up">
          <div className="flex items-center gap-3">
            <BrandMark className="h-9 w-9" />
            <div>
              <p className="text-2xl font-bold leading-none text-ink tracking-[-0.015em]">FulfillIQ</p>
              <p className="mt-1 text-[10px] uppercase tracking-[0.14em] text-ink-muted">
                Supply Chain &amp; Fulfilment Suite
              </p>
            </div>
          </div>

          <div>
            <p className="section-eyebrow mb-1.5">
              {mode === 'login' ? 'Secure Workspace Access' : mode === 'register' ? 'Account Registration' : 'Account Recovery'}
            </p>
            <h1 className="text-[30px] font-bold text-ink leading-tight">
              {mode === 'login'
                ? 'Sign in to your account'
                : mode === 'register'
                ? 'Create an account'
                : 'Reset your password'}
            </h1>
            <p className="mt-1.5 text-sm text-ink-secondary leading-relaxed">
              {mode === 'login'
                ? 'Access order fulfilment, inventory operations, and delivery tracking tailored to your role.'
                : mode === 'register'
                ? 'Customer accounts are activated immediately. Staff access requests are reviewed by an administrator.'
                : 'Request a one-time reset code to restore secure access to your account.'}
            </p>
          </div>

          {error && (
            <div role="alert" className="rounded-md border border-burgundy/25 bg-burgundy-soft px-4 py-3 text-sm text-burgundy">
              {error}
            </div>
          )}

          {infoMsg && (
            <div className="rounded-md border border-botanical/25 bg-botanical-soft px-4 py-3 text-sm text-botanical leading-relaxed break-words">
              {infoMsg}
            </div>
          )}

          {mode === 'login' && (
            <form onSubmit={handleLogin} className="space-y-4">
              <div>
                <label htmlFor="login-email" className="field-label">Email Address</label>
                <div className="relative">
                  <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
                  <input
                    id="login-email"
                    type="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="name@company.com"
                    className="field-input pl-9"
                    autoComplete="email"
                  />
                </div>
              </div>

              <div>
                <div className="flex items-center justify-between mb-1.5">
                  <label htmlFor="login-password" className="field-label mb-0">Password</label>
                  <button
                    type="button"
                    onClick={() => { setMode('forgot'); setError(''); setInfoMsg(''); setResetStage('request'); }}
                    className="text-xs font-semibold text-steel hover:underline"
                  >
                    Forgot password?
                  </button>
                </div>
                <PasswordInput
                  id="login-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Enter your password"
                  autoComplete="current-password"
                  showLockIcon
                />
              </div>

              <button type="submit" disabled={submitting} className="btn-primary w-full py-2.5 text-[15px]">
                {submitting ? 'Signing in…' : 'Sign In'}
                {!submitting && <ArrowRight className="h-4 w-4" />}
              </button>

              <div className="relative py-2 flex items-center">
                <div className="flex-1 border-t border-sand" />
                <span className="px-3 text-[11px] uppercase tracking-[0.08em] text-ink-muted">or</span>
                <div className="flex-1 border-t border-sand" />
              </div>

              {googleConfig.enabled ? (
                <div className="space-y-2">
                  <div ref={googleBtnRef} className="flex justify-center min-h-[40px]" />
                  {!googleReady && (
                    <p className="text-center text-xs text-ink-muted">
                      Loading Google Sign-In…
                    </p>
                  )}
                </div>
              ) : (
                <button
                  type="button"
                  disabled
                  className="btn-secondary w-full py-2 text-sm opacity-75 cursor-not-allowed"
                  title="Google sign-in requires OAuth client ID configuration"
                >
                  Continue with Google — awaiting configuration
                </button>
              )}
            </form>
          )}

          {mode === 'register' && (
            <form onSubmit={handleRegister} className="space-y-4">
              <div>
                <label htmlFor="reg-name" className="field-label">Full Name</label>
                <div className="relative">
                  <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
                  <input id="reg-name" type="text" value={fullName} onChange={(e) => setFullName(e.target.value)} className="field-input pl-9" />
                </div>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label htmlFor="reg-email" className="field-label">Email Address</label>
                  <input id="reg-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} className="field-input" />
                </div>
                <div>
                  <label htmlFor="reg-phone" className="field-label">Phone (optional)</label>
                  <div className="relative">
                    <Phone className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" />
                    <input id="reg-phone" type="text" value={phone} onChange={(e) => setPhone(e.target.value)} className="field-input pl-8" />
                  </div>
                </div>
              </div>
              <div>
                <label htmlFor="reg-role" className="field-label">Account Type</label>
                <select id="reg-role" value={requestedRole} onChange={(e) => setRequestedRole(e.target.value)} className="field-input">
                  {REGISTER_ROLES.map((r) => (
                    <option key={r.value} value={r.value}>{r.label}</option>
                  ))}
                </select>
              </div>
              {requestedRole !== 'CUSTOMER' && (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 rounded-md border border-sand bg-cream/35 p-3">
                  <div>
                    <label htmlFor="reg-unit" className="field-label">Business / Department</label>
                    <input
                      id="reg-unit"
                      type="text"
                      value={businessUnit}
                      onChange={(e) => setBusinessUnit(e.target.value)}
                      placeholder="e.g. Regional Ops, Dispatch"
                      className="field-input"
                    />
                  </div>
                  <div>
                    <label htmlFor="reg-warehouse" className="field-label">Requested Warehouse</label>
                    <select
                      id="reg-warehouse"
                      value={requestedWarehouseCode}
                      onChange={(e) => setRequestedWarehouseCode(e.target.value)}
                      className="field-input"
                    >
                      <option value="">Any / Not Applicable</option>
                      {warehouseOptions.map((w) => (
                        <option key={w.code} value={w.code}>
                          {w.code} — {w.city}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>
              )}
              <div>
                <label htmlFor="reg-password" className="field-label">Password (8+ characters)</label>
                <PasswordInput
                  id="reg-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Minimum 8 characters"
                  autoComplete="new-password"
                  minLength={8}
                  showLockIcon
                />
              </div>
              <button type="submit" disabled={submitting} className="btn-primary w-full py-2.5 text-[15px]">
                {submitting ? 'Submitting…' : requestedRole === 'CUSTOMER' ? 'Create Account' : 'Request Staff Access'}
              </button>
            </form>
          )}

          {mode === 'forgot' && (
            <form onSubmit={handleForgot} className="space-y-4">
              {resetStage === 'request' ? (
                <div>
                  <label htmlFor="fp-email" className="field-label">Account Email</label>
                  <input id="fp-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} className="field-input" required />
                </div>
              ) : (
                <>
                  <div>
                    <label htmlFor="fp-token" className="field-label">Verification Code</label>
                    <input id="fp-token" type="text" value={resetToken} onChange={(e) => setResetToken(e.target.value)} className="field-input" required />
                  </div>
                  <div>
                    <label htmlFor="fp-new" className="field-label">New Password (8+ characters)</label>
                    <PasswordInput
                      id="fp-new"
                      value={newPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      placeholder="Minimum 8 characters"
                      autoComplete="new-password"
                      required
                      minLength={8}
                      showLockIcon
                    />
                  </div>
                </>
              )}
              <button type="submit" disabled={submitting} className="btn-primary w-full py-2.5">
                {submitting ? 'Processing…' : resetStage === 'request' ? 'Request Reset Code' : 'Update Password'}
              </button>
            </form>
          )}

          <div className="border-t border-sand pt-5 flex flex-wrap items-center justify-between gap-2 text-sm text-ink-secondary">
            {mode === 'login' ? (
              <>
                <span>Need an account?</span>
                <button type="button" onClick={() => { setMode('register'); setError(''); setInfoMsg(''); }} className="font-semibold text-steel hover:underline">
                  Register for access
                </button>
              </>
            ) : (
              <>
                <span>Already have an account?</span>
                <button type="button" onClick={() => { setMode('login'); setError(''); setInfoMsg(''); }} className="font-semibold text-steel hover:underline">
                  Return to sign in
                </button>
              </>
            )}
          </div>
        </div>
      </div>

      {/* Right: Sunlit Editorial Warehouse Feature Panel */}
      <div className="hidden lg:flex lg:w-[48%] xl:w-[50%] relative border-l border-sand bg-cream overflow-hidden">
        <img
          src="/assets/warehouse-mumbai.jpg"
          alt="Sunlit modern logistics distribution facility"
          className="absolute inset-0 h-full w-full object-cover"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-ivory/95 via-ivory/35 to-transparent" />
        <div className="relative z-10 mt-auto p-12 max-w-xl">
          <div className="paper-panel p-6 bg-paper/92 backdrop-blur-sm space-y-3">
            <p className="inline-flex items-center gap-1.5 text-[11px] uppercase tracking-[0.12em] font-semibold text-steel">
              <ShieldCheck className="h-3.5 w-3.5" /> Enterprise Fulfilment Governance
            </p>
            <h2 className="text-2xl font-bold text-ink leading-snug">
              Thoughtful coordination across every warehouse, inventory ledger, and customer delivery.
            </h2>
            <p className="text-sm text-ink-secondary leading-relaxed">
              Role-scoped workflows ensure managers oversee their assigned hubs, warehouse teams
              pick and dispatch accurately, and customers track every order transparently.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
