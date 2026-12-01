import { createContext, useCallback, useEffect, useState, useSyncExternalStore } from 'react';
import {
  changePassword, getSession, loadCurrentUser, login, logout, refreshSession, subscribeSession,
} from '../api/client.js';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const session = useSyncExternalStore(subscribeSession, getSession);
  const [restoring, setRestoring] = useState(true);
  const [restoreError, setRestoreError] = useState(null);

  const restore = useCallback(async () => {
    setRestoring(true);
    setRestoreError(null);
    try {
      await refreshSession();
    } catch (error) {
      if (error.status !== 401) {
        setRestoreError(error);
      }
    } finally {
      setRestoring(false);
    }
  }, []);

  useEffect(() => { void restore(); }, [restore]);

  return (
    <AuthContext.Provider value={{
      ...session, restoring, restoreError, restore, login, logout, changePassword, loadCurrentUser,
    }}>
      {children}
    </AuthContext.Provider>
  );
}
