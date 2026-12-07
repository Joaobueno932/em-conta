import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const TRATA = [
  'associados:consultar',
  'associados:consultar-historico',
  'pendencias:consultar',
  'pendencias:tratar',
  'equipe:consultar',
]
const eu = { id: 1, nome: 'Pessoa adm@x.br' }

const pendencia = (s: Record<string, unknown> = {}) => ({
  id: 10,
  associado: { id: 7, nome: 'João Pedro Almeida', tipo: 'PF' },
  categoria: 'DOCUMENTACAO',
  descricao: 'Documento de identificação com foto ausente',
  automatica: true,
  regra: 'DOCUMENTO_OBRIGATORIO',
  referencia: 'IDENTIFICACAO',
  situacao: 'ABERTA',
  identificadaEm: '2026-12-05T13:00:00Z',
  versao: 0,
  ...s,
})
const pagina = (
  itens: unknown[],
  contagens = { abertas: 3, associados: 2, documentos: 1, ucs: 0 },
) =>
  jsonResponse({
    itens,
    pagina: 0,
    tamanho: 8,
    totalItens: itens.length,
    totalPaginas: itens.length ? 1 : 0,
    contagens,
  })
const ABERTAS = [
  pendencia(),
  pendencia({
    id: 11,
    associado: { id: 8, nome: 'Maria Eduarda Lopes', tipo: 'PF' },
    categoria: 'CONTATO',
    descricao: 'Sem meio de contato (telefone ou e-mail)',
    regra: 'SEM_MEIO_DE_CONTATO',
    referencia: undefined,
  }),
  pendencia({
    id: 12,
    associado: { id: 9, nome: 'Lucas Henrique Santos', tipo: 'PF' },
    categoria: 'DUPLICIDADE',
    descricao: 'Documento igual ao do cadastro de Lucas H. Santos',
    regra: 'DOCUMENTO_DUPLICADO',
    referencia: '19',
    responsavel: eu,
  }),
]

function api(permissoes = TRATA, extras: Parameters<typeof apiFalsa>[0] = {}) {
  const urls: string[] = []
  const falsa = apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/pendencias': (_init, url) => {
      urls.push(String(url))
      return String(url).includes('situacao=RESOLVIDA')
        ? pagina([
            pendencia({
              id: 3,
              situacao: 'RESOLVIDA',
              resolvidaEm: '2026-12-04T15:00:00Z',
              resolvidaPor: eu,
            }),
          ])
        : pagina(ABERTAS)
    },
    'GET /api/v1/associados': () =>
      jsonResponse({ itens: [], pagina: 0, tamanho: 100, totalItens: 0, totalPaginas: 0 }),
    'GET /api/v1/equipe': () => jsonResponse([{ ...eu, perfis: ['Administrador'] }]),
    'GET /api/v1/historico': () =>
      jsonResponse({ itens: [], pagina: 0, tamanho: 9, totalItens: 0, totalPaginas: 0 }),
    ...extras,
  })
  return { ...falsa, urls }
}

afterEach(() => window.history.replaceState({}, '', '/'))

describe('Pendências cadastrais pela API (M7)', () => {
  it('mostra os indicadores e as pendências em aberto; o indicador de documentos filtra pela API', async () => {
    const { fetchFn, urls } = api()
    const { router } = await montarApp(fetchFn, '/associados/pendencias')

    expect(await screen.findByText('João Pedro Almeida')).toBeInTheDocument()
    expect(screen.getByText('pessoas distintas').previousElementSibling).toHaveTextContent('2')
    expect(screen.getAllByText('Sem responsável').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByRole('link', { name: /Documentos pendentes/ }))
    await waitFor(() => expect(router.currentRoute.value.query.categoria).toBe('documentacao'))
    await waitFor(() => expect(urls[urls.length - 1]).toContain('categoria=DOCUMENTACAO'))
  })

  it('a aba Resolvidas mostra quem resolveu e quando', async () => {
    await montarApp(api().fetchFn, '/associados/pendencias?aba=resolvidas')
    const linha = (await screen.findByText('João Pedro Almeida')).closest('tr')!
    expect(within(linha).getByText('04/12/2026')).toBeInTheDocument()
    expect(within(linha).getByText('Pessoa adm@x.br')).toBeInTheDocument()
  })

  it('sem meio de contato: o painel cadastra o telefone e a pendência fecha sozinha (RV-C)', async () => {
    let resolvida = false
    const contatos: unknown[] = []
    const detalhe = () => ({
      pendencia: ABERTAS[1] as Record<string, unknown>,
      eventos: [
        {
          tipo: 'IDENTIFICADA',
          detalhe: 'Regra SEM_MEIO_DE_CONTATO',
          ocorridoEm: '2026-12-05T13:00:00Z',
        },
      ],
      cadastros: [],
    })
    await montarApp(
      api(TRATA, {
        'GET /api/v1/pendencias/11': () => {
          const d = detalhe()
          return jsonResponse(
            resolvida
              ? {
                  ...d,
                  pendencia: {
                    ...d.pendencia,
                    situacao: 'RESOLVIDA',
                    resolvidaEm: '2026-12-06T12:00:00Z',
                    resolucao: 'A regra deixou de valer depois da mudança no cadastro.',
                  },
                }
              : d,
          )
        },
        'POST /api/v1/associados/8/contatos': (init) => {
          contatos.push(JSON.parse(String(init?.body)))
          resolvida = true
          return jsonResponse({ id: 1 }, 201)
        },
      }).fetchFn,
      '/associados/pendencias?revisar=11',
    )
    const campo = await screen.findByLabelText(/Telefone ou e-mail/)
    await fireEvent.update(campo, '123')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar contato' }))
    expect(await screen.findByText(/Informe o telefone com DDD/)).toBeInTheDocument()
    await fireEvent.update(campo, '(67) 99999-0000')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar contato' }))
    expect(await screen.findByText(/Resolvida em .* por Sistema/)).toBeInTheDocument()
    expect(contatos).toEqual([{ nome: 'Maria Eduarda Lopes', telefone: '(67) 99999-0000' }])
  })

  it('duplicidade: corrige o CPF só pela pendência, com motivo (RV-X)', async () => {
    const corpos: unknown[] = []
    await montarApp(
      api(TRATA, {
        'GET /api/v1/pendencias/12': () =>
          jsonResponse({
            pendencia: ABERTAS[2],
            eventos: [],
            cadastros: [
              {
                id: 19,
                nome: 'Lucas H. Santos',
                documentoMascarado: '123.***.***-09',
                cadastradoEm: '2026-11-01T12:00:00Z',
                ucs: 1,
              },
              {
                id: 9,
                nome: 'Lucas Henrique Santos',
                documentoMascarado: '987.***.***-10',
                cadastradoEm: '2026-12-01T12:00:00Z',
                ucs: 0,
              },
            ],
          }),
        'POST /api/v1/pendencias/12/correcao-documento': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          return jsonResponse({
            pendencia: {
              ...ABERTAS[2],
              situacao: 'RESOLVIDA',
              resolvidaEm: '2026-12-06T12:00:00Z',
              resolvidaPor: eu,
              resolucao: 'CPF digitado errado',
              versao: 1,
            },
            eventos: [],
            cadastros: [],
          })
        },
      }).fetchFn,
      '/associados/pendencias?revisar=12',
    )
    expect(await screen.findByText('Registros em conflito')).toBeInTheDocument()
    expect(screen.getByText('123.***.***-09')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Corrigir CPF/CNPJ' }))
    await fireEvent.update(screen.getByLabelText(/CPF correto/), '111.444.777-35')
    await fireEvent.update(screen.getByRole('textbox', { name: /^Motivo/ }), 'CPF digitado errado')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar correção' }))
    expect(await screen.findByText(/CPF digitado errado/)).toBeInTheDocument()
    expect(corpos).toEqual([
      { versao: 0, documento: '111.444.777-35', motivo: 'CPF digitado errado' },
    ])
  })

  it('sem pendencias:tratar não abre nem trata pendência', async () => {
    await montarApp(
      api(['associados:consultar', 'pendencias:consultar'], {
        'GET /api/v1/pendencias/10': () =>
          jsonResponse({ pendencia: ABERTAS[0], eventos: [], cadastros: [] }),
      }).fetchFn,
      '/associados/pendencias?revisar=10',
    )
    expect(
      await screen.findByText('Documento de identificação com foto ausente', {
        selector: 'p, span, strong',
      }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Abrir pendência' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Enviar documento' })).not.toBeInTheDocument()
  })

  it('abre pendência manual com responsável', async () => {
    const corpos: unknown[] = []
    await montarApp(
      api(TRATA, {
        'GET /api/v1/associados': () =>
          jsonResponse({
            itens: [{ id: 7, nome: 'João Pedro Almeida', tipo: 'PF' }],
            pagina: 0,
            tamanho: 100,
            totalItens: 1,
            totalPaginas: 1,
          }),
        'POST /api/v1/pendencias': (init) => {
          corpos.push(JSON.parse(String(init?.body)))
          return jsonResponse(
            {
              pendencia: pendencia({
                id: 30,
                automatica: false,
                regra: undefined,
                categoria: 'CADASTRO',
                descricao: 'Endereço incompleto',
              }),
              eventos: [],
              cadastros: [],
            },
            201,
          )
        },
      }).fetchFn,
      '/associados/pendencias',
    )
    await fireEvent.click(await screen.findByRole('button', { name: 'Abrir pendência' }))
    const janela = await screen.findByRole('dialog')
    await within(janela).findByRole('option', { name: 'João Pedro Almeida' })
    await fireEvent.update(within(janela).getByLabelText(/^Associado/), '7')
    await fireEvent.update(within(janela).getByLabelText(/^Categoria/), 'CADASTRO')
    await fireEvent.update(within(janela).getByLabelText(/^Descrição/), 'Endereço incompleto')
    await fireEvent.update(within(janela).getByLabelText(/^Responsável/), '1')
    await fireEvent.click(within(janela).getByRole('button', { name: 'Abrir pendência' }))
    expect(await screen.findByText('Pendência aberta')).toBeInTheDocument()
    expect(corpos).toEqual([
      { associadoId: 7, categoria: 'CADASTRO', descricao: 'Endereço incompleto', responsavelId: 1 },
    ])
  })
})
