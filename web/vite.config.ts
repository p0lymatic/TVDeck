import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  build: {
    outDir: '../tv/app/src/main/assets/web',
    emptyOutDir: true
  }
})
