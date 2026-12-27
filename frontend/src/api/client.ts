import axios from 'axios';
import type { InternalAxiosRequestConfig } from 'axios';
import type { ApiErrorResponse } from '../types/api';

export const TOKEN_STORAGE_KEY = 'dmas_auth_token';

export interface NormalizedApiError {
  status: number | null;
  error: string | null;
  message: string;
  path: string | null;
  validationErrors: Record<string, string> | null;
  formattedMessage: string;
}

let authExpiredCallback: (() => void) | null = null;

export function getStoredToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function setStoredToken(token: string): void {
  try {
    window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } catch {
    // Ignore storage quota or private-mode restrictions
  }
}

export function clearStoredToken(): void {
  try {
    window.localStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // Ignore storage errors
  }
}

/**
 * Registers a callback invoked when an authenticated request receives HTTP 401.
 * Returns an unsubscribe function.
 */
export function setAuthExpiredHandler(handler: (() => void) | null): () => void {
  authExpiredCallback = handler;
  return () => {
    if (authExpiredCallback === handler) {
      authExpiredCallback = null;
    }
  };
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').trim().replace(/\/+$/, '');

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 20000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getStoredToken();
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`);
  }
  return config;
});

function isCredentialSubmissionUrl(url?: string): boolean {
  if (!url) {
    return false;
  }
  return url.includes('/api/auth/login') || url.includes('/api/auth/register');
}

apiClient.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      if (!isCredentialSubmissionUrl(error.config?.url)) {
        clearStoredToken();
        authExpiredCallback?.();
      }
    }
    return Promise.reject(error);
  },
);

function isApiErrorPayload(value: unknown): value is Partial<ApiErrorResponse> {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return (
    typeof candidate.message === 'string' ||
    typeof candidate.status === 'number' ||
    (typeof candidate.validationErrors === 'object' && candidate.validationErrors !== null)
  );
}

export function extractApiError(error: unknown): NormalizedApiError {
  if (axios.isAxiosError(error)) {
    const responseData = error.response?.data;
    if (isApiErrorPayload(responseData)) {
      const status =
        typeof responseData.status === 'number'
          ? responseData.status
          : (error.response?.status ?? null);
      const errLabel = typeof responseData.error === 'string' ? responseData.error : null;
      const path = typeof responseData.path === 'string' ? responseData.path : null;
      const validationErrors =
        responseData.validationErrors &&
        typeof responseData.validationErrors === 'object' &&
        Object.keys(responseData.validationErrors).length > 0
          ? responseData.validationErrors
          : null;

      const baseMessage =
        typeof responseData.message === 'string' && responseData.message.trim().length > 0
          ? responseData.message.trim()
          : error.response?.statusText || error.message || 'Request failed';

      let formattedMessage = baseMessage;
      if (validationErrors) {
        const fieldSummary = Object.entries(validationErrors)
          .map(([field, msg]) => `${field}: ${msg}`)
          .join(' | ');
        formattedMessage =
          baseMessage.toLowerCase() === 'validation failed'
            ? fieldSummary
            : `${baseMessage} (${fieldSummary})`;
      }

      return {
        status,
        error: errLabel,
        message: baseMessage,
        path,
        validationErrors,
        formattedMessage,
      };
    }

    if (error.response) {
      const msg = error.response.statusText || error.message || `HTTP ${error.response.status}`;
      return {
        status: error.response.status,
        error: error.response.statusText || null,
        message: msg,
        path: error.config?.url ?? null,
        validationErrors: null,
        formattedMessage: msg,
      };
    }

    const networkMsg =
      error.code === 'ECONNABORTED'
        ? 'Request timed out while contacting the Emergency Operations API.'
        : 'Unable to reach the Emergency Operations API. Ensure the backend is running on port 8080.';

    return {
      status: null,
      error: 'Network Error',
      message: networkMsg,
      path: error.config?.url ?? null,
      validationErrors: null,
      formattedMessage: networkMsg,
    };
  }

  if (error instanceof Error) {
    return {
      status: null,
      error: error.name,
      message: error.message,
      path: null,
      validationErrors: null,
      formattedMessage: error.message,
    };
  }

  const fallback = typeof error === 'string' && error.trim() ? error : 'An unexpected error occurred.';
  return {
    status: null,
    error: null,
    message: fallback,
    path: null,
    validationErrors: null,
    formattedMessage: fallback,
  };
}

export function extractErrorMessage(error: unknown): string {
  return extractApiError(error).formattedMessage;
}
