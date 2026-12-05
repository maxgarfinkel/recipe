import { defineConfig, loadEnv, UserConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// https://vite.dev/config/
export default defineConfig(({ command, mode }) => {
    // VITE_AUTH_MODE=dev swaps Auth0 for a fixed dev user (src/auth/DevAuthProvider.tsx). The backend must run
    // under its dev or e2e Spring profile to accept that user's token.
    const authMode = process.env.VITE_AUTH_MODE ?? loadEnv(mode, process.cwd(), 'VITE_').VITE_AUTH_MODE;
    const devAuth = authMode === 'dev';
    if (devAuth && command === 'build' && mode === 'production') {
        throw new Error(
            'VITE_AUTH_MODE=dev is not allowed in a production build. Use the dev server, or build with --mode e2e.',
        );
    }

    // Where /api is proxied, by the dev server and by `vite preview`. The e2e stack (scripts/e2e/run.sh) runs its own
    // backend on another port.
    const apiTarget = process.env.API_PROXY_TARGET ?? 'http://localhost:8080';

    return {
        plugins: [react(), tailwindcss()],
        define: {
            __DEV_AUTH__: JSON.stringify(devAuth),
        },
        server: {
            proxy: {
                '/api': {
                    target: apiTarget,
                    changeOrigin: true,
                    secure: false,
                },
            },
        },
        test: {
            environment: 'jsdom',
            setupFiles: ['./src/testUtils/setup.ts'],
        },
    } as UserConfig;
});
