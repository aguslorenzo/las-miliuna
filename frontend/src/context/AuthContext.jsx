import { createContext, useCallback, useContext, useEffect, useState } from "react";
import {
  clearAuthToken,
  getAuthToken,
  setAuthToken,
  setUnauthorizedHandler,
} from "../api/client";
import { getCurrentAdmin, loginAdmin } from "../api/adminApi";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [isLoading, setIsLoading] = useState(() => Boolean(getAuthToken()));

  const logout = useCallback(() => {
    clearAuthToken();
    setUser(null);
  }, []);

  useEffect(() => {
    // Only clear token and local auth state on 401; ProtectedAdminRoute handles redirecting inside /admin/**
    setUnauthorizedHandler(() => {
      setUser(null);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  useEffect(() => {
    const token = getAuthToken();
    if (!token) {
      return;
    }

    let cancelled = false;
    getCurrentAdmin()
      .then((me) => {
        if (!cancelled) {
          setUser(me);
        }
      })
      .catch(() => {
        if (!cancelled) {
          clearAuthToken();
          setUser(null);
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const login = useCallback(async ({ email, password }) => {
    const loginResponse = await loginAdmin({ email, password });
    setAuthToken(loginResponse.accessToken);
    try {
      const me = await getCurrentAdmin();
      setUser(me);
      return me;
    } catch {
      const fallbackUser = {
        userId: loginResponse.userId,
        email: loginResponse.email,
        role: loginResponse.role,
        storeId: loginResponse.storeId,
      };
      setUser(fallbackUser);
      return fallbackUser;
    }
  }, []);

  const isAuthenticated = Boolean(user);
  const isAdmin = Boolean(user && user.role === "ADMIN");

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated,
        isAdmin,
        isLoading,
        login,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth debe utilizarse dentro de AuthProvider");
  }
  return ctx;
}
