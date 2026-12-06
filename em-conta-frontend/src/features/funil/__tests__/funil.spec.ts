import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { beforeEach, describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { modelosDisponiveis } from '@/test/documentos-falsos'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarFunilDemo } from '../funil.mock'

const api = () =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', [])),
    'GET /api/v1/documentos/modelos': modelosDisponiveis,
  })

beforeEach(() => {
  reiniciarFunilDemo()
})

describe('Funil de vendas — Visão geral (FV)', () => {
  it('mostra a coorte, o funil e a reconciliação (FV-01)', async () => {
    await montarApp(api().fetchFn, '/funil')

    expect(
      await screen.findByText(/Reconciliação: 120 entradas = 35 associados \+ 20 perdidas/),
    ).toBeInTheDocument()
    expect(screen.getByText('29,2% das entradas · contrato assinado')).toBeInTheDocument()
    expect(screen.getByText('Chegaram a Em negociação')).toBeInTheDocument()
    expect(screen.getByText('Dados ilustrativos')).toBeInTheDocument()
  })

  it('período e responsável sem entradas (FV-03, FV-05)', async () => {
    const { router } = await montarApp(api().fetchFn, '/funil?periodo=2026-11')
    expect(await screen.findByText('Nenhuma oportunidade no período')).toBeInTheDocument()

    await router.push('/funil?responsavel=Ana+Lima')
    expect(await screen.findByText('Nenhuma oportunidade do responsável')).toBeInTheDocument()
  })
})

describe('Funil de vendas — Oportunidades (OP, DO, OV-V)', () => {
  it('quadro com as contagens das etapas e busca sem resultados (OP-01, OP-04)', async () => {
    const { router } = await montarApp(api().fetchFn, '/funil/oportunidades')

    const coluna = await screen.findByRole('region', { name: 'Oportunidades' })
    expect(await within(coluna).findByText('18')).toBeInTheDocument()
    expect(within(coluna).getByText('Bruno Henrique Teles')).toBeInTheDocument()
    expect(within(coluna).getByText('+ 15 cards · carregar mais')).toBeInTheDocument()

    await router.push('/funil/oportunidades?busca=Teixeira+Gouveia')
    expect(await screen.findByText('Nenhuma oportunidade encontrada')).toBeInTheDocument()
  })

  it('da nova oportunidade ao contrato gerado (OV-V01, OV-V04, OV-V05, DO-01 a DO-03)', async () => {
    await montarApp(api().fetchFn, '/funil/oportunidades')
    await fireEvent.click(await screen.findByRole('button', { name: 'Nova oportunidade' }))

    await fireEvent.click(screen.getByRole('button', { name: 'Salvar oportunidade' }))
    expect(await screen.findByText(/Corrija os 2 campos destacados/)).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText(/Nome completo/), 'Larissa Moreira Santos')
    await fireEvent.update(screen.getByLabelText(/Telefone \(WhatsApp\)/), '(67) 99999-7731')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar oportunidade' }))

    expect(await screen.findByText('Oportunidade criada')).toBeInTheDocument()
    expect(
      await screen.findByText(/Potencial cliente: ainda não aparece em Associados/),
    ).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Atribuir e iniciar negociação' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Iniciar negociação' }))
    expect(await screen.findByText('Negociação iniciada')).toBeInTheDocument()
    expect(await screen.findByText('Atende aos 4 critérios')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Gerar contrato' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Gerar documento' }))
    expect(await screen.findByText('Contrato gerado')).toBeInTheDocument()
    const pendente = screen.getByRole('region', { name: 'Pendente assinatura' })
    await waitFor(() =>
      expect(within(pendente).getByText('Larissa Moreira Santos')).toBeInTheDocument(),
    )
  })

  it('bloqueia mover para Associados sem assinatura e marca como perdido (OV-V09, OV-V10, OV-V06)', async () => {
    await montarApp(api().fetchFn, '/funil/oportunidades')
    await fireEvent.click(
      await screen.findByRole('button', { name: 'Ações de Diego Ramos Vieira' }),
    )
    await fireEvent.click(screen.getByRole('menuitem', { name: /^Associados/ }))
    expect(await screen.findByText('Não é possível mover para Associados')).toBeInTheDocument()
    const fechar = screen.getAllByRole('button', { name: 'Fechar' })
    await fireEvent.click(fechar[fechar.length - 1]!)

    await fireEvent.click(screen.getByRole('button', { name: 'Ações de Diego Ramos Vieira' }))
    await fireEvent.click(screen.getByRole('menuitem', { name: /^Perdido/ }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Confirmar perda' }))
    expect(await screen.findByText('Oportunidade perdida')).toBeInTheDocument()
    const perdido = screen.getByRole('region', { name: 'Perdido' })
    await waitFor(() => expect(within(perdido).getByText('Diego Ramos Vieira')).toBeInTheDocument())
  })
})
