import { createRoot } from 'react-dom/client'
import Chat from './Chat.jsx'

// La API vive donde vive este script: el sitio pega la etiqueta y no tiene que configurar nada más
const origen = (() => {
  try {
    return new URL(document.currentScript.src).origin
  } catch {
    return ''
  }
})()

let montado = null

const FutBot = {
  // Monta el chat dentro de un Shadow DOM para que los estilos del sitio y los del widget no se mezclen
  init(config = {}) {
    if (montado) return montado
    const anfitrion = document.createElement('div')
    anfitrion.id = 'futbot-widget'
    document.body.appendChild(anfitrion)
    const raiz = createRoot(anfitrion.attachShadow({ mode: 'open' }))
    const control = { current: null }
    raiz.render(<Chat config={{ ...config, apiUrl: (config.apiUrl ?? origen).replace(/\/+$/, '') }} control={control} />)

    montado = {
      abrir: () => control.current?.abrir(),
      cerrar: () => control.current?.cerrar(),
      preguntar: texto => {
        control.current?.abrir()
        return control.current?.preguntar(String(texto))
      },
      destruir: () => {
        raiz.unmount()
        anfitrion.remove()
        montado = null
      },
    }
    return montado
  },
}

window.FutBot = FutBot
export default FutBot
