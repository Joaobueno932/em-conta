import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { beforeEach, describe, expect, it } from 'vitest'

import { reiniciarFaturasDemo } from '@/features/financeiro/faturas/faturas.mock'
import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarCobrancasDemo } from '../cobrancas.mock'
import { reiniciarLinksDemo } from '../links.mock'

const api = () =>
  apiFalsa({ 'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', [])) })

const linhaDe = (texto: string) => screen.getByText(texto).closest('tr')!
const ESPERA_EMISSAO = { timeout: 5000 }

beforeEach(() => {
  reiniciarCobrancasDemo()
  reiniciarLinksDemo()
  reiniciarFaturasDemo()
})

describe('Financeiro — Cobranças (FN, FD)', () => {
  it('lista o período com os indicadores somados das cobranças (FN-01)', async () => {
    await montarApp(api().fetchFn, '/financeiro/cobrancas')

    expect(await screen.findByText('COB-10514')).toBeInTheDocument()
    expect(within(linhaDe('COB-10514')).getByText('Parcialmente paga')).toBeInTheDocument()
    expect(within(linhaDe('COB-10518')).getByText('Em processamento')).toBeInTheDocument()
    expect(
      within(linhaDe('COB-10513')).getByText('PF · 1 UC · em renegociação (LNK-0042)'),
    ).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–10 de 10 cobranças')).toBeInTheDocument()
    expect(screen.getByText('Dados ilustrativos')).toBeInTheDocument()
  })

  it('filtra a situação pela URL e mostra o filtro aplicado (FN-02)', async () => {
    await montarApp(api().fetchFn, '/financeiro/cobrancas?situacao=VENCIDA,PARCIAL')

    expect(await screen.findByText('Situação: Vencida, Parcialmente paga')).toBeInTheDocument()
    expect(await screen.findByText('Mostrando 1–3 de 3 cobranças')).toBeInTheDocument()
  })

  it('período sem cobranças oferece o período anterior (FN-05)', async () => {
    const { router } = await montarApp(api().fetchFn, '/financeiro/cobrancas?de=2026-11-01')

    expect(await screen.findByText('Nenhuma cobrança no período')).toBeInTheDocument()
    expect(
      screen.getByText('Não há cobranças com vencimento entre 01/11 e 30/11/2026.'),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Ver período anterior' }))
    await waitFor(() => expect(router.currentRoute.value.query.de).toBeUndefined())
  })

  it('detalhe com pagamento parcial e conciliação (FD-01)', async () => {
    await montarApp(api().fetchFn, '/financeiro/cobrancas/5')

    expect(await screen.findByText('COB-10514 · Fernanda Oliveira Costa')).toBeInTheDocument()
    expect(screen.getByText('Vencido desde 11/10/2026')).toBeInTheDocument()
    expect(screen.getByText('Conciliado')).toBeInTheDocument()
    expect(screen.getByText('Fatura de origem: FAT-2609-0471 (v1) →').closest('a')).toHaveAttribute(
      'href',
      '/financeiro/faturas/1',
    )
  })

  it('falha na emissão: tentar novamente reaproveita a cobrança (FD-03, FD-04)', async () => {
    await montarApp(api().fetchFn, '/financeiro/cobrancas/10')

    expect(await screen.findByText(/CPF do pagador inválido/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(
      await screen.findByText(
        'Nova tentativa enviada para COB-10519. Nenhuma nova cobrança foi criada.',
      ),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Atualizar situação' })).toBeInTheDocument()
  })
})

describe('Gerar cobrança (GC-01 a GC-08)', () => {
  it('da fatura de origem até a emissão, vinculando a cobrança à fatura', async () => {
    const { router } = await montarApp(api().fetchFn, '/financeiro/cobrancas/nova?fatura=3')

    expect(
      await screen.findByText('FAT-2609-0771 conferida · base da cobrança'),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(await screen.findByText('412 kWh (conforme fatura)')).toBeInTheDocument()
    expect(
      screen.getByText('E-mail do associado não informado — afeta apenas o envio por e-mail'),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))

    expect(await screen.findAllByText('R$ 196,30')).toHaveLength(2)
    expect(screen.getByRole('button', { name: 'Gerar cobrança' })).toBeDisabled()
    await fireEvent.click(screen.getByText('Conferi associado, UC, competência e composição.'))
    await fireEvent.click(screen.getByRole('button', { name: 'Gerar cobrança' }))

    expect(await screen.findByText('COB-10522 · Patrícia Gomes Lima')).toBeInTheDocument()
    expect(
      screen.getByText('Registrada no Em Conta — aguardando o sistema externo.'),
    ).toBeInTheDocument()
    expect(
      await screen.findByText(
        'Emissão concluída. A fatura ainda não foi enviada ao associado.',
        undefined,
        ESPERA_EMISSAO,
      ),
    ).toBeInTheDocument()

    await router.push('/financeiro/faturas')
    await waitFor(() =>
      expect(within(linhaDe('Patrícia Gomes Lima')).getByText('COB-10522')).toBeInTheDocument(),
    )
  }, 10000)

  it('bloqueia a duplicidade de associado, UC e competência (GC-02)', async () => {
    await montarApp(api().fetchFn, '/financeiro/cobrancas/nova')

    await fireEvent.update(await screen.findByLabelText(/Associado/), 'Fernanda Oliveira Costa')

    expect(
      await screen.findByText(/Já existe a cobrança COB-10514 para Fernanda Oliveira Costa/),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Abrir COB-10514' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled()
  })
})

describe('Links e renegociação (LK, LD, RN)', () => {
  it('lista os links com os indicadores que não somam às cobranças (LK-01)', async () => {
    await montarApp(api().fetchFn, '/financeiro/links')

    expect(await screen.findByText('Renegociação — João Pedro')).toBeInTheDocument()
    expect(screen.getByText('R$ 498,62', { selector: 'strong' })).toBeInTheDocument()
    expect(screen.getByText('R$ 661,58', { selector: 'strong' })).toBeInTheDocument()
    expect(within(linhaDe('LNK-0043')).getByText('Falha na criação')).toBeInTheDocument()
    expect(within(linhaDe('LNK-0041')).getByText('Pago')).toBeInTheDocument()
  })

  it('renegocia os débitos vencidos e cria o link (RN-01 a RN-09)', async () => {
    await montarApp(api().fetchFn, '/financeiro/links/renegociar')

    await fireEvent.update(await screen.findByRole('combobox'), 'fer')
    await fireEvent.click(await screen.findByRole('option', { name: /Fernanda Oliveira Costa/ }))
    expect(await screen.findByText('COB-10221')).toBeInTheDocument()
    expect(screen.getAllByText('R$ 469,95').length).toBeGreaterThan(0)
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))

    expect(await screen.findByDisplayValue('Renegociação — Fernanda')).toBeInTheDocument()
    expect(screen.getByText('Vencimento estimado: 26/10/2026')).toBeInTheDocument()
    expect(screen.getAllByText('R$ 484,27').length).toBeGreaterThan(0)
    await fireEvent.click(screen.getByRole('button', { name: 'Revisar' }))

    expect(
      await screen.findByText('R$ 14,32 · ilustrativo (469,95 + 14,32 = 484,27)'),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Criar link de renegociação' }))
    expect(await screen.findByText('Criando o link na Solução 360')).toBeInTheDocument()
    expect(
      await screen.findByText(
        /Link de renegociação criado \(LNK-0044\)/,
        undefined,
        ESPERA_EMISSAO,
      ),
    ).toBeInTheDocument()
  }, 10000)

  it('associado com renegociação ativa não segue (RN-10)', async () => {
    await montarApp(api().fetchFn, '/financeiro/links/renegociar?associado=João+Pedro+Almeida')

    expect(
      await screen.findByText(/já possui a renegociação ativa LNK-0042 \(R\$ 498,62\)/),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled()
  })

  it('o detalhe do link separa situação e pagamento (LD-02)', async () => {
    await montarApp(api().fetchFn, '/financeiro/links/3')

    expect(
      await screen.findByRole('heading', { name: 'Renegociação — Carlos Eduardo' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/Pagamento confirmado no link/)).toBeInTheDocument()
    expect(screen.getByText('Valor pago')).toBeInTheDocument()
  })
})
