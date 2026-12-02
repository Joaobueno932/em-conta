import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarHistoricoDemo } from '../historico/historico.mock'
import { reiniciarPendenciasDemo } from '../pendencias/pendencias.mock'
import { obterRevisao, reiniciarRevisoesDemo, salvarCorrecao } from '../pendencias/revisao.mock'

// O histórico geral ainda não tem endpoint: a tela lê historico.mock.ts e só a sessão vem da API.
const api = () =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(usuarioAtual('adm@x.br', ['associados:consultar'])),
  })

beforeEach(() => {
  reiniciarHistoricoDemo()
  reiniciarPendenciasDemo()
  reiniciarRevisoesDemo()
})
afterEach(() => window.history.replaceState({}, '', '/'))

function dialogoAberto(): HTMLElement {
  const janela = document.querySelector<HTMLElement>('dialog[open]')
  if (!janela) throw new Error('Nenhuma janela aberta.')
  return janela
}

describe('Histórico de alterações', () => {
  it('lista os registros do período, mais recentes primeiro, e filtra pela categoria', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/historico')

    expect(await screen.findByText('Mostrando 1–9 de 146 registros')).toBeInTheDocument()
    const primeira = screen.getAllByRole('row')[1]!
    expect(within(primeira).getByText('19/10/2026 08:42')).toBeInTheDocument()
    expect(within(primeira).getByText('Telefone atualizado')).toBeInTheDocument()
    expect(within(primeira).getByText('Manual')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('link', { name: 'Contatos' }))
    await waitFor(() => expect(router.currentRoute.value.query.categoria).toBe('contatos'))
    expect(await screen.findByText('Mostrando 1–5 de 5 registros')).toBeInTheDocument()
    expect(screen.getByText('Hospital Vida')).toBeInTheDocument()
    expect(screen.queryByText('Endereço atualizado')).not.toBeInTheDocument()
  })

  it('combina busca, categoria e o filtro de origem escolhido no popover', async () => {
    const { router } = await montarApp(
      api().fetchFn,
      '/associados/historico?busca=Jo%C3%A3o%20Pedro&categoria=cadastro',
    )
    expect(await screen.findByText('Mostrando 1–1 de 1 registro')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros do histórico' })
    await fireEvent.click(within(popover).getByRole('button', { name: 'Importação' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() => expect(router.currentRoute.value.query.origem).toBe('importacao'))
    expect(await screen.findByText('Origem: Importação')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Filtros (1 aplicados)' })).toBeInTheDocument()
    expect(screen.getByText('Cadastro criado')).toBeInTheDocument()
  })

  it('o período "Hoje" deixa só as alterações do dia', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/historico')
    await screen.findByText('Mostrando 1–9 de 146 registros')

    await fireEvent.click(
      screen.getByRole('button', { name: /Período: 01\/10\/2026 – 19\/10\/2026/ }),
    )
    await fireEvent.click(screen.getByRole('radio', { name: 'Hoje' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Aplicar período' }))

    await waitFor(() => expect(router.currentRoute.value.query.de).toBe('2026-10-19'))
    expect(await screen.findByText('Mostrando 1–3 de 3 registros')).toBeInTheDocument()
  })

  it('busca sem resultados e erro ao carregar têm os próprios estados', async () => {
    await montarApp(api().fetchFn, '/associados/historico?busca=Teixeira%20Lopes')
    expect(await screen.findByText('Nenhum registro encontrado')).toBeInTheDocument()
    expect(
      screen.getByText('Não há alterações para “Teixeira Lopes” no período selecionado.'),
    ).toBeInTheDocument()

    window.history.replaceState({}, '', '/?simular=erro')
    await montarApp(api().fetchFn, '/associados/historico')
    expect(await screen.findByText('Não foi possível carregar o histórico')).toBeInTheDocument()
  })

  it('o painel de detalhes mostra antes e depois, sem e com alteração', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/historico')
    const linha = (await screen.findByText('Endereço atualizado')).closest('tr')!
    await fireEvent.click(within(linha).getByRole('button', { name: /Ver detalhes/ }))

    await waitFor(() => expect(router.currentRoute.value.query.detalhe).toBe('2'))
    const painel = await waitFor(() => dialogoAberto())
    expect(within(painel).getByText('EVT-20261019-0835-1186')).toBeInTheDocument()
    expect(within(painel).getByText('Rua das Acácias Amarelas')).toBeInTheDocument()
    expect(within(painel).getAllByText('Alterado')).toHaveLength(2)
    expect(
      within(painel).getByText(/O CEP continua ausente; a pendência “Endereço incompleto”/),
    ).toBeInTheDocument()

    // O "Fechar" do rodapé; o do cabeçalho é o ícone com o mesmo nome acessível.
    await fireEvent.click(within(painel).getAllByRole('button', { name: 'Fechar' })[1]!)
    await waitFor(() => expect(router.currentRoute.value.query.detalhe).toBeUndefined())
  })

  it('a correção de uma pendência aparece no topo, destacada, e liga a resolução à alteração', async () => {
    await obterRevisao(4)
    await salvarCorrecao(4, '(67) 99876-1820', 'João Lucas')
    const { router } = await montarApp(api().fetchFn, '/associados/historico?pendencia=4')

    expect(await screen.findByText('Mostrando 1–9 de 148 registros')).toBeInTheDocument()
    const [, resolucao, alteracao] = screen.getAllByRole('row')
    expect(resolucao).toHaveClass('destacada')
    expect(within(resolucao!).getByText('Pendência resolvida')).toBeInTheDocument()
    expect(
      within(resolucao!).getByText('Telefone não informado · por correção'),
    ).toBeInTheDocument()
    expect(alteracao).toHaveClass('destacada')
    expect(within(alteracao!).getByText('Telefone atualizado')).toBeInTheDocument()

    await fireEvent.click(within(resolucao!).getByRole('button', { name: /Ver detalhes/ }))
    const painel = await waitFor(() => dialogoAberto())
    expect(within(painel).getByText(/^EVT-20261019-\d{4}-1190$/)).toBeInTheDocument()
    expect(within(painel).getAllByText('(67) 9****-1820')).toHaveLength(1)

    await fireEvent.click(within(painel).getByRole('button', { name: 'Ver evento' }))
    // A alteração é gravada antes da resolução: ids 147 e 148, depois dos 146 do período.
    await waitFor(() => expect(router.currentRoute.value.query.detalhe).toBe('147'))
    expect(
      await screen.findByText('Correção da pendência “Telefone não informado”.'),
    ).toBeInTheDocument()
  })

  it('exporta os resultados atuais com o total do período', async () => {
    await montarApp(api().fetchFn, '/associados/historico')
    await screen.findByText('Mostrando 1–9 de 146 registros')

    await fireEvent.click(screen.getByRole('button', { name: 'Exportar' }))
    const janela = await waitFor(() => dialogoAberto())
    expect(
      await within(janela).findByText(
        '146 registros no período 01/10–19/10/2026 — todas as páginas',
      ),
    ).toBeInTheDocument()

    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    expect(
      await screen.findByText(
        '“historico-alteracoes-19-10-2026.xlsx” gerado com 146 registros. Download demonstrativo.',
      ),
    ).toBeInTheDocument()
  })
})
