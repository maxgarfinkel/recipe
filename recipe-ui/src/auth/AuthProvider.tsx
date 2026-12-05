import { Auth0AuthProvider } from './Auth0AuthProvider.tsx';
import { DevAuthProvider } from './DevAuthProvider.tsx';

/**
 * Auth0, unless built or served with VITE_AUTH_MODE=dev. __DEV_AUTH__ is a build-time constant (vite.config.ts),
 * so a normal build drops DevAuthProvider entirely.
 */
export function AuthProvider({ children }: { children: React.ReactNode }) {
    if (__DEV_AUTH__) {
        return <DevAuthProvider>{children}</DevAuthProvider>;
    }
    return <Auth0AuthProvider>{children}</Auth0AuthProvider>;
}
