import { screen, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const filaVazia = () =>
  jsonResponse({
    itens: [],
    pagina: 0,
    tamanho: 20,
    totalItens: 0,
    totalPaginas: 0,
    contagens: { aguardando: 4, emAndamento: 0, meus: 0, encerrados: 0 },
  })

describe('Painel (quadro 2:282)', () => {
  it('mostra os indicadores ilustrativos do quadro e as conversas da fila real', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': () =>
        jsonResponse(usuarioAtual('adm@x.br', ['atendimento:consultar'])),
      'GET /api/v1/atendimento/atendimentos': filaVazia,
    })
    await montarApp(fetchFn, '/')

    const indicadores = within(await screen.findByRole('list', { name: 'Indicadores do mês' }))
    expect(indicadores.getByText('Faturado no mês')).toBeInTheDocument()
    expect(indicadores.getByText('68% do faturado')).toBeInTheDocument()
    expect(screen.getByText('Dados ilustrativos')).toBeInTheDocument()
    expect(await screen.findByText('4 conversas sem resposta')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Atendimento' })).toBeInTheDocument()
  })

  it('sem permissão de atendimento, esconde as conversas', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', [])),
    })
    await montarApp(fetchFn, '/')

    expect(await screen.findByRole('heading', { name: 'Visão geral' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Atendimento' })).not.toBeInTheDocument()
    expect(screen.queryByText(/conversas sem resposta/)).not.toBeInTheDocument()
  })
})
