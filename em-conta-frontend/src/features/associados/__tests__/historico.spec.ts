import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, montarApp, problema, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

// O histórico geral lê GET /api/v1/historico; o "hoje" fica fixo em 19/10/2026 (só o Date é falso).
const HOJE = new Date(2026, 9, 19, 12, 0)
const autor = { id: 1, nome: 'Pedro Costa' }
const local = (dia: number, hora: number, minuto: number) =>
  new Date(2026, 9, dia, hora, minuto).toISOString()

const telefone = {
  id: 12,
  evento: 'EVT-000012',
  ocorridoEm: local(19, 8, 42),
  associado: { id: 7, nome: 'João Pedro Almeida', tipo: 'PF' },
  acao: 'CONTATO_ALTERADO',
  categoria: 'CONTATOS',
  contatoId: 3,
  referencia: 'João Pedro',
  autor,
  alteracoes: [{ campo: 'telefone', antes: '(67) 9****-1820', depois: '(67) 9****-0000' }],
}
const endereco = {
  id: 11,
  evento: 'EVT-000011',
  ocorridoEm: local(18, 10, 5),
  associado: { id: 8, nome: 'Agropecuária Aurora', tipo: 'PJ' },
  acao: 'ASSOCIADO_ALTERADO',
  categoria: 'CADASTRO',
  autor,
  alteracoes: [{ campo: 'endereco', antes: null, depois: null }],
}
const cadastro = {
  id: 10,
  evento: 'EVT-000010',
  ocorridoEm: local(17, 9, 0),
  associado: { id: 8, nome: 'Agropecuária Aurora', tipo: 'PJ' },
  acao: 'ASSOCIADO_CADASTRADO',
  categoria: 'CADASTRO',
  autor,
  alteracoes: [
    { campo: 'tipo', antes: null, depois: 'PJ' },
    { campo: 'nome', antes: null, depois: 'Agropecuária Aurora' },
  ],
}
const TODOS = [telefone, endereco, cadastro]

function pagina(itens: unknown[]) {
  return jsonResponse({
    itens,
    pagina: 0,
    tamanho: 9,
    totalItens: itens.length,
    totalPaginas: itens.length ? 1 : 0,
  })
}

function api(responder: (params: URLSearchParams) => Response = () => pagina(TODOS)) {
  const consultas: URLSearchParams[] = []
  const resultado = apiFalsa({
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(usuarioAtual('adm@x.br', ['associados:consultar-historico'])),
    'GET /api/v1/historico': (_init, url) => {
      const params = new URL(url ?? '', 'http://x').searchParams
      consultas.push(params)
      return responder(params)
    },
    'GET /api/v1/historico/11': () => jsonResponse(endereco),
    'GET /api/v1/historico/10': () => jsonResponse(cadastro),
  })
  return { ...resultado, consultas }
}

const ultima = (consultas: URLSearchParams[]) => consultas[consultas.length - 1]!

function dialogoAberto(): HTMLElement {
  const janela = document.querySelector<HTMLElement>('dialog[open]')
  if (!janela) throw new Error('Nenhuma janela aberta.')
  return janela
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(HOJE)
})
afterEach(() => {
  vi.useRealTimers()
  window.history.replaceState({}, '', '/')
})

describe('Histórico de alterações', () => {
  it('lista os registros da API, mais recentes primeiro, e filtra pela categoria', async () => {
    const { fetchFn, consultas } = api((params) =>
      pagina(params.get('categoria') === 'CONTATOS' ? [telefone] : TODOS),
    )
    const { router } = await montarApp(fetchFn, '/associados/historico')

    expect(await screen.findByText('Mostrando 1–3 de 3 registros')).toBeInTheDocument()
    const primeira = screen.getAllByRole('row')[1]!
    expect(within(primeira).getByText('19/10/2026 08:42')).toBeInTheDocument()
    expect(within(primeira).getByText('Contato atualizado')).toBeInTheDocument()
    expect(within(primeira).getByText('João Pedro')).toBeInTheDocument()
    expect(within(primeira).getByText('Manual')).toBeInTheDocument()
    // Período padrão: os últimos 30 dias até hoje, convertidos em instantes do dia local.
    const primeiraConsulta = consultas[0]!
    expect(primeiraConsulta.get('desde')).toBe(new Date(2026, 8, 20).toISOString())
    expect(primeiraConsulta.get('ate')).toBe(new Date(2026, 9, 20).toISOString())
    expect(primeiraConsulta.get('ordem')).toBe('RECENTES')

    await fireEvent.click(screen.getByRole('link', { name: 'Contatos' }))
    await waitFor(() => expect(router.currentRoute.value.query.categoria).toBe('contatos'))
    expect(await screen.findByText('Mostrando 1–1 de 1 registro')).toBeInTheDocument()
    expect(ultima(consultas).get('categoria')).toBe('CONTATOS')
  })

  it('traduz busca, ação e ordem para a consulta e mostra vazio nas origens sem registros', async () => {
    const { fetchFn, consultas } = api()
    const { router } = await montarApp(
      fetchFn,
      '/associados/historico?busca=Aurora&acao=criacao&ordem=em',
    )
    await screen.findByText('Mostrando 1–3 de 3 registros')
    const consulta = ultima(consultas)
    expect(consulta.get('busca')).toBe('Aurora')
    expect(consulta.getAll('acao')).toEqual([
      'ASSOCIADO_CADASTRADO',
      'CONTATO_ADICIONADO',
      'UC_CADASTRADA',
      'DOCUMENTO_ENVIADO',
    ])
    expect(consulta.get('ordem')).toBe('ANTIGOS')

    const total = consultas.length
    await fireEvent.click(screen.getByRole('button', { name: /Filtros/ }))
    const popover = screen.getByRole('dialog', { name: 'Filtros do histórico' })
    await fireEvent.click(within(popover).getByRole('button', { name: 'Importação' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() => expect(router.currentRoute.value.query.origem).toBe('importacao'))
    expect(await screen.findByText('Origem: Importação')).toBeInTheDocument()
    expect(await screen.findByText('Nenhum registro encontrado')).toBeInTheDocument()
    expect(consultas).toHaveLength(total)
  })

  it('o período "Hoje" consulta só o dia local', async () => {
    const { fetchFn, consultas } = api()
    const { router } = await montarApp(fetchFn, '/associados/historico')
    await screen.findByText('Mostrando 1–3 de 3 registros')

    await fireEvent.click(
      screen.getByRole('button', { name: /Período: 20\/09\/2026 – 19\/10\/2026/ }),
    )
    await fireEvent.click(screen.getByRole('radio', { name: 'Hoje' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Aplicar período' }))

    await waitFor(() => expect(router.currentRoute.value.query.de).toBe('2026-10-19'))
    await waitFor(() =>
      expect(ultima(consultas).get('desde')).toBe(new Date(2026, 9, 19).toISOString()),
    )
  })

  it('busca sem resultados e erro ao carregar têm os próprios estados', async () => {
    await montarApp(api(() => pagina([])).fetchFn, '/associados/historico?busca=Teixeira%20Lopes')
    expect(await screen.findByText('Nenhum registro encontrado')).toBeInTheDocument()
    expect(
      screen.getByText('Não há alterações para “Teixeira Lopes” no período selecionado.'),
    ).toBeInTheDocument()

    await montarApp(
      api(() => problema(500, 'ERRO_INTERNO', 'Falha.')).fetchFn,
      '/associados/historico',
    )
    expect(await screen.findByText('Não foi possível carregar o histórico')).toBeInTheDocument()
  })

  it('o painel mostra os campos alterados, sem exibir valores pessoais, e os dados iniciais', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/historico')
    const linha = (await screen.findByText('Endereço alterado')).closest('tr')!
    await fireEvent.click(within(linha).getByRole('button', { name: /Ver detalhes/ }))

    await waitFor(() => expect(router.currentRoute.value.query.detalhe).toBe('11'))
    const painel = await waitFor(() => dialogoAberto())
    expect(await within(painel).findByText('EVT-000011')).toBeInTheDocument()
    expect(within(painel).getAllByText('não exibido')).toHaveLength(2)

    await router.push({ query: { detalhe: '10' } })
    expect(await within(dialogoAberto()).findByText('EVT-000010')).toBeInTheDocument()
    // Dados iniciais da criação: o nome cadastrado (o metadado "Associado" traz também o tipo).
    expect(within(dialogoAberto()).getByText('Agropecuária Aurora')).toBeInTheDocument()
  })

  it('exporta com os totais da API', async () => {
    const { fetchFn, consultas } = api((params) =>
      params.get('tamanho') === '1'
        ? jsonResponse({ itens: [], pagina: 0, tamanho: 1, totalItens: 57, totalPaginas: 57 })
        : pagina(TODOS),
    )
    await montarApp(fetchFn, '/associados/historico')
    await screen.findByText('Mostrando 1–3 de 3 registros')

    await fireEvent.click(screen.getByRole('button', { name: 'Exportar' }))
    const janela = await waitFor(() => dialogoAberto())
    expect(
      await within(janela).findByText('3 registros no período 20/09–19/10/2026 — todas as páginas'),
    ).toBeInTheDocument()

    // O total sem filtros vem de uma consulta de uma linha, feita ao abrir a janela.
    await waitFor(() => expect(consultas.some((p) => p.get('tamanho') === '1')).toBe(true))
    await new Promise((resolve) => setTimeout(resolve, 0))
    await fireEvent.click(within(janela).getByRole('radio', { name: /Todos os registros/ }))
    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    expect(
      await screen.findByText(
        '“historico-alteracoes-19-10-2026.xlsx” gerado com 57 registros. Download demonstrativo.',
      ),
    ).toBeInTheDocument()
  })
})
