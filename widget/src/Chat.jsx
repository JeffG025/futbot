import { useEffect, useRef, useState } from 'react'
import TextoBot from './formato.jsx'
import { guardarCharla, leerCharla } from './memoria.js'
import { ESTILOS, textoSobre } from './estilos.js'
import { HERRAMIENTAS, TEXTOS } from './textos.js'

const MAX_MENSAJE = 500
const ESPERA_MS = 60_000
const COLOR = '#0b7a3b'

const Icono = ({ d, relleno }) => (
  <svg viewBox="0 0 24 24" fill={relleno ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2"
    strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={d} /></svg>
)
const Balon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinejoin="round" aria-hidden="true">
    <circle cx="12" cy="12" r="9.2" />
    <path fill="currentColor" d="m12 7.8 4 2.9-1.5 4.7h-5L8 10.7z" />
    <path d="M12 7.8V2.9M16 10.7l4.7-1.5M14.5 15.4l2.9 4M9.5 15.4l-2.9 4M8 10.7 3.3 9.2" />
  </svg>
)

function Consultas({ consultas, idioma, t }) {
  if (!consultas?.length) return null
  return (
    <details>
      <summary>{t.consultas(consultas.length)}</summary>
      <ul>
        {consultas.map((c, i) => (
          <li key={i}>
            {HERRAMIENTAS[c.herramienta]?.[idioma] ?? c.herramienta}{' '}
            <code>{Object.values(c.argumentos ?? {}).join(' · ')}</code>
            {!c.encontrada && ` (${t.sinDatos})`}
          </li>
        ))}
      </ul>
    </details>
  )
}

// Pregunta al servidor de FutBot; la demo pública usa en su lugar config.responder
function preguntarAlServidor(apiUrl, t) {
  return async (mensaje, sesionId) => {
    let res
    try {
      res = await fetch(`${apiUrl}/api/chat`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sesionId, mensaje }),
        signal: AbortSignal.timeout(ESPERA_MS),
      })
    } catch (e) {
      throw new Error(e.name === 'TimeoutError' ? t.errorTiempo : t.errorConexion)
    }
    const datos = await res.json().catch(() => ({}))
    // El servidor explica el motivo (límite de uso, proveedor caído): se muestra tal cual
    if (!res.ok || !datos.respuesta) throw new Error(datos.error || t.errorServidor)
    return datos
  }
}

export default function Chat({ config, control }) {
  const idioma = config.idioma === 'en' ? 'en' : 'es'
  const t = TEXTOS[idioma]
  const color = /^#[0-9a-f]{6}$/i.test(config.color ?? '') ? config.color : COLOR
  const responder = config.responder ?? preguntarAlServidor(config.apiUrl, t)
  const sugerencias = config.sugerencias ?? []
  const recordar = config.recordar !== false

  const [charla, setCharla] = useState(() => (recordar && leerCharla()) || { sesionId: null, mensajes: [] })
  const [abierto, setAbierto] = useState(Boolean(config.abierto))
  const [texto, setTexto] = useState('')
  const [esperando, setEsperando] = useState(false)
  const turno = useRef(0)
  const lista = useRef(null)
  const entrada = useRef(null)
  const burbuja = useRef(null)
  const visto = useRef(false)

  useEffect(() => {
    if (recordar) guardarCharla(charla.mensajes.length ? charla : null)
  }, [charla, recordar])

  // Baja solo la lista del chat (scrollIntoView movía también la página) y deja a la vista el inicio de la respuesta
  useEffect(() => {
    const caja = lista.current
    if (!caja) return
    const inicio = caja.lastElementChild.getBoundingClientRect().top - caja.getBoundingClientRect().top
    caja.scrollTop += inicio - 12
  }, [charla, esperando, abierto])

  // Al abrir se puede escribir de inmediato y al cerrar el foco vuelve al botón
  useEffect(() => {
    if (visto.current) (abierto ? entrada : burbuja).current?.focus({ preventScroll: true })
    visto.current = true
  }, [abierto])

  const agregar = (mensaje, sesionId) =>
    setCharla(c => ({ sesionId: sesionId ?? c.sesionId, mensajes: [...c.mensajes, mensaje] }))

  async function preguntar(pregunta) {
    const mensaje = pregunta.trim().slice(0, MAX_MENSAJE)
    if (!mensaje || esperando) return
    const este = ++turno.current
    setTexto('')
    setEsperando(true)
    agregar({ de: 'usuario', texto: mensaje })
    try {
      const datos = await responder(mensaje, charla.sesionId)
      if (este !== turno.current) return
      agregar({ de: 'bot', texto: datos.respuesta, consultas: datos.consultas }, datos.sesionId)
      window.dispatchEvent(new CustomEvent('futbot:respuesta', { detail: { mensaje, ...datos } }))
    } catch (e) {
      if (este !== turno.current) return
      agregar({ de: 'error', texto: e.message })
    }
    setEsperando(false)
  }

  // Si había una respuesta en camino, se descarta al cambiar de turno
  function reiniciar() {
    turno.current++
    setEsperando(false)
    setCharla({ sesionId: null, mensajes: [] })
    entrada.current?.focus()
  }

  control.current = { abrir: () => setAbierto(true), cerrar: () => setAbierto(false), preguntar }

  return (
    <div className={`futbot${abierto ? ' abierto' : ''}`} lang={idioma} style={{ '--color': color, '--sobre': textoSobre(color) }}
      onKeyDown={e => {
        // Las teclas del chat no deben activar los atajos del sitio
        e.stopPropagation()
        if (e.key === 'Escape') setAbierto(false)
      }}>
      <style>{ESTILOS}</style>

      {abierto && (
        <section className="ventana" role="dialog" aria-label={config.titulo ?? 'FutBot'}>
          <header className="encabezado">
            <div>
              <strong>{config.titulo ?? 'FutBot'}</strong>
              <span>{config.subtitulo ?? t.subtitulo}</span>
            </div>
            {charla.mensajes.length > 0 && (
              <button type="button" onClick={reiniciar} aria-label={t.nueva} title={t.nueva}>
                <Icono d="M4 12a8 8 0 1 0 2.6-5.9M4 4v4.6h4.6" />
              </button>
            )}
            <button type="button" onClick={() => setAbierto(false)} aria-label={t.cerrar}>
              <Icono d="M6 6l12 12M18 6 6 18" />
            </button>
          </header>

          <div className="mensajes" ref={lista} role="log" aria-live="polite" tabIndex={0} aria-label={config.titulo ?? 'FutBot'}>
            <div className="mensaje bot"><TextoBot texto={config.bienvenida ?? t.bienvenida} /></div>
            {!charla.mensajes.length && sugerencias.length > 0 && (
              <div className="sugerencias">
                {sugerencias.map(s => <button type="button" key={s} onClick={() => preguntar(s)}>{s}</button>)}
              </div>
            )}
            {charla.mensajes.map((m, i) => (
              <div key={i} className={`mensaje ${m.de}`}>
                {m.de === 'bot' ? <TextoBot texto={m.texto} /> : m.texto}
                {m.de === 'bot' && <Consultas consultas={m.consultas} idioma={idioma} t={t} />}
              </div>
            ))}
            {esperando && (
              <div className="mensaje bot pensando"><i /><i /><i /><span className="oculto">{t.pensando}</span></div>
            )}
          </div>

          <form onSubmit={e => { e.preventDefault(); preguntar(texto) }}>
            <input ref={entrada} value={texto} maxLength={MAX_MENSAJE} placeholder={t.escribe} aria-label={t.escribe}
              autoComplete="off" enterKeyHint="send" onChange={e => setTexto(e.target.value)} />
            <button type="submit" aria-label={t.enviar} aria-disabled={esperando || !texto.trim()}>
              <Icono d="M4 12h15M13 6l6 6-6 6" />
            </button>
          </form>
        </section>
      )}

      <button type="button" className="burbuja" ref={burbuja} onClick={() => setAbierto(a => !a)}
        aria-label={abierto ? t.cerrar : t.abrir} aria-expanded={abierto}>
        {abierto ? <Icono d="m6 9 6 6 6-6" /> : <Balon />}
      </button>
    </div>
  )
}
