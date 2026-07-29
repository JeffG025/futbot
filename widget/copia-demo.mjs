import { copyFileSync } from 'node:fs'

// Copia el bundle al backend para que sirva la demo en /demo.html
copyFileSync('dist/futbot.js', '../backend/src/main/resources/static/futbot.js')
console.log('futbot.js copiado a backend/src/main/resources/static/')
