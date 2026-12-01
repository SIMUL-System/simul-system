/**
 * Testes unitários da apresentação da coleta (o que o morador vê na consulta).
 * Rodam com o executor de testes nativo do Node: npm test
 */
import { test } from 'node:test'
import assert from 'node:assert/strict'

import {
  calcularProximaColeta,
  descreverAntecedencia,
  descreverHorario,
  descreverQuando,
  formatarHora,
  ordenarCronogramas,
} from './coleta.js'

// 25/11/2026 é quarta-feira. Datas locais: o teste não depende do fuso da máquina.
const QUARTA_10H = new Date(2026, 10, 25, 10, 0)
const FAIXA_GOIANIA = {
  diurnoInicio: '07:00:00',
  diurnoFim: '16:00:00',
  noturnoInicio: '19:00:00',
  noturnoFim: '04:00:00',
}

test('formata a hora da API sem os segundos', () => {
  assert.equal(formatarHora('07:00:00'), '07:00')
  assert.equal(formatarHora(null), '')
})

test('descreve horário exato, turno com faixa da cidade e turno sem faixa', () => {
  assert.equal(
    descreverHorario({ diaSemana: 'SEGUNDA', horarioInicio: '07:00:00', horarioFim: '12:00:00' }),
    '07:00 – 12:00',
  )
  assert.equal(
    descreverHorario({ diaSemana: 'SEGUNDA', turno: 'NOTURNO' }, false, FAIXA_GOIANIA),
    'Turno noturno · aprox. 19:00 – 04:00',
  )
  assert.equal(
    descreverHorario({ diaSemana: 'SEGUNDA', turno: 'DIURNO' }),
    'Turno diurno (horário não informado)',
  )
  assert.equal(descreverHorario({ diaSemana: 'SEGUNDA', turno: 'NAO_INFORMADO' }, true), 'Turno não informado')
})

test('a próxima coleta é a do dia seguinte quando a de hoje já passou', () => {
  const cronogramas = [
    { diaSemana: 'QUARTA', horarioInicio: '06:00:00', horarioFim: '08:00:00' },
    { diaSemana: 'QUINTA', horarioInicio: '06:00:00', horarioFim: '08:00:00' },
  ]

  const proxima = calcularProximaColeta(cronogramas, QUARTA_10H)

  assert.equal(proxima.cronograma.diaSemana, 'QUINTA')
  assert.equal(proxima.amanha, true)
  assert.equal(descreverQuando(proxima), 'Amanhã')
})

test('coleta em andamento conta como a próxima', () => {
  const cronogramas = [{ diaSemana: 'QUARTA', horarioInicio: '09:00:00', horarioFim: '12:00:00' }]

  const proxima = calcularProximaColeta(cronogramas, QUARTA_10H)

  assert.equal(proxima.emAndamento, true)
  assert.equal(descreverQuando(proxima), 'Acontecendo agora')
})

test('coleta só com turno usa a faixa da cidade e avisa que é aproximada', () => {
  const cronogramas = [{ diaSemana: 'QUARTA', turno: 'NOTURNO' }]

  const proxima = calcularProximaColeta(cronogramas, QUARTA_10H, FAIXA_GOIANIA)

  assert.equal(proxima.semHorario, true)
  assert.equal(proxima.inicio.getHours(), 19)
  assert.deepEqual(proxima.faixa, { inicio: '19:00', fim: '04:00' })
  assert.equal(descreverQuando(proxima), 'Hoje')
})

test('turno noturno de ontem que passa da meia-noite ainda está em andamento', () => {
  const quintaUmaDaManha = new Date(2026, 10, 26, 1, 0)

  const proxima = calcularProximaColeta([{ diaSemana: 'QUARTA', turno: 'NOTURNO' }], quintaUmaDaManha, FAIXA_GOIANIA)

  assert.equal(proxima.emAndamento, true)
  assert.equal(descreverQuando(proxima), 'Turno em andamento')
})

test('sem coletas não há próxima coleta', () => {
  assert.equal(calcularProximaColeta([], QUARTA_10H), null)
  assert.equal(descreverQuando(null), '')
})

test('ordena na ordem da semana, de segunda a domingo', () => {
  const ordenados = ordenarCronogramas([{ diaSemana: 'DOMINGO' }, { diaSemana: 'SEGUNDA' }, { diaSemana: 'QUARTA' }])

  assert.deepEqual(
    ordenados.map((c) => c.diaSemana),
    ['SEGUNDA', 'QUARTA', 'DOMINGO'],
  )
})

test('descreve a antecedência do lembrete', () => {
  assert.equal(descreverAntecedencia(0), 'no horário da coleta')
  assert.equal(descreverAntecedencia(1), '1 hora antes')
  assert.equal(descreverAntecedencia(12), '12 horas antes')
})
