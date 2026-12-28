// Guarda la charla en la pestaña; hay navegadores que bloquean sessionStorage dentro de otros sitios
const CLAVE = 'futbot-charla'

export function leerCharla() {
  try {
    const charla = JSON.parse(sessionStorage.getItem(CLAVE))
    return Array.isArray(charla?.mensajes) ? charla : null
  } catch {
    return null
  }
}

export function guardarCharla(charla) {
  try {
    if (charla) sessionStorage.setItem(CLAVE, JSON.stringify(charla))
    else sessionStorage.removeItem(CLAVE)
  } catch {
    // Sin almacenamiento la charla dura lo que dure la página
  }
}
