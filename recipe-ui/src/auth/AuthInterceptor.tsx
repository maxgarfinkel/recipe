import { useEffect } from 'react';
import api from '../api.ts';
import { useAppAuth } from './AppAuth.ts';

export function AuthInterceptor() {
    const { getAccessToken } = useAppAuth();

    useEffect(() => {
        const interceptorId = api.interceptors.request.use(async (config) => {
            const token = await getAccessToken();
            config.headers.Authorization = `Bearer ${token}`;
            return config;
        });
        return () => api.interceptors.request.eject(interceptorId);
    }, [getAccessToken]);

    return null;
}
