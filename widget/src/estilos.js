// Texto blanco u oscuro según cuál se lee mejor sobre el color que elija el sitio
export function textoSobre(color) {
  const canal = i => {
    const v = parseInt(color.slice(i, i + 2), 16) / 255
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4
  }
  const luz = 0.2126 * canal(1) + 0.7152 * canal(3) + 0.0722 * canal(5)
  return 1.05 / (luz + 0.05) >= 4.5 ? '#ffffff' : '#0c1b14'
}

export const ESTILOS = `
:host { all: initial; }
*, *::before, *::after { box-sizing: border-box; }
.futbot { font: 14px/1.5 system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; color: #14241b; }
button, input { font: inherit; color: inherit; margin: 0; }
button { cursor: pointer; }
:focus-visible { outline: 2px solid #14241b; outline-offset: 2px; }

.burbuja { position: fixed; right: 20px; bottom: calc(20px + env(safe-area-inset-bottom)); z-index: 2147483000;
  width: 56px; height: 56px; border: 0; border-radius: 50%; background: var(--color); color: var(--sobre);
  display: grid; place-items: center; box-shadow: 0 4px 14px rgb(0 0 0 / .28); }
.burbuja:focus-visible { box-shadow: 0 0 0 5px #fff; }
.burbuja svg { width: 30px; height: 30px; }

.ventana { position: fixed; right: 20px; bottom: calc(88px + env(safe-area-inset-bottom)); z-index: 2147483000;
  width: min(372px, calc(100vw - 32px)); height: min(560px, calc(100dvh - 112px));
  display: flex; flex-direction: column; overflow: hidden; background: #fff; border-radius: 14px;
  box-shadow: 0 12px 44px rgb(0 0 0 / .3); animation: aparecer .18s ease-out; }
.encabezado { display: flex; align-items: center; gap: 4px; padding: 11px 8px 11px 16px; background: var(--color); color: var(--sobre); }
.encabezado div { flex: 1; min-width: 0; }
.encabezado strong { display: block; font-size: 16px; line-height: 1.3; }
.encabezado span { font-size: 12.5px; }
.encabezado button { width: 40px; height: 40px; border: 0; border-radius: 8px; background: none; color: inherit; display: grid; place-items: center; }
.encabezado button:hover { background: rgb(0 0 0 / .14); }
.encabezado button:focus-visible { outline-color: currentColor; outline-offset: -3px; }
.encabezado svg { width: 18px; height: 18px; }

.mensajes { flex: 1; overflow-y: auto; overscroll-behavior: contain; padding: 14px 12px; background: #eff3ee;
  display: flex; flex-direction: column; gap: 9px; }
.mensaje { max-width: 86%; padding: 9px 13px; border-radius: 13px; overflow-wrap: anywhere; }
.bot { align-self: flex-start; background: #fff; border: 1px solid #dbe3d9; border-bottom-left-radius: 4px; }
.usuario { align-self: flex-end; background: var(--color); color: var(--sobre); border-bottom-right-radius: 4px; white-space: pre-wrap; }
.error { align-self: flex-start; background: #fdeeee; color: #82202b; border: 1px solid #efc4c8; border-bottom-left-radius: 4px; }
.mensaje p, .mensaje ul { margin: 0; }
.mensaje > * + * { margin-top: 7px; }
.mensaje ul { padding-left: 17px; }
.mensaje li + li { margin-top: 2px; }

details { font-size: 12.5px; color: #4a5c51; border-top: 1px solid #e3e9e1; padding-top: 6px; }
summary { cursor: pointer; }
details ul { list-style: none; padding: 0; margin-top: 4px; }
details code { font: 12px/1.5 ui-monospace, Consolas, monospace; color: #2c3f34; }

.sugerencias { display: flex; flex-direction: column; align-items: flex-end; gap: 6px; }
.sugerencias button { min-height: 40px; padding: 8px 13px; text-align: left; background: #fff; border: 1px solid #8fa396; border-radius: 13px; }
.sugerencias button:hover { background: #e4ede2; }

.pensando { display: flex; gap: 5px; padding: 14px; }
.pensando i { width: 7px; height: 7px; border-radius: 50%; background: #75877b; animation: rebote 1s infinite; }
.pensando i:nth-child(2) { animation-delay: .15s; }
.pensando i:nth-child(3) { animation-delay: .3s; }

form { display: flex; gap: 8px; padding: 10px; background: #fff; border-top: 1px solid #dbe3d9; margin: 0; }
input { flex: 1; min-width: 0; height: 44px; padding: 0 15px; font-size: 16px; background: #fff; border: 1px solid #b9c6bc; border-radius: 22px; }
input::placeholder { color: #5f7066; opacity: 1; }
form button { width: 44px; height: 44px; flex: none; border: 0; border-radius: 50%; background: var(--color); color: var(--sobre); display: grid; place-items: center; }
form button[aria-disabled=true] { opacity: .45; }
form svg { width: 20px; height: 20px; }

.oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }

@media (max-width: 480px) {
  .ventana { inset: auto 8px calc(8px + env(safe-area-inset-bottom)) 8px; width: auto; height: min(640px, calc(100dvh - 24px)); }
  .abierto .burbuja { display: none; }
}
@keyframes aparecer { from { opacity: 0; transform: translateY(10px); } }
@keyframes rebote { 0%, 80%, 100% { transform: scale(.6); opacity: .4; } 40% { transform: none; opacity: 1; } }
@media (prefers-reduced-motion: reduce) { .ventana, .pensando i { animation: none; } }
`
