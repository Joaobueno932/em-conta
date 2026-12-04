import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarHistoricoDemo } from '../historico/historico.mock'
import { reiniciarPendenciasDemo } from '../pendencias/pendencias.mock'
import { reiniciarRevisoesDemo } from '../pendencias/revisao.mock'

// Pendências ainda não têm endpoint: a tela lê pendencias.mock.ts; a sessão e o histórico geral
// (aberto pelo menu da linha) vêm da API.
const api = () =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(
        usuarioAtual('adm@x.br', ['associados:consultar', 'associados:consultar-historico']),
      ),
    'GET /api/v1/historico': () =>
      jsonResponse({ itens: [], pagina: 0, tamanho: 9, totalItens: 0, totalPaginas: 0 }),
  })

beforeEach(() => {
  reiniciarHistoricoDemo()
  reiniciarPendenciasDemo()
  reiniciarRevisoesDemo()
})
afterEach(() => window.history.replaceState({}, '', '/'))

describe('Pendências cadastrais', () => {
  it('mostra os indicadores e as pendências em aberto; o indicador de documentos filtra a lista', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/pendencias')

    expect(await screen.findByText('João Pedro Almeida')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–8 de 24 pendências')).toBeInTheDocument()
    expect(screen.getByText('pessoas distintas').previousElementSibling).toHaveTextContent('18')

    await fireEvent.click(screen.getByRole('link', { name: /Documentos pendentes/ }))
    await waitFor(() => expect(router.currentRoute.value.query.categoria).toBe('documentacao'))
    expect(await screen.findByText('Cooperativa Rio Verde')).toBeInTheDocument()
    expect(screen.getByText('Categoria: Documentação')).toBeInTheDocument()
    expect(screen.queryByText('Lucas Henrique Santos')).not.toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Limpar filtros' }))
    await waitFor(() => expect(router.currentRoute.value.query.categoria).toBeUndefined())
  })

  it('a aba Resolvidas mostra quem resolveu e quando', async () => {
    await montarApp(api().fetchFn, '/associados/pendencias?aba=resolvidas')

    const linha = (await screen.findByText('Juliana Martins Rocha')).closest('tr')!
    expect(within(linha).getByText('14/10/2026')).toBeInTheDocument()
    expect(within(linha).getByText('Pedro Costa')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–8 de 31 pendências resolvidas')).toBeInTheDocument()
  })

  it('busca sem resultados e erro ao carregar têm os próprios estados', async () => {
    await montarApp(api().fetchFn, '/associados/pendencias?busca=Teixeira%20Lopes')
    expect(await screen.findByText('Nenhuma pendência encontrada')).toBeInTheDocument()

    window.history.replaceState({}, '', '/?simular=erro')
    await montarApp(api().fetchFn, '/associados/pendencias')
    expect(await screen.findByText('Não foi possível carregar as pendências')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument()
  })

  it('revisar o contato valida o telefone, resolve a pendência e a leva às resolvidas', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/pendencias')
    const linha = (await screen.findByText('Maria Eduarda Lopes')).closest('tr')!
    await fireEvent.click(within(linha).getByRole('button', { name: 'Revisar' }))

    const telefone = await screen.findByRole('textbox', { name: 'Telefone' })
    await fireEvent.update(telefone, '(67) 9999-12')
    await fireEvent.click(screen.getByRole('button', { name: /Salvar correção/ }))
    expect(
      await screen.findByText('Telefone incompleto. Informe DDD + 8 ou 9 dígitos.'),
    ).toBeInTheDocument()

    await fireEvent.update(telefone, '(67) 99876-1820')
    await fireEvent.click(screen.getByRole('button', { name: /Salvar correção/ }))
    expect(await screen.findByText('Pendência resolvida')).toBeInTheDocument()
    await waitFor(() => expect(router.currentRoute.value.query.revisar).toBeUndefined())
    expect(await screen.findByText('Mostrando 1–8 de 23 pendências')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('link', { name: /telefone atualizado/ }))
    await waitFor(() => expect(router.currentRoute.value.query.aba).toBe('resolvidas'))
    const resolvida = (await screen.findByText('Maria Eduarda Lopes')).closest('tr')!
    expect(resolvida).toHaveClass('destacada')
  })

  it('o popover de filtros aplica o responsável e o período de identificação', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/pendencias')
    await screen.findByText('Mostrando 1–8 de 24 pendências')

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de pendências' })
    await fireEvent.update(within(popover).getByLabelText('Responsável'), 'Pedro Costa')
    await fireEvent.update(
      within(popover).getByLabelText('Período de identificação'),
      '2026-10-19|2026-10-19',
    )
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() => expect(router.currentRoute.value.query.responsavel).toBe('Pedro Costa'))
    expect(router.currentRoute.value.query.de).toBe('2026-10-19')
    expect(await screen.findByText('Identificada: 19/10/2026')).toBeInTheDocument()
    expect(await screen.findByText('Mostrando 1–1 de 1 pendência')).toBeInTheDocument()
    expect(screen.getByText('João Pedro Almeida')).toBeInTheDocument()
  })

  it('o menu da linha leva ao histórico do associado', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/pendencias')
    await fireEvent.click(
      await screen.findByRole('button', {
        name: 'Mais ações para Telefone não informado — Maria Eduarda Lopes',
      }),
    )
    await fireEvent.click(screen.getByRole('menuitem', { name: 'Ver histórico do associado' }))

    // As pendências de demonstração não têm id de associado: o histórico abre buscando pelo nome.
    await waitFor(() => expect(router.currentRoute.value.name).toBe('historico-alteracoes'))
    expect(router.currentRoute.value.query.busca).toBe('Maria Eduarda Lopes')
    expect(await screen.findByRole('searchbox', { name: 'Buscar no histórico' })).toHaveValue(
      'Maria Eduarda Lopes',
    )
  })

  it('exporta as duas situações com o total de registros', async () => {
    await montarApp(api().fetchFn, '/associados/pendencias')
    await screen.findByText('Mostrando 1–8 de 24 pendências')

    await fireEvent.click(screen.getByRole('button', { name: 'Exportar' }))
    const janela = document.querySelector('dialog[open]') as HTMLElement
    expect(await within(janela).findByText('55 registros')).toBeInTheDocument()
    await fireEvent.click(within(janela).getByRole('radio', { name: /Ambas/ }))
    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))

    expect(
      await screen.findByText(/“pendencias-todas-19-10-2026\.xlsx” gerado com 55 registros/),
    ).toBeInTheDocument()
  })

  it('documento: o arquivo recebido só resolve a pendência depois da conferência', async () => {
    await montarApp(api().fetchFn, '/associados/pendencias?revisar=1')
    expect(await screen.findByText('Documento de identificação com foto')).toBeInTheDocument()
    const enviar = screen.getByRole('button', { name: /Enviar arquivo/ })
    expect(enviar).toBeDisabled()

    const entrada = document.querySelector('input[type="file"]') as HTMLInputElement
    const arquivo = new File(['%PDF'], 'rg-joao-pedro.pdf', { type: 'application/pdf' })
    Object.defineProperty(entrada, 'files', { value: [arquivo] })
    await fireEvent.update(entrada)
    await waitFor(() => expect(enviar).toBeEnabled())
    await fireEvent.click(enviar)
    expect(
      await screen.findByText(/A pendência só é resolvida após a conferência/),
    ).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Aprovar documento/ }))
    expect(await screen.findByText(/Pendência resolvida por conferência/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Fechar$/ })).toBeInTheDocument()
  })
})
