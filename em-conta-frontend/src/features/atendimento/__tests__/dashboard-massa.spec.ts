import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const tempos = { esperaMedia: 225, primeiraRespostaMedia: 80, respostaMedia: 95, duracaoMedia: 690 }
const aoVivo = {
  calculadoEm: '2026-12-05T15:00:00Z',
  emEspera: 2,
  emAndamento: 1,
  esperaMedia: 260,
  esperaMaxima: 760,
  hoje: tempos,
  esperaPorSetor: [
    { id: 1, nome: 'Comercial', quantidade: 1 },
    { nome: null, quantidade: 1 },
  ],
  andamentoPorSetor: [{ id: 2, nome: 'Financeiro', quantidade: 1 }],
  abertosPorEtiqueta: [{ id: 5, nome: 'Segunda via', quantidade: 2 }],
  abertosHojePorHora: Array.from({ length: 24 }, (_, h) => (h === 9 ? 3 : 0)),
  equipe: [
    {
      id: 7,
      nome: 'Paula Martins',
      presenca: 'DISPONIVEL',
      emAndamento: 1,
      maisAntigoDesde: '2026-12-05T14:52:00Z',
    },
    { id: 8, nome: 'Julia Santos', presenca: 'AUSENTE', emAndamento: 0 },
  ],
  maiorEspera: [
    { atendimentoId: 31, contato: 'Fernando Almeida', setor: 'Comercial', esperaSegundos: 760 },
  ],
  fuso: 'America/Campo_Grande',
}
const periodo = (finalizados: number) => ({
  de: '2026-12-01',
  ate: '2026-12-05',
  finalizados,
  tempos,
  finalizadosPorHoraDeAbertura: Array.from({ length: 24 }, (_, h) => (h === 10 ? finalizados : 0)),
  porSetor: [{ id: 1, nome: 'Comercial', quantidade: finalizados }],
  porEtiqueta: [],
  desempenho: [{ atendenteId: 7, nome: 'Paula Martins', finalizados, tempos }],
  fuso: 'America/Campo_Grande',
})

const api = (permissoes = ['atendimento:consultar', 'atendimento:consultar-indicadores']) =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/atendimento/setores': () =>
      jsonResponse({
        itens: [
          { id: 1, nome: 'Comercial', ativo: true, versao: 0 },
          { id: 2, nome: 'Financeiro', ativo: true, versao: 0 },
        ],
      }),
    'GET /api/v1/atendimento/indicadores/ao-vivo': () => jsonResponse(aoVivo),
    'GET /api/v1/atendimento/indicadores/periodo': (_init, url) =>
      jsonResponse(periodo(url?.includes('setorId=1') ? 4 : 9)),
    'GET /api/v1/comercial/resultado': () =>
      jsonResponse({
        competencia: '2026-12',
        contratos: 12,
        recebido: 2465,
        meta: 5000,
        rankingValor: [{ pessoa: { id: 7, nome: 'Paula Martins' }, valor: 2465 }],
        rankingQuantidade: [{ pessoa: { id: 7, nome: 'Paula Martins' }, valor: 12 }],
        comissoes: [
          {
            vendedor: { id: 7, nome: 'Paula Martins' },
            associados: 3,
            recebido: 2465,
            comissao: 246.5,
          },
        ],
        percentualComissao: 10,
        indicadores: [],
        calculadoEm: '2026-12-05T15:00:00Z',
      }),
  })

describe('Dashboard de atendimento (DA-01..DA-04)', () => {
  it('visão geral mostra os indicadores da API, inclusive o resultado comercial (DA-01)', async () => {
    const { router } = await montarApp(api().fetchFn, '/atendimento/dashboard')

    expect(await screen.findByRole('heading', { name: 'Atendimento ao vivo' })).toBeTruthy()
    expect(await screen.findByText('04min 20s')).toBeTruthy() // espera média na fila
    expect(screen.getByText('01min 20s')).toBeTruthy() // 1ª resposta média de hoje
    expect(screen.getByText('11min 30s')).toBeTruthy() // duração média de hoje
    expect(screen.getByText('Sem setor')).toBeTruthy()
    expect(screen.queryAllByText('Dados ilustrativos')).toHaveLength(0)
    expect(await screen.findByText('49,3% atingido')).toBeTruthy()
    expect(screen.getAllByText('Recebido na 1ª cobrança').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByRole('link', { name: 'Comercial' }))
    await waitFor(() => expect(router.currentRoute.value.query.aba).toBe('comercial'))
    const tabela = await screen.findByRole('table')
    const total = within(tabela).getByRole('rowheader', { name: 'TOTAL' }).closest('tr')!
    expect(total.textContent).toMatch(/R\$\s246,50/)
    expect(total.textContent).toMatch(/R\$\s2\.465,00/)
  })

  it('resultado comercial filtra por origem e investidor na API', async () => {
    const falsa = api()
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/instituicoes/opcoes': () => jsonResponse([{ id: 3, nome: 'SEMAPA' }]),
    })
    const juntas: typeof fetch = (entrada, init) => {
      const url = String(entrada)
      return url.includes('/instituicoes/opcoes')
        ? fetchFn(entrada, init)
        : falsa.fetchFn(entrada, init)
    }
    await montarApp(juntas, '/atendimento/dashboard')

    const origem = await screen.findByLabelText('Origem do resultado comercial')
    await fireEvent.update(origem, 'GDASH')
    const investidor = screen.getByLabelText('Investidor do resultado comercial')
    await waitFor(() => expect(within(investidor).getByText('SEMAPA')).toBeTruthy())
    await fireEvent.update(investidor, '3')

    await waitFor(() =>
      expect(
        falsa.chamadas.some(
          (c) =>
            c.includes('/comercial/resultado') &&
            c.includes('origem=GDASH') &&
            c.includes('instituicaoId=3'),
        ),
      ).toBe(true),
    )
    expect(chamadas.length).toBeGreaterThan(0)
  })

  it('ao vivo mostra a equipe, a maior espera e filtra a busca (DA-02)', async () => {
    await montarApp(api().fetchFn, '/atendimento/dashboard?aba=ao-vivo')

    expect(await screen.findByText('Tempo real')).toBeTruthy()
    expect(await screen.findByText('Fernando Almeida')).toBeTruthy()
    expect(screen.getByText('Máxima: 12min 40s')).toBeTruthy()
    expect(screen.getByText('08min 00s')).toBeTruthy() // atendimento mais antigo da Paula
    await fireEvent.update(screen.getAllByPlaceholderText('Buscar atendente')[0]!, 'julia')
    expect(screen.getByText('Julia Santos')).toBeTruthy()
    expect(screen.queryByText('Paula Martins')).toBeNull()

    await fireEvent.click(screen.getAllByRole('button', { name: 'Em andamento' })[0]!)
    const fila = screen.getAllByRole('region', { name: 'Volume por fila' })[0]!
    expect(within(fila).getByText('Financeiro')).toBeTruthy()
  })

  it('dados históricos consultam o período e o setor na API (DA-03)', async () => {
    const { fetchFn, chamadas } = api()
    await montarApp(fetchFn, '/atendimento/dashboard?aba=historico')
    const linha = () => screen.getByRole('row', { name: /Paula Martins/ })
    await waitFor(() => expect(linha().textContent).toContain('9'))
    expect(screen.getByText('cliente → próxima resposta')).toBeTruthy()

    await fireEvent.update(screen.getByLabelText('Setor'), '1')
    await waitFor(() => expect(linha().textContent).toMatch(/Paula Martins\s*4/))
    expect(
      chamadas.some((c) => c.includes('/indicadores/periodo?') && c.includes('setorId=1')),
    ).toBe(true)
  })

  it('sem a permissão de indicadores o dashboard não abre', async () => {
    const { router } = await montarApp(
      api(['atendimento:consultar']).fetchFn,
      '/atendimento/dashboard',
    )
    await waitFor(() => expect(router.currentRoute.value.name).not.toBe('atendimento-dashboard'))
  })

  it('exportar mostra a exportação pronta com o nome do arquivo (997:72463)', async () => {
    await montarApp(api().fetchFn, '/atendimento/dashboard')
    await screen.findByText('04min 20s')

    await fireEvent.click(await screen.findByRole('button', { name: 'Exportar' }))
    const janela = await screen.findByRole('dialog', {
      name: 'Exportar dados de atendimento gerais',
    })
    expect(within(janela).getByLabelText(/Resultados dos filtros atuais/)).toBeDisabled()
    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    expect(
      await screen.findByText(/dados-atendimentos-gerais-.*\.pdf” gerado com 3 registros/),
    ).toBeTruthy()
  })
})

describe('Mensagens em massa (MM-01, MM-02)', () => {
  it('ajusta destinatários, edita a mensagem e registra o envio no histórico', async () => {
    await montarApp(api().fetchFn, '/atendimento/mensagens-em-massa')

    expect(await screen.findByText('24 contatos selecionados')).toBeTruthy()

    await fireEvent.click(screen.getByRole('button', { name: /Ver destinatários/ }))
    const selecionar = await screen.findByRole('dialog', { name: 'Selecionar Destinatários' })
    await fireEvent.click(within(selecionar).getByRole('button', { name: 'Remover Ana Souza' }))
    await fireEvent.click(within(selecionar).getByRole('button', { name: /Salvar destinatários/ }))
    expect(await screen.findByText('23 contatos selecionados')).toBeTruthy()

    await fireEvent.click(screen.getByRole('button', { name: /Editar/ }))
    const enviar = screen.getByRole('button', { name: /Enviar para 23 contatos/ })
    expect(enviar).toBeDisabled()
    await fireEvent.update(screen.getByLabelText('Conteúdo'), 'Aviso de manutenção amanhã.')
    await fireEvent.click(screen.getByRole('button', { name: /Salvar$/ }))
    expect(enviar).toBeEnabled()

    await fireEvent.click(enviar)
    expect(await screen.findByText('Mensagem em massa enviada')).toBeTruthy()

    await fireEvent.click(screen.getByRole('button', { name: /Histórico de envios/ }))
    const historico = await screen.findByRole('dialog', { name: 'Histórico de Envios' })
    expect(await within(historico).findByText('Aviso de manutenção amanhã.')).toBeTruthy()
    await fireEvent.click(within(historico).getByRole('button', { name: '23 contatos' }))
    expect(await screen.findByRole('dialog', { name: 'Visualizar Destinatários' })).toBeTruthy()
  })
})
