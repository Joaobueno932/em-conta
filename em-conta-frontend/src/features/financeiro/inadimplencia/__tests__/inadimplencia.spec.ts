import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

/** Dados sintéticos. */
const cartao = (s: Record<string, unknown> = {}) => ({
  id: 5,
  associadoId: 7,
  associadoNome: 'Associado Sintético',
  ucs: ['1000000001'],
  usinas: [{ id: 1, nome: 'Usina Teste' }],
  situacao: 'ABERTO',
  coluna: 'AVISO_NEGATIVACAO',
  colunaDesde: '2026-12-01T12:00:00Z',
  colunaSugerida: 'NEGATIVADO',
  atrasadoNaRegua: true,
  vencimentoReferencia: '2026-10-01',
  dias: 71,
  totalVencido: 300.5,
  totalEmConta: 300.5,
  totalGdash: 0,
  quantidadeCobrancas: 2,
  contatarHoje: true,
  promessaPendente: false,
  promessaVencida: false,
  acordoEmAtraso: false,
  marcas: [],
  versao: 3,
  ...s,
})
const detalhe = (s: Record<string, unknown> = {}) => ({
  cartao: cartao(s),
  cobrancas: [
    {
      origem: 'EM_CONTA',
      id: 1,
      referencia: 'COB-2609-0001',
      competencia: '2026-09',
      vencimento: '2026-10-01',
      valor: 150.25,
      dias: 71,
    },
  ],
  eventos: [
    {
      id: 1,
      tipo: 'ENTRADA',
      colunaPara: 'AVISO_NEGATIVACAO',
      retrocesso: false,
      detalhe: 'Cobrança vencida desde 01/10/2026',
      ocorridoEm: '2026-12-01T12:00:00Z',
    },
  ],
  parcelas: [],
  lembretes: [],
})

function api(permissoes: string[], extras: Parameters<typeof apiFalsa>[0] = {}) {
  return apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('fin@x.br', permissoes)),
    'GET /api/v1/inadimplencia/quadro': () =>
      jsonResponse({ hoje: '2026-12-11', diaUtil: true, cartoes: [cartao()], totais: [] }),
    'GET /api/v1/inadimplencia/casos/5': () => jsonResponse(detalhe()),
    'GET /api/v1/equipe': () => jsonResponse([{ id: 2, nome: 'Pessoa Financeiro', perfis: [] }]),
    ...extras,
  })
}

const TRATAR = ['inadimplencia:consultar', 'inadimplencia:tratar']

describe('Financeiro — Inadimplência (etapa 3)', () => {
  it('lista o caso e abre o modal com selos, cobranças e histórico', async () => {
    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')

    await fireEvent.click(await screen.findByRole('button', { name: 'Associado Sintético' }))
    const modal = await screen.findByRole('dialog')
    expect(
      await within(modal).findByText('Atrasado na régua: sugerida Negativado e excluído da usina'),
    ).toBeInTheDocument()
    expect(within(modal).getByText('COB-2609-0001')).toBeInTheDocument()
    expect(
      within(modal).getByText('Entrou no quadro em Aviso de negativação/rescisão'),
    ).toBeInTheDocument()
    expect(within(modal).getByRole('button', { name: 'Mover' })).toBeInTheDocument()
  })

  it('só consulta: sem botões de tratamento', async () => {
    await montarApp(api(['inadimplencia:consultar']).fetchFn, '/financeiro/inadimplencia')

    await fireEvent.click(await screen.findByRole('button', { name: 'Associado Sintético' }))
    const modal = await screen.findByRole('dialog')
    await within(modal).findByText('COB-2609-0001')
    expect(within(modal).queryByRole('button', { name: 'Mover' })).not.toBeInTheDocument()
    expect(
      within(modal).queryByRole('button', { name: 'Registrar contato' }),
    ).not.toBeInTheDocument()
  })

  it('voltar na régua exige justificativa e a envia com a versão', async () => {
    let corpo: Record<string, unknown> | undefined
    const falsa = api(TRATAR, {
      'POST /api/v1/inadimplencia/casos/5/movimento': (init) => {
        corpo = JSON.parse(String(init?.body))
        return jsonResponse(detalhe({ coluna: 'AVISO_PROTESTO', versao: 4 }))
      },
    })
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await fireEvent.click(await screen.findByRole('button', { name: 'Associado Sintético' }))
    const modal = await screen.findByRole('dialog')
    await fireEvent.click(await within(modal).findByRole('button', { name: 'Mover' }))

    await fireEvent.update(within(modal).getByLabelText(/Destino/), 'AVISO_PROTESTO')
    await fireEvent.click(within(modal).getByRole('button', { name: 'Mover caso' }))
    expect(
      await within(modal).findByText('Para voltar na régua, justifique (de 10 a 500 caracteres).'),
    ).toBeInTheDocument()
    expect(corpo).toBeUndefined()

    await fireEvent.update(
      within(modal).getByLabelText(/Justificativa/),
      'Associado comprovou pagamento parcial',
    )
    await fireEvent.click(within(modal).getByRole('button', { name: 'Mover caso' }))
    await waitFor(() => expect(corpo).toBeDefined())
    expect(corpo).toMatchObject({
      versao: 3,
      destino: 'AVISO_PROTESTO',
      justificativa: 'Associado comprovou pagamento parcial',
    })
    expect(corpo!.acao).toBeUndefined()
  })

  it('avançar para Negativado registra a ação com a data', async () => {
    let corpo: Record<string, unknown> | undefined
    const falsa = api(TRATAR, {
      'POST /api/v1/inadimplencia/casos/5/movimento': (init) => {
        corpo = JSON.parse(String(init?.body))
        return jsonResponse(detalhe({ coluna: 'NEGATIVADO', versao: 4 }))
      },
    })
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await fireEvent.click(await screen.findByRole('button', { name: 'Associado Sintético' }))
    const modal = await screen.findByRole('dialog')
    await fireEvent.click(await within(modal).findByRole('button', { name: 'Mover' }))

    expect(within(modal).getByText(/Negativação no SCPC e exclusão da usina/)).toBeInTheDocument()
    await fireEvent.update(within(modal).getByLabelText(/Protocolo/), 'SCPC-123')
    await fireEvent.click(within(modal).getByRole('button', { name: 'Mover caso' }))
    await waitFor(() => expect(corpo).toBeDefined())
    expect(corpo).toMatchObject({ destino: 'NEGATIVADO', acao: { protocolo: 'SCPC-123' } })
    expect((corpo!.acao as { data: string }).data).toMatch(/^\d{4}-\d{2}-\d{2}$/)
  })
})
