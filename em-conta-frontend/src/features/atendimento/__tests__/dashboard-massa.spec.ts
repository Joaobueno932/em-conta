import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const api = () =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(usuarioAtual('adm@x.br', ['atendimento:consultar'])),
  })

describe('Dashboard de atendimento (DA-01..DA-04)', () => {
  it('abas na URL, indicadores ilustrativos e comissões somadas (DA-01, DA-04)', async () => {
    const { router } = await montarApp(api().fetchFn, '/atendimento/dashboard')

    expect(await screen.findByRole('heading', { name: 'Atendimento ao vivo' })).toBeTruthy()
    expect(screen.getByText('Dados ilustrativos')).toBeTruthy()
    expect(screen.getByText('49,3% atingido')).toBeTruthy()
    expect(screen.getByText('50,7% da meta')).toBeTruthy()

    await fireEvent.click(screen.getByRole('link', { name: 'Comercial' }))
    await waitFor(() => expect(router.currentRoute.value.query.aba).toBe('comercial'))
    const tabela = await screen.findByRole('table')
    const total = within(tabela).getByRole('rowheader', { name: 'TOTAL' }).closest('tr')!
    expect(total.textContent).toContain('110')
    expect(total.textContent).toContain('R$ 19.362,60')
    expect(total.textContent).toContain('R$ 2.323,52')
  })

  it('ao vivo filtra a equipe e alterna a fila entre em espera e em andamento (DA-02)', async () => {
    await montarApp(api().fetchFn, '/atendimento/dashboard?aba=ao-vivo')

    expect(await screen.findByText('Tempo real')).toBeTruthy()
    await fireEvent.update(screen.getAllByPlaceholderText('Buscar atendente')[0]!, 'julia')
    expect(screen.getByText('Julia Santos')).toBeTruthy()
    expect(screen.queryByText('Paula Martins')).toBeNull()

    await fireEvent.click(screen.getAllByRole('button', { name: 'Em andamento' })[0]!)
    expect(screen.getByText('conversas em andamento')).toBeTruthy()
  })

  it('exportar mostra a exportação pronta com o nome do arquivo (997:72463)', async () => {
    await montarApp(api().fetchFn, '/atendimento/dashboard')

    await fireEvent.click(await screen.findByRole('button', { name: 'Exportar' }))
    const janela = await screen.findByRole('dialog', {
      name: 'Exportar dados de atendimento gerais',
    })
    expect(within(janela).getByLabelText(/Resultados dos filtros atuais/)).toBeDisabled()
    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    expect(
      await screen.findByText(
        /dados-atendimentos-gerais-19-10-2026\.pdf” gerado com 128 registros/,
      ),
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
