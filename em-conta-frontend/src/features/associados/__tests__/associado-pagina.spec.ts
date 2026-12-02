import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual, type Rotas } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarCadastroDemo } from '../cadastro/cadastro-demo.mock'
import { reiniciarContratosDemo } from '../contratos/contratos.mock'
import { reiniciarComplementosAssociado } from '../detalhe/associado-demo.mock'
import { reiniciarLinhaDoTempo } from '../detalhe/linha-do-tempo.mock'

const PERMISSOES = [
  'associados:consultar',
  'associados:cadastrar',
  'associados:editar',
  'associados:consultar-historico',
  'ucs:consultar',
  'ucs:cadastrar',
  'ucs:editar',
]
const sessao = () => jsonResponse(usuarioAtual('adm@x.br', PERMISSOES))
const autor = { id: 1, nome: 'Pedro Costa' }

// O associado das pranchas: com o nome dele, a página traz os dados de demonstração.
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
const vazia = () =>
  jsonResponse({ itens: [], pagina: 0, tamanho: 50, totalItens: 0, totalPaginas: 0 })

function api(extra: Rotas = {}) {
  return apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': sessao,
    'GET /api/v1/associados/7': () => jsonResponse(aurora()),
    'GET /api/v1/associados/7/ucs': () => jsonResponse(UCS),
    'GET /api/v1/associados/7/historico': vazia,
    ...extra,
  })
}

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
  reiniciarComplementosAssociado()
  reiniciarLinhaDoTempo()
  reiniciarContratosDemo()
  reiniciarCadastroDemo()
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
    expect(screen.getByRole('tab', { name: 'Contratos (3)' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Pendências (2)' })).toBeInTheDocument()
    expect(
      await screen.findByRole('tab', { name: 'Unidades consumidoras (3)' }),
    ).toBeInTheDocument()

    const geradoras = screen.getByRole('region', { name: 'Geradoras' })
    expect(within(geradoras).getByText('Serra Solar')).toBeInTheDocument()
    const ucs = screen.getByRole('region', { name: 'Unidades consumidoras' })
    expect(await within(ucs).findByText('Sede administrativa')).toBeInTheDocument()
    expect(within(ucs).getAllByText('Faturando')).toHaveLength(2)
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

  it('aba Contratos lista os contratos do associado no módulo Contratos (AD-03)', async () => {
    const { fetchFn } = api()
    await montarApp(fetchFn, '/associados/7?aba=contratos')

    const cartao = await screen.findByRole('region', { name: 'Contratos do associado' })
    expect(within(cartao).getByText('3 documentos')).toBeInTheDocument()
    expect(
      within(cartao).getByRole('link', { name: 'Aditivo de UC — Ordenha' }),
    ).toBeInTheDocument()
    expect(within(cartao).getByText('22/03/2026')).toBeInTheDocument()
  })

  it('adiciona nota com menção no histórico e avisa a pessoa mencionada (AD-11)', async () => {
    const { fetchFn } = api()
    await montarApp(fetchFn, '/associados/7?aba=historico')

    const campo = await screen.findByLabelText(/Adicione uma nota/)
    await fireEvent.update(campo, '@Pedro Costa, revisar o endereço da sede.')
    await fireEvent.click(screen.getByRole('button', { name: 'Adicionar nota' }))

    expect(await screen.findByText('Nota adicionada')).toBeInTheDocument()
    expect(
      screen.getByText('A nota foi registrada no Histórico e @Pedro Costa foi notificado.'),
    ).toBeInTheDocument()
    expect(screen.getByText('@Pedro Costa, revisar o endereço da sede.')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Notas' }))
    expect(screen.getAllByText('João Lucas adicionou uma nota')).toHaveLength(2)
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
      'PUT /api/v1/associados/7': () => jsonResponse(aurora({ nome: 'Aurora Agro', versao: 1 })),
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
