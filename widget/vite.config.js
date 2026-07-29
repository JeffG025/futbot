import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig(({ command }) => ({
  plugins: [react()],
  server: {
    port: 5175,
    strictPort: true,
  },
  // En modo librería Vite no reemplaza process.env.NODE_ENV (React lo referencia y el navegador no tiene process)
  define: command === 'build' ? { 'process.env.NODE_ENV': JSON.stringify('production') } : undefined,
  build: {
    // Un solo archivo autocontenido (React incluido) que expone window.FutBot
    lib: {
      entry: 'src/widget.jsx',
      name: 'FutBot',
      formats: ['iife'],
      fileName: () => 'futbot.js',
    },
  },
}))
