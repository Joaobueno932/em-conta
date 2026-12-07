import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

describe('estrutura da área autenticada (quadro do Painel)', () => {
  it('mostra a lateral completa do protótipo e leva os módulos sem telas a "Em breve"', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': () =>
        jsonResponse(usuarioAtual('adm@x.br', ['associados:consultar', 'funil:consultar'])),
    })
    const { router } = await montarApp(fetchFn, '/')

    const lateral = within(await screen.findByRole('navigation', { name: 'Principal' }))
    const rotulos = lateral.getAllByRole('link').map((l) => l.textContent?.trim())
    expect(rotulos).toEqual([
      'Painel',
      'Funil de vendas',
      'Associados',
      'Financeiro',
      'O&M',
      'Gestão de Créditos',
      'Documentos',
      'Automações',
      'IntegraçõesAPIs e Webhooks',
      'Configurações',
      'Ajuda',
    ])
    expect(screen.getByText('Plataforma')).toBeInTheDocument()
    expect(screen.getByText('Conectividade')).toBeInTheDocument()

    await fireEvent.click(lateral.getByRole('link', { name: 'O&M' }))
    await router.isReady()
    await screen.findByText('O&M ainda não está disponível nesta versão do sistema.')
    expect(router.currentRoute.value.fullPath).toBe('/em-breve/om')
    expect(lateral.getByRole('link', { name: 'O&M' })).toHaveAttribute('aria-current', 'page')

    await fireEvent.click(lateral.getByRole('link', { name: 'Funil de vendas' }))
    await waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/funil'))
  })
})
