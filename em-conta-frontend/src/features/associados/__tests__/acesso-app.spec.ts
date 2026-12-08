import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { defineComponent, h } from 'vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, type Rotas } from '@/test/api-falsa'
import { jsonResponse, renderWithProviders } from '@/test/render-with-providers'

import AcessoAppJanela from '../portal/AcessoAppJanela.vue'

const pessoa = {
  contaId: 11,
  nome: 'Rita Representante',
  email: 'rita@empresa.com.br',
  cpfMascarado: '***.456.789-**',
  papel: 'REPRESENTANTE',
  concedidoEm: '2026-12-07T12:00:00Z',
}
const convite = {
  id: 5,
  nome: 'Mário Membro',
  email: 'mario@empresa.com.br',
  cpfMascarado: '***.111.222-**',
  papel: 'MEMBRO',
  criadoEm: '2026-12-07T12:00:00Z',
  expiraEm: '2026-12-14T12:00:00Z',
}

function montar(rotas: Rotas) {
  const api = apiFalsa({ ...csrf(), ...rotas })
  const Janela = defineComponent(
    () => () => h(AcessoAppJanela, { aberta: true, associadoId: 7, tipo: 'PJ' }),
  )
  return { api, render: renderWithProviders(Janela, api.fetchFn) }
}

describe('Acesso ao app do associado', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista pessoas e convites e envia um convite com papel de PJ', async () => {
    let corpoEnviado: unknown = null
    const { api } = montar({
      'GET /api/v1/portal/associados/7/acessos': () =>
        jsonResponse({ pessoas: [pessoa], convitesPendentes: [convite] }),
      'POST /api/v1/portal/associados/7/convites': async (init) => {
        corpoEnviado = JSON.parse(String(init?.body))
        return jsonResponse(
          { convite: { ...convite, id: 6, nome: 'Nova Pessoa' }, emailEnviado: true },
          201,
        )
      },
    })
    expect(await screen.findByText('Rita Representante')).toBeTruthy()
    expect(screen.getByText('Mário Membro')).toBeTruthy()
    // PJ não oferece titular.
    expect(screen.queryByRole('option', { name: 'Titular' })).toBeNull()

    await fireEvent.update(screen.getByLabelText(/Nome/), 'Nova Pessoa')
    await fireEvent.update(screen.getByLabelText(/E-mail/), 'nova@empresa.com.br')
    await fireEvent.update(screen.getByLabelText(/CPF/), '529.982.247-25')
    await fireEvent.click(screen.getByRole('button', { name: 'Enviar convite' }))
    await waitFor(() => expect(api.chamadas).toContain('POST /api/v1/portal/associados/7/convites'))
    expect(corpoEnviado).toEqual({
      nome: 'Nova Pessoa',
      email: 'nova@empresa.com.br',
      cpf: '529.982.247-25',
      papel: 'REPRESENTANTE',
    })
  })

  it('revoga o acesso depois da confirmação', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const { api } = montar({
      'GET /api/v1/portal/associados/7/acessos': () =>
        jsonResponse({ pessoas: [pessoa], convitesPendentes: [] }),
      'POST /api/v1/portal/associados/7/acessos/11/revogacao': () =>
        new Response(null, { status: 204 }),
    })
    await fireEvent.click(await screen.findByRole('button', { name: 'Revogar' }))
    await waitFor(() =>
      expect(api.chamadas).toContain('POST /api/v1/portal/associados/7/acessos/11/revogacao'),
    )
  })
})
