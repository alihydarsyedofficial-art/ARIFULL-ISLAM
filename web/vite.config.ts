import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  base: './',
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:3000',
        changeOrigin: true,
      },
    },
  },
  esbuild: {
    drop: ['debugger'],
    pure: ['console.debug'],
  },
  optimizeDeps: {
    include: ['react', 'react-dom', 'lucide-react', 'hls.js'],
    exclude: ['@mediapipe/tasks-vision'],
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    target: 'es2020',
    minify: 'esbuild',
    cssCodeSplit: true,
    cssMinify: true,
    sourcemap: false,
    reportCompressedSize: false,
    chunkSizeWarningLimit: 700,
    rollupOptions: {
      output: {
        manualChunks(id) {
          const normId = id.replace(/\\/g, '/');
          if (!normId.includes('/node_modules/')) return undefined;
          if (normId.includes('/firebase/') || normId.includes('/@firebase/')) {
            return 'vendor-firebase';
          }
          if (
            normId.includes('/recharts/') ||
            normId.includes('/d3-') ||
            normId.includes('/victory-vendor/') ||
            normId.includes('/decimal.js-light/') ||
            normId.includes('/recharts-scale/')
          ) {
            return 'vendor-charts';
          }
          if (normId.includes('/lucide-react/')) {
            return 'vendor-icons';
          }
          if (
            normId.includes('/react/') ||
            normId.includes('/react-dom/') ||
            normId.includes('/scheduler/')
          ) {
            return 'vendor-react';
          }
          if (normId.includes('/hls.js/')) {
            return 'vendor-hls';
          }
          if (normId.includes('/@mediapipe/')) {
            return 'vendor-mediapipe';
          }
          if (normId.includes('/@zip.js/')) {
            return 'vendor-zip';
          }
          return undefined;
        },
      },
    },
  },
});
