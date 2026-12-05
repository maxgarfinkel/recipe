import { AppAuth, AppAuthContext } from './AppAuth.ts';

/**
 * Dev-only login bypass: always logged in, sending the token the backend accepts under its dev/e2e profile
 * (DevJwtDecoder.TOKEN). Only reachable when built with VITE_AUTH_MODE=dev; production bundles must not contain it
 * (scripts/check-no-dev-auth.mjs).
 */
export const DEV_TOKEN = 'dev-token';

const devAuth: AppAuth = Object.freeze({
    isLoading: false,
    isAuthenticated: true,
    login: () => {},
    logout: () => {},
    getAccessToken: () => Promise.resolve(DEV_TOKEN),
});

export function DevAuthProvider({ children }: { children: React.ReactNode }) {
    return <AppAuthContext.Provider value={devAuth}>{children}</AppAuthContext.Provider>;
}
