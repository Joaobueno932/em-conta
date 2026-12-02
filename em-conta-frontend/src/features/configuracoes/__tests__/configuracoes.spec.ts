import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { beforeEach, describe, expect, it } from 'vitest'

import { reiniciarNotificacoesDemo } from '@/features/notificacoes/notificacoes.mock'
import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarConfiguracoesDemo } from '../configuracoes.mock'

const ADMIN = ['usuarios:consultar', 'associados:consultar', 'atendimento:consultar']

const api = (permissoes = ADMIN) =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/perfis': () =>
      jsonResponse([
        {
          codigo: 'ADMINISTRADOR',
          nome: 'Administrador',
          permissoes: ['usuarios:consultar', 'atendimento:consultar', 'usinas:editar'],
        },
      ]),
  })

beforeEach(() => {
  reiniciarConfiguracoesDemo()
  reiniciarNotificacoesDemo()
})

describe('Configurações (CF-06..CF-13, CF-XX)', () => {
  it('perfil restrito só vê as seções pessoais (CF-09)', async () => {
    await montarApp(api([]).fetchFn, '/configuracoes/conta')
    const nav = await screen.findByRole('navigation', { name: 'Seções de configurações' })
    expect(
      within(nav)
        .getAllByRole('link')
        .map((l) => l.textContent?.trim()),
    ).toEqual(['Minha conta', 'Preferências de notificações', 'Atalhos'])
    expect(screen.getByText(/Seções administrativas não aparecem/)).toBeInTheDocument()
  })

  it('perfis do backend com permissões e telas reais; propostos marcados (CF-XX)', async () => {
    const { fetchFn, chamadas } = api()
    await montarApp(fetchFn, '/configuracoes/perfis')

    const linha = (await screen.findByText('Administrador')).closest('tr')!
    expect(within(linha).getByText('No sistema')).toBeInTheDocument()
    expect(chamadas).toContain('GET /api/v1/perfis')
    expect(screen.getByRole('button', { name: /Novo Perfil/ })).toBeDisabled()

    await fireEvent.click(within(linha).getByRole('button', { name: 'Ver permissões' }))
    const janela = await screen.findByRole('dialog', { name: 'Perfil Administrador · permissões' })
    expect(within(janela).getByText('usinas:editar')).toBeInTheDocument()
    // Telas da rota que exige a permissão (meta.permissao, conferida pelos guardas).
    expect(within(janela).getByText(/Histórico geral/)).toBeInTheDocument()

    const fechar = within(janela).getAllByRole('button', { name: 'Fechar' })
    await fireEvent.click(fechar[fechar.length - 1]!)
    const comercial = screen.getByText('Comercial').closest('tr')!
    expect(within(comercial).getByText('Proposta')).toBeInTheDocument()
    await fireEvent.click(within(comercial).getByRole('button', { name: 'Ver permissões' }))
    expect(await screen.findByText(/Matriz em validação/)).toBeInTheDocument()
    expect(screen.getByText('Consultar e editar oportunidades atribuídas')).toBeInTheDocument()
  })

  it('parâmetro exige valor válido e justificativa e entra na auditoria (CF-11, ST-08, CF-12)', async () => {
    await montarApp(api().fetchFn, '/configuracoes/parametros')
    const cartao = await screen.findByRole('region', { name: 'Lembrete de assinatura pendente' })
    await fireEvent.click(within(cartao).getByRole('button', { name: /Editar/ }))
    const janela = await screen.findByRole('dialog')
    const confirmar = within(janela).getByRole('button', { name: 'Revisar e confirmar' })
    await fireEvent.update(within(janela).getByLabelText(/Novo valor/), '500')
    expect(await within(janela).findByText('Informe um número inteiro entre 1 e 168.')).toBeTruthy()
    await fireEvent.update(within(janela).getByLabelText(/Novo valor/), '48')
    expect(confirmar).toBeDisabled()
    await fireEvent.update(within(janela).getByLabelText(/Justificativa/), 'Ajuste da coordenação')
    await fireEvent.click(confirmar)
    expect(await screen.findByText('Parâmetro atualizado')).toBeInTheDocument()
    expect(await within(cartao).findByText('48 horas')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('link', { name: 'Auditoria' }))
    expect(await screen.findByText('Alterou lembrete de assinatura pendente')).toBeInTheDocument()
  })

  it('preferência obrigatória não desliga; as demais salvam na hora (CF-10)', async () => {
    await montarApp(api().fetchFn, '/configuracoes/preferencias')
    expect(await screen.findByRole('switch', { name: 'Falha de integração' })).toBeDisabled()
    const pagamento = screen.getByRole('switch', { name: 'Pagamento confirmado' })
    expect(pagamento.getAttribute('aria-checked')).toBe('false')
    await fireEvent.click(pagamento)
    expect(await screen.findByText('Preferências salvas')).toBeInTheDocument()
    await waitFor(() => expect(pagamento.getAttribute('aria-checked')).toBe('true'))
  })
})

describe('Sino, notificações e tema (NT, REV-NT, UM)', () => {
  it('marcar todas zera as não lidas e a aba Não lidas mostra o filtro vazio (REV-NT)', async () => {
    await montarApp(api().fetchFn, '/configuracoes/conta')
    await fireEvent.click(await screen.findByRole('button', { name: 'Notificações: 3 não lidas' }))
    const painel = await screen.findByRole('dialog', { name: 'Notificações' })
    expect(within(painel).getByText('3 não lidas')).toBeInTheDocument()

    await fireEvent.click(within(painel).getByRole('button', { name: 'Marcar todas como lidas' }))
    expect(within(painel).queryByText('3 não lidas')).toBeNull()
    await fireEvent.click(within(painel).getByRole('tab', { name: /Não lidas/ }))
    expect(within(painel).getByText('Nenhuma notificação não lida')).toBeInTheDocument()
    await fireEvent.click(within(painel).getByRole('tab', { name: 'Todas' }))
    expect(within(painel).getByText('Pagamento confirmado')).toBeInTheDocument()

    await fireEvent.click(within(painel).getByText('Pagamento confirmado'))
    expect(within(painel).getByText(/não está mais disponível/)).toBeInTheDocument()
  })

  it('menu do usuário troca o tema e grava a escolha (UM-02..UM-04)', async () => {
    await montarApp(api().fetchFn, '/configuracoes/conta')
    await fireEvent.click(await screen.findByRole('button', { name: /menu da conta/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Tema/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Escuro/ }))
    expect(document.documentElement.dataset.tema).toBe('escuro')
    expect(localStorage.getItem('em-conta:tema')).toBe('escuro')
    await fireEvent.click(screen.getByRole('button', { name: /Tema/ }))
    await fireEvent.click(screen.getByRole('button', { name: /^Claro/ }))
    expect(document.documentElement.dataset.tema).toBe('claro')
  })
})
