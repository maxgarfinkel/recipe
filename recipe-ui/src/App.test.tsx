import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AxiosAdapter, InternalAxiosRequestConfig } from 'axios';
import App from './App.tsx';
import api from './api.ts';
import { DevAuthProvider, DEV_TOKEN } from './auth/DevAuthProvider.tsx';
import { Auth0AuthProvider } from './auth/Auth0AuthProvider.tsx';
import { AuthProvider } from './auth/AuthProvider.tsx';

const auth0 = vi.hoisted(() => ({
    state: { isLoading: false, isAuthenticated: false },
    loginWithRedirect: vi.fn(),
    logout: vi.fn(),
    getAccessTokenSilently: vi.fn(),
    providerProps: vi.fn(),
}));

vi.mock('@auth0/auth0-react', () => ({
    Auth0Provider: (props: { children: React.ReactNode }) => {
        auth0.providerProps(props);
        return <>{props.children}</>;
    },
    useAuth0: () => ({
        ...auth0.state,
        loginWithRedirect: auth0.loginWithRedirect,
        logout: auth0.logout,
        getAccessTokenSilently: auth0.getAccessTokenSilently,
    }),
}));

// Pages that load the Markdown editor, which jsdom can't style; not under test here.
vi.mock('./recipe/RecipeEditorPage.tsx', () => ({ default: () => null }));
vi.mock('./recipe/importing/ImportRecipePage.tsx', () => ({ default: () => null }));

const requests: InternalAxiosRequestConfig[] = [];
const originalAdapter = api.defaults.adapter;

beforeEach(() => {
    requests.length = 0;
    auth0.state = { isLoading: false, isAuthenticated: false };
    auth0.loginWithRedirect.mockReset();
    auth0.getAccessTokenSilently.mockReset();
    auth0.providerProps.mockReset();
    const adapter: AxiosAdapter = async (config) => {
        requests.push(config);
        return { data: [], status: 200, statusText: 'OK', headers: {}, config };
    };
    api.defaults.adapter = adapter;
});

afterEach(() => {
    cleanup();
    api.defaults.adapter = originalAdapter;
});

function renderApp(provider: (children: React.ReactNode) => React.ReactNode) {
    return render(<MemoryRouter initialEntries={['/']}>{provider(<App />)}</MemoryRouter>);
}

describe('dev auth (VITE_AUTH_MODE=dev)', () => {
    it('goes straight to the recipe list, sending the dev token, without Auth0', async () => {
        renderApp((children) => <DevAuthProvider>{children}</DevAuthProvider>);

        expect(await screen.findByRole('heading', { name: 'Recipes' })).toBeInTheDocument();
        await waitFor(() => expect(requests).toHaveLength(1));
        expect(requests[0].url).toBe('recipe/');
        expect(requests[0].headers.Authorization).toBe(`Bearer ${DEV_TOKEN}`);
        expect(auth0.providerProps).not.toHaveBeenCalled();
        expect(auth0.loginWithRedirect).not.toHaveBeenCalled();
    });
});

describe('Auth0 (default)', () => {
    it('is the provider a normal build uses', () => {
        render(
            <AuthProvider>
                <span>child</span>
            </AuthProvider>,
        );

        expect(auth0.providerProps).toHaveBeenCalled();
    });

    it('redirects a logged-out visitor to Auth0 login and shows nothing', async () => {
        renderApp((children) => <Auth0AuthProvider>{children}</Auth0AuthProvider>);

        await waitFor(() => expect(auth0.loginWithRedirect).toHaveBeenCalledTimes(1));
        expect(screen.queryByRole('heading', { name: 'Recipes' })).not.toBeInTheDocument();
        expect(requests).toHaveLength(0);
    });

    it('shows a loading screen while Auth0 is loading', () => {
        auth0.state = { isLoading: true, isAuthenticated: false };

        renderApp((children) => <Auth0AuthProvider>{children}</Auth0AuthProvider>);

        expect(screen.getByText('Loading...')).toBeInTheDocument();
        expect(auth0.loginWithRedirect).not.toHaveBeenCalled();
    });

    it('shows the recipe list to a logged-in user, sending their Auth0 token', async () => {
        auth0.state = { isLoading: false, isAuthenticated: true };
        auth0.getAccessTokenSilently.mockResolvedValue('auth0-access-token');

        renderApp((children) => <Auth0AuthProvider>{children}</Auth0AuthProvider>);

        expect(await screen.findByRole('heading', { name: 'Recipes' })).toBeInTheDocument();
        await waitFor(() => expect(requests).toHaveLength(1));
        expect(requests[0].headers.Authorization).toBe('Bearer auth0-access-token');
        expect(auth0.loginWithRedirect).not.toHaveBeenCalled();
    });
});
