import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, problema, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const TODAS = [
  'usinas:consultar',
  'usinas:cadastrar',
  'usinas:editar',
  'usinas:consultar-historico',
  'vinculos-usina:consultar',
  'vinculos-usina:criar',
  'vinculos-usina:encerrar',
  'associados:consultar',
  'ucs:consultar',
  'instituicoes:consultar',
]

const INSTITUICAO = { id: 2, codigo: 'INS-0002', nome: 'Investidor Sul', ativa: true }

/** Opções do seletor (só ativas) e dos filtros (`incluirInativas=true`). */
const opcoes = (_init?: RequestInit, url = '') =>
  jsonResponse(
    [INSTITUICAO, { id: 3, codigo: 'INS-0003', nome: 'Fundo Antigo', ativa: false }]
      .filter((i) => i.ativa || url.includes('incluirInativas=true'))
      .map(({ id, nome, ativa }) => ({ id, nome, ativa })),
  )

const sessao =
  (permissoes = TODAS) =>
  () =>
    jsonResponse(usuarioAtual('adm@x.br', permissoes))

const autor = { id: 1, nome: 'Pessoa adm@x.br' }

function usina(sobrescrever: Record<string, unknown> = {}) {
  return {
    id: 5,
    codigo: 'USN-0005',
    nome: 'Usina Teste',
    cidade: 'Sidrolândia',
    uf: 'MS',
    instituicao: INSTITUICAO,
    instituicaoPelaFazenda: false,
    recebeNovosClientes: true,
    tags: [],
    ucsVinculadas: 0,
    associadosDistintos: 0,
    vinculosEncerrados: 0,
    criadoEm: '2026-10-29T12:00:00Z',
    criadoPor: autor,
    atualizadoEm: '2026-10-29T12:00:00Z',
    atualizadoPor: autor,
    versao: 0,
    ...sobrescrever,
  }
}

const uc = {
  id: 9,
  numero: '0001234',
  concessionariaNome: 'Energisa MS',
  associadoId: 7,
  associadoNome: 'Titular Teste',
  associadoTipo: 'PJ',
  associadoDocumentoMascarado: '11.222.***/0001-81',
}

function vinculo(sobrescrever: Record<string, unknown> = {}) {
  return {
    id: 3,
    usina: { id: 5, codigo: 'USN-0005', nome: 'Usina Teste' },
    uc,
    inicio: '2026-10-01',
    vigente: true,
    criadoEm: '2026-10-29T12:00:00Z',
    criadoPor: autor,
    versao: 0,
    ...sobrescrever,
  }
}

const paginaVazia = () =>
  jsonResponse({ itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 })

function corpoProblema(status: number, corpo: Record<string, unknown>) {
  return new Response(JSON.stringify({ status, ...corpo }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
  vi.restoreAllMocks()
})

describe('listagem de usinas', () => {
  it('usa filtros da URL e mostra só dados cadastrais', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['usinas:consultar']),
      'GET /api/v1/usinas': () =>
        jsonResponse({
          itens: [
            {
              id: 5,
              codigo: 'USN-0005',
              nome: 'Usina Teste',
              uf: 'MS',
              cidade: 'Terenos',
              ucsVinculadas: 2,
              associadosDistintos: 1,
              criadoEm: '2026-10-29T12:00:00Z',
            },
          ],
          pagina: 0,
          tamanho: 20,
          totalItens: 1,
          totalPaginas: 1,
        }),
    })
    await montarApp(fetchFn, '/usinas?busca=teste&uf=MS')

    expect(await screen.findByRole('link', { name: 'Usina Teste' })).toBeInTheDocument()
    expect(screen.getByText('Terenos/MS')).toBeInTheDocument()
    expect(screen.queryByText(/kWp/)).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Nova usina' })).not.toBeInTheDocument()
    const consulta = chamadas.find((c) => c.startsWith('GET /api/v1/usinas?'))
    expect(consulta).toContain('busca=teste')
    expect(consulta).toContain('uf=MS')
  })

  it('distingue vazio, sem resultados e erro; sessão expirada leva ao login', async () => {
    const vazia = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas': paginaVazia,
    })
    await montarApp(vazia.fetchFn, '/usinas')
    expect(await screen.findByText('Nenhuma usina cadastrada ainda')).toBeInTheDocument()

    const falha = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas': () => problema(503, 'X', 'x'),
    })
    await montarApp(falha.fetchFn, '/usinas?busca=x')
    expect(await screen.findByText(/A API está indisponível/)).toBeInTheDocument()

    const expirada = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas': () => problema(401, 'SESSAO_EXPIRADA', 'Sua sessão expirou.'),
    })
    const { router } = await montarApp(expirada.fetchFn, '/usinas')
    await waitFor(() => expect(router.currentRoute.value.name).toBe('entrar'))
  })
})

describe('listagem de usinas — overlays', () => {
  const resumo = (id: number, nome: string, cidade: string, uf: string, extra = {}) => ({
    id,
    codigo: `USN-000${id}`,
    nome,
    cidade,
    uf,
    recebeNovosClientes: true,
    ucsVinculadas: 1,
    associadosDistintos: 1,
    criadoEm: '2026-10-29T12:00:00Z',
    ...extra,
  })
  const pagina = (itens: unknown[]) =>
    jsonResponse({ itens, pagina: 0, tamanho: 10, totalItens: itens.length, totalPaginas: 1 })
  const api = () =>
    apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas': () =>
        pagina([
          resumo(1, 'Fazenda Araras', 'Sidrolândia', 'MS', {
            instituicao: INSTITUICAO,
            responsavel: { id: 4, nome: 'Pedro Costa' },
            potenciaKwp: 1200,
            marcaInversores: 'Fronius',
            quantidadeInversores: 4,
          }),
          resumo(2, 'Trevo', 'Rio Verde', 'GO'),
        ]),
      'GET /api/v1/usinas/localidades': () =>
        jsonResponse([
          { uf: 'GO', cidade: 'Rio Verde' },
          { uf: 'MS', cidade: 'Sidrolândia' },
        ]),
      'GET /api/v1/instituicoes/opcoes': opcoes,
    })

  it('mostra os dados do complemento e a instituição efetiva vindos da API', async () => {
    await montarApp(api().fetchFn, '/usinas')
    const linha = (await screen.findByRole('link', { name: 'Fazenda Araras' })).closest('tr')!
    expect(within(linha).getByText('Investidor Sul')).toBeInTheDocument()
    expect(within(linha).getByText('Pedro Costa')).toBeInTheDocument()
    expect(within(linha).getByText('1.200 kWp')).toBeInTheDocument()
    expect(within(linha).getByText('Fronius')).toBeInTheDocument()
    const outra = screen.getByRole('link', { name: 'Trevo' }).closest('tr')!
    expect(within(outra).getByText('Sem instituição')).toBeInTheDocument()
  })

  it('o popover filtra por UF, cidade, instituição e UCs vinculadas pela API', async () => {
    const { fetchFn, chamadas } = api()
    const { router } = await montarApp(fetchFn, '/usinas')
    await screen.findByRole('link', { name: 'Fazenda Araras' })

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de usinas' })
    await fireEvent.click(await within(popover).findByRole('button', { name: 'GO' }))
    await fireEvent.click(await within(popover).findByRole('button', { name: 'Rio Verde' }))
    // Cidades acompanham a UF escolhida.
    expect(within(popover).queryByRole('button', { name: 'Sidrolândia' })).not.toBeInTheDocument()
    // Instituição inativa continua no filtro, marcada.
    expect(
      await within(popover).findByRole('button', { name: 'Fundo Antigo (inativa)' }),
    ).toBeInTheDocument()
    await fireEvent.click(within(popover).getByRole('button', { name: 'Investidor Sul' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Sem UCs vinculadas' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() =>
      expect(router.currentRoute.value.query).toMatchObject({
        uf: 'GO',
        cidade: 'Rio Verde',
        instituicao: '2',
        ucs: 'SEM',
      }),
    )
    expect(await screen.findByText('Instituição: Investidor Sul')).toBeInTheDocument()
    await waitFor(() => {
      const consulta =
        chamadas.filter((c) => c.startsWith('GET /api/v1/usinas?')).slice(-1)[0] ?? ''
      expect(consulta).toContain('uf=GO')
      expect(consulta).toContain('cidade=Rio+Verde')
      expect(consulta).toContain('instituicaoId=2')
      expect(consulta).toContain('ucsVinculadas=SEM')
    })

    await fireEvent.click(screen.getByRole('button', { name: /Remover filtro Instituição/ }))
    await waitFor(() => expect(router.currentRoute.value.query.instituicao).toBeUndefined())
  })

  it('o menu da linha leva à edição e ao vínculo; exportar avisa por toast', async () => {
    await montarApp(api().fetchFn, '/usinas')
    await fireEvent.click(await screen.findByRole('button', { name: 'Ações de Trevo' }))
    expect(screen.getByRole('menuitem', { name: 'Editar informações' })).toHaveAttribute(
      'href',
      '/usinas/2?aba=informacoes&editar=1',
    )
    expect(screen.getByRole('menuitem', { name: 'Vincular unidade consumidora' })).toHaveAttribute(
      'href',
      '/usinas/2?aba=ucs&vincular=1',
    )

    await fireEvent.click(screen.getByRole('button', { name: 'Exportar' }))
    const janela = screen.getByRole('dialog', { name: 'Exportar' })
    expect(within(janela).getByRole('radio', { name: /Resultados atuais/ })).toBeChecked()
    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    expect(await screen.findByText('Exportação gerada')).toBeInTheDocument()
  })

  it('"Nova usina" sem nome mostra o erro sem enviar', async () => {
    const { fetchFn, chamadas } = api()
    await montarApp(fetchFn, '/usinas')
    await fireEvent.click(await screen.findByRole('button', { name: 'Nova usina' }))
    const janela = await screen.findByRole('dialog', { name: 'Nova usina' })
    await fireEvent.click(within(janela).getByRole('button', { name: 'Salvar usina' }))

    expect(
      within(janela).getByText('Corrija 2 campos obrigatórios para salvar.'),
    ).toBeInTheDocument()
    expect(within(janela).getByText('Informe o nome da usina.')).toBeInTheDocument()
    expect(within(janela).getByText('Sem fazenda, informe a instituição.')).toBeInTheDocument()
    expect(within(janela).getByLabelText(/Nome da usina/)).toHaveAttribute('aria-invalid', 'true')
    expect(chamadas.some((c) => c.startsWith('POST'))).toBe(false)
  })
})

describe('cadastro de usina', () => {
  it('aviso de nome parecido permite confirmar e mantém o preenchimento', async () => {
    const corpos: unknown[] = []
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/fazendas': paginaVazia,
      'GET /api/v1/usinas': paginaVazia,
      'POST /api/v1/usinas': (init) => {
        const corpo = JSON.parse(String(init?.body))
        corpos.push(corpo)
        if (!corpo.confirmarNomeRepetido) {
          return corpoProblema(409, {
            codigo: 'NOME_POSSIVEL_DUPLICIDADE',
            detail: 'Já existe cadastro com nome igual ou muito parecido.',
            campos: { nome: 'Já existe cadastro com nome igual ou muito parecido.' },
            existentes: [{ id: 2, codigo: 'USN-0002', nome: 'São Miguel' }],
          })
        }
        return jsonResponse(usina({ nome: 'Sao Miguel' }), 201)
      },
      'GET /api/v1/usinas/5': () => jsonResponse(usina({ nome: 'Sao Miguel' })),
      'GET /api/v1/instituicoes/opcoes': opcoes,
    })
    const { router } = await montarApp(fetchFn, '/usinas/nova')
    const janela = await screen.findByRole('dialog', { name: 'Nova usina' })
    expect(router.currentRoute.value.name).toBe('usinas')

    await fireEvent.update(within(janela).getByLabelText(/Nome da usina/), 'Sao Miguel')
    await fireEvent.update(within(janela).getByLabelText('Cidade'), 'Maracaju')
    await within(janela).findByRole('option', { name: 'Investidor Sul' })
    await fireEvent.update(within(janela).getByLabelText(/Instituição \/ investidor/), '2')
    await fireEvent.click(within(janela).getByRole('button', { name: 'Salvar usina' }))

    expect(
      await within(janela).findByText(
        /Já existe uma usina com nome semelhante: São Miguel \(USN-0002\)/,
      ),
    ).toBeInTheDocument()
    expect(within(janela).getByRole('link', { name: 'Ver usina existente' })).toHaveAttribute(
      'href',
      '/usinas/2',
    )
    expect(within(janela).getByLabelText(/Nome da usina/)).toHaveValue('Sao Miguel')
    expect(within(janela).getByLabelText('Cidade')).toHaveValue('Maracaju')

    await fireEvent.click(within(janela).getByRole('button', { name: 'Salvar mesmo assim' }))
    expect(await screen.findByText('Usina cadastrada')).toBeInTheDocument()
    expect(screen.getByText(/Sao Miguel \(USN-0005\) foi criada/)).toBeInTheDocument()
    await waitFor(() => expect(router.currentRoute.value.query.nova).toBeUndefined())
    expect(corpos).toHaveLength(2)
    expect(corpos[1]).toMatchObject({
      nome: 'Sao Miguel',
      cidade: 'Maracaju',
      instituicaoId: 2,
      confirmarNomeRepetido: true,
    })
  })

  it('usuário sem permissão de instituições cadastra usina sem fazenda escolhendo a instituição', async () => {
    const corpos: Record<string, unknown>[] = []
    const { fetchFn, chamadas } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(['usinas:consultar', 'usinas:cadastrar']),
      'GET /api/v1/usinas': paginaVazia,
      'GET /api/v1/instituicoes/opcoes': opcoes,
      'POST /api/v1/usinas': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        return jsonResponse(usina(), 201)
      },
    })
    await montarApp(fetchFn, '/usinas/nova')
    const janela = await screen.findByRole('dialog', { name: 'Nova usina' })
    await fireEvent.update(within(janela).getByLabelText(/Nome da usina/), 'Usina Parcial')
    // Só as ativas são oferecidas para escolha.
    await within(janela).findByRole('option', { name: 'Investidor Sul' })
    expect(within(janela).queryByRole('option', { name: /Fundo Antigo/ })).not.toBeInTheDocument()
    await fireEvent.update(within(janela).getByLabelText(/Instituição \/ investidor/), '2')
    await fireEvent.click(within(janela).getByRole('button', { name: 'Salvar usina' }))

    // O aviso de sucesso pode ter sobrado do teste anterior; o que vale é o envio.
    await waitFor(() => expect(corpos).toHaveLength(1))
    expect(corpos[0]).toMatchObject({ nome: 'Usina Parcial', instituicaoId: 2 })
    expect(chamadas).not.toContain('GET /api/v1/instituicoes')
    expect(screen.queryByRole('link', { name: 'Instituições' })).not.toBeInTheDocument()
  })

  it('422 de instituição obrigatória vindo da API aparece na janela', async () => {
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas': paginaVazia,
      'GET /api/v1/instituicoes/opcoes': opcoes,
      'POST /api/v1/usinas': () =>
        problema(422, 'INSTITUICAO_OBRIGATORIA', 'Usina sem fazenda precisa de instituição.'),
    })
    await montarApp(fetchFn, '/usinas/nova')
    const janela = await screen.findByRole('dialog', { name: 'Nova usina' })
    await fireEvent.update(within(janela).getByLabelText(/Nome da usina/), 'Sem instituição')
    await within(janela).findByRole('option', { name: 'Investidor Sul' })
    await fireEvent.update(within(janela).getByLabelText(/Instituição \/ investidor/), '2')
    await fireEvent.click(within(janela).getByRole('button', { name: 'Salvar usina' }))
    expect(
      await within(janela).findByText(/Usina sem fazenda precisa de instituição\. Escolha/),
    ).toBeInTheDocument()
  })

  it('conflito de versão preserva o texto e oferece recarga', async () => {
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/fazendas': paginaVazia,
      'GET /api/v1/usinas/5': () => jsonResponse(usina()),
      'PUT /api/v1/usinas/5': () => problema(409, 'CONFLITO_CONCORRENTE', 'Alterado.'),
    })
    await montarApp(fetchFn, '/usinas/5/editar')
    const nome = await screen.findByLabelText(/Nome da usina/)
    await waitFor(() => expect(nome).toHaveValue('Usina Teste'))
    await fireEvent.update(nome, 'Minha edição')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))

    expect(await screen.findByText(/alterada por outra pessoa/)).toBeInTheDocument()
    expect(screen.getByLabelText(/Nome da usina/)).toHaveValue('Minha edição')
    expect(screen.getByRole('button', { name: /Recarregar a versão atual/ })).toBeInTheDocument()
  })
})

describe('detalhe da usina e vínculos', () => {
  it('sem permissão de vínculos não mostra a aba de UCs nem ações', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['usinas:consultar']),
      'GET /api/v1/usinas/5': () => jsonResponse(usina({ ucsVinculadas: 3 })),
    })
    await montarApp(fetchFn, '/usinas/5?aba=ucs')

    expect(
      await screen.findByRole('heading', { name: 'Usina Teste', level: 1 }),
    ).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Visão geral' })).toHaveAttribute(
      'aria-selected',
      'true',
    )
    expect(screen.queryByRole('tab', { name: /Unidades consumidoras/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Editar informações' })).not.toBeInTheDocument()
    expect(chamadas.some((c) => c.includes('/vinculos'))).toBe(false)
    expect(screen.getByText(/Não indicam produção/)).toBeInTheDocument()
  })

  it('vincula UC existente, bloqueia UC de outra usina e atualiza os dados', async () => {
    let vinculada = false
    const corpos: unknown[] = []
    const { fetchFn, chamadas } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas/5': () => jsonResponse(usina({ ucsVinculadas: vinculada ? 1 : 0 })),
      'GET /api/v1/usinas/5/vinculos': () =>
        jsonResponse({
          itens: vinculada ? [vinculo()] : [],
          pagina: 0,
          tamanho: 20,
          totalItens: vinculada ? 1 : 0,
          totalPaginas: vinculada ? 1 : 0,
        }),
      'GET /api/v1/vinculos-usina/ucs-candidatas': () =>
        jsonResponse([
          { uc },
          {
            uc: { ...uc, id: 10, numero: '0009999', associadoNome: 'Outro Titular' },
            vinculoVigente: {
              vinculoId: 1,
              usina: { id: 8, codigo: 'USN-0008', nome: 'Outra Usina' },
              inicio: '2026-09-01',
              criadoEm: '2026-09-01T12:00:00Z',
              criadoPor: { id: 4, nome: 'Pedro Costa' },
            },
          },
        ]),
      'POST /api/v1/usinas/5/vinculos': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        vinculada = true
        return jsonResponse(vinculo(), 201)
      },
    })
    await montarApp(fetchFn, '/usinas/5?aba=ucs')

    expect(await screen.findByText('Nenhuma UC vinculada a esta usina')).toBeInTheDocument()
    await fireEvent.click(
      within(screen.getByRole('tabpanel')).getByRole('button', {
        name: 'Vincular unidade consumidora',
      }),
    )
    const janela = await screen.findByRole('dialog', { name: 'Vincular unidade consumidora' })
    expect(within(janela).getByRole('button', { name: 'Continuar' })).toBeDisabled()
    await fireEvent.update(within(janela).getByRole('searchbox', { name: 'Buscar UC' }), 'Titular')

    // A UC de outra usina leva ao aviso de conflito, sem alterar nada.
    await fireEvent.click(
      await within(janela).findByRole('button', { name: /UC 0009999/ }, { timeout: 2000 }),
    )
    expect(
      await screen.findByRole('dialog', { name: 'Esta UC já tem vínculo com outra usina' }),
    ).toBeInTheDocument()
    expect(screen.getByText('Outra Usina (USN-0008)')).toBeInTheDocument()
    expect(screen.getByText('Pedro Costa')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Voltar à busca' }))

    await fireEvent.click(await screen.findByRole('button', { name: /UC 0001234/ }))
    await fireEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(screen.getByText('Nenhuma usina')).toBeInTheDocument()
    expect(screen.getByText('Usina Teste (USN-0005)')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Confirmar vínculo' }))

    expect(await screen.findByText('UC vinculada')).toBeInTheDocument()
    expect(corpos[0]).toEqual({ ucId: 9, inicio: new Date().toLocaleDateString('sv-SE') })
    const tabela = await screen.findByRole('table')
    expect(within(tabela).getByText('0001234')).toBeInTheDocument()
    expect(within(tabela).getByText('Titular Teste')).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.getByRole('tab', { name: 'Unidades consumidoras (1)' })).toBeInTheDocument(),
    )
    expect(
      chamadas.filter((c) => c.startsWith('GET /api/v1/usinas/5/vinculos')).length,
    ).toBeGreaterThan(1)
  })

  it('a aba de UCs busca, filtra e pagina pela API', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas/5': () => jsonResponse(usina({ ucsVinculadas: 25 })),
      'GET /api/v1/usinas/5/vinculos': () =>
        jsonResponse({
          itens: [vinculo()],
          pagina: 0,
          tamanho: 10,
          totalItens: 25,
          totalPaginas: 3,
        }),
    })
    await montarApp(fetchFn, '/usinas/5?aba=ucs')
    await screen.findByRole('row', { name: /UC 0001234/ })
    const ultima = () =>
      chamadas.filter((c) => c.startsWith('GET /api/v1/usinas/5/vinculos?')).slice(-1)[0] ?? ''
    expect(ultima()).toContain('pagina=0')
    expect(ultima()).toContain('tamanho=10')

    const busca = screen.getByRole('searchbox', { name: 'Buscar UCs da usina' })
    await fireEvent.update(busca, 'Titular')
    await fireEvent.submit(busca.closest('form')!)
    await waitFor(() => expect(ultima()).toContain('busca=Titular'))

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de UCs da usina' })
    await fireEvent.click(within(popover).getByRole('button', { name: 'Energisa MS' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))
    await waitFor(() => expect(ultima()).toContain('concessionaria=ENERGISA_MS'))
  })

  it('encerramento exige confirmação e mostra erro do motivo no campo', async () => {
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(true)
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/usinas/5': () => jsonResponse(usina({ ucsVinculadas: 1 })),
      'GET /api/v1/usinas/5/vinculos': () =>
        jsonResponse({
          itens: [vinculo()],
          pagina: 0,
          tamanho: 20,
          totalItens: 1,
          totalPaginas: 1,
        }),
      'POST /api/v1/usinas/5/vinculos/3/encerramento': () =>
        corpoProblema(400, {
          codigo: 'DADOS_INVALIDOS',
          detail: 'Informe o motivo do encerramento (mínimo 5 caracteres).',
          campos: { motivo: 'Informe o motivo do encerramento (mínimo 5 caracteres).' },
        }),
    })
    await montarApp(fetchFn, '/usinas/5?aba=ucs')

    // A linha abre o detalhe da UC; o encerramento fica no fim do painel.
    await fireEvent.click(await screen.findByRole('row', { name: /UC 0001234/ }))
    const painel = await screen.findByRole('dialog', { name: 'UC 0001234' })
    expect(within(painel).getByText('Usina Teste (USN-0005)')).toBeInTheDocument()
    await fireEvent.click(within(painel).getByRole('button', { name: 'Encerrar vínculo da UC' }))
    await fireEvent.update(screen.getByLabelText(/Motivo/), 'abc')
    await fireEvent.click(screen.getByRole('button', { name: 'Encerrar vínculo' }))

    expect(confirmar).toHaveBeenCalled()
    const motivo = screen.getByLabelText(/Motivo/)
    await waitFor(() => expect(motivo).toHaveAttribute('aria-invalid', 'true'))
    expect(motivo).toHaveValue('abc')
  })
})

describe('ficha do associado', () => {
  const ficha = {
    id: 7,
    tipo: 'PJ',
    documento: '11.222.333/0001-81',
    nome: 'Titular Teste',
    contatos: [],
    quantidadeUcs: 1,
    endereco: {},
    comunicacao: { relatorioEmail: false, relatorioWhatsapp: false, acessoPortal: false },
    responsaveis: [],
    compartilhadoCom: [],
    tags: [],
    camposPersonalizados: [],
    criadoEm: '2026-10-29T12:00:00Z',
    criadoPor: autor,
    atualizadoEm: '2026-10-29T12:00:00Z',
    atualizadoPor: autor,
    versao: 0,
  }
  const ucsDoAssociado = () =>
    jsonResponse([
      {
        id: 9,
        associadoId: 7,
        concessionaria: 'ENERGISA_MS',
        concessionariaNome: 'Energisa MS',
        numero: '0001234',
        criadoEm: '2026-10-29T12:00:00Z',
        atualizadoEm: '2026-10-29T12:00:00Z',
        versao: 0,
      },
    ])

  it('mostra a usina da UC e o histórico do vínculo, sem link sem permissão de usinas', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao([
        'associados:consultar',
        'ucs:consultar',
        'vinculos-usina:consultar',
      ]),
      'GET /api/v1/associados/7': () => jsonResponse(ficha),
      'GET /api/v1/associados/7/ucs': ucsDoAssociado,
      'GET /api/v1/associados/7/vinculos-usina': () =>
        jsonResponse([
          vinculo(),
          vinculo({
            id: 2,
            usina: { id: 4, codigo: 'USN-0004', nome: 'Usina Antiga' },
            vigente: false,
            inicio: '2026-01-01',
            fim: '2026-10-01',
            motivoEncerramento: 'Troca de usina',
            encerradoPor: autor,
          }),
        ]),
    })
    await montarApp(fetchFn, '/associados/7?aba=ucs')

    // AD-02: a geradora da UC é a do vínculo vigente.
    expect(await screen.findByRole('columnheader', { name: 'Geradora' })).toBeInTheDocument()
    expect((await screen.findAllByText('Usina Teste')).length).toBeGreaterThan(0)
    expect(screen.queryByRole('link', { name: 'Usina Teste' })).not.toBeInTheDocument()

    // O vínculo encerrado, com o motivo, fica na linha do tempo do Histórico.
    await fireEvent.click(screen.getByRole('tab', { name: 'Histórico' }))
    expect(await screen.findByText(/Usina Antiga · Motivo: Troca de usina/)).toBeInTheDocument()
  })

  it('sem permissão de vínculos não consulta nem mostra usinas', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['associados:consultar', 'ucs:consultar']),
      'GET /api/v1/associados/7': () => jsonResponse(ficha),
      'GET /api/v1/associados/7/ucs': ucsDoAssociado,
    })
    await montarApp(fetchFn, '/associados/7?aba=ucs')

    expect(await screen.findByText('0001234')).toBeInTheDocument()
    expect(screen.queryByText(/Usina \(vínculo cadastral\)/)).not.toBeInTheDocument()
    expect(screen.queryByText('Vínculos com usinas')).not.toBeInTheDocument()
    expect(chamadas.some((c) => c.includes('vinculos-usina'))).toBe(false)
  })
})
