// Demo sin servidor: usa el widget real, pero responde con lo que el bot contestó de verdad ese día
const TEXTOS = {
  en: {
    pagina: 'FutBot: a football chatbot that shows its data',
    otroIdioma: 'Español', codigo: 'Code on GitHub',
    titulo: 'Ask about football, then check the data',
    entrada: 'FutBot is a chat widget you can drop into any website. Instead of answering from memory, it picks a data lookup, reads the result and writes the reply. Pick a question and compare the two.',
    preguntas: 'Questions', datos: 'What the bot received',
    sinConsulta: 'The bot made no lookups for this one: the question is not about football, so it declined without spending the data quota.',
    demo: 'This page only replays recorded answers, so I can’t look that one up. Pick a question from the list, or run FutBot with your own free API keys: the steps are in the GitHub README.',
    tiempo: s => `The bot took ${s} s to answer when this was recorded.`,
    rechazo: 'The backend returned this error (in Spanish) instead of data, and the bot said so without making up a table:',
    equipoId: 'Team found', mas: n => `and ${n} more rows`,
    instalar: 'Adding it to a site', instalarTexto: 'Two script tags. The widget runs inside a Shadow DOM, so the site’s styles and its own never mix.',
    grabado: 'Answers recorded on 28 December 2026 from the real bot (Spring Boot, Gemini and two football APIs). Tables and fixtures are from that day. This page sends nothing to any server.',
    otraFuente: 'Match details from API-Football.',
    columnas: { equipo: 'Team', jugados: 'P', ganados: 'W', empatados: 'D', perdidos: 'L', diferencia: 'GD', puntos: 'Pts', nombre: 'Player', goles: 'Goals', penales: 'Penalties', asistencias: 'Assists', minuto: 'Min', jugador: 'Player', fecha: 'Date', local: 'Home', marcador: 'Score', visitante: 'Away' },
  },
  es: {
    pagina: 'FutBot: un chatbot de fútbol que enseña sus datos',
    otroIdioma: 'English', codigo: 'Código en GitHub',
    titulo: 'Pregunta de fútbol y comprueba los datos',
    entrada: 'FutBot es un chat que se agrega a cualquier página web. En lugar de contestar de memoria, elige una consulta de datos, lee el resultado y escribe la respuesta. Elige una pregunta y compara las dos cosas.',
    preguntas: 'Preguntas', datos: 'Lo que recibió el bot',
    sinConsulta: 'Para esta no hizo ninguna consulta: la pregunta no es de fútbol, así que la rechazó sin gastar datos.',
    demo: 'Esta página solo repite respuestas grabadas, así que no puedo buscar eso. Elige una pregunta de la lista, o corre FutBot con tus propias claves gratuitas: los pasos están en el README de GitHub.',
    tiempo: s => `El bot tardó ${s} s en contestar cuando se grabó.`,
    rechazo: 'El backend devolvió este error en lugar de datos, y el bot lo dijo sin inventar una tabla:',
    equipoId: 'Equipo encontrado', mas: n => `y ${n} filas más`,
    instalar: 'Cómo se agrega a un sitio', instalarTexto: 'Dos etiquetas de script. El widget vive en un Shadow DOM: los estilos del sitio y los suyos no se mezclan.',
    grabado: 'Respuestas grabadas el 28 de diciembre de 2026 con el bot real (Spring Boot, Gemini y dos APIs de fútbol). Las tablas y los calendarios son de ese día. Esta página no envía nada a ningún servidor.',
    otraFuente: 'Detalle de partidos de API-Football.',
    columnas: { equipo: 'Equipo', jugados: 'PJ', ganados: 'G', empatados: 'E', perdidos: 'P', diferencia: 'DG', puntos: 'Pts', nombre: 'Jugador', goles: 'Goles', penales: 'Penales', asistencias: 'Asistencias', minuto: 'Min', jugador: 'Jugador', fecha: 'Fecha', local: 'Local', marcador: 'Marcador', visitante: 'Visitante' },
  },
}

const ESTADISTICAS = {
  'Shots on Goal': 'Tiros a puerta', 'Shots off Goal': 'Tiros fuera', 'Total Shots': 'Tiros totales', 'Blocked Shots': 'Tiros bloqueados',
  'Shots insidebox': 'Tiros dentro del área', 'Shots outsidebox': 'Tiros fuera del área', Fouls: 'Faltas', 'Corner Kicks': 'Córners',
  Offsides: 'Fueras de juego', 'Ball Possession': 'Posesión', 'Yellow Cards': 'Amarillas', 'Red Cards': 'Rojas',
  'Goalkeeper Saves': 'Atajadas', 'Total passes': 'Pases', 'Passes accurate': 'Pases acertados', 'Passes %': 'Precisión de pase',
}

const NOMBRES = {
  obtener_tabla: { es: 'Tabla de posiciones', en: 'League table' },
  obtener_goleadores: { es: 'Goleadores', en: 'Top scorers' },
  goles_de_partido: { es: 'Goles del partido', en: 'Goals in the match' },
  obtener_estadisticas_partido: { es: 'Estadísticas del partido', en: 'Match stats' },
  obtener_partidos_jornada: { es: 'Partidos de la jornada', en: 'Matchday results' },
  buscar_equipo: { es: 'Buscar equipo', en: 'Find team' },
  partidos_de_equipo: { es: 'Partidos del equipo', en: 'Team matches' },
}

const FILAS = 10
const ANCHO_CON_CHAT = 1000
const $ = id => document.getElementById(id)
const respuestas = await fetch('respuestas.json').then(r => r.json())

let idioma = new URLSearchParams(location.search).get('lang') ?? (navigator.language.startsWith('es') ? 'es' : 'en')
if (!TEXTOS[idioma]) idioma = 'en'
let chat = null

const normal = texto => texto.toLowerCase().normalize('NFD').replace(/[^a-z0-9]+/g, ' ').trim()
const grabadas = () => respuestas.filter(r => r.idioma === idioma)

// Crea un elemento con texto, sin insertar HTML
function el(etiqueta, clase, ...hijos) {
  const nodo = document.createElement(etiqueta)
  if (clase) nodo.className = clase
  nodo.append(...hijos.map(h => h ?? ''))
  return nodo
}

function tabla(columnas, filas) {
  const t = TEXTOS[idioma]
  const numerica = c => !['equipo', 'nombre', 'jugador', 'minuto', 'fecha', 'local', 'visitante'].includes(c)
  const cuerpo = el('tbody')
  for (const fila of filas.slice(0, FILAS)) {
    cuerpo.append(el('tr', '', ...columnas.map(c =>
      el('td', [numerica(c) && 'n', ['puntos', 'goles', 'marcador'].includes(c) && 'fuerte'].filter(Boolean).join(' '), String(fila[c] ?? '0')))))
  }
  const cabecera = el('tr', '', ...columnas.map(c => {
    const th = el('th', numerica(c) ? 'n' : '', t.columnas[c])
    th.scope = 'col'
    return th
  }))
  const caja = el('div', 'tabla', el('table', '', el('thead', '', cabecera), cuerpo))
  caja.tabIndex = 0
  caja.setAttribute('role', 'region')
  caja.setAttribute('aria-label', t.datos)
  return filas.length > FILAS ? [caja, el('p', 'nota', t.mas(filas.length - FILAS))] : [caja]
}

function duelo(local, visitante, filas) {
  const caja = el('div', 'duelo', el('b', '', local), el('span', '', 'vs'), el('b', '', visitante))
  for (const f of filas) {
    caja.append(el('span', '', f.local), el('span', '', idioma === 'es' ? ESTADISTICAS[f.nombre] ?? f.nombre : f.nombre), el('span', '', f.visitante))
  }
  return caja
}

function partidos(lista) {
  const dia = new Intl.DateTimeFormat(idioma === 'es' ? 'es-MX' : 'en-US', { day: 'numeric', month: 'short', year: 'numeric' })
  return tabla(['fecha', 'local', 'marcador', 'visitante'], lista.map(p => ({
    ...p, fecha: dia.format(new Date(p.fechaUtc)), marcador: p.golesLocal == null ? '–' : `${p.golesLocal} – ${p.golesVisitante}`,
  })))
}

// Dibuja lo que devolvió cada herramienta, sin pasar por el texto del bot
function detalle(c) {
  const t = TEXTOS[idioma]
  const d = c.datos
  if (!c.encontrada || !d) return [el('p', '', t.rechazo), Object.assign(el('p', 'aviso', c.error), { lang: 'es' })]
  switch (c.herramienta) {
    case 'obtener_tabla':
      return [el('p', 'nota', `${d.competicion}, ${d.temporada}`), ...tabla(['equipo', 'jugados', 'ganados', 'empatados', 'perdidos', 'diferencia', 'puntos'], d.posiciones)]
    case 'obtener_goleadores':
      return [el('p', 'nota', `${d.competicion}, ${d.temporada}`), ...tabla(['nombre', 'equipo', 'goles', 'penales', 'asistencias'], d.goleadores)]
    case 'goles_de_partido':
      return [el('p', '', `${d.local} ${d.golesLocal} – ${d.golesVisitante} ${d.visitante}`), ...tabla(['minuto', 'jugador', 'equipo'], d.goles)]
    case 'obtener_estadisticas_partido':
      return [duelo(d.local, d.visitante, d.estadisticas)]
    case 'obtener_partidos_jornada':
    case 'partidos_de_equipo':
      return partidos(d)
    case 'buscar_equipo':
      return [el('p', '', `${t.equipoId}: ${d.map(e => `${e.nombre} (id ${e.id})`).join(', ')}`)]
    default:
      return [el('pre', '', JSON.stringify(d, null, 2))]
  }
}

// Abre los datos justo debajo de la pregunta para compararlos con el chat de al lado
function mostrarDatos(grabada) {
  const t = TEXTOS[idioma]
  document.querySelector('.datos')?.remove()
  for (const boton of $('preguntas').querySelectorAll('button')) {
    const elegida = boton.dataset.id === grabada?.id
    boton.setAttribute('aria-expanded', elegida)
    if (!elegida) continue
    const consultas = grabada.consultas.map(c => el('div', 'consulta',
      el('h3', '', `${t.datos}: ${(NOMBRES[c.herramienta]?.[idioma] ?? c.herramienta).toLowerCase()}`),
      el('p', 'llamada', `${c.herramienta}(${Object.entries(c.argumentos).map(([k, v]) => `${k}: ${JSON.stringify(v)}`).join(', ')})`),
      ...detalle(c)))
    const panel = el('div', 'datos',
      ...(consultas.length ? consultas : [el('p', '', t.sinConsulta)]),
      el('p', 'nota', t.tiempo((grabada.ms / 1000).toLocaleString(idioma, { maximumFractionDigits: 1 }))))
    boton.after(panel)
    boton.parentElement.scrollIntoView({ block: 'nearest', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
  }
}

// Ocupa el lugar del servidor: misma forma de respuesta que POST /api/chat
async function responder(mensaje) {
  await new Promise(listo => setTimeout(listo, 700))
  const t = TEXTOS[idioma]
  const grabada = grabadas().find(r => normal(r.pregunta) === normal(mensaje))
  mostrarDatos(grabada)
  return grabada
    ? { sesionId: 'demo', respuesta: grabada.respuesta, consultas: grabada.consultas }
    : { sesionId: 'demo', respuesta: t.demo, consultas: [] }
}

function pintar() {
  const t = TEXTOS[idioma]
  document.documentElement.lang = idioma
  document.title = t.pagina
  for (const nodo of document.querySelectorAll('[data-t]')) nodo.textContent = t[nodo.dataset.t]
  $('idioma').textContent = t.otroIdioma
  $('idioma').lang = idioma === 'es' ? 'en' : 'es'
  $('preguntas').replaceChildren(...grabadas().map(r => {
    const boton = el('button', '', r.pregunta)
    boton.type = 'button'
    boton.dataset.id = r.id
    boton.setAttribute('aria-expanded', 'false')
    boton.addEventListener('click', () => chat.preguntar(r.pregunta))
    return el('li', '', boton)
  }))
  chat?.destruir()
  chat = window.FutBot.init({ idioma, color: '#ffd23f', recordar: false, abierto: innerWidth >= ANCHO_CON_CHAT, responder })
}

$('idioma').addEventListener('click', () => {
  idioma = idioma === 'es' ? 'en' : 'es'
  history.replaceState(null, '', `?lang=${idioma}`)
  pintar()
})

pintar()
