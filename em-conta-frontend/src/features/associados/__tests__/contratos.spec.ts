import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { modelosDisponiveis } from '@/test/documentos-falsos'
import { jsonResponse } from '@/test/render-with-providers'

const TODAS = [
  'associados:consultar',
  'contratos:consultar',
  'contratos:enviar',
  'contratos:cancelar',
  'documentos:consultar',
]
const eu = { id: 1, nome: 'Pessoa adm@x.br' }

const resumo = (s: Record<string, unknown> = {}) => ({
  id: 4,
  numero: 'CT-2026-0004',
  tipo: 'ADITIVO',
  documento: 'Aditivo de UC',
  associadoId: 7,
  associadoNome: 'Agropecuária Aurora',
  associadoTipo: 'PJ',
  situacao: 'PARCIAL',
  assinaturas: 1,
  signatarios: 2,
  criadoEm: '2026-12-01T12:00:00Z',
  versao: 2,
  ...s,
})
const pagina = (itens: unknown[]) =>
  jsonResponse({
    itens,
    pagina: 0,
    tamanho: 8,
    totalItens: itens.length,
    totalPaginas: 1,
    contagens: { todos: 12, assinados: 7, aguardando: 4, recusados: 1 },
  })
const detalhe = (s: Record<string, unknown> = {}, r: Record<string, unknown> = {}) => ({
  resumo: resumo(r),
  modeloId: 2,
  modeloVersao: 1,
  criadoPor: eu,
  signatarios: [
    {
      id: 10,
      ordem: 1,
      papel: 'ASSOCIADO',
      nome: 'Ricardo Alves',
      email: 'ri***@aurora.com.br',
      situacao: 'ASSINADO',
      assinadoEm: '2026-12-02T12:00:00Z',
      lembretes: 0,
    },
    {
      id: 11,
      ordem: 2,
      papel: 'EM_CONTA',
      nome: 'Pessoa adm@x.br',
      email: 'ad***@x.br',
      situacao: 'ENVIADO',
      lembretes: 0,
    },
  ],
  ucs: [{ id: 3, numero: '6012345678', denominacao: 'Ordenha' }],
  eventos: [
    {
      tipo: 'GERADO',
      detalhe: 'Aditivo de UC · versão 1',
      autor: eu,
      ocorridoEm: '2026-12-01T12:00:00Z',
    },
    {
      tipo: 'ENVIADO',
      detalhe: 'Para Ricardo Alves',
      autor: eu,
      ocorridoEm: '2026-12-01T12:01:00Z',
    },
    { tipo: 'ASSINADO', detalhe: 'Ricardo Alves', ocorridoEm: '2026-12-02T12:00:00Z' },
  ],
  simulacao: true,
  ...s,
})

/** Os dois assinaram. */
function concluido() {
  const d = detalhe({}, { situacao: 'ASSINADO', assinaturas: 2 })
  d.signatarios[1] = {
    ...d.signatarios[1]!,
    situacao: 'ASSINADO',
    assinadoEm: '2026-12-03T12:00:00Z',
  }
  return d
}

function api(permissoes = TODAS, extras: Parameters<typeof apiFalsa>[0] = {}) {
  const urls: string[] = []
  const falsa = apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/contratos': (_init, url) => {
      urls.push(String(url))
      return pagina([
        resumo(),
        resumo({
          id: 5,
          documento: 'Termo de Adesão',
          associadoNome: 'Prefeitura de Maracaju',
          situacao: 'ASSINADO',
        }),
      ])
    },
    'GET /api/v1/contratos/motivos-cancelamento': () =>
      jsonResponse([
        'Dados do documento incorretos',
        'Signatário incorreto',
        'Documento enviado em duplicidade',
        'Associado desistiu da adesão',
        'Outro',
      ]),
    'GET /api/v1/documentos/modelos': modelosDisponiveis,
    ...extras,
  })
  return { ...falsa, urls }
}

afterEach(() => {
  window.history.replaceState({}, '', '/')
  vi.restoreAllMocks()
})

describe('Contratos pela API (M9)', () => {
  it('mostra os indicadores e a aba escolhida vai para a API', async () => {
    const { fetchFn, urls } = api()
    const { router } = await montarApp(fetchFn, '/associados/contratos')
    const abas = await screen.findByRole('navigation', { name: 'Situação da assinatura' })
    expect(await within(abas).findByRole('link', { name: /Todos\s*12/ })).toBeInTheDocument()
    expect(await screen.findByText('Prefeitura de Maracaju')).toBeInTheDocument()
    await fireEvent.click(within(abas).getByRole('link', { name: /Recusados\s*1/ }))
    await waitFor(() => expect(router.currentRoute.value.query.situacao).toBe('recusados'))
    await waitFor(() => expect(urls[urls.length - 1]).toContain('situacao=RECUSADO'))
  })

  it('detalhe com assinatura parcial simula a assinatura da Em Conta (homologação)', async () => {
    let assinado = false
    const corpos: unknown[] = []
    await montarApp(
      api(TODAS, {
        'GET /api/v1/contratos/4': () => jsonResponse(assinado ? concluido() : detalhe()),
        'POST /api/v1/contratos/4/assinaturas/simulacao': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          assinado = true
          return jsonResponse(concluido())
        },
      }).fetchFn,
      '/associados/contratos/4',
    )
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Aditivo de UC' }),
    ).toBeInTheDocument()
    expect(screen.getByText('1 de 2 assinaram')).toBeInTheDocument()
    expect(screen.getByText(/o documento só é concluído quando todos/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Simular assinatura' }))
    await waitFor(() => expect(corpos).toEqual([{ signatarioId: 11, assinou: true }]))
    expect(await screen.findByText('2 de 2 assinaram')).toBeInTheDocument()
  })

  it('cancelamento exige o texto com o motivo Outro e envia a versão (OV-C07, OV-C08)', async () => {
    const corpos: Record<string, unknown>[] = []
    await montarApp(
      api(TODAS, {
        'GET /api/v1/contratos/4': () => jsonResponse(detalhe()),
        'POST /api/v1/contratos/4/cancelamento': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          return jsonResponse(detalhe({ motivoCancelamento: 'Outro' }, { situacao: 'CANCELADO' }))
        },
      }).fetchFn,
      '/associados/contratos/4',
    )
    await fireEvent.click(await screen.findByRole('button', { name: /Cancelar solicitação/ }))
    const janela = await screen.findByRole('dialog')
    await within(janela).findByRole('option', { name: 'Outro' })
    await fireEvent.update(within(janela).getByLabelText(/^Motivo/), 'Outro')
    await fireEvent.update(within(janela).getByLabelText(/Observação/), 'Pediu outra data')
    await fireEvent.click(within(janela).getByRole('button', { name: /Continuar/ }))
    const dialogos = await screen.findAllByRole('dialog')
    const confirmacao = dialogos[dialogos.length - 1]!
    const botoes = within(confirmacao).getAllByRole('button', { name: /^Cancelar solicitação$/ })
    await fireEvent.click(botoes[botoes.length - 1]!)
    expect(await screen.findByText('Solicitação de assinatura cancelada')).toBeInTheDocument()
    expect(corpos[0]).toEqual({ versao: 2, motivo: 'Outro', observacao: 'Pediu outra data' })
  })

  it('sem contratos:cancelar o detalhe não oferece o cancelamento', async () => {
    await montarApp(
      api(['contratos:consultar'], { 'GET /api/v1/contratos/4': () => jsonResponse(detalhe()) })
        .fetchFn,
      '/associados/contratos/4',
    )
    await screen.findByRole('heading', { level: 1, name: 'Aditivo de UC' })
    expect(screen.queryByRole('button', { name: /Cancelar solicitação/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Simular assinatura' })).not.toBeInTheDocument()
  })
})

describe('Novo contrato pela API (NC-01 a NC-08)', () => {
  const candidato = {
    id: 7,
    nome: 'Fábio Henrique Matos',
    tipo: 'PF',
    documentoMascarado: '278.***.***-16',
    temAdesaoAssinada: true,
    ucs: [
      { id: 3, numero: '6012349021', denominacao: 'Sítio Boa Vista', contratada: false },
      { id: 4, numero: '6012345530', denominacao: 'Residência', contratada: true },
    ],
  }

  async function ateConfirmacao() {
    await fireEvent.update(await screen.findByLabelText(/Buscar associado/), 'Fábio')
    expect(
      await screen.findByRole('checkbox', { name: /Residência/ }, { timeout: 2000 }),
    ).toBeDisabled()
    await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
    expect(await screen.findByText('Selecione o modelo interno')).toBeInTheDocument()
    expect(await screen.findByText(/Versão 1 · inclusão de UC/)).toBeInTheDocument()
    for (const titulo of [
      'Confira os dados e as condições comerciais',
      'Confira a documentação e os signatários',
    ]) {
      await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
      expect(await screen.findByText(titulo)).toBeInTheDocument()
    }
    await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
    expect(await screen.findByRole('button', { name: 'Abrir PDF da prévia' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
    expect(await screen.findByText('Confirme o envio para assinatura')).toBeInTheDocument()
  }

  it('busca o associado, escolhe as UCs e envia; o contrato vai para a assinatura', async () => {
    const corpos: unknown[] = []
    await montarApp(
      api(TODAS, {
        'GET /api/v1/contratos/candidatos': () => jsonResponse([candidato]),
        'GET /api/v1/associados/7/documentos': () => jsonResponse([{ tipo: 'IDENTIFICACAO' }]),
        'POST /api/v1/contratos': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          return jsonResponse(detalhe({}, { id: 9, situacao: 'AGUARDANDO', assinaturas: 0 }), 201)
        },
      }).fetchFn,
      '/associados/contratos/novo',
    )
    await ateConfirmacao()
    await fireEvent.click(screen.getByRole('checkbox', { name: /Conferi os dados/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Enviar para assinatura/ }))
    expect(
      await screen.findByText(/Documento gerado e enviado para assinatura/),
    ).toBeInTheDocument()
    expect(corpos).toEqual([{ associadoId: 7, modeloId: 2, ucIds: [3] }])
  })

  it('falha no sistema de assinatura mantém o rascunho e o reenvio usa o mesmo contrato', async () => {
    const chamadas: string[] = []
    await montarApp(
      api(TODAS, {
        'GET /api/v1/contratos/candidatos': () => jsonResponse([candidato]),
        'GET /api/v1/associados/7/documentos': () => jsonResponse([]),
        'POST /api/v1/contratos': () => {
          chamadas.push('criar')
          return jsonResponse(detalhe({}, { id: 9, situacao: 'RASCUNHO', assinaturas: 0 }), 201)
        },
        'POST /api/v1/contratos/9/envio': () => {
          chamadas.push('reenviar')
          return jsonResponse(detalhe({}, { id: 9, situacao: 'AGUARDANDO', assinaturas: 0 }))
        },
      }).fetchFn,
      '/associados/contratos/novo',
    )
    await ateConfirmacao()
    await fireEvent.click(screen.getByRole('checkbox', { name: /Conferi os dados/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Enviar para assinatura/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O documento foi mantido como rascunho e nada foi enviado aos signatários.',
    )
    await fireEvent.click(screen.getAllByRole('button', { name: /Tentar novamente/ })[0]!)
    expect(
      await screen.findByText(/Documento gerado e enviado para assinatura/),
    ).toBeInTheDocument()
    expect(chamadas).toEqual(['criar', 'reenviar'])
  })
})
