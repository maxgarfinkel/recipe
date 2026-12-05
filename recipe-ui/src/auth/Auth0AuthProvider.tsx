import { Auth0Provider, useAuth0 } from '@auth0/auth0-react';
import { useMemo } from 'react';
import { AppAuth, AppAuthContext } from './AppAuth.ts';

function Auth0Bridge({ children }: { children: React.ReactNode }) {
    const { isLoading, isAuthenticated, loginWithRedirect, logout, getAccessTokenSilently } = useAuth0();

    const auth = useMemo<AppAuth>(
        () => ({
            isLoading,
            isAuthenticated,
            login: () => {
                void loginWithRedirect();
            },
            logout: () => {
                void logout({ logoutParams: { returnTo: window.location.origin } });
            },
            getAccessToken: () => getAccessTokenSilently(),
        }),
        [isLoading, isAuthenticated, loginWithRedirect, logout, getAccessTokenSilently],
    );

    return <AppAuthContext.Provider value={auth}>{children}</AppAuthContext.Provider>;
}

export function Auth0AuthProvider({ children }: { children: React.ReactNode }) {
    return (
        <Auth0Provider
            domain={import.meta.env.VITE_AUTH0_DOMAIN}
            clientId={import.meta.env.VITE_AUTH0_CLIENT_ID}
            authorizationParams={{
                redirect_uri: window.location.origin,
                audience: import.meta.env.VITE_AUTH0_AUDIENCE,
            }}
        >
            <Auth0Bridge>{children}</Auth0Bridge>
        </Auth0Provider>
    );
}
