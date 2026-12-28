// Deja el widget compilado donde el backend lo sirve junto con /demo.html
import { copyFileSync } from 'node:fs'

copyFileSync('dist/futbot.js', '../backend/src/main/resources/static/futbot.js')
console.log('futbot.js copiado al backend')
