import { createContext, useContext } from 'react';

/**
 * What the app needs from authentication, independent of how it is done.
 * Provided by Auth0AuthProvider normally, or by DevAuthProvider when built with VITE_AUTH_MODE=dev.
 */
export interface AppAuth {
    isLoading: boolean;
    isAuthenticated: boolean;
    login: () => void;
    logout: () => void;
    getAccessToken: () => Promise<string>;
}

export const AppAuthContext = createContext<AppAuth | null>(null);

export function useAppAuth(): AppAuth {
    const auth = useContext(AppAuthContext);
    if (!auth) {
        throw new Error('useAppAuth must be used inside an auth provider (see auth/AuthProvider.tsx)');
    }
    return auth;
}
