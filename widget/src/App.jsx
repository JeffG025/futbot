import Chat from './Chat.jsx'

// Página de desarrollo: simula un sitio de estadísticas con el widget montado (HMR)
function App() {
  return (
    <div style={{ fontFamily: 'system-ui, sans-serif', minHeight: '100vh', background: '#f7f8fa', margin: 0 }}>
      <header style={{ background: '#0b7a3b', color: '#fff', padding: '18px 32px' }}>
        <strong style={{ fontSize: 20 }}>GolStats ⚽</strong>
        <span style={{ marginLeft: 12, opacity: 0.85 }}>Estadísticas y resultados (página de prueba en dev)</span>
      </header>
      <main style={{ padding: 32, maxWidth: 900 }}>
        <h2 style={{ color: '#1c2430' }}>Desarrollo del widget</h2>
        <p style={{ color: '#4a5568' }}>
          Esta página solo existe en modo dev para trabajar la UI del chat con recarga en caliente.
          El botón flotante de la esquina inferior derecha es el producto.
        </p>
      </main>
      <Chat config={{}} />
    </div>
  )
}

export default App
