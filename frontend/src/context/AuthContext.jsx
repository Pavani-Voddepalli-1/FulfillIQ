import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { TOKEN_KEY } from '../api/client';
import { fulfillIqApi } from '../api/fulfillIqApi';

const AuthContext = createContext(null);

export const ROLE_LABELS = {
  SUPER_ADMIN: 'Admin',
  OPERATIONS_MANAGER: 'Operations Manager',
  WAREHOUSE_MANAGER: 'Warehouse Manager',
  INVENTORY_MANAGER: 'Inventory Manager',
  FULFILMENT_OPERATOR: 'Fulfilment Operator',
  ANALYST: 'Analyst',
  CUSTOMER: 'Customer',
};

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [token, setToken] = useState(() => localStorage.getItem(TOKEN_KEY));
  const [initializing, setInitializing] = useState(Boolean(localStorage.getItem(TOKEN_KEY)));

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY);
    setToken(null);
    setUser(null);
  }, []);

  const refreshProfile = useCallback(async () => {
    try {
      const profile = await fulfillIqApi.getMe();
      setUser(profile);
      return profile;
    } catch {
      logout();
      return null;
    }
  }, [logout]);

  useEffect(() => {
    const onUnauthorized = () => logout();
    window.addEventListener('fulfilliq:unauthorized', onUnauthorized);
    return () => window.removeEventListener('fulfilliq:unauthorized', onUnauthorized);
  }, [logout]);

  useEffect(() => {
    if (!token) {
      setInitializing(false);
      return;
    }
    let mounted = true;
    fulfillIqApi
      .getMe()
      .then((profile) => {
        if (mounted) setUser(profile);
      })
      .catch(() => {
        if (mounted) logout();
      })
      .finally(() => {
        if (mounted) setInitializing(false);
      });
    return () => {
      mounted = false;
    };
  }, [token, logout]);

  const login = useCallback(async (email, password) => {
    const data = await fulfillIqApi.login({ email, password });
    localStorage.setItem(TOKEN_KEY, data.accessToken);
    setToken(data.accessToken);
    setUser(data.user);
    return data;
  }, []);

  const googleLogin = useCallback(async (idToken) => {
    const data = await fulfillIqApi.googleLogin(idToken);
    localStorage.setItem(TOKEN_KEY, data.accessToken);
    setToken(data.accessToken);
    setUser(data.user);
    return data;
  }, []);

  const register = useCallback(async (payload) => {
    const data = await fulfillIqApi.register(payload);
    if (data.accessToken) {
      localStorage.setItem(TOKEN_KEY, data.accessToken);
      setToken(data.accessToken);
      setUser(data.user);
    }
    return data;
  }, []);

  const hasRole = useCallback(
    (...roles) => Boolean(user && roles.includes(user.role)),
    [user]
  );

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        initializing,
        isAuthenticated: Boolean(user && token),
        login,
        googleLogin,
        register,
        logout,
        refreshProfile,
        setUser,
        hasRole,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
