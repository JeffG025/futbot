// Junta la demo publicable: página, respuestas grabadas y widget compilado
import { copyFileSync, cpSync, rmSync } from 'node:fs'

const destino = process.argv[2] ?? 'dist-demo'
rmSync(destino, { recursive: true, force: true })
cpSync('demo', destino, { recursive: true })
copyFileSync('dist/futbot.js', `${destino}/futbot.js`)
copyFileSync('node_modules/@fontsource-variable/archivo/files/archivo-latin-wdth-normal.woff2', `${destino}/archivo.woff2`)
console.log(`Demo lista en ${destino}`)
