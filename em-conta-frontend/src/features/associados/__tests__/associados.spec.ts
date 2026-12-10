import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, problema, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { cnpjValido, cpfValido, formatarDocumento } from '../documento'

const PERMISSOES_ASSOCIADOS = [
  'associados:consultar',
  'associados:cadastrar',
  'associados:editar',
  'associados:consultar-historico',
  'ucs:consultar',
  'ucs:cadastrar',
  'ucs:editar',
]

const sessao =
  (permissoes = PERMISSOES_ASSOCIADOS) =>
  () =>
    jsonResponse(usuarioAtual('adm@x.br', permissoes))

const autor = { id: 1, nome: 'Pessoa adm@x.br' }

function associado(sobrescrever: Record<string, unknown> = {}) {
  return {
    id: 7,
    tipo: 'PJ',
    documento: '12.ABC.345/01DE-35',
    nome: 'Agropecuária Aurora Ltda.',
    nomeFantasia: 'Aurora',
    contatos: [{ id: 3, nome: 'Ricardo', email: 'ricardo@aurora.com.br', versao: 0 }],
    quantidadeUcs: 0,
    endereco: {},
    comunicacao: { relatorioEmail: false, relatorioWhatsapp: false, acessoPortal: false },
    responsaveis: [],
    compartilhadoCom: [],
    tags: [],
    camposPersonalizados: [],
    criadoEm: '2026-10-28T12:00:00Z',
    criadoPor: autor,
    atualizadoEm: '2026-10-28T12:00:00Z',
    atualizadoPor: autor,
    versao: 0,
    ...sobrescrever,
  }
}

function pagina(itens: unknown[], total = itens.length) {
  return jsonResponse({ itens, pagina: 0, tamanho: 20, totalItens: total, totalPaginas: 1 })
}

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
  vi.restoreAllMocks()
})

describe('documentos no navegador', () => {
  it('valida CPF e CNPJ, inclusive alfanumérico, sem depender da pontuação', () => {
    expect(cpfValido('529.982.247-25')).toBe(true)
    expect(cpfValido('52998224724')).toBe(false)
    expect(cpfValido('111.111.111-11')).toBe(false)
    expect(cnpjValido('11.222.333/0001-81')).toBe(true)
    expect(cnpjValido('12.abc.345/01de-35')).toBe(true)
    expect(cnpjValido('12ABC34501DE36')).toBe(false)
    expect(formatarDocumento('PJ', '12abc34501de35')).toBe('12.ABC.345/01DE-35')
    expect(formatarDocumento('PF', '5299822')).toBe('5299822')
  })
})

describe('visão geral de associados (AS-01)', () => {
  it('soma total, PF e PJ pela API e deixa a situação do cliente em "—"', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['associados:consultar']),
      'GET /api/v1/associados': (_init, url) => {
        const tipo = new URL(url ?? '', 'http://x').searchParams.get('tipo')
        const recente = {
          id: 3,
          tipo: 'PF',
          documentoMascarado: '654.***.987-00',
          nome: 'Juliana Martins Rocha',
          quantidadeUcs: 1,
          responsaveis: [],
          criadoEm: '2026-10-17T12:00:00Z',
        }
        return pagina([recente], tipo === 'PF' ? 214 : tipo === 'PJ' ? 426 : 640)
      },
    })
    await montarApp(fetchFn, '/associados/visao-geral')

    const total = await screen.findByRole('link', { name: /Total de associados/ })
    await waitFor(() => expect(total).toHaveTextContent('640'))
    await waitFor(() => expect(total).toHaveTextContent('214 PF · 426 PJ'))
    expect(screen.getByRole('link', { name: /^Ativos/ })).toHaveTextContent('—')
    expect(screen.getByRole('link', { name: 'Juliana Martins Rocha' })).toBeInTheDocument()
    expect(chamadas.some((c) => c.includes('ordenacao=CADASTRO_RECENTE'))).toBe(true)
  })
})

describe('listagem de associados', () => {
  it('lê filtros e página da URL e mantém-nos na consulta', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados': () =>
        pagina([
          {
            id: 7,
            tipo: 'PJ',
            documentoMascarado: '12.ABC.***/01DE-35',
            nome: 'Agropecuária Aurora Ltda.',
            quantidadeUcs: 2,
            responsaveis: [{ id: 4, nome: 'Pedro Costa' }],
            criadoEm: '2026-10-28T12:00:00Z',
          },
        ]),
    })
    await montarApp(fetchFn, '/associados?busca=aurora&tipo=PJ&pagina=2')

    expect(
      await screen.findByRole('link', { name: 'Agropecuária Aurora Ltda.' }),
    ).toBeInTheDocument()
    expect(screen.getByText('12.ABC.***/01DE-35')).toBeInTheDocument()
    expect(screen.getByText('Pedro Costa')).toBeInTheDocument()
    const consulta = chamadas.find((c) => c.startsWith('GET /api/v1/associados?'))
    expect(consulta).toContain('busca=aurora')
    expect(consulta).toContain('tipo=PJ')
    expect(consulta).toContain('pagina=2')
    expect(screen.getByRole('searchbox', { name: 'Buscar associados' })).toHaveValue('aurora')
  })

  it('distingue lista vazia, busca sem resultados e erro', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['associados:consultar']),
      'GET /api/v1/associados': () => pagina([]),
    })
    await montarApp(fetchFn, '/associados?busca=ninguem')
    expect(await screen.findByText('Nenhum associado encontrado')).toBeInTheDocument()
    expect(
      screen.getByText(
        'Não há resultados para “ninguem”. Confira a grafia ou busque pelo CPF/CNPJ.',
      ),
    ).toBeInTheDocument()
    // O "×" do campo e o botão do estado vazio limpam a mesma busca.
    expect(screen.getAllByRole('button', { name: 'Limpar busca' })).toHaveLength(2)
    expect(screen.queryByRole('link', { name: 'Novo associado' })).not.toBeInTheDocument()

    const falha = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['associados:consultar']),
      'GET /api/v1/associados': () => problema(503, 'INDISPONIVEL', 'x'),
    })
    await montarApp(falha.fetchFn, '/associados')
    expect(await screen.findByText('Não foi possível carregar os associados')).toBeInTheDocument()
    expect(
      screen.getByText(
        'Houve uma falha na comunicação com o servidor. Seus dados não foram alterados.',
      ),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument()
  })

  it('mostra as colunas das pranchas com "—" onde a API não tem o dado e destaca o recém-criado', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['associados:consultar']),
      'GET /api/v1/associados': () =>
        pagina([
          {
            id: 9,
            tipo: 'PF',
            documentoMascarado: '741.***.258-00',
            nome: 'Lúcia Prado Nogueira',
            quantidadeUcs: 0,
            responsaveis: [],
            criadoEm: '2026-10-28T12:00:00Z',
          },
        ]),
    })
    await montarApp(fetchFn, '/associados?ordenacao=CADASTRO_RECENTE&destaque=9')

    const link = await screen.findByRole('link', { name: 'Lúcia Prado Nogueira' })
    const colunas = screen.getAllByRole('columnheader').map((c) => c.textContent?.trim())
    expect(colunas.slice(0, 8)).toEqual([
      expect.stringContaining('Associado'),
      'Tipo',
      'CPF/CNPJ',
      'UCs',
      'Usina (vínculo)',
      'Situação do cliente',
      'Pendências',
      'Responsável',
    ])
    const linha = link.closest('tr')!
    expect(linha).toHaveClass('destacada')
    const celulas = within(linha)
      .getAllByRole('cell')
      .map((c) => c.textContent?.trim())
    expect(celulas.slice(4, 8)).toEqual(['—', '—', '—', '—'])
  })

  it('sessão expirada durante o uso leva ao login e descarta os dados', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados': () =>
        problema(401, 'SESSAO_EXPIRADA', 'Sua sessão expirou. Entre novamente.'),
    })
    const { router, queryClient } = await montarApp(fetchFn, '/associados')

    await waitFor(() => expect(router.currentRoute.value.name).toBe('entrar'))
    expect(router.currentRoute.value.query).toMatchObject({ motivo: 'expirada' })
    expect(queryClient.getQueryCache().findAll({ queryKey: ['associados'] })).toHaveLength(0)
  })
})

describe('cadastro de associado', () => {
  it('mostra erros do servidor nos campos certos e mantém o preenchimento', async () => {
    let liberar: (r: Response) => void = () => {}
    const { fetchFn, chamadas } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'POST /api/v1/associados': () => new Promise<Response>((resolve) => (liberar = resolve)),
    })
    await montarApp(fetchFn, '/associados/novo')

    await fireEvent.update(await screen.findByLabelText(/Nome completo/), 'Lúcia Prado')
    await fireEvent.update(screen.getByLabelText(/^CPF/), '529.982.247-25')
    await fireEvent.update(screen.getByLabelText('Telefone (WhatsApp)'), '(67) 99812-3344')

    const salvar = screen.getByRole('button', { name: 'Salvar associado' })
    await fireEvent.click(salvar)
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvando…' })).toBeDisabled())
    // Segundo clique durante o envio não gera nova requisição.
    await fireEvent.click(screen.getByRole('button', { name: 'Salvando…' }))
    expect(chamadas.filter((c) => c === 'POST /api/v1/associados')).toHaveLength(1)

    liberar(
      new Response(
        JSON.stringify({
          status: 400,
          codigo: 'DADOS_INVALIDOS',
          detail: 'Informe um e-mail ou um telefone.',
          campos: { 'contatos[0].email': 'Informe um e-mail ou um telefone.' },
        }),
        { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    )

    const email = await screen.findByLabelText('E-mail')
    await waitFor(() => expect(email).toHaveAttribute('aria-invalid', 'true'))
    expect(email).toHaveAccessibleDescription('Informe um e-mail ou um telefone.')
    expect(screen.getByText('Corrija 1 campo para salvar o cadastro.')).toBeInTheDocument()
    expect(screen.getByLabelText(/Nome completo/)).toHaveValue('Lúcia Prado')
    expect(screen.getByLabelText(/^CPF/)).toHaveValue('529.982.247-25')
  })

  it('documento duplicado oferece o cadastro existente sem sobrescrever', async () => {
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados/7': () => jsonResponse(associado()),
      'POST /api/v1/associados': () =>
        new Response(
          JSON.stringify({
            status: 409,
            codigo: 'DOCUMENTO_JA_CADASTRADO',
            detail: 'Já existe um associado com este documento.',
            campos: { documento: 'Já existe um associado com este documento.' },
            associadoExistenteId: 7,
          }),
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
    })
    await montarApp(fetchFn, '/associados/novo')
    await fireEvent.click(await screen.findByLabelText(/Pessoa jurídica/))
    await fireEvent.update(screen.getByLabelText(/Razão social/), 'Aurora')
    await fireEvent.update(screen.getByLabelText(/^CNPJ/), '12ABC34501DE35')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar associado' }))

    const link = await screen.findByRole('link', { name: 'Abrir o cadastro existente' })
    expect(link).toHaveAttribute('href', '/associados/7')
    expect(screen.getByLabelText(/Razão social/)).toHaveValue('Aurora')
    // NA-03: o nome do cadastro existente vem da API, no erro do próprio campo.
    expect(
      await screen.findByText(
        'CNPJ já cadastrado (Agropecuária Aurora Ltda.). O cadastro existente não será sobrescrito.',
      ),
    ).toBeInTheDocument()
  })

  it('pede confirmação na janela de descarte antes de sair do formulário alterado', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados': () => pagina([]),
    })
    const { router } = await montarApp(fetchFn, '/associados/novo')
    await fireEvent.update(await screen.findByLabelText(/Nome completo/), 'Rascunho')

    const ficar = router.push('/associados')
    const janela = await screen.findByRole('dialog', { name: 'Descartar alterações?' })
    expect(within(janela).getByText(/Nenhum cadastro foi criado ou alterado/)).toBeInTheDocument()
    await fireEvent.click(within(janela).getByRole('button', { name: 'Continuar editando' }))
    await ficar
    expect(router.currentRoute.value.name).toBe('associado-novo')
    expect(screen.getByLabelText(/Nome completo/)).toHaveValue('Rascunho')

    const sair = router.push('/associados')
    await fireEvent.click(await screen.findByRole('button', { name: 'Descartar' }))
    await sair
    expect(router.currentRoute.value.name).toBe('associados')
  })

  it('cadastro concluído volta para a listagem com o aviso de OV-C13', async () => {
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'POST /api/v1/associados': () => jsonResponse(associado(), 201),
      'GET /api/v1/associados': () => pagina([]),
    })
    const { router } = await montarApp(fetchFn, '/associados/novo')
    await fireEvent.click(await screen.findByLabelText(/Pessoa jurídica/))
    await fireEvent.update(screen.getByLabelText(/Razão social/), 'Aurora')
    await fireEvent.update(screen.getByLabelText(/^CNPJ/), '12ABC34501DE35')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar associado' }))

    await waitFor(() => expect(router.currentRoute.value.name).toBe('associados'))
    // AS-12: a listagem abre pelo cadastro mais recente, com o novo associado destacado.
    expect(router.currentRoute.value.query).toEqual({
      ordenacao: 'CADASTRO_RECENTE',
      destaque: String(associado().id),
    })
    expect(await screen.findByText('Associado Cadastrado')).toBeInTheDocument()
    expect(screen.getByText('Acesse os detalhes na listagem de associados')).toBeInTheDocument()
  })
})

describe('listagem de associados — overlays', () => {
  const resumo = {
    id: 7,
    tipo: 'PJ',
    documentoMascarado: '12.ABC.***/01DE-35',
    nome: 'Agropecuária Aurora Ltda.',
    quantidadeUcs: 2,
    responsaveis: [],
    criadoEm: '2026-10-28T12:00:00Z',
  }
  const api = () =>
    apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados': () => pagina([resumo], 1),
    })

  it('filtra por situação, negativação e origem GDASH pela URL e pela API', async () => {
    const { fetchFn, chamadas } = api()
    const { router } = await montarApp(fetchFn, '/associados')
    await screen.findByRole('link', { name: 'Agropecuária Aurora Ltda.' })

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de associados' })
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aguardando ativação' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Negativados' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Importados do GDASH' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() => expect(router.currentRoute.value.query.situacao).toBe('CADASTRADO'))
    expect(router.currentRoute.value.query).toMatchObject({ negativado: 'sim', gdash: 'sim' })
    expect(await screen.findByText('Situação: Aguardando ativação')).toBeInTheDocument()
    await waitFor(() =>
      expect(
        chamadas.some(
          (c) =>
            c.includes('situacao=CADASTRADO') &&
            c.includes('negativado=true') &&
            c.includes('gdash=true'),
        ),
      ).toBe(true),
    )
  })

  it('o popover filtra pelo tipo e mantém desabilitadas as pendências sem backend', async () => {
    const { router } = await montarApp(api().fetchFn, '/associados')
    await screen.findByRole('link', { name: 'Agropecuária Aurora Ltda.' })

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de associados' })
    expect(within(popover).getAllByRole('button', { name: 'Todos' })[0]).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(within(popover).getByRole('button', { name: 'Aguardando ativação' })).toBeEnabled()
    expect(within(popover).getByRole('button', { name: 'Com pendências' })).toBeDisabled()
    expect(within(popover).getByLabelText('Responsável')).toBeDisabled()

    await fireEvent.click(within(popover).getByRole('button', { name: 'PJ' }))
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))
    await waitFor(() => expect(router.currentRoute.value.query.tipo).toBe('PJ'))
    expect(await screen.findByText('Tipo: PJ')).toBeInTheDocument()
  })

  it('filtra por responsável com a equipe da API', async () => {
    const { fetchFn, chamadas } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao([...PERMISSOES_ASSOCIADOS, 'equipe:consultar']),
      'GET /api/v1/associados': () => pagina([resumo], 1),
      'GET /api/v1/equipe': () =>
        jsonResponse([{ id: 4, nome: 'Pedro Costa', perfis: ['Administrador'] }]),
    })
    const { router } = await montarApp(fetchFn, '/associados')
    await screen.findByRole('link', { name: 'Agropecuária Aurora Ltda.' })

    await fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    const popover = screen.getByRole('dialog', { name: 'Filtros de associados' })
    const responsavel = within(popover).getByLabelText('Responsável')
    await waitFor(() => expect(responsavel).toBeEnabled())
    await fireEvent.update(responsavel, '4')
    await fireEvent.click(within(popover).getByRole('button', { name: 'Aplicar filtros' }))

    await waitFor(() => expect(router.currentRoute.value.query.responsavel).toBe('4'))
    expect(await screen.findByText('Responsável: Pedro Costa')).toBeInTheDocument()
    await waitFor(() => expect(chamadas.some((c) => c.includes('responsavelId=4'))).toBe(true))
  })

  it('o menu da linha leva à ficha, à edição e aos contratos', async () => {
    await montarApp(api().fetchFn, '/associados')
    await fireEvent.click(
      await screen.findByRole('button', { name: 'Ações de Agropecuária Aurora Ltda.' }),
    )
    expect(screen.getByRole('menuitem', { name: 'Ver detalhes' })).toHaveAttribute(
      'href',
      '/associados/7',
    )
    expect(screen.getByRole('menuitem', { name: 'Editar cadastro' })).toHaveAttribute(
      'href',
      '/associados/7/editar',
    )
    expect(screen.getByRole('menuitem', { name: 'Novo contrato' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Ver contratos' })).toHaveAttribute(
      'href',
      expect.stringContaining('/associados/contratos?busca=Agropecu'),
    )
  })

  it('importa em três etapas: recusa o formato, valida, mostra a prévia e o resultado', async () => {
    await montarApp(api().fetchFn, '/associados')
    await fireEvent.click(await screen.findByRole('button', { name: 'Importar associados' }))
    const janela = screen.getByRole('dialog', { name: 'Importar associados' })
    expect(within(janela).getByRole('button', { name: 'Validar arquivo' })).toBeDisabled()

    const enviar = (nome: string) =>
      fireEvent.change(within(janela).getByLabelText(/Arraste o arquivo|Formato não suportado/), {
        target: { files: [new File(['tipo;nome'], nome)] },
      })
    await enviar('associados.pdf')
    expect(within(janela).getByText(/Não foi possível ler “associados.pdf”/)).toBeInTheDocument()

    await enviar('associados-outubro.csv')
    expect(within(janela).getByText('associados-outubro.csv')).toBeInTheDocument()
    await fireEvent.click(within(janela).getByRole('button', { name: 'Validar arquivo' }))
    expect(
      within(janela).getByText('Validando campos e possíveis duplicidades…'),
    ).toBeInTheDocument()

    expect(
      await within(janela).findByText('Registros válidos', {}, { timeout: 3000 }),
    ).toBeVisible()
    expect(
      within(janela).getByText('— Responsável “Joana Reis” não encontrado'),
    ).toBeInTheDocument()
    expect(within(janela).getByText('Serão importados 118 registros.')).toBeInTheDocument()
    await fireEvent.click(within(janela).getByRole('button', { name: 'Confirmar importação' }))

    const resultado = await screen.findByRole('dialog', { name: 'Importação concluída' })
    expect(within(resultado).getByText(/118 associados importados/)).toBeInTheDocument()
    expect(within(resultado).getByRole('link', { name: 'Revisar duplicidades' })).toHaveAttribute(
      'href',
      '/associados/pendencias?categoria=duplicidade',
    )
  })

  it('exporta todos os associados com o total da API', async () => {
    await montarApp(api().fetchFn, '/associados')
    await screen.findByRole('link', { name: 'Agropecuária Aurora Ltda.' })
    await fireEvent.click(screen.getByRole('button', { name: 'Exportar associados' }))
    const janela = screen.getByRole('dialog', { name: 'Exportar associados' })
    expect(await within(janela).findByText('1 registro')).toBeInTheDocument()
    expect(within(janela).getByRole('radio', { name: /Resultados da busca/ })).toBeDisabled()

    await fireEvent.click(within(janela).getByRole('button', { name: 'Exportar' }))
    const pronta = await screen.findByRole('dialog', { name: 'Exportação pronta' })
    expect(
      within(pronta).getByText(/associados-\d\d-\d\d-\d{4}\.xlsx” gerado com 1 registro/),
    ).toBeInTheDocument()
  })
})

describe('edição de associado', () => {
  it('conflito de versão preserva o que foi digitado e oferece recarga', async () => {
    let versaoServidor = 0
    const { fetchFn } = apiFalsa({
      ...csrf(),
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados/7': () =>
        jsonResponse(associado({ versao: versaoServidor, nome: `Nome v${versaoServidor}` })),
      'PUT /api/v1/associados/7': () => {
        versaoServidor = 1
        return problema(409, 'CONFLITO_CONCORRENTE', 'Os dados foram alterados.')
      },
    })
    await montarApp(fetchFn, '/associados/7/editar')

    const nome = await screen.findByLabelText(/Razão social/)
    await waitFor(() => expect(nome).toHaveValue('Nome v0'))
    await fireEvent.update(nome, 'Minha edição')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))

    expect(await screen.findByText(/alterado por outra pessoa/)).toBeInTheDocument()
    expect(screen.getByLabelText(/Razão social/)).toHaveValue('Minha edição')
    expect(screen.getByLabelText(/^CNPJ/)).toHaveAttribute('readonly')

    await fireEvent.click(screen.getByRole('button', { name: /Recarregar a versão atual/ }))
    await waitFor(() => expect(screen.getByLabelText(/Razão social/)).toHaveValue('Nome v1'))
  })
})

describe('página do associado', () => {
  it('mostra só as abas e ações permitidas e indica áreas indisponíveis', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(['associados:consultar']),
      'GET /api/v1/associados/7': () => jsonResponse(associado()),
    })
    await montarApp(fetchFn, '/associados/7')

    expect(
      await screen.findByRole('heading', { name: 'Agropecuária Aurora Ltda.', level: 1 }),
    ).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Dados cadastrais' })).toBeInTheDocument()
    expect(screen.queryByRole('tab', { name: /Unidades consumidoras/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Editar cadastro' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Unidades consumidoras' })).not.toBeInTheDocument()
    // Associado sem dados de demonstração: o que a API não tem aparece como "—".
    const resumo = screen.getByRole('region', { name: 'Dados do associado' })
    expect(within(resumo).getByText('Ricardo')).toBeInTheDocument()
    expect(within(resumo).getByText('ricardo@aurora.com.br')).toBeInTheDocument()
    expect(screen.getByRole('list', { name: 'Situações do associado' })).toHaveTextContent(
      /Situação do cliente\s*—/,
    )
  })

  it('histórico traz as alterações da API para a linha do tempo', async () => {
    const { fetchFn } = apiFalsa({
      'GET /api/v1/auth/sessao': sessao(),
      'GET /api/v1/associados/7': () => jsonResponse(associado()),
      'GET /api/v1/associados/7/historico': () =>
        jsonResponse({
          itens: [
            {
              id: 1,
              ocorridoEm: '2026-10-28T12:00:00Z',
              acao: 'CONTATO_ALTERADO',
              categoria: 'CONTATOS',
              contatoId: 3,
              referencia: 'Ricardo',
              autor: { id: 9, nome: 'Usuária Desativada' },
              alteracoes: [
                { campo: 'email', antes: 'r***@aurora.com.br', depois: 'r***@novo.com' },
              ],
            },
          ],
          pagina: 0,
          tamanho: 20,
          totalItens: 1,
          totalPaginas: 1,
        }),
    })
    await montarApp(fetchFn, '/associados/7?aba=historico')

    expect(
      await screen.findByText('Usuária Desativada atualizou o contato Ricardo'),
    ).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Notas' }))
    expect(screen.getByText('Nenhum registro neste filtro.')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Alterações' }))
    expect(screen.getByText('Usuária Desativada atualizou o contato Ricardo')).toBeInTheDocument()
  })
})
