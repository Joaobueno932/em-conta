import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const PERMISSOES = [
  'cobrancas:consultar',
  'cobrancas:emitir',
  'cobrancas:cancelar',
  'cobrancas:disponibilizar',
  'associados:consultar',
]

const resumo = (s: Record<string, unknown> = {}) => ({
  id: 1,
  codigo: 'COB-2610-0001',
  associadoId: 7,
  associadoNome: 'Fernanda Oliveira Costa',
  ucId: 3,
  ucNumero: '6000004471',
  competencia: '2026-10',
  vencimento: '2026-11-10',
  valor: 254.93,
  situacao: 'AGUARDANDO',
  emissaoIncerta: false,
  bloqueadaS360: false,
  faturaSubstituida: false,
  criadaEm: '2026-11-01T12:00:00Z',
  criadaPor: 'Pedro Costa',
  ...s,
})
const detalhe = (r: Record<string, unknown> = {}, s: Record<string, unknown> = {}) => ({
  resumo: resumo(r),
  faturaId: 9,
  faturaIdentificador: 'FAT-2610-0009',
  modeloComercial: 'ASSOCIACAO',
  energiaKwh: 229,
  tarifaKwh: 0.9866,
  tarifaOrigem: 'SIMULADOR',
  classificacaoTarifaria: 'B1',
  configuracaoSimuladorVersao: 1,
  tarifaFaturaKwh: 1.30983,
  descontoPercentual: 15,
  linhaDigitavel: '00190.00009 01234.567890 12345.678901 1 00000000025493',
  pixCopiaCola: '00020126580014BR.GOV.BCB.PIX',
  tituloIdExterno: '4321',
  boletoIdExterno: 'B55',
  pagamento: {},
  eventos: [
    { tipo: 'GERADA', autor: 'Pedro Costa', ocorridoEm: '2026-11-01T12:00:00Z' },
    { tipo: 'BOLETO_REGISTRADO', ocorridoEm: '2026-11-01T12:01:00Z' },
  ],
  versao: 3,
  ...s,
})

function api(extras: Parameters<typeof apiFalsa>[0] = {}) {
  return apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', PERMISSOES)),
    'GET /api/v1/cobrancas': () =>
      jsonResponse({
        itens: [
          resumo(),
          resumo({ id: 2, codigo: 'COB-2610-0002', situacao: 'PARCIAL', recebido: 50 }),
          resumo({ id: 3, codigo: 'COB-2610-0003', situacao: 'RENEGOCIADA' }),
        ],
        total: 3,
        resumo: { emitido: 764.79, recebido: 50, aberto: 459.86, vencido: 0 },
      }),
    ...extras,
  })
}

const linhaDe = (texto: string) => screen.getByText(texto).closest('tr')!

describe('Financeiro — Cobranças (FN, FD)', () => {
  it('lista da API com os indicadores e as situações novas (FN-01)', async () => {
    const falsa = api()
    await montarApp(falsa.fetchFn, '/financeiro/cobrancas')

    expect(await screen.findByText('COB-2610-0001')).toBeInTheDocument()
    expect(within(linhaDe('COB-2610-0002')).getByText('Parcialmente paga')).toBeInTheDocument()
    expect(within(linhaDe('COB-2610-0003')).getByText('Renegociada')).toBeInTheDocument()
    expect(screen.getByText('R$ 764,79')).toBeInTheDocument()
    expect(screen.queryByText('Dados ilustrativos')).not.toBeInTheDocument()
  })

  it('manda a situação filtrada para a API (FN-02)', async () => {
    const falsa = api()
    await montarApp(falsa.fetchFn, '/financeiro/cobrancas?situacao=VENCIDA,PARCIAL')

    expect(await screen.findByText('Situação: Vencida, Parcialmente paga')).toBeInTheDocument()
    await waitFor(() =>
      expect(
        falsa.chamadas.some(
          (c) =>
            c.includes('/api/v1/cobrancas?') && c.includes('situacao=VENCIDA&situacao=PARCIAL'),
        ),
      ).toBe(true),
    )
  })

  it('detalhe mostra a composição DP-11 e os meios registrados (FD-01)', async () => {
    await montarApp(
      api({ 'GET /api/v1/cobrancas/1': () => jsonResponse(detalhe()) }).fetchFn,
      '/financeiro/cobrancas/1',
    )

    expect(await screen.findByText('COB-2610-0001 · Fernanda Oliveira Costa')).toBeInTheDocument()
    expect(
      screen.getByText(
        /229 kWh × R\$ 0,9866 \(tarifa sem tributos B1, configuração do simulador v1\) × \(1 − 15%\)/,
      ),
    ).toBeInTheDocument()
    expect(screen.getByText(/00190\.00009/)).toBeInTheDocument()
    expect(screen.getByText('Fatura de origem: FAT-2610-0009 →').closest('a')).toHaveAttribute(
      'href',
      '/financeiro/faturas/9',
    )
  })

  it('falha na emissão: nova tentativa reaproveita a cobrança (FD-03, FD-04)', async () => {
    let tentou = false
    const falsa = api({
      'GET /api/v1/cobrancas/4': () =>
        jsonResponse(
          tentou
            ? detalhe(
                { id: 4, situacao: 'PROCESSANDO' },
                { linhaDigitavel: null, pixCopiaCola: null },
              )
            : detalhe(
                { id: 4, situacao: 'FALHA' },
                { falhaMotivo: 'Convênio inativo', linhaDigitavel: null, pixCopiaCola: null },
              ),
        ),
      'POST /api/v1/cobrancas/4/nova-tentativa': () => {
        tentou = true
        return jsonResponse(
          detalhe({ id: 4, situacao: 'PROCESSANDO' }, { linhaDigitavel: null, pixCopiaCola: null }),
        )
      },
    })
    await montarApp(falsa.fetchFn, '/financeiro/cobrancas/4')

    expect(await screen.findByText(/Convênio inativo/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByRole('button', { name: 'Atualizar situação' })).toBeInTheDocument()
    expect(falsa.chamadas).toContain('POST /api/v1/cobrancas/4/nova-tentativa')
  })
})

describe('Gerar cobrança (GC-01 a GC-08)', () => {
  const contexto = (s: Record<string, unknown> = {}) => ({
    ucId: 3,
    associadoId: 7,
    associadoNome: 'Fernanda Oliveira Costa',
    ucNumero: '6000004471',
    competencia: '2026-10',
    aptidao: 'APTA',
    motivos: [],
    faturaId: 9,
    energiaKwh: 229,
    tarifaKwh: 0.9866,
    tarifaOrigem: 'SIMULADOR',
    classificacaoTarifaria: 'B1',
    configuracaoSimuladorVersao: 1,
    tarifaFaturaKwh: 1.30983,
    descontoPercentual: 15,
    valor: 192.04,
    vencimento: '2026-11-10',
    modeloComercial: 'ASSOCIACAO',
    ...s,
  })
  const ucs = () =>
    jsonResponse([
      {
        ucId: 3,
        ucNumero: '6000004471',
        associadoId: 7,
        associadoNome: 'Fernanda Oliveira Costa',
        faturaId: 9,
        classificacaoTarifaria: 'B1',
      },
    ])

  it('da UC à emissão, com a base calculada no backend', async () => {
    const falsa = api({
      'GET /api/v1/cobrancas/lotes/ucs': ucs,
      'GET /api/v1/cobrancas/contexto': () => jsonResponse(contexto()),
      'POST /api/v1/cobrancas': () => jsonResponse(detalhe(), 201),
      'GET /api/v1/cobrancas/1': () => jsonResponse(detalhe()),
    })
    await montarApp(falsa.fetchFn, '/financeiro/cobrancas/nova?uc=3&competencia=10/2026')

    await waitFor(() => expect(screen.getByRole('button', { name: 'Continuar' })).toBeEnabled())
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(await screen.findByText('229 kWh (conforme fatura)')).toBeInTheDocument()
    expect(
      screen.getByText('R$ 0,9866 /kWh (sem tributos, configuração do simulador v1)'),
    ).toBeInTheDocument()
    expect(screen.getByText('R$ 1,30983 /kWh (com tributos — só referência)')).toBeInTheDocument()
    expect(screen.queryByLabelText(/Tarifa \(R\$\/kWh/)).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await fireEvent.click(screen.getByText('Conferi associado, UC, competência e composição.'))
    await fireEvent.click(screen.getByRole('button', { name: 'Gerar cobrança' }))

    expect(await screen.findByText('COB-2610-0001 · Fernanda Oliveira Costa')).toBeInTheDocument()
    expect(
      screen.getByText('Emissão concluída. A fatura ainda não foi enviada ao associado.'),
    ).toBeInTheDocument()
  })

  it('modelo sem regra de cálculo bloqueia a etapa 2 (DP-11)', async () => {
    const falsa = api({
      'GET /api/v1/cobrancas/lotes/ucs': ucs,
      'GET /api/v1/cobrancas/contexto': () =>
        jsonResponse(
          contexto({
            aptidao: 'IMPEDITIVA',
            motivos: ['Regra de cálculo não definida para o modelo comercial Locação'],
            modeloComercial: 'LOCACAO',
            valor: null,
          }),
        ),
    })
    await montarApp(falsa.fetchFn, '/financeiro/cobrancas/nova?uc=3&competencia=10/2026')

    await waitFor(() => expect(screen.getByRole('button', { name: 'Continuar' })).toBeEnabled())
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(
      await screen.findByText('Regra de cálculo não definida para o modelo comercial Locação'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled()
  })

  it('bloqueia a duplicidade de UC e competência (GC-02)', async () => {
    await montarApp(
      api({
        'GET /api/v1/cobrancas/lotes/ucs': ucs,
        'GET /api/v1/cobrancas/contexto': () =>
          jsonResponse(
            contexto({
              aptidao: 'EMITIDA',
              motivos: ['Já existe a cobrança COB-2610-0001 para a UC e competência'],
              cobrancaExistenteId: 1,
            }),
          ),
      }).fetchFn,
      '/financeiro/cobrancas/nova?uc=3&competencia=10/2026',
    )

    expect(await screen.findByText(/Já existe a cobrança COB-2610-0001/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Abrir a cobrança' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled()
  })
})

describe('Links e renegociação (LK, LD, RN)', () => {
  const link = (s: Record<string, unknown> = {}) => ({
    id: 1,
    codigo: 'LNK-0001',
    associadoId: 7,
    associadoNome: 'Fernanda Oliveira Costa',
    finalidade: 'RENEGOCIACAO',
    meio: 'PIX',
    valor: 469.95,
    descricao: 'Débitos de 08 e 09/2026',
    validoAte: '2026-12-15',
    pixCopiaCola: '000201PIX',
    situacao: 'ATIVO',
    pago: false,
    cobrancasOrigem: 'COB-2608-0001, COB-2609-0002',
    criadoEm: '2026-12-07T12:00:00Z',
    criadoPor: 'Pedro Costa',
    ...s,
  })

  it('lista os links só Pix, sem a opção de cartão (LK-01)', async () => {
    await montarApp(
      api({
        'GET /api/v1/links': () =>
          jsonResponse([
            link(),
            link({ id: 2, codigo: 'LNK-0002', situacao: 'FALHA', pago: false }),
          ]),
      }).fetchFn,
      '/financeiro/links',
    )

    expect(await screen.findByText('LNK-0001')).toBeInTheDocument()
    expect(within(linhaDe('LNK-0002')).getByText('Falha na criação')).toBeInTheDocument()
    expect(screen.getByText(/Cartão de crédito: fora do escopo atual/)).toBeInTheDocument()
  })

  it('renegocia os débitos vencidos e cria o link Pix (RN-01 a RN-09)', async () => {
    const falsa = api({
      'GET /api/v1/renegociacoes/associados': () =>
        jsonResponse([
          { associadoId: 7, nome: 'Fernanda Oliveira Costa', cobrancas: 2, total: 469.95 },
        ]),
      'GET /api/v1/renegociacoes/associados/7/debitos': () =>
        jsonResponse([
          {
            id: 11,
            codigo: 'COB-2608-0001',
            competencia: '2026-08',
            vencimento: '2026-09-10',
            valor: 230,
          },
          {
            id: 12,
            codigo: 'COB-2609-0002',
            competencia: '2026-09',
            vencimento: '2026-10-10',
            valor: 239.95,
          },
        ]),
      'GET /api/v1/links': () => jsonResponse([]),
      'POST /api/v1/links': () => jsonResponse(link(), 201),
    })
    await montarApp(falsa.fetchFn, '/financeiro/links/renegociar')

    await fireEvent.update(await screen.findByRole('combobox'), 'fer')
    await fireEvent.click(await screen.findByRole('option', { name: /Fernanda Oliveira Costa/ }))
    expect(await screen.findByText('COB-2608-0001')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(await screen.findByDisplayValue('Renegociação — Fernanda')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Revisar' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Criar link de renegociação' }))

    expect(await screen.findByText(/Link de renegociação criado \(LNK-0001\)/)).toBeInTheDocument()
    expect(falsa.chamadas).toContain('POST /api/v1/links')
  })

  it('associado com renegociação ativa não segue (RN-10)', async () => {
    await montarApp(
      api({
        'GET /api/v1/renegociacoes/associados': () =>
          jsonResponse([
            { associadoId: 7, nome: 'Fernanda Oliveira Costa', cobrancas: 1, total: 230 },
          ]),
        'GET /api/v1/renegociacoes/associados/7/debitos': () =>
          jsonResponse([
            {
              id: 11,
              codigo: 'COB-2608-0001',
              competencia: '2026-08',
              vencimento: '2026-09-10',
              valor: 230,
            },
          ]),
        'GET /api/v1/links': () => jsonResponse([link()]),
      }).fetchFn,
      '/financeiro/links/renegociar?associado=7',
    )

    expect(await screen.findByText(/já possui a renegociação ativa LNK-0001/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled()
  })

  it('o detalhe do link separa situação e pagamento (LD-02)', async () => {
    await montarApp(
      api({ 'GET /api/v1/links/1': () => jsonResponse(link({ pago: true })) }).fetchFn,
      '/financeiro/links/1',
    )

    expect(
      await screen.findByRole('heading', { name: 'Renegociação — Fernanda' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/Pagamento confirmado no link/)).toBeInTheDocument()
    expect(screen.getByText('COB-2608-0001')).toBeInTheDocument()
  })
})

describe('Tarifa do simulador e classificação da UC', () => {
  it('lote filtra as UCs sem classificação e marca cada uma', async () => {
    const falsa = api({
      'GET /api/v1/cobrancas/lotes/ucs': () =>
        jsonResponse([
          {
            ucId: 3,
            ucNumero: '6000004471',
            associadoId: 7,
            associadoNome: 'Fernanda Oliveira Costa',
            faturaId: 9,
            classificacaoTarifaria: null,
          },
        ]),
    })
    await montarApp(falsa.fetchFn, '/financeiro/cobrancas/lote?competencia=10/2026')

    expect(await screen.findByRole('link', { name: 'Sem classificação' })).toBeInTheDocument()
    await fireEvent.click(screen.getByLabelText('Só UCs sem classificação tarifária'))
    await waitFor(() =>
      expect(falsa.chamadas.some((c) => c.includes('semClassificacao=true'))).toBe(true),
    )
  })

  it('oferece o relatório de diferença de tarifa das cobranças já emitidas', async () => {
    await montarApp(api().fetchFn, '/financeiro/cobrancas')

    expect(
      await screen.findByRole('button', { name: /Relatório de diferença de tarifa/ }),
    ).toBeInTheDocument()
  })
})
