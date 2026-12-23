import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Local development only; no browser-to-database connection or CORS relaxation.
export default defineConfig({
  plugins: [react()],
  test: { environment: 'jsdom', include: ['src/test/*.test.jsx'] },
  server: { host: '127.0.0.1', port: 5173, strictPort: true,
    proxy: {
      '/api/v1': { target: 'http://127.0.0.1:8080', changeOrigin: true },
      '/actuator/health': { target: 'http://127.0.0.1:8080', changeOrigin: true }
    } },
  preview: { host: '127.0.0.1', port: 4173, strictPort: true,
    proxy: {
      '/api/v1': { target: 'http://127.0.0.1:8080', changeOrigin: true },
      '/actuator/health': { target: 'http://127.0.0.1:8080', changeOrigin: true }
    } },
});
