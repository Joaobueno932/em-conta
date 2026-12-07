import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual, type Rotas } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarComplementosAssociado } from '../detalhe/associado-demo.mock'
import { reiniciarLinhaDoTempo } from '../detalhe/linha-do-tempo.mock'

const PERMISSOES = [
  'associados:consultar',
  'associados:cadastrar',
  'associados:editar',
  'associados:consultar-historico',
  'associados:anotar',
  'associados:consultar-documentos',
  'associados:enviar-documentos',
  'equipe:consultar',
  'ucs:consultar',
  'ucs:cadastrar',
  'ucs:editar',
  'contratos:consultar',
]
const sessao = () => jsonResponse(usuarioAtual('adm@x.br', PERMISSOES))
const autor = { id: 1, nome: 'Pedro Costa' }
const EQUIPE = [
  { id: 1, nome: 'Pedro Costa', perfis: ['Administrador'] },
  { id: 2, nome: 'Ana Lima', perfis: ['Administrador'] },
]

// O associado das pranchas: o cadastro vem da API; com o nome dele, situações, caixas e linha do
// tempo trazem os dados de demonstração.
function aurora(sobrescrever: Record<string, unknown> = {}) {
  return {
    id: 7,
    tipo: 'PJ',
    documento: '22.333.***/0001-55',
    nome: 'Agropecuária Aurora',
    contatos: [
      {
        id: 3,
        nome: 'Ricardo Alves',
        email: 'ric@aurora.com.br',
        telefone: '67999994410',
        versao: 0,
      },
    ],
    quantidadeUcs: 3,
    numeroCliente: '282334417',
    origem: 'PROSPECCAO_COMERCIAL',
    concessionaria: 'ENERGISA_MS',
    endereco: {
      logradouro: 'Rodovia MS-080, km 12',
      bairro: 'Zona Rural',
      cidade: 'Campo Grande',
      uf: 'MS',
    },
    comunicacao: { relatorioEmail: true, relatorioWhatsapp: false, acessoPortal: true },
    vendedor: autor,
    responsaveis: [autor],
    compartilhadoCom: [{ id: 2, nome: 'Ana Lima' }],
    tags: [{ id: 5, nome: 'Agronegócio' }],
    camposPersonalizados: [
      {
        campoId: 8,
        nome: 'Segmento',
        tipo: 'TEXTO_CURTO',
        ativo: true,
        valor: 'Agronegócio — grãos',
      },
    ],
    criadoEm: '2026-03-12T12:00:00Z',
    criadoPor: autor,
    atualizadoEm: '2026-03-12T12:00:00Z',
    atualizadoPor: autor,
    versao: 0,
    ...sobrescrever,
  }
}

const uc = (id: number, numero: string, denominacao: string) => ({
  id,
  associadoId: 7,
  concessionaria: 'ENERGISA_MS',
  concessionariaNome: 'Energisa MS',
  numero,
  denominacao,
  endereco: `Rod. MS-080, km 12, ${denominacao}`,
  criadoEm: '2026-03-12T12:00:00Z',
  atualizadoEm: '2026-03-12T12:00:00Z',
  versao: 0,
})
const UCS = [
  uc(1, '6***1738', 'Sede administrativa'),
  uc(2, '6***1920', 'Escritório da fazenda'),
  uc(3, '6***2390', 'Poço artesiano'),
]
const contrato = (id: number, documento: string, criadoEm: string) => ({
  id,
  numero: `CT-2026-000${id}`,
  tipo: 'ADITIVO',
  documento,
  associadoId: 7,
  associadoNome: 'Agropecuária Aurora',
  associadoTipo: 'PJ',
  situacao: 'ASSINADO',
  assinaturas: 2,
  signatarios: 2,
  criadoEm,
  concluidoEm: '2026-05-01T12:00:00Z',
  versao: 1,
})
const CONTRATOS = {
  itens: [
    contrato(1, 'Termo de Adesão', '2026-03-12T12:00:00Z'),
    contrato(2, 'Aditivo de UC — Ordenha', '2026-03-22T12:00:00Z'),
    contrato(3, 'Aditivo de UC', '2026-04-02T12:00:00Z'),
  ],
  pagina: 0,
  tamanho: 100,
  totalItens: 3,
  totalPaginas: 1,
  contagens: { todos: 3, assinados: 3, aguardando: 0, recusados: 0 },
}
const vazia = () =>
  jsonResponse({ itens: [], pagina: 0, tamanho: 50, totalItens: 0, totalPaginas: 0 })

function api(extra: Rotas = {}) {
  return apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': sessao,
    'GET /api/v1/associados/7': () => jsonResponse(aurora()),
    'GET /api/v1/associados/7/ucs': () => jsonResponse(UCS),
    'GET /api/v1/associados/7/historico': vazia,
    'GET /api/v1/associados/7/notas': vazia,
    'GET /api/v1/associados/7/documentos': () => jsonResponse([]),
    'GET /api/v1/equipe': () => jsonResponse(EQUIPE),
    'GET /api/v1/contratos': () => jsonResponse(CONTRATOS),
    'GET /api/v1/associados/tags': () => jsonResponse([{ id: 5, nome: 'Agronegócio' }]),
    'GET /api/v1/associados/campos-personalizados': () =>
      jsonResponse([
        {
          id: 8,
          nome: 'Segmento',
          tipo: 'TEXTO_CURTO',
          obrigatorio: false,
          ativo: true,
          ordem: 1,
          versao: 0,
        },
      ]),
    ...extra,
  })
}

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
  reiniciarComplementosAssociado()
  reiniciarLinhaDoTempo()
  vi.restoreAllMocks()
})

describe('página do associado — pranchas AD e OV-D', () => {
  it('mostra situações, abas com contagens e as caixas da visão geral (AD-01)', async () => {
    const { fetchFn } = api()
    await montarApp(fetchFn, '/associados/7')

    expect(
      await screen.findByText(/Nº cliente 282334417 · Criado em 12\/03\/2026/),
    ).toBeInTheDocument()
    const situacoes = screen.getByRole('list', { name: 'Situações do associado' })
    expect(within(situacoes).getByText('Ativo')).toBeInTheDocument()
    expect(within(situacoes).getByText('Assinatura parcial')).toBeInTheDocument()
    expect(within(situacoes).getByText('2 documentos')).toBeInTheDocument()
    expect(await screen.findByRole('tab', { name: 'Contratos (3)' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Pendências (2)' })).toBeInTheDocument()
    expect(
      await screen.findByRole('tab', { name: 'Unidades consumidoras (3)' }),
    ).toBeInTheDocument()

    const geradoras = screen.getByRole('region', { name: 'Geradoras' })
    expect(within(geradoras).getByText('Serra Solar')).toBeInTheDocument()
    const ucs = screen.getByRole('region', { name: 'Unidades consumidoras' })
    expect(await within(ucs).findByText('Sede administrativa')).toBeInTheDocument()
    expect(within(ucs).getAllByText('Faturando')).toHaveLength(2)

    // O cadastro complementar vem da API.
    const resumo = screen.getByRole('region', { name: 'Dados do associado' })
    expect(within(resumo).getByText('Prospecção comercial')).toBeInTheDocument()
    expect(within(resumo).getByText('Agronegócio')).toBeInTheDocument()
    expect(within(resumo).getByText('Segmento: Agronegócio — grãos')).toBeInTheDocument()
    expect(
      within(resumo).getByText('Rodovia MS-080, km 12 · Zona Rural · Campo Grande/MS'),
    ).toBeInTheDocument()
    expect(
      within(resumo).getByText('Relatório por e-mail · Portal do associado ativo'),
    ).toBeInTheDocument()
    expect(screen.getByText('Pedro Costa', { selector: '.vendedor strong' })).toBeInTheDocument()
  })

  it('vincula um negócio pela janela e confirma com o toast de OV-D12', async () => {
    const { fetchFn } = api()
    await montarApp(fetchFn, '/associados/7')
    await screen.findByRole('region', { name: 'Negócios' })

    await fireEvent.click(screen.getByRole('button', { name: 'Vincular negócio' }))
    const janela = await screen.findByRole('dialog', { name: 'Vincular negócio' })
    await fireEvent.click(within(janela).getByLabelText(/Renovação 2027/))
    await fireEvent.click(within(janela).getByRole('button', { name: 'Vincular' }))

    expect(await screen.findByText('Registrado com sucesso')).toBeInTheDocument()
    const negocios = screen.getByRole('region', { name: 'Negócios' })
    expect(within(negocios).getByText('Renovação 2027')).toBeInTheDocument()
    expect(within(negocios).getByText('(2)')).toBeInTheDocument()
  })

  it('aba de UCs junta a API ao complemento e filtra pelo status (AD-02, OV-D13)', async () => {
    const { fetchFn } = api()
    await montarApp(fetchFn, '/associados/7?aba=ucs')

    const tabela = await screen.findByRole('table')
    expect(
      await within(tabela).findByText('Escritório da fazenda', { exact: false }),
    ).toBeInTheDocument()
    expect(within(tabela).getByText('Em contratação')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 3 de 3 UCs · 16 colunas')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Em contratação' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Aplicar filtros' }))
    expect(await screen.findByText('Mostrando 1 de 3 UCs · 16 colunas')).toBeInTheDocument()
    expect(screen.getByText('Status: Em contratação')).toBeInTheDocument()
  })

  it('anexa, lista e remove arquivos pela API de documentos (AD-01)', async () => {
    const documentos: Record<string, unknown>[] = [
      {
        id: 31,
        tipo: 'IDENTIFICACAO',
        tipoRotulo: 'Documento de identificação com foto',
        descricao: 'do representante',
        nomeArquivo: 'cnh.pdf',
        formato: 'PDF',
        tamanho: 296960,
        enviadoEm: '2026-10-18T12:00:00Z',
        enviadoPor: autor,
        versao: 0,
      },
    ]
    let enviado: FormData | null = null
    const { fetchFn, chamadas } = api({
      'GET /api/v1/associados/7/documentos': () => jsonResponse(documentos),
      'POST /api/v1/associados/7/documentos': (init) => {
        enviado = init?.body as FormData
        const novo = {
          id: 32,
          tipo: 'OUTRO',
          tipoRotulo: 'Outro',
          nomeArquivo: 'conta-energisa.pdf',
          formato: 'PDF',
          tamanho: 2048,
          enviadoEm: '2026-10-19T12:00:00Z',
          enviadoPor: autor,
          versao: 0,
        }
        documentos.push(novo)
        return jsonResponse(novo, 201)
      },
      'POST /api/v1/associados/7/documentos/32/remocao': () => {
        documentos.pop()
        return new Response(null, { status: 204 })
      },
    })
    await montarApp(fetchFn, '/associados/7')
    const arquivos = await screen.findByRole('region', { name: 'Arquivos' })

    await fireEvent.click(within(arquivos).getByRole('tab', { name: 'Documentos' }))
    expect(
      await within(arquivos).findByText('Documento de identificação com foto'),
    ).toBeInTheDocument()

    await fireEvent.click(within(arquivos).getByRole('tab', { name: 'Anexos' }))
    const entrada = arquivos.querySelector<HTMLInputElement>('input[type=file]')!
    await fireEvent.change(entrada, {
      target: {
        files: [new File(['%PDF-1.4'], 'conta-energisa.pdf', { type: 'application/pdf' })],
      },
    })
    expect(await screen.findByText('conta-energisa.pdf anexado ao cadastro.')).toBeInTheDocument()
    expect(enviado!.get('tipo')).toBe('OUTRO')
    expect(await within(arquivos).findByText('conta-energisa.pdf')).toBeInTheDocument()

    await fireEvent.click(within(arquivos).getByRole('button', { name: /Remover/ }))
    expect(await screen.findByText('conta-energisa.pdf removido do cadastro.')).toBeInTheDocument()
    expect(chamadas).toContain('POST /api/v1/associados/7/documentos/32/remocao')
  })

  it('aba Contratos lista os contratos do associado no módulo Contratos (AD-03)', async () => {
    const { fetchFn } = api()
    await montarApp(fetchFn, '/associados/7?aba=contratos')

    const cartao = await screen.findByRole('region', { name: 'Contratos do associado' })
    expect(await within(cartao).findByText('3 documentos')).toBeInTheDocument()
    expect(
      within(cartao).getByRole('link', { name: 'Aditivo de UC — Ordenha' }),
    ).toBeInTheDocument()
    expect(within(cartao).getByText('22/03/2026')).toBeInTheDocument()
  })

  it('adiciona nota com menção pela API e mostra na linha do tempo (AD-11)', async () => {
    const texto = '@Ana Lima, revisar o endereço da sede.'
    const notas: unknown[] = []
    let corpo: Record<string, unknown> = {}
    const { fetchFn } = api({
      ...csrf(),
      'GET /api/v1/associados/7/notas': () =>
        jsonResponse({
          itens: notas,
          pagina: 0,
          tamanho: 50,
          totalItens: notas.length,
          totalPaginas: 1,
        }),
      'POST /api/v1/associados/7/notas': (init) => {
        corpo = JSON.parse(String(init?.body))
        const nota = {
          id: 11,
          texto,
          autor,
          criadoEm: '2026-10-19T11:50:00Z',
          mencoes: [{ id: 2, nome: 'Ana Lima' }],
        }
        notas.push(nota)
        return jsonResponse(nota, 201)
      },
    })
    await montarApp(fetchFn, '/associados/7?aba=historico')

    const campo = await screen.findByLabelText(/Adicione uma nota/)
    await fireEvent.update(campo, texto)
    await waitFor(() =>
      expect(screen.getByRole('button', { name: 'Adicionar nota' })).toBeEnabled(),
    )
    await fireEvent.click(screen.getByRole('button', { name: 'Adicionar nota' }))

    expect(await screen.findByText('Nota adicionada')).toBeInTheDocument()
    expect(
      screen.getByText('A nota foi registrada no Histórico e @Ana Lima foi mencionado.'),
    ).toBeInTheDocument()
    expect(corpo).toEqual({ texto, mencoes: [2] })
    expect(await screen.findByText(texto)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Notas' }))
    expect(screen.getAllByText('Pedro Costa adicionou uma nota')).toHaveLength(1)
  })
})

describe('editar cadastro — ED-01', () => {
  it('salva o nome e sincroniza o contato principal e o do financeiro', async () => {
    const corpos: Record<string, unknown> = {}
    const registrar = (chave: string) => (init?: RequestInit) => {
      corpos[chave] = JSON.parse(String(init?.body))
      return jsonResponse({ id: 9, nome: 'Financeiro', email: 'fin@aurora.com.br', versao: 0 })
    }
    const { fetchFn, chamadas } = api({
      'PUT /api/v1/associados/7': (init) => {
        corpos.associado = JSON.parse(String(init?.body))
        return jsonResponse(aurora({ nome: 'Aurora Agro', versao: 1 }))
      },
      'PUT /api/v1/associados/7/contatos/3': registrar('principal'),
      'POST /api/v1/associados/7/contatos': registrar('financeiro'),
    })
    const { router } = await montarApp(fetchFn, '/associados/7/editar')

    const nome = await screen.findByLabelText(/Razão social/)
    await waitFor(() => expect(nome).toHaveValue('Agropecuária Aurora'))
    expect(screen.getByLabelText('Representante legal')).toHaveValue('Ricardo Alves')
    await fireEvent.update(nome, 'Aurora Agro')
    await fireEvent.update(screen.getByLabelText('E-mail'), 'ricardo@aurora.com.br')
    await fireEvent.update(screen.getByLabelText('E-mail do financeiro'), 'fin@aurora.com.br')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))

    await waitFor(() => expect(router.currentRoute.value.name).toBe('associado'))
    expect(chamadas).toContain('PUT /api/v1/associados/7')
    // O PUT substitui tudo: o formulário manda o complemento e as atribuições que já existiam.
    expect(corpos.associado).toMatchObject({
      versao: 0,
      nome: 'Aurora Agro',
      numeroCliente: '282334417',
      origem: 'PROSPECCAO_COMERCIAL',
      concessionaria: 'ENERGISA_MS',
      endereco: { logradouro: 'Rodovia MS-080, km 12', cidade: 'Campo Grande', uf: 'MS' },
      comunicacao: { relatorioEmail: true, relatorioWhatsapp: false, acessoPortal: true },
      vendedorId: 1,
      responsaveisIds: [1],
      compartilhadoComIds: [2],
      tagIds: [5],
      camposPersonalizados: [{ campoId: 8, valor: 'Agronegócio — grãos' }],
    })
    expect(corpos.principal).toMatchObject({
      nome: 'Ricardo Alves',
      email: 'ricardo@aurora.com.br',
      telefone: '67999994410',
      versao: 0,
    })
    expect(corpos.financeiro).toEqual({ nome: 'Financeiro', email: 'fin@aurora.com.br' })
    expect(await screen.findByText('Cadastro atualizado')).toBeInTheDocument()
  })

  it('aponta o e-mail inválido antes de enviar (NA-03)', async () => {
    const { fetchFn, chamadas } = api()
    await montarApp(fetchFn, '/associados/7/editar')
    const email = await screen.findByLabelText('E-mail')
    await fireEvent.update(email, 'ricardo@')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))

    expect(await screen.findByText('Corrija 1 campo para salvar o cadastro.')).toBeInTheDocument()
    expect(email).toHaveAccessibleDescription('Formato de e-mail inválido.')
    expect(chamadas.some((c) => c.startsWith('PUT'))).toBe(false)
  })
})
