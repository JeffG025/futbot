import { useEffect, useRef, useState } from 'react'

// Animaciones que no se pueden expresar con estilos inline
const CSS_ANIMACIONES = `
@keyframes futbot-rebote { 0%,80%,100%{transform:scale(.6);opacity:.4} 40%{transform:scale(1);opacity:1} }
@keyframes futbot-aparecer { from{opacity:0;transform:translateY(12px)} to{opacity:1;transform:translateY(0)} }
`

// Convierte el markdown ligero del bot (negritas y viñetas) a JSX sin dependencias
function TextoBot({ texto }) {
  return texto.split('\n').map((linea, i) => (
    <span key={i}>
      {i > 0 && <br />}
      {linea.replace(/^\s*\* /, '• ').split('**').map((trozo, j) =>
        j % 2 === 1 ? <strong key={j}>{trozo}</strong> : trozo
      )}
    </span>
  ))
}

export default function Chat({ config = {} }) {
  const apiUrl = config.apiUrl ?? 'http://localhost:8086'
  const color = config.color ?? '#0b7a3b'
  const titulo = config.titulo ?? 'FutBot'
  const subtitulo = config.subtitulo ?? 'Tu asistente de fútbol'
  const bienvenida = config.bienvenida ??
    '¡Hola! ⚽ Pregúntame por resultados, tablas de posiciones, goleadores o los partidos de tu equipo.'

  const [abierto, setAbierto] = useState(false)
  const [mensajes, setMensajes] = useState([{ de: 'bot', texto: bienvenida }])
  const [texto, setTexto] = useState('')
  const [escribiendo, setEscribiendo] = useState(false)
  const sesionRef = useRef(sessionStorage.getItem('futbot-sesion') || '')
  const finRef = useRef(null)

  useEffect(() => {
    finRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [mensajes, escribiendo, abierto])

  async function enviar() {
    const mensaje = texto.trim()
    if (!mensaje || escribiendo) return
    setTexto('')
    setMensajes(m => [...m, { de: 'usuario', texto: mensaje }])
    setEscribiendo(true)
    try {
      const res = await fetch(`${apiUrl}/api/chat`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sesionId: sesionRef.current || null, mensaje }),
      })
      const data = await res.json().catch(() => ({}))
      if (!res.ok) {
        // El servidor explica el motivo (límite de uso, proveedor caído…); mostrarlo tal cual
        setMensajes(m => [...m, {
          de: 'bot',
          error: true,
          texto: data.error || 'El servidor no pudo procesar la pregunta. Intenta de nuevo.',
        }])
        return
      }
      sesionRef.current = data.sesionId
      sessionStorage.setItem('futbot-sesion', data.sesionId)
      setMensajes(m => [...m, { de: 'bot', texto: data.respuesta }])
    } catch (e) {
      setMensajes(m => [...m, {
        de: 'bot',
        error: true,
        texto: 'No pude conectar con el servidor en este momento. Intenta de nuevo en unos segundos.',
      }])
    } finally {
      setEscribiendo(false)
    }
  }

  const st = estilos(color)

  return (
    <>
      <style>{CSS_ANIMACIONES}</style>

      {abierto && (
        <div style={st.ventana}>
          <div style={st.encabezado}>
            <div>
              <div style={st.titulo}>⚽ {titulo}</div>
              <div style={st.subtitulo}>{subtitulo}</div>
            </div>
            <button style={st.cerrar} onClick={() => setAbierto(false)} aria-label="Cerrar chat">✕</button>
          </div>

          <div style={st.mensajes}>
            {mensajes.map((m, i) => (
              <div key={i} style={{
                ...st.burbujaMensaje,
                ...(m.de === 'usuario' ? st.msgUsuario : m.error ? st.msgError : st.msgBot),
              }}>
                {m.de === 'bot' && !m.error ? <TextoBot texto={m.texto} /> : m.texto}
              </div>
            ))}
            {escribiendo && (
              <div style={{ ...st.burbujaMensaje, ...st.msgBot, ...st.escribiendo }}>
                {[0, 1, 2].map(n => (
                  <span key={n} style={{ ...st.punto, animationDelay: `${n * 0.15}s` }} />
                ))}
              </div>
            )}
            <div ref={finRef} />
          </div>

          <div style={st.zonaInput}>
            <input
              style={st.input}
              value={texto}
              placeholder="Escribe tu pregunta…"
              onChange={e => setTexto(e.target.value)}
              onKeyDown={e => e.key === 'Enter' && !e.shiftKey && enviar()}
              disabled={escribiendo}
            />
            <button
              style={{ ...st.enviar, opacity: escribiendo || !texto.trim() ? 0.5 : 1 }}
              onClick={enviar}
              disabled={escribiendo || !texto.trim()}
              aria-label="Enviar"
            >➤</button>
          </div>
        </div>
      )}

      <button style={st.burbujaFlotante} onClick={() => setAbierto(a => !a)} aria-label="Abrir chat de fútbol">
        {abierto ? '✕' : '⚽'}
      </button>
    </>
  )
}

function estilos(color) {
  const fuente = "system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif"
  return {
    burbujaFlotante: {
      position: 'fixed', bottom: 20, right: 20, zIndex: 999999,
      width: 56, height: 56, borderRadius: '50%', border: 'none',
      background: color, color: '#fff', fontSize: 26, cursor: 'pointer',
      boxShadow: '0 4px 14px rgba(0,0,0,.25)', fontFamily: fuente,
      display: 'flex', alignItems: 'center', justifyContent: 'center',
    },
    ventana: {
      position: 'fixed', bottom: 88, right: 20, zIndex: 999999,
      width: 360, maxWidth: 'calc(100vw - 32px)', height: 520, maxHeight: 'calc(100vh - 120px)',
      background: '#fff', borderRadius: 16, overflow: 'hidden',
      boxShadow: '0 10px 40px rgba(0,0,0,.28)', fontFamily: fuente,
      display: 'flex', flexDirection: 'column', animation: 'futbot-aparecer .2s ease-out',
    },
    encabezado: {
      background: color, color: '#fff', padding: '13px 16px',
      display: 'flex', justifyContent: 'space-between', alignItems: 'center',
    },
    titulo: { fontWeight: 700, fontSize: 16 },
    subtitulo: { fontSize: 12, opacity: 0.85, marginTop: 2 },
    cerrar: {
      background: 'transparent', border: 'none', color: '#fff',
      fontSize: 16, cursor: 'pointer', padding: 4,
    },
    mensajes: {
      flex: 1, overflowY: 'auto', padding: 12, background: '#f2f4f7',
      display: 'flex', flexDirection: 'column', gap: 8,
    },
    burbujaMensaje: {
      maxWidth: '82%', padding: '9px 13px', borderRadius: 14,
      fontSize: 14, lineHeight: 1.45,
    },
    msgBot: {
      alignSelf: 'flex-start', background: '#fff', color: '#1c2430',
      border: '1px solid #e2e6ec', borderBottomLeftRadius: 4,
    },
    msgUsuario: {
      alignSelf: 'flex-end', background: color, color: '#fff',
      borderBottomRightRadius: 4,
    },
    msgError: {
      alignSelf: 'flex-start', background: '#fdecec', color: '#8a1f2b',
      border: '1px solid #f3c2c7', borderBottomLeftRadius: 4,
    },
    escribiendo: { display: 'flex', gap: 4, padding: '12px 14px' },
    punto: {
      width: 7, height: 7, borderRadius: '50%', background: '#9aa4b1',
      display: 'inline-block', animation: 'futbot-rebote 1s infinite',
    },
    zonaInput: {
      display: 'flex', gap: 8, padding: 10, background: '#fff',
      borderTop: '1px solid #e2e6ec',
    },
    input: {
      flex: 1, padding: '10px 14px', borderRadius: 999, border: '1px solid #cdd4dd',
      outline: 'none', fontSize: 14, fontFamily: fuente, color: '#1c2430', background: '#fff',
    },
    enviar: {
      width: 42, height: 42, borderRadius: '50%', border: 'none',
      background: color, color: '#fff', fontSize: 16, cursor: 'pointer',
    },
  }
}
