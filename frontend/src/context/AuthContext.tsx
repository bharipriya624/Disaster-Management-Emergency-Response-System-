import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import {
  clearStoredToken,
  getStoredToken,
  setAuthExpiredHandler,
  setStoredToken,
} from '../api/client';
import { authApi } from '../api/endpoints';
import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  Role,
  UserSummary,
} from '../types/api';

export interface AuthContextValue {
  user: UserSummary | null;
  token: string | null;
  isAuthenticated: boolean;
  loading: boolean;
  authNotice: string | null;
  clearAuthNotice: () => void;
  login: (request: LoginRequest) => Promise<AuthResponse>;
  registerCitizen: (request: Omit<RegisterRequest, 'role'>) => Promise<AuthResponse>;
  logout: () => void;
  refreshProfile: () => Promise<UserSummary | null>;
  hasRole: (...roles: Role[]) => boolean;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export interface AuthProviderProps {
  children: ReactNode;
}

export function AuthProvider({ children }: AuthProviderProps) {
  const [token, setToken] = useState<string | null>(() => getStoredToken());
  const [user, setUser] = useState<UserSummary | null>(null);
  const [loading, setLoading] = useState<boolean>(() => Boolean(getStoredToken()));
  const [authNotice, setAuthNotice] = useState<string | null>(null);

  const clearSession = useCallback((notice: string | null = null) => {
    clearStoredToken();
    setToken(null);
    setUser(null);
    setAuthNotice(notice);
  }, []);

  useEffect(() => {
    return setAuthExpiredHandler(() => {
      clearSession('Your session expired or is no longer valid. Please sign in again.');
    });
  }, [clearSession]);

  useEffect(() => {
    let active = true;

    async function restoreSession() {
      const existingToken = getStoredToken();
      if (!existingToken) {
        if (active) {
          setToken(null);
          setUser(null);
          setLoading(false);
        }
        return;
      }

      try {
        const profile = await authApi.me();
        if (active) {
          setToken(existingToken);
          setUser(profile);
        }
      } catch {
        if (active) {
          clearStoredToken();
          setToken(null);
          setUser(null);
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }

    void restoreSession();
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (request: LoginRequest): Promise<AuthResponse> => {
    const response = await authApi.login(request);
    setStoredToken(response.token);
    setToken(response.token);
    setUser(response.user);
    setAuthNotice(null);
    setLoading(false);
    return response;
  }, []);

  const registerCitizen = useCallback(
    async (request: Omit<RegisterRequest, 'role'>): Promise<AuthResponse> => {
      const response = await authApi.register({
        ...request,
        role: 'CITIZEN',
      });
      setStoredToken(response.token);
      setToken(response.token);
      setUser(response.user);
      setAuthNotice(null);
      setLoading(false);
      return response;
    },
    [],
  );

  const logout = useCallback(() => {
    clearSession(null);
  }, [clearSession]);

  const clearAuthNotice = useCallback(() => {
    setAuthNotice(null);
  }, []);

  const refreshProfile = useCallback(async (): Promise<UserSummary | null> => {
    const existingToken = getStoredToken();
    if (!existingToken) {
      clearSession(null);
      return null;
    }
    const profile = await authApi.me();
    setUser(profile);
    return profile;
  }, [clearSession]);

  const hasRole = useCallback(
    (...roles: Role[]): boolean => {
      if (!user) {
        return false;
      }
      if (roles.length === 0) {
        return true;
      }
      return roles.includes(user.role);
    },
    [user],
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      token,
      isAuthenticated: Boolean(token && user),
      loading,
      authNotice,
      clearAuthNotice,
      login,
      registerCitizen,
      logout,
      refreshProfile,
      hasRole,
    }),
    [
      user,
      token,
      loading,
      authNotice,
      clearAuthNotice,
      login,
      registerCitizen,
      logout,
      refreshProfile,
      hasRole,
    ],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return ctx;
}
