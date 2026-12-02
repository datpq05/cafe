import { create } from 'zustand';
import { AUTH_TOKEN_STORAGE_KEY, configureHttpAuth } from '../services/http';
import { sessionDetails, type LoginResponse } from '../types/auth';

const DETAILS_KEY = 'artisan.auth.employee';
function restore(): LoginResponse | null {
  try {
    const accessToken = sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
    const details = sessionDetails.safeParse(JSON.parse(sessionStorage.getItem(DETAILS_KEY) ?? 'null'));
    if (accessToken && details.success && Date.parse(details.data.expiresAt) > Date.now()) {
      return { accessToken, ...details.data };
    }
    clearStorage();
  } catch { clearStorage(); }
  return null;
}
function clearStorage() {
  try {
    sessionStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
    sessionStorage.removeItem(DETAILS_KEY);
  } catch { /* Session storage can be unavailable in private browsing. */ }
}
interface SessionState {
  session: LoginResponse | null;
  start: (response: LoginResponse) => void;
  logout: () => void;
}
export const useSession = create<SessionState>((set) => ({
  session: restore(),
  start: (session) => {
    try {
      sessionStorage.setItem(DETAILS_KEY, JSON.stringify({ expiresAt: session.expiresAt, employee: session.employee }));
      sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, session.accessToken);
    } catch { clearStorage(); }
    set({ session });
  },
  logout: () => {
    clearStorage();
    set({ session: null });
  },
}));
const sessionEvents = new EventTarget();
export function onSessionExpired(listener: () => void) {
  sessionEvents.addEventListener('expired', listener);
  return () => sessionEvents.removeEventListener('expired', listener);
}
configureHttpAuth({
  getToken: () => useSession.getState().session?.accessToken ?? null,
  clearToken: () => useSession.getState().logout(),
  onUnauthorized: () => sessionEvents.dispatchEvent(new Event('expired')),
});
