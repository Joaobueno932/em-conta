import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { beforeEach, describe, expect, it } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarFaturasDemo } from '../faturas.mock'

const api = () =>
  apiFalsa({ 'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', [])) })

const linhaDe = (texto: string) => screen.getByText(texto).closest('tr')!

beforeEach(() => reiniciarFaturasDemo())

describe('Financeiro — Faturas (FA-01 a FA-08)', () => {
  it('lista as faturas da competência 09/2026 com as situações do quadro', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas')

    expect(await screen.findByText('Fernanda Oliveira Costa')).toBeInTheDocument()
    expect(within(linhaDe('Larissa Moreira Santos')).getByText('Divergência')).toBeInTheDocument()
    expect(within(linhaDe('Patrícia Gomes Lima')).getByText('Apta a gerar')).toBeInTheDocument()
    expect(within(linhaDe('FAT-2609-0812')).getByText('Não identificado')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–8 de 8 faturas · 09/2026')).toBeInTheDocument()
    expect(screen.queryByText('FAT-2608-0471')).not.toBeInTheDocument()
  })

  it('filtra a conferência pela URL e mostra o filtro aplicado (FA-02)', async () => {
    await montarApp(
      api().fetchFn,
      '/financeiro/faturas?conferencia=PENDENTE,DIVERGENCIA,UC_NAO_LOCALIZADA',
    )

    expect(
      await screen.findByText('Conferência: pendente, divergência ou UC não localizada'),
    ).toBeInTheDocument()
    expect(await screen.findByText('Mostrando 1–3 de 3 faturas · 09/2026')).toBeInTheDocument()
  })

  it('busca sem resultados oferece limpar a busca (FA-03)', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas?busca=6***0000')

    expect(await screen.findByText('Nenhuma fatura encontrada')).toBeInTheDocument()
    expect(
      screen.getByText('Não há faturas para “6***0000” na competência 09/2026.'),
    ).toBeInTheDocument()
  })

  it('associado em todas as competências (FA-08)', async () => {
    await montarApp(
      api().fetchFn,
      '/financeiro/faturas?associado=Fernanda+Oliveira+Costa&competencia=todas',
    )

    expect(
      await screen.findByText('Associado: Fernanda Oliveira Costa · UC 6***4471'),
    ).toBeInTheDocument()
    expect(screen.getByText('FAT-2608-0471')).toBeInTheDocument()
    expect(
      screen.getByText('Mostrando 1–3 de 3 faturas · todas as competências'),
    ).toBeInTheDocument()
  })

  it('seleção em lote abre o lote de Cobranças só com as aptas (FA-05, GL-01)', async () => {
    const { router } = await montarApp(api().fetchFn, '/financeiro/faturas')
    await screen.findByText('Patrícia Gomes Lima')

    await fireEvent.click(screen.getByRole('checkbox', { name: 'Selecionar FAT-2609-0771' }))
    await fireEvent.click(screen.getByRole('checkbox', { name: 'Selecionar FAT-2609-0884' }))
    expect(screen.getByText(/2 faturas selecionadas · 1 apta a gerar cobrança/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Gerar cobranças (1)' }))

    await waitFor(() => expect(router.currentRoute.value.name).toBe('cobrancas-lote'))
    expect(await screen.findByRole('button', { name: 'Conferir aptidão (1)' })).toBeEnabled()
  })

  it('"Gerar cobrança Em Conta" do menu abre o assistente com a fatura (OF-03, GC-01)', async () => {
    const { router } = await montarApp(api().fetchFn, '/financeiro/faturas')
    await fireEvent.click(
      await screen.findByRole('button', { name: 'Ações da fatura FAT-2609-0771' }),
    )
    await fireEvent.click(screen.getByRole('menuitem', { name: 'Gerar cobrança Em Conta' }))

    await waitFor(() => expect(router.currentRoute.value.name).toBe('cobranca-nova'))
    expect(
      await screen.findByText('FAT-2609-0771 · UC 6***7710 · 09/2026 · v1 · conferida'),
    ).toBeInTheDocument()
  })

  it('importação: arquivos, processamento e resultado acrescentam as faturas de 10/2026 (IM-01 a IM-03, FA-06)', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas')
    await fireEvent.click(await screen.findByRole('button', { name: 'Importar faturas' }))

    const entrada = screen.getByLabelText('Selecionar arquivos de fatura')
    const arquivos = ['a.pdf', 'b.pdf', 'c.xml', 'd.pdf', 'e.pdf', 'scan.jpg'].map(
      (nome) => new File(['x'], nome),
    )
    await fireEvent.update(entrada)
    Object.defineProperty(entrada, 'files', { value: arquivos })
    await fireEvent.change(entrada)
    expect(screen.getByText('6 arquivos selecionados')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Importar 6 arquivos' }))
    expect(await screen.findByRole('heading', { name: 'Importando faturas' })).toBeInTheDocument()
    expect(
      await screen.findByRole('heading', { name: 'Resultado da importação' }, { timeout: 6000 }),
    ).toBeInTheDocument()
    expect(screen.getByText('Arquivo ilegível ou formato inválido')).toBeInTheDocument()
    expect(screen.getByText('UC 6***9930 não localizada no cadastro')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Ver faturas importadas' }))
    expect(await screen.findByText('Importação concluída')).toBeInTheDocument()
    expect(await screen.findByText('Ana Paula Figueiredo')).toBeInTheDocument()
  }, 15000)

  it('inserção manual valida, revisa e salva com conferência pendente sem energia compensada (MN-01 a MN-03)', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas')
    await fireEvent.click(await screen.findByRole('button', { name: 'Inserir dados manualmente' }))

    await fireEvent.update(screen.getByLabelText(/^Valor da conta/), 'abc')
    await fireEvent.click(screen.getByRole('button', { name: 'Revisar' }))
    expect(screen.getByText('Corrija 3 campos para continuar.')).toBeInTheDocument()
    expect(screen.getByText('Informe a competência.')).toBeInTheDocument()
    expect(screen.getByText('Valor inválido.')).toBeInTheDocument()

    const janela = within(screen.getByRole('dialog', { name: 'Inserir dados manualmente' }))
    await fireEvent.update(janela.getByLabelText(/^UC/), '6***7342')
    await fireEvent.update(janela.getByLabelText(/^Competência/), '10/2026')
    await fireEvent.update(janela.getByLabelText(/^Valor da conta/), '201,40')
    await fireEvent.click(screen.getByRole('button', { name: 'Revisar' }))

    expect(screen.getByRole('heading', { name: 'Revisar inserção manual' })).toBeInTheDocument()
    expect(screen.getByText('Não identificado — não será considerado zero')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar fatura' }))
    expect(await screen.findByText('Fatura registrada')).toBeInTheDocument()
    expect(screen.getByText('Inserção manual salva · conferência pendente.')).toBeInTheDocument()
  })
})

describe('Detalhe da fatura (FE-01 a FE-04)', () => {
  it('reprocessar a fatura com cobrança registra a segunda via e preserva a v1 (FE-01 → FE-04)', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas/1')

    expect(
      await screen.findByRole('heading', { name: 'FAT-2609-0471 · Fernanda Oliveira Costa' }),
    ).toBeInTheDocument()
    expect(screen.getByText('COB-10514 · Parcialmente paga')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Reprocessar' }))

    expect(await screen.findByText('v2 · segunda via')).toBeInTheDocument()
    expect(screen.getByText(/A cobrança COB-10514 foi gerada com a v1/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Comparar com v1' })).toBeInTheDocument()
  })

  it('divergência bloqueia a cobrança até confirmar a conferência (FE-02)', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas/4')

    expect(await screen.findByText(/1 divergência impede gerar a cobrança/)).toBeInTheDocument()
    expect(screen.getByText('Bloqueado até resolver a divergência')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Confirmar conferência' }))

    expect(await screen.findByText('Conferência confirmada')).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Reprocessar' })).toBeInTheDocument()
  })

  it('fatura sem compensação explica o valor zerado (FE-03)', async () => {
    await montarApp(api().fetchFn, '/financeiro/faturas/5')

    expect(await screen.findByText('0 kWh (informado na fatura)')).toBeInTheDocument()
    expect(screen.getByText(/Fatura válida sem compensação/)).toBeInTheDocument()
  })
})
