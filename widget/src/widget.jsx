import { createRoot } from 'react-dom/client'
import Chat from './Chat.jsx'

// Punto de entrada del build embebible: expone window.FutBot.init({...})
const FutBot = {
  init(config = {}) {
    if (document.getElementById('futbot-widget')) return
    const contenedor = document.createElement('div')
    contenedor.id = 'futbot-widget'
    document.body.appendChild(contenedor)
    createRoot(contenedor).render(<Chat config={config} />)
  },
}

window.FutBot = FutBot
export default FutBot
