import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    // A single browser origin keeps the session cookie on both HTTP and SSE requests.
    proxy: { '/api': 'http://127.0.0.1:8080' },
  },
})
