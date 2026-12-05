import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, problema, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const ADMIN = [
  'usinas:consultar',
  'usinas:cadastrar',
  'usinas:editar',
  'instituicoes:consultar',
  'instituicoes:cadastrar',
  'instituicoes:editar',
  'instituicoes:alterar-situacao',
]
const sessao =
  (permissoes = ADMIN) =>
  () =>
    jsonResponse(usuarioAtual('adm@x.br', permissoes))
const autor = { id: 1, nome: 'Pessoa adm@x.br' }

const SUL = { id: 2, codigo: 'INS-0002', nome: 'Investidor Sul', ativa: true }
const ANTIGO = { id: 3, codigo: 'INS-0003', nome: 'Fundo Antigo', ativa: false }

const pagina = (itens: unknown[]) =>
  jsonResponse({ itens, pagina: 0, tamanho: 20, totalItens: itens.length, totalPaginas: 1 })
const instituicoes = () =>
  pagina([
    { ...SUL, fazendas: 1, usinas: 2 },
    { ...ANTIGO, fazendas: 0, usinas: 0 },
  ])
/** Opções do seletor (só ativas) e dos filtros (`incluirInativas=true`). */
const opcoes = (_init?: RequestInit, url = '') =>
  jsonResponse(
    [SUL, ANTIGO]
      .filter((i) => i.ativa || url.includes('incluirInativas=true'))
      .map(({ id, nome, ativa }) => ({ id, nome, ativa })),
  )
const detalhe = (i: typeof SUL, versao = 4) => ({
  ...i,
  criadoEm: '2026-12-01T12:00:00Z',
  criadoPor: autor,
  atualizadoEm: '2026-12-01T12:00:00Z',
  atualizadoPor: autor,
  versao,
})

function fazenda(sobrescrever: Record<string, unknown> = {}) {
  return {
    id: 7,
    codigo: 'FZD-0007',
    nome: 'Fazenda Boa Vista',
    criadoEm: '2026-12-01T12:00:00Z',
    criadoPor: autor,
    atualizadoEm: '2026-12-01T12:00:00Z',
    atualizadoPor: autor,
    versao: 1,
    ...sobrescrever,
  }
}

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
})

describe('fazendas e instituição', () => {
  it('lista mostra a instituição ou "Sem instituição" e filtra pela API', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/instituicoes/opcoes': opcoes,
      'GET /api/v1/fazendas': () =>
        pagina([
          { id: 7, codigo: 'FZD-0007', nome: 'Boa Vista', instituicao: SUL, usinas: 2 },
          { id: 8, codigo: 'FZD-0008', nome: 'Sem Dono', usinas: 0 },
        ]),
    })
    await montarApp(fetchFn, '/fazendas')

    const linha = (await screen.findByText('Boa Vista')).closest('tr')!
    expect(within(linha).getByText('Investidor Sul')).toBeInTheDocument()
    const outra = screen.getByText('Sem Dono').closest('tr')!
    expect(within(outra).getByText('Sem instituição')).toBeInTheDocument()

    const filtro = screen.getByLabelText('Instituição')
    await screen.findByRole('option', { name: 'Fundo Antigo (inativa)' })
    await fireEvent.update(filtro, 'SEM')
    await waitFor(() =>
      expect(
        chamadas.some((c) => c.includes('/fazendas?') && c.includes('semInstituicao=true')),
      ).toBe(true),
    )
    await fireEvent.update(filtro, '2')
    await waitFor(() =>
      expect(chamadas.some((c) => c.includes('/fazendas?') && c.includes('instituicaoId=2'))).toBe(
        true,
      ),
    )
  })

  it('formulário envia a instituição e mostra o 409 de troca bloqueada', async () => {
    const corpos: Record<string, unknown>[] = []
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/instituicoes/opcoes': opcoes,
      'GET /api/v1/fazendas/7': () => jsonResponse(fazenda({ instituicao: ANTIGO })),
      'PUT /api/v1/fazendas/7': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        return problema(
          409,
          'TROCA_DE_INSTITUICAO_BLOQUEADA',
          'A instituição não pode ser trocada.',
        )
      },
    })
    await montarApp(fetchFn, '/fazendas/7/editar')

    const campo = await screen.findByLabelText(/Instituição \/ investidor/)
    // A atual, mesmo inativa, continua entre as opções e selecionada.
    await waitFor(() => expect(campo).toHaveValue('3'))
    expect(screen.getByRole('option', { name: 'Fundo Antigo (inativa)' })).toBeInTheDocument()
    await screen.findByRole('option', { name: 'Investidor Sul' })
    await fireEvent.update(campo, '2')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar fazenda' }))

    expect(await screen.findByText(/não pode ser trocada: há usina com UC/)).toBeInTheDocument()
    expect(corpos[0]).toMatchObject({ instituicaoId: 2, versao: 1 })
    expect(campo).toHaveValue('2')
  })
})

describe('tela de instituições', () => {
  it('cadastra, renomeia e mostra o 409 ao inativar instituição em uso', async () => {
    const corpos: Record<string, unknown>[] = []
    const { fetchFn, chamadas } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/instituicoes': instituicoes,
      'GET /api/v1/instituicoes/2': () => jsonResponse(detalhe(SUL)),
      'POST /api/v1/instituicoes': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        return jsonResponse(
          detalhe({ id: 9, codigo: 'INS-0009', nome: 'Nova Ltda', ativa: true }, 0),
          201,
        )
      },
      'PUT /api/v1/instituicoes/2': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        return jsonResponse(detalhe({ ...SUL, nome: 'Investidor Sul S.A.' }, 5))
      },
      'POST /api/v1/instituicoes/2/inativacao': () =>
        problema(409, 'INSTITUICAO_EM_USO', 'Instituição em uso.'),
    })
    await montarApp(fetchFn, '/instituicoes')

    const linha = (await screen.findByText('Investidor Sul', { selector: 'strong' })).closest('tr')!
    expect(within(linha).getByText('Ativa')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Nova instituição'), 'Nova Ltda')
    await fireEvent.click(screen.getByRole('button', { name: /Cadastrar/ }))
    expect(
      await screen.findByText('Instituição Nova Ltda (INS-0009) cadastrada.'),
    ).toBeInTheDocument()
    expect(corpos[0]).toEqual({ nome: 'Nova Ltda' })

    await fireEvent.click(within(linha).getByRole('button', { name: /Renomear/ }))
    await fireEvent.update(within(linha).getByLabelText(/Novo nome/), 'Investidor Sul S.A.')
    await fireEvent.click(within(linha).getByRole('button', { name: 'Salvar' }))
    expect(
      await screen.findByText('Instituição renomeada para Investidor Sul S.A..'),
    ).toBeInTheDocument()
    expect(corpos[1]).toEqual({ nome: 'Investidor Sul S.A.', versao: 4 })

    await fireEvent.click(
      within(screen.getByText('Investidor Sul', { selector: 'strong' }).closest('tr')!).getByRole(
        'button',
        {
          name: /Inativar/,
        },
      ),
    )
    expect(
      await screen.findByText(/não pode ser inativada: ainda há fazenda ou usina/),
    ).toBeInTheDocument()
    expect(chamadas).toContain('POST /api/v1/instituicoes/2/inativacao')
  })

  it('sem permissão de alteração só consulta', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['usinas:consultar', 'instituicoes:consultar']),
      'GET /api/v1/instituicoes': instituicoes,
    })
    await montarApp(fetchFn, '/instituicoes')
    await screen.findByText('Investidor Sul', { selector: 'strong' })
    expect(screen.queryByLabelText('Nova instituição')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Renomear/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Inativar/ })).not.toBeInTheDocument()
  })

  it('sem instituicoes:consultar a rota é negada', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['usinas:consultar']),
    })
    const { router } = await montarApp(fetchFn, '/instituicoes')
    await waitFor(() => expect(router.currentRoute.value.name).not.toBe('instituicoes'))
  })
})
