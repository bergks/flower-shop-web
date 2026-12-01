import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig(({ mode }) => {
  const { BACKEND_PROXY_TARGET } = loadEnv(mode, process.cwd(), 'BACKEND_PROXY_TARGET');

  return {
    plugins: [react()],
    server: {
      proxy: {
        '^/(?:api(?:/|$)|swagger-ui(?:\\.html$|/|$)|v3/api-docs(?:/|$))': {
          target: BACKEND_PROXY_TARGET || 'http://127.0.0.1:8080',
        },
      },
    },
  };
});
