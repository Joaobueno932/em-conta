import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { destino } from '@/features/notificacoes/notificacoes-api'

import { dataHoraLocal, FILTRO_VAZIO, urlExportacaoInadimplencia } from '../inadimplencia-api'

/** Dados sintéticos. O caso foi aberto há três dias. */
const ABERTO_EM = new Date(Date.now() - 3 * 86_400_000).toISOString()

const cartao = (s: Record<string, unknown> = {}) => ({
  id: 5,
  associadoId: 7,
  associadoNome: 'Associado Sintético',
  ucs: ['1000000001'],
  usinas: [{ id: 1, nome: 'Usina Teste' }],
  situacao: 'ABERTO',
  coluna: 'AVISO_NEGATIVACAO',
  colunaDesde: '2026-12-01T12:00:00Z',
  abertoEm: ABERTO_EM,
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
      registradoEm: '2026-12-01T12:00:00Z',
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
    'GET /api/v1/inadimplencia/email': () => jsonResponse({ disponivel: false, modelos: [] }),
    'GET /api/v1/usinas': () =>
      jsonResponse({
        itens: [
          { id: 1, nome: 'Usina Teste' },
          { id: 9, nome: 'Usina Sem Caso' },
        ],
        pagina: 0,
        tamanho: 100,
        totalItens: 2,
        totalPaginas: 1,
      }),
    ...extras,
  })
}

const TRATAR = ['inadimplencia:consultar', 'inadimplencia:tratar']

describe('Financeiro — Inadimplência: quadro (etapa 4)', () => {
  it('mostra as nove colunas com quantidade e valor e o cartão na coluna do caso', async () => {
    const falsa = api(TRATAR, {
      'GET /api/v1/inadimplencia/quadro': () =>
        jsonResponse({
          hoje: '2026-12-11',
          diaUtil: true,
          cartoes: [
            cartao(),
            cartao({
              id: 6,
              associadoNome: 'Outro Sintético',
              coluna: 'EM_COBRANCA',
              dias: 3,
              atrasadoNaRegua: false,
              contatarHoje: false,
            }),
          ],
          totais: [
            { coluna: 'EM_COBRANCA', rotulo: 'Em cobrança', quantidade: 1, valor: 300.5 },
            { coluna: 'AVISO_NEGATIVACAO', rotulo: 'Aviso', quantidade: 1, valor: 300.5 },
          ],
        }),
    })
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')

    const coluna = await screen.findByRole('region', { name: 'Aviso de negativação/rescisão' })
    expect(within(coluna).getByText('1 · R$ 300,50')).toBeInTheDocument()
    expect(within(coluna).getByRole('button', { name: /^Associado Sintético/ })).toBeInTheDocument()
    expect(within(coluna).getByText('Atrasado: Negativado e excluído da usina')).toBeInTheDocument()
    expect(
      within(screen.getByRole('region', { name: 'Em cobrança' })).getByRole('button', {
        name: /^Outro Sintético/,
      }),
    ).toBeInTheDocument()
    expect(
      within(screen.getByRole('region', { name: 'Prescrito' })).getByText('Nenhum caso'),
    ).toBeInTheDocument()
    // Totais do filtro.
    expect(screen.getByText('R$ 601,00')).toBeInTheDocument()
  })

  it('filtros da URL vão para a API e para a exportação', async () => {
    const falsa = api(['inadimplencia:consultar'])
    await montarApp(
      falsa.fetchFn,
      '/financeiro/inadimplencia?responsavel=sem&diasMin=40&recortes=contatarHoje,acordoEmAtraso&origem=GDASH',
    )
    await screen.findByRole('button', { name: /^Associado Sintético/ })
    const chamada = falsa.chamadas.find((c) => c.includes('/api/v1/inadimplencia/quadro?'))!
    const p = new URL(chamada.split(' ')[1]!, 'http://x').searchParams
    expect(p.get('semResponsavel')).toBe('true')
    expect(p.get('diasMinimo')).toBe('40')
    expect(p.get('contatarHoje')).toBe('true')
    expect(p.get('acordoEmAtraso')).toBe('true')
    expect(p.get('origem')).toBe('GDASH')
    expect(screen.getByText('Sem responsável', { selector: '.chip, .chip *' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Contatar hoje', pressed: true })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Conferir agora' })).not.toBeInTheDocument()

    expect(
      urlExportacaoInadimplencia({
        ...FILTRO_VAZIO,
        responsavel: '2',
        valorMinimo: '1.000,50',
        recortes: ['promessaVencida'],
      }),
    ).toBe(
      '/api/v1/inadimplencia/exportacao?responsavelId=2&valorMinimo=1000.5&promessaVencida=true',
    )
  })

  it('recorte rápido entra na URL', async () => {
    const falsa = api(TRATAR)
    const { router } = await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await fireEvent.click(
      await screen.findByRole('button', { name: 'Atrasado na régua', pressed: false }),
    )
    await waitFor(() => expect(router.currentRoute.value.query.recortes).toBe('atrasadosNaRegua'))
    await waitFor(() =>
      expect(falsa.chamadas.some((c) => c.includes('atrasadosNaRegua=true'))).toBe(true),
    )
  })
})

// O jsdom não tem PointerEvent nem elementFromPoint: um PointerEvent mínimo (com clientX/Y e button) e o ponto
// apontando para a coluna de destino bastam para o arraste por ponteiro.
if (typeof window.PointerEvent === 'undefined') {
  class PointerEventFalso extends MouseEvent {}
  ;(window as unknown as { PointerEvent: typeof MouseEvent }).PointerEvent = PointerEventFalso
}
let elementoNoPonto: Element | null = null
Object.defineProperty(document, 'elementFromPoint', {
  configurable: true,
  value: () => elementoNoPonto,
})

/** Pressiona o cartão, move sobre a coluna (passa do limiar de arraste) e mostra o estado no meio do arraste. */
async function levantarSobre(nomeColuna: string) {
  const cartaoCaso = await screen.findByRole('button', { name: /^Associado Sintético/ })
  const coluna = screen.getByRole('region', { name: nomeColuna })
  elementoNoPonto = coluna
  await fireEvent.pointerDown(cartaoCaso, { button: 0, clientX: 10, clientY: 10 })
  await fireEvent.pointerMove(window, { clientX: 200, clientY: 40 })
  return { cartaoCaso, coluna }
}

async function arrastarPara(nomeColuna: string) {
  await levantarSobre(nomeColuna)
  await fireEvent.pointerUp(window, { clientX: 200, clientY: 40 })
}

describe('Financeiro — Inadimplência: ajustes da etapa 4', () => {
  it('o filtro de usina usa a lista completa de usinas', async () => {
    const falsa = api(TRATAR)
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia?usina=9')
    expect(await screen.findByText('Usina: Usina Sem Caso')).toBeInTheDocument()
    expect(
      falsa.chamadas.some((c) => c.includes('/api/v1/usinas?') && c.includes('tamanho=100')),
    ).toBe(true)
  })

  it('durante o arraste: cartão levantado, coluna de destino destacada e espaço reservado', async () => {
    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')
    const { coluna } = await levantarSobre('Em cobrança')

    expect(document.querySelector('[data-cartao-flutuante]')).toHaveTextContent(
      'Associado Sintético',
    )
    expect(coluna).toHaveClass('coluna--alvo')
    expect(coluna.querySelector('[data-vaga]')).not.toBeNull()
    // O cartão sai da origem enquanto está levantado.
    const origem = screen.getByRole('region', { name: 'Aviso de negativação/rescisão' })
    expect(within(origem).queryByRole('button', { name: /^Associado Sintético/ })).toBeNull()

    // Esc cancela: o cartão volta à origem, sem modal.
    await fireEvent.keyDown(window, { key: 'Escape' })
    expect(document.querySelector('[data-cartao-flutuante]')).toBeNull()
    expect(within(origem).getByRole('button', { name: /^Associado Sintético/ })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it.each([
    [false, true],
    [true, false],
  ])('prefers-reduced-motion=%s: encaixe e volta animados = %s', async (reduzido, anima) => {
    const animate = vi.fn<() => { finished: Promise<void> }>(() => ({
      finished: Promise.resolve(),
    }))
    const original = Element.prototype.animate
    const matchMediaOriginal = window.matchMedia
    Element.prototype.animate = animate as unknown as typeof Element.prototype.animate
    window.matchMedia = ((q: string) => ({
      matches: reduzido && q.includes('reduce'),
      media: q,
      addEventListener: () => {},
      removeEventListener: () => {},
    })) as unknown as typeof window.matchMedia
    try {
      await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')
      await arrastarPara('Em cobrança')
      const modal = await screen.findByRole('dialog')
      await fireEvent.click(await within(modal).findByRole('button', { name: 'Cancelar' }))
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
      expect(animate.mock.calls.length > 0).toBe(anima)
    } finally {
      Element.prototype.animate = original
      window.matchMedia = matchMediaOriginal
    }
  })

  it('soltar fora de outra coluna devolve o cartão à origem sem abrir o modal', async () => {
    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')
    const origem = await screen.findByRole('region', { name: 'Aviso de negativação/rescisão' })
    await levantarSobre('Aviso de negativação/rescisão')
    await fireEvent.pointerUp(window, { clientX: 200, clientY: 40 })
    await waitFor(() => expect(document.querySelector('[data-cartao-flutuante]')).toBeNull())
    expect(within(origem).getByRole('button', { name: /^Associado Sintético/ })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('arrastar para trás abre o movimento com o destino e a justificativa; cancelar não move', async () => {
    const falsa = api(TRATAR)
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await arrastarPara('Em cobrança')

    const modal = await screen.findByRole('dialog')
    // Enquanto o modal está aberto, o cartão fica na coluna de destino.
    expect(
      within(screen.getByRole('region', { name: 'Em cobrança' })).getByRole('button', {
        name: /^Associado Sintético/,
      }),
    ).toHaveClass('cartao-caso--pendente')
    expect(await within(modal).findByRole('button', { name: 'Mover caso' })).toBeInTheDocument()
    expect((within(modal).getByLabelText(/Destino/) as HTMLSelectElement).value).toBe('EM_COBRANCA')
    expect(within(modal).getByLabelText(/Justificativa/)).toBeInTheDocument()

    await fireEvent.click(within(modal).getByRole('button', { name: 'Cancelar' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(falsa.chamadas.some((c) => c.startsWith('POST') && c.includes('/movimento'))).toBe(false)
    expect(
      within(screen.getByRole('region', { name: 'Aviso de negativação/rescisão' })).getByRole(
        'button',
        {
          name: /^Associado Sintético/,
        },
      ),
    ).toBeInTheDocument()
  })

  it('arrastar para uma coluna de ação pede a ação e grava o movimento', async () => {
    let corpo: Record<string, unknown> | undefined
    const falsa = api(TRATAR, {
      'POST /api/v1/inadimplencia/casos/5/movimento': (init) => {
        corpo = JSON.parse(String(init?.body))
        return jsonResponse(detalhe({ coluna: 'NEGATIVADO', versao: 4 }))
      },
    })
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await arrastarPara('Negativado e excluído da usina')

    const modal = await screen.findByRole('dialog')
    expect(
      await within(modal).findByText(/Negativação no SCPC e exclusão da usina/),
    ).toBeInTheDocument()
    await fireEvent.click(within(modal).getByRole('button', { name: 'Mover caso' }))
    await waitFor(() => expect(corpo).toMatchObject({ destino: 'NEGATIVADO', versao: 3 }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('arrastar para Prescrito pede a confirmação', async () => {
    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')
    await arrastarPara('Prescrito')
    const modal = await screen.findByRole('dialog')
    expect(await within(modal).findByLabelText(/Confirmo a prescrição/)).toBeInTheDocument()
  })

  it('sem inadimplencia:tratar o cartão não arrasta', async () => {
    await montarApp(api(['inadimplencia:consultar']).fetchFn, '/financeiro/inadimplencia')
    await arrastarPara('Em cobrança')
    expect(document.querySelector('[data-cartao-flutuante]')).toBeNull()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})

describe('Financeiro — Inadimplência: e-mail (etapa 5)', () => {
  it('sem SMTP real não há botão de e-mail', async () => {
    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')
    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
    const modal = await screen.findByRole('dialog')
    await within(modal).findByRole('button', { name: 'Registrar contato' })
    expect(within(modal).queryByRole('button', { name: 'Enviar e-mail' })).not.toBeInTheDocument()
  })

  it('com SMTP real sugere o modelo do aviso da coluna, mostra a prévia e envia ao contato escolhido', async () => {
    let corpo: Record<string, unknown> | undefined
    const falsa = api(TRATAR, {
      'GET /api/v1/inadimplencia/email': () =>
        jsonResponse({
          disponivel: true,
          modelos: [
            { id: 11, nome: 'Modelo de protesto', versao: 2, tipoAviso: 'AVISO_PROTESTO' },
            { id: 12, nome: 'Modelo de negativação', versao: 1, tipoAviso: 'AVISO_NEGATIVACAO' },
          ],
        }),
      'GET /api/v1/inadimplencia/casos/5/email': () =>
        jsonResponse({
          modelo: {
            id: 12,
            nome: 'Modelo de negativação',
            versao: 1,
            tipoAviso: 'AVISO_NEGATIVACAO',
          },
          assunto: 'Assunto sintético',
          corpo: 'Olá, Associado Sintético. Total de R$ 300,50.',
          destinatarios: ['contato@exemplo.com.br', 'outro@exemplo.com.br'],
        }),
      'POST /api/v1/inadimplencia/casos/5/email': (init) => {
        corpo = JSON.parse(String(init?.body))
        return jsonResponse(detalhe())
      },
    })
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
    const modal = await screen.findByRole('dialog')
    await fireEvent.click(await within(modal).findByRole('button', { name: 'Enviar e-mail' }))

    expect(
      await within(modal).findByText('Olá, Associado Sintético. Total de R$ 300,50.'),
    ).toBeInTheDocument()
    // Caso em "Aviso de negativação/rescisão": o modelo de negativação vem primeiro e já escolhido.
    expect((within(modal).getByLabelText(/^Modelo/) as HTMLSelectElement).value).toBe('12')
    expect(within(modal).getByText('Assunto sintético', { selector: 'strong' })).toBeInTheDocument()
    expect(
      within(modal).getByText('Aviso de negativação', { selector: 'strong' }),
    ).toBeInTheDocument()
    expect(within(modal).getByText(/Aviso enviado/)).toBeInTheDocument()
    expect(within(modal).queryByLabelText(/Tipo do contato/)).not.toBeInTheDocument()
    await fireEvent.update(within(modal).getByLabelText(/^Para/), 'outro@exemplo.com.br')
    await fireEvent.click(within(modal).getByRole('button', { name: 'Enviar e-mail' }))
    await waitFor(() =>
      expect(corpo).toEqual({ modeloId: 12, destinatario: 'outro@exemplo.com.br' }),
    )
  })
})

describe('Financeiro — Inadimplência: avisos no sino', () => {
  it('a notificação abre o caso no quadro', async () => {
    expect(
      destino({
        id: 1,
        tipo: 'INADIMPLENCIA_PROMESSA_VENCIDA',
        titulo: 'Promessa de pagamento vencida',
        referenciaTipo: 'CASO_INADIMPLENCIA',
        referenciaId: 5,
        criadaEm: '2026-12-14T12:00:00Z',
      }),
    ).toEqual({ name: 'inadimplencia', query: { caso: '5' } })

    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia?caso=5')
    const modal = await screen.findByRole('dialog')
    expect(await within(modal).findByText('COB-2609-0001')).toBeInTheDocument()
  })
})

describe('Financeiro — Inadimplência (etapa 3)', () => {
  it('lista o caso e abre o modal com selos, cobranças e histórico', async () => {
    await montarApp(api(TRATAR).fetchFn, '/financeiro/inadimplencia')

    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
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

    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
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
    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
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
    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
    const modal = await screen.findByRole('dialog')
    await fireEvent.click(await within(modal).findByRole('button', { name: 'Mover' }))

    expect(within(modal).getByText(/Negativação no SCPC e exclusão da usina/)).toBeInTheDocument()
    await fireEvent.update(within(modal).getByLabelText(/Protocolo/), 'SCPC-123')
    await fireEvent.click(within(modal).getByRole('button', { name: 'Mover caso' }))
    await waitFor(() => expect(corpo).toBeDefined())
    expect(corpo).toMatchObject({ destino: 'NEGATIVADO', acao: { protocolo: 'SCPC-123' } })
    expect((corpo!.acao as { data: string }).data).toMatch(/^\d{4}-\d{2}-\d{2}$/)
  })

  it('contato: "Quando" vem com agora, recusa futuro e antes da abertura e envia a data informada', async () => {
    let corpo: Record<string, unknown> | undefined
    const falsa = api(TRATAR, {
      'POST /api/v1/inadimplencia/casos/5/contatos': (init) => {
        corpo = JSON.parse(String(init?.body))
        return jsonResponse(detalhe({ contatarHoje: false }))
      },
    })
    await montarApp(falsa.fetchFn, '/financeiro/inadimplencia')
    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
    const modal = await screen.findByRole('dialog')
    await fireEvent.click(await within(modal).findByRole('button', { name: 'Registrar contato' }))

    const quando = within(modal).getByLabelText(/Quando/) as HTMLInputElement
    expect(quando.type).toBe('datetime-local')
    expect(quando.value).toBe(dataHoraLocal(new Date()))
    expect(quando.min).toBe(dataHoraLocal(new Date(ABERTO_EM)))

    const enviar = () =>
      fireEvent.click(within(modal).getByRole('button', { name: 'Registrar contato' }))
    await fireEvent.update(quando, dataHoraLocal(new Date(Date.now() + 2 * 3_600_000)))
    await enviar()
    expect(
      await within(modal).findByText('A data do contato não pode ser futura.'),
    ).toBeInTheDocument()
    await fireEvent.update(quando, dataHoraLocal(new Date(Date.now() - 5 * 86_400_000)))
    await enviar()
    expect(
      await within(modal).findByText('A data do contato não pode ser anterior à abertura do caso.'),
    ).toBeInTheDocument()
    expect(corpo).toBeUndefined()

    const ontem = new Date(Date.now() - 86_400_000)
    ontem.setSeconds(0, 0)
    await fireEvent.update(quando, dataHoraLocal(ontem))
    await enviar()
    await waitFor(() => expect(corpo).toBeDefined())
    expect(corpo).toMatchObject({ ocorridoEm: ontem.toISOString(), canal: 'TELEFONE' })
  })

  it('histórico mostra quando o contato foi registrado, se depois do informado', async () => {
    const comContato = {
      ...detalhe(),
      eventos: [
        {
          id: 2,
          tipo: 'CONTATO',
          retrocesso: false,
          canal: 'TELEFONE',
          tipoContato: 'COBRANCA_DIARIA',
          resultado: 'SEM_RESPOSTA',
          ocorridoEm: '2026-12-09T13:00:00Z',
          registradoEm: '2026-12-10T15:30:00Z',
        },
      ],
    }
    await montarApp(
      api(TRATAR, { 'GET /api/v1/inadimplencia/casos/5': () => jsonResponse(comContato) }).fetchFn,
      '/financeiro/inadimplencia',
    )
    await fireEvent.click(await screen.findByRole('button', { name: /^Associado Sintético/ }))
    const modal = await screen.findByRole('dialog')
    expect(
      await within(modal).findByText(
        new RegExp(`registrado em ${new Date('2026-12-10T15:30:00Z').toLocaleString('pt-BR')}`),
      ),
    ).toBeInTheDocument()
  })
})
