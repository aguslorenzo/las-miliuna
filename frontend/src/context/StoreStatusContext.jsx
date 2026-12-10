import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { getStoreStatus } from "../api/publicApi";

const StoreStatusContext = createContext(null);

export function StoreStatusProvider({ children }) {
  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const setStoreStatus = useCallback((nextStatus) => {
    setStatus(nextStatus);
    setError(null);
    setLoading(false);
  }, []);

  const refreshStatus = useCallback(async () => {
    try {
      const data = await getStoreStatus();
      setStatus(data);
      setError(null);
      return data;
    } catch (err) {
      setError(err);
      return null;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshStatus();
  }, [refreshStatus]);

  const operationalMode = status?.operationalMode || "ONLINE_OPEN";
  const isWebPaused = operationalMode === "POS_OPEN_WEB_PAUSED";
  const onlineStoreOpen = status ? Boolean(status.onlineStoreOpen) : true;

  return (
    <StoreStatusContext.Provider
      value={{
        status,
        loading,
        error,
        operationalMode,
        isWebPaused,
        onlineStoreOpen,
        message: status?.message || "",
        refreshStatus,
        setStoreStatus,
      }}
    >
      {children}
    </StoreStatusContext.Provider>
  );
}

export function useStoreStatus() {
  const ctx = useContext(StoreStatusContext);
  if (!ctx) {
    throw new Error("useStoreStatus debe utilizarse dentro de StoreStatusProvider");
  }
  return ctx;
}
