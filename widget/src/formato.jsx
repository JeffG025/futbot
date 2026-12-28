// Convierte el markdown ligero del bot (negritas, viñetas y títulos) a elementos; nunca inserta HTML
function conNegritas(texto) {
  return texto.split(/\*\*(.+?)\*\*/).map((trozo, i) => (i % 2 ? <strong key={i}>{trozo}</strong> : trozo))
}

export default function TextoBot({ texto }) {
  const bloques = []
  for (const linea of texto.split('\n')) {
    const vineta = linea.match(/^\s*[*•-]\s+(.*)$/)
    const ultimo = bloques.at(-1)
    if (vineta) {
      if (ultimo?.puntos) ultimo.puntos.push(vineta[1])
      else bloques.push({ puntos: [vineta[1]] })
    } else if (linea.trim()) {
      bloques.push({ parrafo: linea.replace(/^#+\s*/, '') })
    }
  }
  return bloques.map((b, i) =>
    b.puntos
      ? <ul key={i}>{b.puntos.map((p, j) => <li key={j}>{conNegritas(p)}</li>)}</ul>
      : <p key={i}>{conNegritas(b.parrafo)}</p>
  )
}
