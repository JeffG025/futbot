import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ command }) => ({
  plugins: [react()],
  server: { port: 5175, strictPort: true },
  // Se escribe en React y se empaqueta con Preact: el visitante descarga la quinta parte
  resolve: {
    alias: {
      'react-dom/client': 'preact/compat/client',
      'react-dom': 'preact/compat',
      'react/jsx-runtime': 'preact/jsx-runtime',
      react: 'preact/compat',
    },
  },
  // En modo librería Vite no reemplaza process.env.NODE_ENV y el navegador no tiene process
  define: command === 'build' ? { 'process.env.NODE_ENV': JSON.stringify('production') } : undefined,
  build: {
    // Un solo archivo que expone window.FutBot
    lib: { entry: 'src/widget.jsx', name: 'FutBot', formats: ['iife'], fileName: () => 'futbot.js' },
  },
}))
