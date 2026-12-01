/**
 * Testes unitários da tela de áreas atendidas (busca, duplicidade e contorno GeoJSON).
 */
import { test } from 'node:test'
import assert from 'node:assert/strict'

import { converterGeoJson, encontrarDuplicada, filtrarAreas, validarGeometria } from './areas.js'

const AREAS = [
  { id: 1, cidade: 'Goiânia', bairro: 'Setor Bueno', rotaId: 10, possuiGeometria: true },
  { id: 2, cidade: 'Goiânia', bairro: 'Água Branca', rotaId: 11, possuiGeometria: false },
  { id: 3, cidade: 'Trindade', bairro: 'Centro', rotaId: 12, possuiGeometria: false },
]

test('filtra por texto sem acento, por rota e por contorno no mapa', () => {
  assert.deepEqual(
    filtrarAreas(AREAS, { busca: 'agua', rotaId: '', mapa: '' }).map((a) => a.id),
    [2],
  )
  assert.deepEqual(
    filtrarAreas(AREAS, { busca: 'goiania', rotaId: '10', mapa: '' }).map((a) => a.id),
    [1],
  )
  assert.deepEqual(
    filtrarAreas(AREAS, { busca: '', rotaId: '', mapa: 'sem' }).map((a) => a.bairro),
    ['Água Branca', 'Centro'],
  )
})

test('encontra bairro repetido na mesma cidade, mas não a própria área', () => {
  assert.equal(encontrarDuplicada(AREAS, { id: null, cidade: 'goiania', bairro: 'SETOR BUENO' })?.id, 1)
  assert.equal(encontrarDuplicada(AREAS, { id: 1, cidade: 'Goiânia', bairro: 'Setor Bueno' }), undefined)
  assert.equal(encontrarDuplicada(AREAS, { id: null, cidade: 'Goiânia', bairro: 'Centro' }), undefined)
})

test('aceita só Polygon ou MultiPolygon com coordenadas', () => {
  const poligono = { type: 'Polygon', coordinates: [[[-49.1, -16.7], [-49.0, -16.7], [-49.1, -16.7]]] }

  assert.equal(validarGeometria(poligono), poligono)
  assert.equal(validarGeometria({ type: 'Point', coordinates: [-49.1, -16.7] }), null)
  assert.equal(validarGeometria({ type: 'Polygon', coordinates: [] }), null)
  assert.deepEqual(converterGeoJson(JSON.stringify(poligono)), poligono)
  assert.equal(converterGeoJson('isto não é json'), null)
})
