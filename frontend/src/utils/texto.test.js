/**
 * Testes unitários das funções de texto usadas na busca de bairros e nos formulários.
 */
import { test } from 'node:test'
import assert from 'node:assert/strict'

import { comoLista, emailValido, normalizarTexto, ordenarTexto, semAcento } from './texto.js'

test('busca sem acento e sem diferenciar maiúsculas', () => {
  assert.equal(semAcento('São Francisco'), 'sao francisco')
  assert.equal(semAcento('GOIÂNIA'), 'goiania')
  assert.equal(semAcento(null), '')
})

test('ordena em português ignorando acentos', () => {
  assert.deepEqual(['Vila Brasília', 'Águas Lindas', 'Centro'].sort(ordenarTexto), [
    'Águas Lindas',
    'Centro',
    'Vila Brasília',
  ])
})

test('limpa espaços extras do texto digitado', () => {
  assert.equal(normalizarTexto('  Jardim   das   Oliveiras '), 'Jardim das Oliveiras')
})

test('confere o formato básico do e-mail', () => {
  assert.equal(emailValido('morador@simul.com.br'), true)
  assert.equal(emailValido('morador@simul'), false)
  assert.equal(emailValido('morador simul.com'), false)
})

test('garante uma lista mesmo com resposta inesperada da API', () => {
  assert.deepEqual(comoLista(null), [])
  assert.deepEqual(comoLista([1]), [1])
})
