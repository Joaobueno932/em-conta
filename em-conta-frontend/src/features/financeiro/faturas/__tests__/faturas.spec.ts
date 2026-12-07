import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const TODAS = [
  'faturas-concessionaria:consultar',
  'faturas-concessionaria:importar',
  'faturas-concessionaria:conferir',
]
const autor = { id: 1, nome: 'Pessoa adm@x.br' }
const ucApi = (s: Record<string, unknown> = {}) => ({
  id: 3,
  associadoId: 7,
  associadoNome: 'Fernanda Oliveira Costa',
  numero: '6012345678',
  concessionariaNome: 'Energisa MS',
  ...s,
})

const linha = (s: Record<string, unknown>) => ({
  tipo: 'FATURA',
  id: 1,
  identificador: 'FAT-2609-0001',
  associadoId: 7,
  associadoNome: 'Fernanda Oliveira Costa',
  ucId: 3,
  ucNumero: '6012345678',
  competencia: '2026-09',
  valorConta: 412.3,
  energiaCompensadaKwh: 380,
  processamento: 'ARQUIVO',
  conferencia: 'CONFERIDA',
  versaoDocumento: 1,
  importacaoId: 11,
  nomeArquivo: 'fatura.pdf',
  ocorridoEm: '2026-10-01T12:00:00Z',
  ...s,
})
const LINHAS = [
  linha({}),
  linha({
    tipo: 'IMPORTACAO',
    id: 12,
    identificador: undefined,
    associadoNome: 'Larissa Moreira Santos',
    associadoId: 8,
    ucId: 4,
    ucNumero: '6099990000',
    conferencia: 'DIVERGENCIA',
    energiaCompensadaKwh: undefined,
    versaoDocumento: undefined,
    importacaoId: 12,
  }),
  linha({
    tipo: 'ARQUIVO_LOTE',
    id: 5,
    identificador: undefined,
    associadoId: undefined,
    associadoNome: undefined,
    ucId: undefined,
    ucNumero: undefined,
    competencia: undefined,
    valorConta: undefined,
    importacaoId: undefined,
    conferencia: 'UC_NAO_LOCALIZADA',
    ucDocumento: '6.012.999.000-11',
    loteId: 9,
    nomeArquivo: 'sem-uc.pdf',
  }),
]
const pagina = (itens: unknown[]) =>
  jsonResponse({
    itens,
    pagina: 0,
    tamanho: 10,
    totalItens: itens.length,
    totalPaginas: 1,
    total: 3,
  })

const faturaApi = (s: Record<string, unknown>) => ({
  id: 21,
  identificador: 'FAT-2609-0021',
  dados: { competencia: '2026-09', valorConta: 415.1, energiaCompensadaKwh: 382 },
  origem: {},
  importacaoId: 30,
  nomeArquivo: 'segunda-via.pdf',
  registradaEm: '2026-10-18T14:02:00Z',
  registradaPor: autor,
  origemRegistro: 'ARQUIVO',
  versaoDocumento: 2,
  vigente: true,
  conferencia: 'PENDENTE',
  versao: 0,
  ...s,
})

function api(permissoes = TODAS, extras: Parameters<typeof apiFalsa>[0] = {}) {
  const urls: string[] = []
  const falsa = apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/faturas': (_init, url) => {
      urls.push(String(url))
      return pagina(LINHAS)
    },
    ...extras,
  })
  return { ...falsa, urls }
}

const linhaDe = (texto: string) => screen.getByText(texto).closest('tr')!

describe('Financeiro — Faturas pela API (FA, FE, IM, MN)', () => {
  it('lista faturas, importações e arquivos sem UC com processamento e conferência separados', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas')

    expect(await screen.findByText('Fernanda Oliveira Costa')).toBeInTheDocument()
    expect(within(linhaDe('Fernanda Oliveira Costa')).getByText('Apta a gerar')).toBeInTheDocument()
    expect(within(linhaDe('Larissa Moreira Santos')).getByText('Divergência')).toBeInTheDocument()
    expect(
      within(linhaDe('Larissa Moreira Santos')).getByText('Não identificado'),
    ).toBeInTheDocument()
    expect(within(linhaDe('Arquivo sem-uc.pdf')).getByText('UC não localizada')).toBeInTheDocument()
    expect(screen.queryByText('Dados ilustrativos')).not.toBeInTheDocument()
  })

  it('competência e conferência vão para a API (FA-02)', async () => {
    const { fetchFn, urls } = api()
    await montarApp(fetchFn, '/financeiro/faturas?competencia=09/2026&conferencia=PENDENTE')
    await screen.findByText('Fernanda Oliveira Costa')
    const ultima = urls[urls.length - 1]
    expect(ultima).toContain('competencia=2026-09')
    expect(ultima).toContain('conferencia=PENDENTE')
    expect(screen.getByText('Conferência: pendente')).toBeInTheDocument()
  })

  it('a linha da importação abre a conferência e a do arquivo sem UC abre o lote', async () => {
    const { router } = await montarApp(
      api(TODAS, {
        'GET /api/v1/associados/8/ucs/4/faturas/importacoes/12': () => jsonResponse({}, 404),
        'GET /api/v1/faturas/lotes/9': () => jsonResponse({}, 404),
      }).fetchFn,
      '/financeiro/faturas',
    )
    await fireEvent.click(await screen.findByText('Larissa Moreira Santos'))
    await waitFor(() => expect(router.currentRoute.value.name).toBe('fatura-importacao'))
    expect(router.currentRoute.value.params).toMatchObject({
      associadoId: '8',
      ucId: '4',
      importacaoId: '12',
    })
    await router.push('/financeiro/faturas')
    await fireEvent.click(await screen.findByText('Arquivo sem-uc.pdf'))
    await waitFor(() => expect(router.currentRoute.value.name).toBe('fatura-lote'))
  })

  it('segunda via pendente: compara com a v1 e confirma a conferência à parte (FE-04)', async () => {
    const corpos: unknown[] = []
    let conferida = false
    const detalhe = () => ({
      fatura: faturaApi(conferida ? { conferencia: 'CONFERIDA', versao: 1 } : {}),
      uc: ucApi(),
      versoes: [
        faturaApi(conferida ? { conferencia: 'CONFERIDA' } : {}),
        faturaApi({
          id: 20,
          versaoDocumento: 1,
          vigente: false,
          conferencia: 'CONFERIDA',
          dados: { competencia: '2026-09', valorConta: 412.3, energiaCompensadaKwh: 380 },
        }),
      ],
      eventos: [{ tipo: 'SEGUNDA_VIA_REGISTRADA', ocorridoEm: '2026-10-18T14:02:00Z', autor }],
    })
    await montarApp(
      api(TODAS, {
        'GET /api/v1/faturas/21': () => jsonResponse(detalhe()),
        'POST /api/v1/faturas/21/conferencia': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          conferida = true
          return jsonResponse(detalhe())
        },
      }).fetchFn,
      '/financeiro/faturas/21',
    )
    expect(await screen.findByText('v2 · segunda via')).toBeInTheDocument()
    expect(screen.getByText(/382 kWh \(v1: 380 kWh\)/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Comparar com v1/ })).toHaveAttribute(
      'href',
      '/financeiro/faturas/21?versao=1',
    )
    await fireEvent.click(screen.getByRole('button', { name: 'Confirmar conferência da v2' }))
    expect(await screen.findByText('Conferência confirmada')).toBeInTheDocument()
    expect(corpos).toEqual([{ versao: 0 }])
  })

  it('sem faturas-concessionaria:conferir a conferência não aparece', async () => {
    const um = faturaApi({ versaoDocumento: 1 })
    await montarApp(
      api(['faturas-concessionaria:consultar'], {
        'GET /api/v1/faturas/21': () =>
          jsonResponse({ fatura: um, uc: ucApi(), versoes: [um], eventos: [] }),
      }).fetchFn,
      '/financeiro/faturas/21',
    )
    expect(await screen.findByText('Aguardando conferência')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Confirmar conferência/ })).not.toBeInTheDocument()
  })

  it('conferência: o conflito com a fatura registrada vira segunda via (IM-05, FE-04)', async () => {
    let situacao = 'EM_CONFLITO'
    const acoes: string[] = []
    const importacao = () => ({
      resumo: {
        id: 12,
        situacao,
        nomeArquivo: 'segunda-via.pdf',
        tamanho: 100,
        paginas: 2,
        ucNoDocumento: 'ENCONTRADA',
        ucInformadaManualmente: false,
        faturaId: situacao === 'CONFIRMADA' ? 21 : undefined,
        criadoEm: '2026-10-18T14:00:00Z',
        criadoPor: autor,
      },
      versao: 3,
      leitura: 'ENERGISA_MS_DANF3E',
      ucDocumento: '6.012.345.678-90',
      dadosExtraidos: { competencia: '2026-09', valorConta: 415.1 },
      dadosConferidos: { competencia: '2026-09', valorConta: 415.1 },
      pendencias: {},
      faturaEmConflito: faturaApi({ id: 20, identificador: 'FAT-2609-0020', versaoDocumento: 1 }),
      divergencias: [{ campo: 'valorConta', existente: '412.30', importado: '415.10' }],
      eventos: [],
    })
    const base = '/api/v1/associados/7/ucs/3/faturas/importacoes/12'
    const { router } = await montarApp(
      api(TODAS, {
        [`GET ${base}`]: () => jsonResponse(importacao()),
        [`POST ${base}/segunda-via`]: (init) => {
          acoes.push(String(init?.body))
          situacao = 'CONFIRMADA'
          return jsonResponse(importacao())
        },
      }).fetchFn,
      '/financeiro/faturas/importacoes/7/3/12',
    )
    expect(await screen.findByText('Já existe fatura desta UC na competência')).toBeInTheDocument()
    expect(screen.getByText('412.30')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Abrir original' })).toHaveAttribute(
      'href',
      `${base}/arquivo`,
    )
    await fireEvent.click(screen.getByRole('button', { name: 'Registrar como segunda via' }))
    expect(await screen.findByText('Segunda via registrada')).toBeInTheDocument()
    expect(acoes).toEqual([JSON.stringify({ versao: 3 })])
    await fireEvent.click(await screen.findByRole('link', { name: /Ver/ }))
    await waitFor(() => expect(router.currentRoute.value.name).toBe('fatura'))
  })

  it('importação em lote mostra o estado de cada arquivo e vincula o sem UC (IM-01 a IM-05)', async () => {
    let ligado = false
    const lote = () => ({
      id: 9,
      criadoEm: '2026-12-06T12:00:00Z',
      criadoPor: autor,
      arquivos: [
        {
          id: 1,
          ordem: 1,
          nomeArquivo: 'a.pdf',
          situacao: 'IMPORTADO',
          importacaoId: 40,
          ucId: 3,
          associadoId: 7,
          versao: 0,
        },
        ligado
          ? {
              id: 2,
              ordem: 2,
              nomeArquivo: 'b.pdf',
              situacao: 'IMPORTADO',
              importacaoId: 41,
              ucId: 4,
              associadoId: 8,
              versao: 1,
            }
          : {
              id: 2,
              ordem: 2,
              nomeArquivo: 'b.pdf',
              situacao: 'UC_NAO_LOCALIZADA',
              mensagem: 'Nenhuma UC cadastrada com o número 6.0.',
              ucDocumento: '6.0',
              versao: 0,
            },
        {
          id: 3,
          ordem: 3,
          nomeArquivo: 'c.pdf',
          situacao: 'FALHA',
          mensagem: 'O conteúdo do arquivo não é um PDF.',
          versao: 0,
        },
      ],
    })
    const ligacoes: unknown[] = []
    await montarApp(
      api(TODAS, {
        'POST /api/v1/faturas/lotes': () => jsonResponse(lote(), 201),
        'GET /api/v1/faturas/ucs': () =>
          jsonResponse([ucApi({ id: 4, associadoId: 8, associadoNome: 'Larissa', numero: '6.0' })]),
        'POST /api/v1/faturas/lotes/9/arquivos/2/uc': (init) => {
          ligacoes.push(JSON.parse(String(init?.body)))
          ligado = true
          return jsonResponse(lote())
        },
      }).fetchFn,
      '/financeiro/faturas',
    )
    await fireEvent.click(await screen.findByRole('button', { name: /Importar faturas/ }))
    const entrada = screen.getByLabelText('Selecionar arquivos de fatura') as HTMLInputElement
    const arquivos = ['a.pdf', 'b.pdf', 'c.pdf'].map(
      (n) => new File(['%PDF-1.4'], n, { type: 'application/pdf' }),
    )
    Object.defineProperty(entrada, 'files', { value: arquivos })
    await fireEvent.change(entrada)
    await fireEvent.click(screen.getByRole('button', { name: 'Importar 3 arquivos' }))

    expect(await screen.findByText('Resultado da importação')).toBeInTheDocument()
    expect(screen.getByText('Importada · aguardando conferência')).toBeInTheDocument()
    expect(screen.getByText('O conteúdo do arquivo não é um PDF.')).toBeInTheDocument()

    await fireEvent.click(screen.getByText('Nenhuma UC cadastrada com o número 6.0.'))
    await fireEvent.update(await screen.findByLabelText('Vincular a uma UC já cadastrada'), '6.0')
    const escolha = await screen.findByRole('option', { name: '6.0 · Larissa' })
    await fireEvent.update(escolha.closest('select')!, '4')
    await fireEvent.click(screen.getByRole('button', { name: 'Vincular à UC' }))
    await waitFor(() => expect(ligacoes).toEqual([{ versao: 0, ucId: 4 }]))
  })

  it('inserção manual busca a UC na API e salva com conferência pendente sem energia (MN-01 a MN-03)', async () => {
    const corpos: Record<string, unknown>[] = []
    await montarApp(
      api(TODAS, {
        'GET /api/v1/faturas/ucs': () => jsonResponse([ucApi({ associadoNome: 'Fernanda' })]),
        'POST /api/v1/faturas': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          const f = faturaApi({ id: 50, versaoDocumento: 1, origemRegistro: 'MANUAL' })
          return jsonResponse({ fatura: f, uc: ucApi(), versoes: [f], eventos: [] }, 201)
        },
      }).fetchFn,
      '/financeiro/faturas',
    )
    await fireEvent.click(await screen.findByRole('button', { name: /Inserir dados manualmente/ }))
    await fireEvent.update(screen.getByLabelText('Buscar UC'), '6012')
    const opcao = await screen.findByRole(
      'option',
      { name: '6012345678 · Fernanda' },
      { timeout: 2000 },
    )
    await fireEvent.update(opcao.closest('select')!, '3')
    const janela = screen.getByRole('dialog')
    await fireEvent.update(within(janela).getByLabelText(/^Competência/), '08/2026')
    await fireEvent.update(within(janela).getByLabelText(/^Valor da conta/), '201,40')
    await fireEvent.click(screen.getByRole('button', { name: 'Revisar' }))
    expect(
      await screen.findByText('Não identificado — não será considerado zero'),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar fatura' }))
    expect(
      await screen.findByText('Inserção manual salva · conferência pendente.'),
    ).toBeInTheDocument()
    expect(corpos[0]).toEqual({ ucId: 3, competencia: '2026-08', valorConta: 201.4 })
  })
})
