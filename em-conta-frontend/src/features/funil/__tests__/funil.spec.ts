import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const PERMISSOES = ['funil:consultar', 'funil:editar', 'contratos:consultar', 'equipe:consultar']
const pedro = { id: 5, nome: 'Pedro Costa' }

const oportunidade = (s: Record<string, unknown> = {}) => ({
  id: 1,
  codigo: 'OP-0001',
  nome: 'Bruno Henrique Teles',
  telefone: '67999991234',
  origem: 'LP',
  etapa: 'OPORTUNIDADE',
  etapaDesde: '2026-12-05T13:00:00Z',
  criadoEm: '2026-12-05T13:00:00Z',
  versao: 0,
  tarefas: [],
  eventos: [],
  ...s,
})
const LISTA = [
  oportunidade(),
  oportunidade({
    id: 2,
    codigo: 'OP-0002',
    nome: 'Diego Ramos Vieira',
    etapa: 'NEGOCIACAO',
    responsavel: pedro,
    versao: 1,
  }),
  oportunidade({
    id: 3,
    codigo: 'OP-0003',
    nome: 'Gilberto Nunes Farias',
    etapa: 'PERDIDO',
    motivoPerdaId: 1,
    resultadoEm: '2026-12-06T10:00:00Z',
  }),
]
const CONFIGURACAO = {
  etapas: [],
  motivosPerda: [
    { id: 1, rotulo: 'Economia considerada insuficiente', rotuloResumo: 'x' },
    { id: 2, rotulo: 'Sem retorno do contato', rotuloResumo: 'y' },
  ],
  criterios: [{ id: 1, rotulo: 'Consumo médio mínimo de 155 kWh', rotuloResumo: 'Consumo abaixo' }],
}

function api(extras: Parameters<typeof apiFalsa>[0] = {}) {
  return apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', PERMISSOES)),
    'GET /api/v1/equipe': () => jsonResponse([pedro]),
    'GET /api/v1/funil/configuracao': () => jsonResponse(CONFIGURACAO),
    'GET /api/v1/oportunidades': (_init, url) =>
      jsonResponse(String(url).includes('busca=') ? [] : LISTA),
    'GET /api/v1/oportunidades/2': () => jsonResponse(LISTA[1]),
    ...extras,
  })
}

describe('Funil de vendas — Visão geral (FV)', () => {
  it('mostra a coorte, o funil e a reconciliação vindos da API (FV-01)', async () => {
    const falsa = api({
      'GET /api/v1/funil/resumo': () =>
        jsonResponse({
          entradas: 10,
          convertidas: 2,
          abertas: 5,
          perdidas: 2,
          naoEncaixam: 1,
          alcancaramNegociacao: 6,
          alcancaramPendente: 3,
          perdas: { 'Sem retorno do contato': 2 },
          naoEncaixa: { 'Consumo abaixo': 1 },
          porEtapa: { OPORTUNIDADE: 2, NEGOCIACAO: 2, PENDENTE: 1 },
        }),
    })
    await montarApp(falsa.fetchFn, '/funil')

    expect(
      await screen.findByText(/Reconciliação: 10 entradas = 2 associados \+ 2 perdidas/),
    ).toBeInTheDocument()
    expect(screen.getByText('20,0% das entradas · contrato assinado')).toBeInTheDocument()
    expect(screen.getByText('Sem retorno do contato')).toBeInTheDocument()
  })

  it('período sem entradas (FV-03)', async () => {
    const falsa = api({
      'GET /api/v1/funil/resumo': () =>
        jsonResponse({
          entradas: 0,
          convertidas: 0,
          abertas: 0,
          perdidas: 0,
          naoEncaixam: 0,
          alcancaramNegociacao: 0,
          alcancaramPendente: 0,
          perdas: {},
          naoEncaixa: {},
          porEtapa: {},
        }),
    })
    await montarApp(falsa.fetchFn, '/funil')
    expect(await screen.findByText('Nenhuma oportunidade no período')).toBeInTheDocument()
  })
})

describe('Funil de vendas — Oportunidades (OP, DO, OV-V)', () => {
  it('quadro com os cards por etapa e busca sem resultados (OP-01, OP-04)', async () => {
    const { router } = await montarApp(api().fetchFn, '/funil/oportunidades')

    const coluna = await screen.findByRole('region', { name: 'Oportunidades' })
    expect(await within(coluna).findByText('Bruno Henrique Teles')).toBeInTheDocument()
    const perdido = screen.getByRole('region', { name: 'Perdido' })
    expect(
      within(perdido).getByText(/Motivo: economia considerada insuficiente/),
    ).toBeInTheDocument()

    await router.push('/funil/oportunidades?busca=Teixeira+Gouveia')
    expect(await screen.findByText('Nenhuma oportunidade encontrada')).toBeInTheDocument()
  })

  it('pendente vinda do GDASH sem contrato mostra o rótulo e abre "Ligar contrato"', async () => {
    const gdash = oportunidade({
      id: 4,
      codigo: 'OP-0004',
      nome: 'Helena Prado Souza',
      origem: 'GDASH',
      etapa: 'PENDENTE',
      responsavel: pedro,
    })
    await montarApp(
      api({ 'GET /api/v1/oportunidades': () => jsonResponse([...LISTA, gdash]) }).fetchFn,
      '/funil/oportunidades',
    )

    const card = (await screen.findByText('Helena Prado Souza')).closest('article')!
    expect(
      within(card as HTMLElement).getByText('Importado do GDASH, sem contrato no sistema'),
    ).toBeInTheDocument()
    expect(screen.getAllByText('Importado do GDASH, sem contrato no sistema')).toHaveLength(1)

    await fireEvent.click(
      within(card as HTMLElement).getByRole('button', { name: 'Gerar contrato' }),
    )
    expect(await screen.findByRole('dialog', { name: 'Ligar contrato' })).toBeInTheDocument()
  })

  it('nova oportunidade: duplicidade recusada pela API e depois criada (OV-V01 a OV-V03)', async () => {
    let tentativas = 0
    const falsa = api({
      'POST /api/v1/oportunidades': () => {
        tentativas++
        return tentativas === 1
          ? new Response(
              JSON.stringify({
                status: 409,
                codigo: 'DUPLICIDADE',
                detail: 'Já existe um associado com este telefone. Nada foi criado.',
                associadoId: 7,
                nome: 'Maria Eduarda Lopes',
              }),
              { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
            )
          : jsonResponse(oportunidade({ id: 9, codigo: 'OP-0009', nome: 'Larissa Moreira' }), 201)
      },
      'GET /api/v1/oportunidades/9': () =>
        jsonResponse(oportunidade({ id: 9, codigo: 'OP-0009', nome: 'Larissa Moreira' })),
    })
    await montarApp(falsa.fetchFn, '/funil/oportunidades')
    await fireEvent.click(await screen.findByRole('button', { name: 'Nova oportunidade' }))

    await fireEvent.click(screen.getByRole('button', { name: 'Salvar oportunidade' }))
    expect(await screen.findByText(/Corrija os 2 campos destacados/)).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText(/Nome completo/), 'Larissa Moreira')
    await fireEvent.update(screen.getByLabelText(/Telefone \(WhatsApp\)/), '(67) 99999-7731')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar oportunidade' }))
    expect(await screen.findByText(/Já existe um associado com este telefone/)).toBeInTheDocument()
    expect(screen.getByText('Maria Eduarda Lopes')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Voltar e revisar' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar oportunidade' }))
    expect(await screen.findByText('Oportunidade criada')).toBeInTheDocument()
  })

  it('bloqueia mover para Associados e marca como perdido com o motivo da tabela (OV-V09, OV-V10, OV-V06)', async () => {
    const corpos: unknown[] = []
    const falsa = api({
      'POST /api/v1/oportunidades/2/perda': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        return jsonResponse(LISTA[1])
      },
    })
    await montarApp(falsa.fetchFn, '/funil/oportunidades')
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
    await waitFor(() => expect(corpos).toEqual([{ versao: 1, motivoId: 1 }]))
  })
})
