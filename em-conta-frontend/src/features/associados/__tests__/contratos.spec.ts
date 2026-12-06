import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { modelosDisponiveis } from '@/test/documentos-falsos'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarContratosDemo } from '../contratos/contratos.mock'

// Contratos ainda não têm endpoint: as telas leem contratos.mock.ts e só a sessão vem da API.
const api = () =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(usuarioAtual('adm@x.br', ['associados:consultar'])),
    // Os modelos internos do Novo contrato vêm de Documentos (API).
    'GET /api/v1/documentos/modelos': modelosDisponiveis,
  })

beforeEach(() => reiniciarContratosDemo())
afterEach(() => {
  window.history.replaceState({}, '', '/')
  vi.restoreAllMocks()
})

describe('Contratos', () => {
  it('mostra os indicadores, filtra pela aba escolhida e mantém a aba na URL', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/contratos')

    const abas = await screen.findByRole('navigation', { name: 'Situação da assinatura' })
    expect(await within(abas).findByRole('link', { name: /Todos\s*128/ })).toHaveAttribute(
      'aria-current',
      'true',
    )
    expect(await screen.findByText('Prefeitura de Maracaju')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–8 de 128 contratos')).toBeInTheDocument()

    await fireEvent.click(within(abas).getByRole('link', { name: /Recusados\s*4/ }))
    await waitFor(() => expect(router.currentRoute.value.query.situacao).toBe('recusados'))
    expect(await screen.findByText('Academia Corpo Ativo')).toBeInTheDocument()
    expect(screen.queryByText('Prefeitura de Maracaju')).not.toBeInTheDocument()
  })

  it('busca sem resultados mostra o estado vazio e "Limpar busca" volta à lista', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/contratos?busca=Distrato')

    expect(await screen.findByText('Nenhum contrato encontrado')).toBeInTheDocument()
    expect(screen.getByText(/Não há documentos para “Distrato”/)).toBeInTheDocument()

    const limpar = screen.getAllByRole('button', { name: 'Limpar busca' })
    await fireEvent.click(limpar[limpar.length - 1]!)
    await waitFor(() => expect(router.currentRoute.value.query.busca).toBeUndefined())
    expect(await screen.findByText('Prefeitura de Maracaju')).toBeInTheDocument()
  })

  it('detalhe com assinatura parcial mostra o progresso e copia o link de assinatura', async () => {
    const escrever = vi.fn<(texto: string) => Promise<void>>().mockResolvedValue(undefined)
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText: escrever },
      configurable: true,
    })
    await montarApp(api().fetchFn, '/associados/contratos/4')

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Aditivo de UC — Ordenha' }),
    ).toBeInTheDocument()
    expect(screen.getByText('1 de 2 assinaram')).toBeInTheDocument()
    expect(screen.getByText(/o documento só é concluído quando todos/)).toBeInTheDocument()

    await fireEvent.click(screen.getAllByRole('button', { name: /Copiar link de assinatura/ })[0]!)
    await waitFor(() => expect(escrever).toHaveBeenCalledWith('https://assina.exemplo/d/k7Q2m9Xa'))
    expect(await screen.findByText('Link de assinatura copiado')).toBeInTheDocument()
  })

  it('contrato assinado oferece o documento assinado e as evidências', async () => {
    await montarApp(api().fetchFn, '/associados/contratos/1')

    expect(await screen.findByText('2 de 2 assinaram')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Baixar documento assinado/ })).toBeInTheDocument()
    expect(screen.getByText('Trilha de auditoria da assinatura (PDF)')).toBeInTheDocument()
    expect(screen.getByText('Indisponível')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Baixar documento assinado/ }))
    expect(await screen.findByText('Download iniciado')).toBeInTheDocument()
    expect(
      screen.getByText('Termo de Adesão — Prefeitura de Maracaju (PDF). Demonstração.'),
    ).toBeInTheDocument()
  })
})

describe('Contratos — overlays', () => {
  function janelaAberta(): HTMLElement {
    const janela = document.querySelector<HTMLElement>('dialog[open]')
    if (!janela) throw new Error('Nenhuma janela aberta.')
    return janela
  }
  const menuDe = (nome: string) => screen.findByRole('button', { name: `Ações de ${nome}` })

  it('o popover parte da aba escolhida e combina situação e documento', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/contratos?situacao=aguardando')
    await screen.findByText('Mostrando 1–8 de 28 contratos')

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de contratos' })
    expect(within(popover).getByRole('button', { name: /Aguardando assinatura/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(within(popover).getByRole('button', { name: /Assinatura parcial/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aditivo de UC' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() => expect(router.currentRoute.value.query.documento).toBe('aditivo'))
    expect(router.currentRoute.value.query.situacao).toBe('aguardando')
    expect(await screen.findByText('Documento: Aditivo de UC')).toBeInTheDocument()
    expect(await screen.findByText('Agropecuária Aurora')).toBeInTheDocument()
    expect(screen.queryByText('Comércio São Jorge')).not.toBeInTheDocument()
  })

  it('o menu muda com a situação e abre os signatários', async () => {
    await montarApp(api().fetchFn, '/associados/contratos')

    await fireEvent.click(await menuDe('Termo de Adesão — Posto Avenida'))
    expect(screen.getByRole('menuitem', { name: 'Copiar link (indisponível)' })).toBeDisabled()
    expect(screen.queryByRole('menuitem', { name: 'Cancelar solicitação' })).toBeNull()

    await fireEvent.click(await menuDe('Aditivo de UC — Ordenha — Agropecuária Aurora'))
    await fireEvent.click(screen.getByRole('menuitem', { name: 'Consultar signatários' }))
    const janela = await waitFor(() => janelaAberta())
    expect(within(janela).getByText('Assinou em 18/10/2026, 16:42')).toBeInTheDocument()
    expect(
      within(janela).getByText('Representante legal · ric***@aurora.com.br'),
    ).toBeInTheDocument()
  })

  it('cancela a solicitação em duas etapas e a linha passa a Cancelada', async () => {
    await montarApp(api().fetchFn, '/associados/contratos')

    await fireEvent.click(await menuDe('Aditivo de UC — Ordenha — Agropecuária Aurora'))
    await fireEvent.click(screen.getByRole('menuitem', { name: 'Cancelar solicitação' }))
    const etapa1 = await waitFor(() => janelaAberta())
    expect(within(etapa1).getByText('1 de 2 (parcial)')).toBeInTheDocument()
    const continuar = within(etapa1).getByRole('button', { name: /Continuar/ })
    expect(continuar).toBeDisabled()

    await fireEvent.update(
      within(etapa1).getByLabelText(/Motivo do cancelamento/),
      'Dados do documento incorretos',
    )
    await fireEvent.click(continuar)
    const etapa2 = await waitFor(() => {
      const j = janelaAberta()
      if (!within(j).queryByText('Confirmar cancelamento?')) throw new Error('Ainda na etapa 1.')
      return j
    })
    expect(
      within(etapa2).getByText(
        'A solicitação de assinatura do Aditivo de UC — Ordenha (Agropecuária Aurora) será cancelada. A assinatura já registrada perde efeito para este documento. O Termo de Adesão já assinado continua vigente.',
      ),
    ).toBeInTheDocument()

    await fireEvent.click(within(etapa2).getByRole('button', { name: /Cancelar solicitação/ }))
    expect(await screen.findByText('Solicitação de assinatura cancelada')).toBeInTheDocument()
    const linha = (await screen.findByText('Aditivo de UC — Ordenha')).closest('tr')!
    expect(await within(linha).findByText('Cancelada')).toBeInTheDocument()
    expect(
      await screen.findByRole('link', { name: /Aguardando assinatura\s*27/ }),
    ).toBeInTheDocument()
  })

  it('exporta todos os contratos; os resultados atuais só valem com busca ou filtro', async () => {
    await montarApp(api().fetchFn, '/associados/contratos')
    await screen.findByText('Mostrando 1–8 de 128 contratos')

    await fireEvent.click(screen.getByRole('button', { name: 'Exportar' }))
    const janela = await waitFor(() => janelaAberta())
    expect(await within(janela).findByText('128 registros')).toBeInTheDocument()
    expect(within(janela).getByRole('radio', { name: /Resultados da busca/ })).toBeDisabled()

    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    expect(
      await screen.findByText(
        'Arquivo “contratos-19-10-2026.xlsx” gerado com 128 registros. Download demonstrativo — nenhum arquivo real é baixado no protótipo.',
      ),
    ).toBeInTheDocument()
  })

  it('o documento só pode ser baixado depois de assinado', async () => {
    await montarApp(api().fetchFn, '/associados/contratos/4')
    await fireEvent.click(await screen.findByRole('button', { name: /Visualizar documento/ }))

    const janela = await waitFor(() => janelaAberta())
    expect(within(janela).getByText('ADITIVO DE INCLUSÃO DE UC')).toBeInTheDocument()
    expect(
      within(janela).getByText('Associado: Agropecuária Aurora · CNPJ 22.333.***/0001-55'),
    ).toBeInTheDocument()
    expect(within(janela).getByRole('button', { name: /Baixar documento assinado/ })).toBeDisabled()

    await fireEvent.click(within(janela).getByRole('button', { name: 'Próxima página' }))
    expect(within(janela).getByText('Página 2 de 3')).toBeInTheDocument()
  })
})

describe('Novo contrato', () => {
  async function ateConfirmacao() {
    await screen.findByText('Selecione o associado e as UCs')
    await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
    expect(await screen.findByText('Selecione o modelo interno')).toBeInTheDocument()
    // Os modelos internos vêm de GET /documentos/modelos.
    expect(await screen.findByText(/Versão 1 · inclusão de UC/)).toBeInTheDocument()
    for (const titulo of [
      'Confira os dados e as condições comerciais',
      'Confira a documentação e os signatários',
    ]) {
      await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
      expect(await screen.findByText(titulo)).toBeInTheDocument()
    }
    await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
    expect(
      await screen.findByText(/ADITIVO DE INCLUSÃO DE UNIDADE CONSUMIDORA/),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /Continuar/ }))
    expect(await screen.findByText('Confirme o envio para assinatura')).toBeInTheDocument()
  }

  it('só envia depois da conferência e o contrato aparece em Contratos aguardando assinatura', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados/contratos/novo')

    // UCs que já têm contrato assinado não podem ser marcadas.
    expect(await screen.findByRole('checkbox', { name: /Residência/ })).toBeDisabled()
    await ateConfirmacao()

    const enviar = screen.getByRole('button', { name: /Enviar para assinatura/ })
    expect(enviar).toBeDisabled()
    await fireEvent.click(screen.getByRole('checkbox', { name: /Conferi os dados/ }))
    await fireEvent.click(enviar)

    expect(await screen.findByText(/Documento enviado para assinatura/)).toBeInTheDocument()
    expect(
      screen.getByRole('heading', { name: 'Aditivo de UC — Sítio Boa Vista' }),
    ).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('link', { name: /Concluir/ }))
    await waitFor(() => expect(router.currentRoute.value.name).toBe('contratos'))
    expect(await screen.findByText('Aditivo de UC — Sítio Boa Vista')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Aguardando assinatura\s*29/ })).toBeInTheDocument()
  })

  it('falha no envio mantém o rascunho e permite tentar de novo', async () => {
    window.history.replaceState({}, '', '/?simular=falha-envio')
    await montarApp(api().fetchFn, '/associados/contratos/novo')
    await ateConfirmacao()

    await fireEvent.click(screen.getByRole('checkbox', { name: /Conferi os dados/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Enviar para assinatura/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O documento foi mantido como rascunho e nada foi enviado aos signatários.',
    )
    expect(screen.getAllByRole('button', { name: /Tentar novamente/ })).toHaveLength(2)
  })
})
