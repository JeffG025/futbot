import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { textoSobre } from '../src/estilos.js'
import { guardarCharla, leerCharla } from '../src/memoria.js'
import { HERRAMIENTAS, TEXTOS } from '../src/textos.js'

const respuestas = JSON.parse(readFileSync(new URL('../demo/respuestas.json', import.meta.url)))

test('el texto se lee sobre cualquier color que elija el sitio', () => {
  assert.equal(textoSobre('#0b7a3b'), '#ffffff')
  assert.equal(textoSobre('#ffd23f'), '#0c1b14')
  assert.equal(textoSobre('#ffffff'), '#0c1b14')
})

test('sin sessionStorage, o con datos dañados, el chat empieza vacío', () => {
  assert.equal(leerCharla(), null)
  guardarCharla({ mensajes: [] })
  globalThis.sessionStorage = { getItem: () => '{"mensajes":"roto"}' }
  assert.equal(leerCharla(), null)
  delete globalThis.sessionStorage
})

test('los dos idiomas tienen los mismos textos', () => {
  assert.deepEqual(Object.keys(TEXTOS.es), Object.keys(TEXTOS.en))
  for (const nombre of Object.values(HERRAMIENTAS)) assert.ok(nombre.es && nombre.en)
})

test('cada pregunta de la demo está grabada en los dos idiomas', () => {
  const ids = idioma => respuestas.filter(r => r.idioma === idioma).map(r => r.id)
  assert.ok(ids('en').length >= 8)
  assert.deepEqual(ids('en'), ids('es'))
})

// Si el bot hubiera inventado un marcador o un minuto, aquí saldría
test('todas las cifras de las respuestas vienen de la pregunta o de los datos', () => {
  for (const r of respuestas) {
    const fuente = JSON.stringify([r.pregunta, r.consultas])
    for (const cifra of r.respuesta.match(/\d+/g) ?? []) {
      if (r.id === 'proximos') continue
      assert.ok(new RegExp(`(?<!\\d)0*${Number(cifra)}(?!\\d)`).test(fuente), `${r.id}-${r.idioma}: ${cifra} no está en los datos`)
    }
  }
})
