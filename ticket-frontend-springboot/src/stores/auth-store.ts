import { create } from "zustand";
import { persist, createJSONStorage } from "zustand/middleware";
import type { UserInfo } from "@/types/auth";
import { clearTokens, setTokens, getAccessToken, isTokenExpired } from "@/lib/auth";

const AUTH_COOKIE_NAME = "auth_active";
const AUTH_COOKIE_MAX_AGE = 604800; // 7 days in seconds

function setAuthCookie() {
  document.cookie = `${AUTH_COOKIE_NAME}=true; path=/; max-age=${AUTH_COOKIE_MAX_AGE}; SameSite=Lax`;
}

function clearAuthCookie() {
  document.cookie = `${AUTH_COOKIE_NAME}=; expires=Thu, 01 Jan 1970 00:00:00 UTC; path=/;`;
}

interface AuthState {
  user: UserInfo | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  mfaRequired: boolean;
  mfaToken: string | null;
  setUser: (user: UserInfo) => void;
  setAuth: (user: UserInfo, accessToken: string, refreshToken: string) => void;
  setMfaRequired: (mfaToken: string) => void;
  clearMfa: () => void;
  logout: () => void;
  setLoading: (loading: boolean) => void;
  hydrate: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      user: null,
      isAuthenticated: false,
      isLoading: true,
      mfaRequired: false,
      mfaToken: null,

      setUser: (user) => set({ user, isAuthenticated: true }),

      setAuth: (user, accessToken, refreshToken) => {
        setTokens(accessToken, refreshToken);
        setAuthCookie();
        set({ user, isAuthenticated: true, mfaRequired: false, mfaToken: null });
      },

      setMfaRequired: (mfaToken) => set({ mfaRequired: true, mfaToken }),

      clearMfa: () => set({ mfaRequired: false, mfaToken: null }),

      logout: () => {
        clearTokens();
        clearAuthCookie();
        set({ user: null, isAuthenticated: false, mfaRequired: false, mfaToken: null });
      },

      setLoading: (isLoading) => set({ isLoading }),

      hydrate: () => {
        const token = getAccessToken();
        const isValid = !!token && !isTokenExpired(token);
        if (!isValid && token) {
          clearTokens();
        }
        set({ isLoading: false, isAuthenticated: isValid });
      },
    }),
    {
      name: "auth-storage",
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({
        user: state.user,
        isAuthenticated: state.isAuthenticated,
      }),
      onRehydrateStorage: () => (state) => {
        state?.hydrate();
      },
    }
  )
);
