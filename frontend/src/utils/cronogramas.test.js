/**
 * Testes unitários do editor da semana de coleta (painel administrativo).
 */
import { test } from 'node:test'
import assert from 'node:assert/strict'

import {
  compararColetas,
  erroDaSemana,
  horaParaApi,
  listarDias,
  mesmaSemana,
  resumirSemana,
  semanaDaRota,
  semanaParaApi,
  semanaVazia,
  turnoDe,
  viraODia,
} from './cronogramas.js'

test('converte a hora do formulário para o formato da API', () => {
  assert.equal(horaParaApi('06:00'), '06:00:00')
  assert.equal(horaParaApi(''), null)
})

test('identifica coleta que termina no dia seguinte', () => {
  assert.equal(viraODia('19:00', '04:00'), true)
  assert.equal(viraODia('07:00', '16:00'), false)
})

test('deduz o turno de registros antigos pelo horário', () => {
  assert.equal(turnoDe({ horarioInicio: '19:00:00' }), 'NOTURNO')
  assert.equal(turnoDe({ horarioInicio: '07:00:00' }), 'DIURNO')
  assert.equal(turnoDe({ turno: 'NAO_INFORMADO' }), 'NAO_INFORMADO')
})

test('ordena por dia e, no mesmo dia, diurno antes de noturno', () => {
  const coletas = [
    { diaSemana: 'QUINTA', turno: 'NOTURNO' },
    { diaSemana: 'QUINTA', turno: 'DIURNO' },
    { diaSemana: 'SEGUNDA', turno: 'NOTURNO' },
  ].sort(compararColetas)

  assert.deepEqual(
    coletas.map((c) => `${c.diaSemana}-${c.turno}`),
    ['SEGUNDA-NOTURNO', 'QUINTA-DIURNO', 'QUINTA-NOTURNO'],
  )
})

test('monta a semana da rota por turno e devolve o formato da API', () => {
  const cronogramas = [
    { rotaId: 5, ativo: true, diaSemana: 'QUARTA', turno: 'DIURNO' },
    { rotaId: 5, ativo: true, diaSemana: 'SEGUNDA', turno: 'DIURNO' },
    { rotaId: 5, ativo: true, diaSemana: 'SEXTA', turno: 'NOTURNO', horarioInicio: '19:00:00', horarioFim: '23:00:00' },
    { rotaId: 5, ativo: false, diaSemana: 'DOMINGO', turno: 'DIURNO' },
    { rotaId: 9, ativo: true, diaSemana: 'TERCA', turno: 'DIURNO' },
  ]

  const { semana, horariosDiferentes } = semanaDaRota(cronogramas, 5)

  assert.deepEqual(semana.DIURNO.dias, ['SEGUNDA', 'QUARTA'])
  assert.equal(semana.NOTURNO.informado, true)
  assert.deepEqual(horariosDiferentes, [])

  assert.deepEqual(semanaParaApi(semana), [
    { diaSemana: 'SEGUNDA', turno: 'DIURNO', horarioInicio: null, horarioFim: null },
    { diaSemana: 'QUARTA', turno: 'DIURNO', horarioInicio: null, horarioFim: null },
    { diaSemana: 'SEXTA', turno: 'NOTURNO', horarioInicio: '19:00:00', horarioFim: '23:00:00' },
  ])
  assert.equal(resumirSemana(semana), 'diurna seg e qua · noturna sex (19:00–23:00)')
})

test('compara semanas ignorando a ordem dos dias', () => {
  const a = semanaVazia()
  const b = semanaVazia()
  a.DIURNO.dias = ['SEGUNDA', 'QUARTA']
  b.DIURNO.dias = ['QUARTA', 'SEGUNDA']

  assert.equal(mesmaSemana(a, b), true)

  b.NOTURNO.dias = ['SEXTA']
  assert.equal(mesmaSemana(a, b), false)
})

test('valida a semana antes de salvar', () => {
  const semana = semanaVazia()
  assert.equal(erroDaSemana(semana), 'Marque pelo menos um dia de coleta.')

  semana.DIURNO.dias = ['SEGUNDA']
  semana.DIURNO.informado = true
  semana.DIURNO.inicio = '07:00'
  assert.match(erroDaSemana(semana), /Preencha o início e o fim/)

  semana.DIURNO.fim = '07:00'
  assert.match(erroDaSemana(semana), /não podem ser iguais/)

  semana.DIURNO.fim = '12:00'
  assert.equal(erroDaSemana(semana), '')
})

test('lista os dias por extenso e no formato curto', () => {
  assert.equal(listarDias(['SEXTA', 'SEGUNDA', 'QUARTA']), 'segunda-feira, quarta-feira e sexta-feira')
  assert.equal(listarDias(['TERCA'], 'curto'), 'ter')
})
