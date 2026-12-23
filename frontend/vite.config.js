import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// npm run build puts the site inside the Spring Boot app (students don't need Node).
// npm run dev serves it on :5173 and sends /api calls to ./gradlew bootRun on :8080.
export default defineConfig({
  plugins: [react()],
  server: { proxy: { '/api': 'http://localhost:8080' } },
  build: { outDir: '../src/main/resources/static', emptyOutDir: true, chunkSizeWarningLimit: 6000 },
});
