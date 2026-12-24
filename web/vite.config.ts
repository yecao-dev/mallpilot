import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// In dev, /api/* is forwarded to Spring Boot on 8080, so the browser sees one origin and we need no CORS setup.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080' },
  },
})
