import { createContext, useCallback, useEffect, useMemo, useState } from 'react';
import { setAuthFailureHandler, setAuthSessionHandler } from '../services/api';
import { authService } from '../services/authService';
import {
  isAdminRole,
  isBranchAdminRole,
  isRoleAllowedForPortal,
  isSuperAdminRole,
} from '../utils/roleRoutes';
import { tokenStorage } from '../utils/tokenStorage';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  // Never trust unverified localStorage user metadata; always hydrate role/branch from the server.
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(() => Boolean(tokenStorage.getAccessToken()));

  const clearSessionState = useCallback(() => {
    tokenStorage.clear();
    setUser(null);
  }, []);

  useEffect(() => {
    let active = true;

    setAuthFailureHandler(() => {
      setUser(null);
    });
    setAuthSessionHandler((payload) => {
      if (payload?.user) {
        setUser(payload.user);
      }
    });

    const handleStorageSync = (event) => {
      if (!event.key || event.key.startsWith('pms_')) {
        const currentToken = tokenStorage.getAccessToken();
        if (!currentToken) {
          setUser(null);
          return;
        }
        authService
          .getCurrentUser()
          .then((currentUser) => {
            if (!active) return;
            setUser(currentUser);
            tokenStorage.setSession({ user: currentUser });
          })
          .catch(() => {
            if (!active) return;
            clearSessionState();
          });
      }
    };
    window.addEventListener('storage', handleStorageSync);

    return () => {
      active = false;
      setAuthFailureHandler(null);
      setAuthSessionHandler(null);
      window.removeEventListener('storage', handleStorageSync);
    };
  }, [clearSessionState]);

  useEffect(() => {
    let isMounted = true;
    const token = tokenStorage.getAccessToken();
    if (!token) {
      setLoading(false);
      return () => {
        isMounted = false;
      };
    }

    authService
      .getCurrentUser()
      .then((currentUser) => {
        if (!isMounted) return;
        setUser(currentUser);
        tokenStorage.setSession({ user: currentUser });
      })
      .catch(() => {
        if (!isMounted) return;
        clearSessionState();
      })
      .finally(() => {
        if (isMounted) {
          setLoading(false);
        }
      });

    return () => {
      isMounted = false;
    };
  }, [clearSessionState]);

  const login = useCallback(
    async (credentials) => {
      const authData = await authService.login(credentials);
      const actualRole = authData?.user?.role;

      const portalAllowed = isRoleAllowedForPortal({
        expectedPortal: credentials?.expectedPortal,
        expectedRole: credentials?.expectedRole,
        actualRole,
      });

      if (!portalAllowed) {
        if (authData?.refreshToken) {
          authService.logout(authData.refreshToken).catch(() => {});
        }
        clearSessionState();
        throw new Error('Access denied: your account is not authorized for this login portal.');
      }

      tokenStorage.setSession(authData);
      setUser(authData.user);
      return authData;
    },
    [clearSessionState]
  );

  const completeOAuthSession = useCallback((authData) => {
    if (!authData?.accessToken || !authData?.user?.role) {
      throw new Error('Invalid authentication session received from Google OAuth.');
    }
    tokenStorage.setSession(authData);
    setUser(authData.user);
    return authData;
  }, []);

  const register = useCallback(async (payload) => {
    if (payload?.role !== 'STUDENT' && payload?.role !== 'COMPANY') {
      throw new Error('Self-registration is restricted to STUDENT and COMPANY accounts.');
    }
    const authData = await authService.register(payload);
    if (authData?.accessToken && !authData?.verificationRequired) {
      tokenStorage.setSession(authData);
      setUser(authData.user);
    }
    return authData;
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = tokenStorage.getRefreshToken();
    try {
      if (refreshToken) {
        await authService.logout(refreshToken);
      }
    } catch {
      // Always clear local session state even if server logout fails.
    } finally {
      clearSessionState();
    }
  }, [clearSessionState]);

  const logoutAll = useCallback(async () => {
    try {
      if (tokenStorage.getAccessToken() || tokenStorage.getRefreshToken()) {
        await authService.logoutAll();
      }
    } catch {
      // Always clear local session state even if logout-all fails.
    } finally {
      clearSessionState();
    }
  }, [clearSessionState]);

  const value = useMemo(
    () => ({
      user,
      role: user?.role ?? null,
      branch: user?.branch ?? null,
      isSuperAdmin: isSuperAdminRole(user?.role),
      isBranchAdmin: isBranchAdminRole(user?.role),
      isAdmin: isAdminRole(user?.role),
      isAuthenticated: Boolean(user && tokenStorage.getAccessToken()),
      loading,
      login,
      completeOAuthSession,
      register,
      logout,
      logoutAll,
      clearSession: clearSessionState,
    }),
    [user, loading, login, completeOAuthSession, register, logout, logoutAll, clearSessionState]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
