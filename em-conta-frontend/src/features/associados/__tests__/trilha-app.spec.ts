import { describe, expect, it } from 'vitest'

import { FILTROS_LINHA } from '../detalhe/linha-do-tempo.mock'
import { eventoDaTrilha } from '../portal/trilha-app'

describe('Trilha do app do cliente na linha do tempo', () => {
  const nomes = new Map([[11, 'Rita Representante']])

  it('vira evento do filtro "App do cliente", com a pessoa e a referência', () => {
    const e = eventoDaTrilha(
      {
        id: 3,
        contaId: 11,
        acao: 'BOLETO_BAIXADO',
        referencia: 'cobrança 42',
        ocorridoEm: '2026-12-08T12:00:00Z',
      },
      nomes,
    )
    expect(e.tipo).toBe('APP')
    expect(e.filtros).toEqual(['app'])
    expect(e.texto).toBe('Rita Representante baixou um boleto pelo app (cobrança 42)')
    expect(FILTROS_LINHA.map((f) => f.rotulo)).toContain('App do cliente')
  })

  it('cobre login, termos, chamados e pedidos; pessoa fora da lista aparece pelo número', () => {
    const texto = (acao: string, contaId: number | undefined = 99) =>
      eventoDaTrilha({ id: 1, contaId, acao, ocorridoEm: '2026-12-08T12:00:00Z' }, nomes).texto
    expect(texto('LOGIN')).toBe('Pessoa #99 entrou no app')
    expect(texto('TERMOS_ACEITOS')).toContain('aceitou os termos de uso')
    expect(texto('CHAMADO_ABERTO')).toContain('abriu um chamado pelo app')
    expect(texto('ALTERACAO_CADASTRAL_SOLICITADA')).toContain('pediu alteração cadastral')
    const semConta = eventoDaTrilha(
      { id: 2, acao: 'AUTOCADASTRO_CODIGO_ENVIADO', ocorridoEm: '2026-12-08T12:00:00Z' },
      nomes,
    ).texto
    expect(semConta).toBe('Código do autocadastro enviado ao contato do associado')
  })
})
