import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarContratosDemo } from '../contratos/contratos.mock'

// Contratos ainda não têm endpoint: as telas leem contratos.mock.ts e só a sessão vem da API.
const api = () =>
  apiFalsa({
    'GET /api/v1/auth/sessao': () =>
      jsonResponse(usuarioAtual('adm@x.br', ['associados:consultar'])),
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
  })
})

describe('Novo contrato', () => {
  async function ateConfirmacao() {
    await screen.findByText('Selecione o associado e as UCs')
    for (const titulo of [
      'Selecione o modelo interno',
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
