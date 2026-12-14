import { screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

/** Indicadores sintéticos. */
const meta = (titulo: string, s: Record<string, unknown> = {}) => ({
  titulo,
  de: '2026-12-01',
  ate: '2026-12-14',
  formula: `Fórmula de ${titulo}`,
  fonte: `Fonte de ${titulo}`,
  filtros: 'Todos os filtros do quadro',
  atualizadoEm: '2026-12-14T12:00:00Z',
  ...s,
})
const valor = (rotulo: string, quantidade: number, v: number | null = null) => ({
  rotulo,
  quantidade,
  valor: v,
})
const resposta = {
  indicadores: {
    de: '2026-12-01',
    ate: '2026-12-14',
    carteira: {
      meta: meta('Carteira em atraso', { de: '2026-12-14' }),
      porColuna: [valor('Em cobrança', 2, 300), valor('Prescrito', 0, 0)],
      porFaixa: [valor('0 a 30 dias', 2, 300)],
      casos: 2,
      total: 300,
    },
    regularizados: {
      meta: meta('Regularizados no período'),
      casos: 1,
      valor: 120,
      diasMedios: 12.5,
    },
    promessas: {
      meta: meta('Promessas de pagamento'),
      feitas: 4,
      cumpridas: 3,
      descumpridas: 1,
      pendentes: 0,
      percentualCumpridas: 75,
    },
    acordos: {
      meta: meta('Acordos'),
      feitos: 1,
      valorAcordado: 200,
      parcelasPagasNoPrazo: 1,
      parcelasPagasComAtraso: 0,
      parcelasEmAtraso: 1,
      valorRecuperado: 100,
    },
    acoes: { meta: meta('Ações'), porAcao: [valor('PROTESTO', 2, 30)], custoTotal: 30 },
    contatos: {
      meta: meta('Contatos'),
      porCanal: [valor('TELEFONE', 5)],
      porResultado: [valor('AVISO_ENVIADO', 2)],
      contatarPrevistos: 10,
      contatarFeitos: 8,
      cobertura: 80,
    },
    responsaveis: {
      meta: meta('Por responsável'),
      linhas: [
        { responsavelId: 2, casos: 1, valor: 200, regularizados: 1 },
        { casos: 1, valor: 100, regularizados: 0 },
      ],
    },
    recuperacao: {
      meta: meta('Taxa de recuperação'),
      recebido: 120,
      vencidoInicio: 400,
      taxa: 30,
    },
    evolucao: {
      meta: meta('Evolução mensal', { de: '2026-11-01' }),
      inicioSerie: '2026-12-14',
      meses: [
        { mes: '2026-11', recebido: 0 },
        {
          mes: '2026-12',
          totalVencido: 300,
          casosAbertos: 2,
          recebido: 120,
          vencidoInicio: 400,
          taxa: 30,
        },
      ],
    },
  },
  responsaveis: [{ id: 2, nome: 'Pessoa Financeiro' }],
}

function api() {
  return apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(usuarioAtual('fin@x.br', ['inadimplencia:consultar'])),
    'GET /api/v1/inadimplencia/indicadores': () => jsonResponse(resposta),
  })
}

describe('Financeiro — Inadimplência: indicadores (etapa 6)', () => {
  it('mostra os nove indicadores com período, fórmula, fonte e atualização', async () => {
    await montarApp(
      api().fetchFn,
      '/financeiro/inadimplencia/indicadores?de=2026-12-01&ate=2026-12-14',
    )

    const recuperacao = await screen.findByRole('region', { name: 'Taxa de recuperação' })
    expect(within(recuperacao).getByText('30%')).toBeInTheDocument()
    expect(within(recuperacao).getByText('Fórmula de Taxa de recuperação')).toBeInTheDocument()
    expect(within(recuperacao).getByText('Fonte de Taxa de recuperação')).toBeInTheDocument()
    expect(within(recuperacao).getByText('01/12/2026 a 14/12/2026')).toBeInTheDocument()

    for (const titulo of [
      'Carteira em atraso',
      'Regularizados no período',
      'Promessas de pagamento',
      'Acordos',
      'Ações',
      'Contatos',
      'Por responsável',
      'Evolução mensal',
    ])
      expect(screen.getByRole('region', { name: titulo })).toBeInTheDocument()

    const responsaveis = screen.getByRole('region', { name: 'Por responsável' })
    expect(within(responsaveis).getByText('Pessoa Financeiro')).toBeInTheDocument()
    expect(within(responsaveis).getByText('Sem responsável')).toBeInTheDocument()

    // Mês antes da implantação da foto: sem dado (não inventa o passado).
    const evolucao = screen.getByRole('region', { name: 'Evolução mensal' })
    expect(within(evolucao).getAllByText('sem dado').length).toBeGreaterThan(0)
    expect(within(evolucao).getByText(/Série desde 14\/12\/2026/)).toBeInTheDocument()

    expect(
      within(screen.getByRole('region', { name: 'Ações' })).getByText('Protesto'),
    ).toBeInTheDocument()
  })

  it('manda o período e os filtros do quadro para a API', async () => {
    const falsa = api()
    await montarApp(
      falsa.fetchFn,
      '/financeiro/inadimplencia/indicadores?de=2026-11-01&ate=2026-11-30&responsavel=sem&origem=GDASH',
    )
    await screen.findByRole('region', { name: 'Taxa de recuperação' })
    await waitFor(() => {
      const chamada = falsa.chamadas.find((c) => c.includes('/api/v1/inadimplencia/indicadores?'))!
      const p = new URL(chamada.split(' ')[1]!, 'http://x').searchParams
      expect(p.get('de')).toBe('2026-11-01')
      expect(p.get('ate')).toBe('2026-11-30')
      expect(p.get('semResponsavel')).toBe('true')
      expect(p.get('origem')).toBe('GDASH')
    })
    expect(screen.getByText('Sem responsável', { selector: '.chip, .chip *' })).toBeInTheDocument()
  })
})
