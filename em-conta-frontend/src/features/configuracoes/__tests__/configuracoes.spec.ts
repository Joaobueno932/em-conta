import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const ADMIN = [
  'usuarios:consultar',
  'associados:consultar',
  'atendimento:consultar',
  'configuracoes:consultar',
  'configuracoes:editar',
  'auditoria:consultar',
]

const autor = { id: 1, nome: 'Pessoa adm@x.br' }
const lembrete = (valor: number | null, versao = 0) => ({
  chave: 'LEMBRETE_ASSINATURA_HORAS',
  titulo: 'Lembrete de assinatura pendente',
  descricao: 'Horas sem assinatura até registrar e encaminhar lembrete.',
  unidade: 'HORAS',
  valor,
  minimo: 1,
  maximo: 720,
  origem: 'RN-CON-06',
  alcance: 'Solicitações enviadas depois da alteração.',
  atualizadoEm: '2026-12-05T12:00:00Z',
  versao,
})
const limitacao = {
  chave: 'INADIMPLENCIA_LIMITACAO_RATEIO_DIAS',
  titulo: 'Atraso que limita o rateio',
  descricao: 'Regra ainda precisa ser aprovada.',
  unidade: 'DIAS',
  minimo: 1,
  maximo: 365,
  origem: 'RN-RAT-03 e RN-RAT-04 (sem valor no documento)',
  alcance: 'Sugestões de rateio calculadas depois da alteração.',
  atualizadoEm: '2026-12-05T12:00:00Z',
  versao: 0,
}
const paginaAuditoria = (itens: unknown[]) =>
  jsonResponse({ itens, pagina: 0, tamanho: 20, totalItens: itens.length, totalPaginas: 1 })
const erroCampo = (campo: string, mensagem: string) =>
  new Response(
    JSON.stringify({
      status: 400,
      codigo: 'DADOS_INVALIDOS',
      detail: mensagem,
      campos: { [campo]: mensagem },
    }),
    { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
  )

const api = (permissoes = ADMIN, extras: Parameters<typeof apiFalsa>[0] = {}) =>
  apiFalsa({
    ...csrf(),
    'GET /api/v1/usuarios/eu': () =>
      jsonResponse({ id: 1, nome: 'Pessoa adm@x.br', email: 'adm@x.br', temFoto: false }),
    'GET /api/v1/usuarios/eu/preferencias': () => jsonResponse({}),
    'PUT /api/v1/usuarios/eu/preferencias': (init) => jsonResponse(JSON.parse(String(init?.body))),
    ...extras,
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/perfis': () =>
      jsonResponse([
        {
          codigo: 'ADMINISTRADOR',
          nome: 'Administrador',
          permissoes: ['usuarios:consultar', 'atendimento:consultar', 'usinas:editar'],
        },
        {
          codigo: 'FINANCEIRO',
          nome: 'Financeiro',
          permissoes: ['cobrancas:consultar', 'cobrancas:cancelar'],
        },
      ]),
  })

describe('Configurações (CF-06..CF-13, CF-XX)', () => {
  it('perfil restrito só vê as seções pessoais (CF-09)', async () => {
    await montarApp(api([]).fetchFn, '/configuracoes/conta')
    const nav = await screen.findByRole('navigation', { name: 'Seções de configurações' })
    expect(
      within(nav)
        .getAllByRole('link')
        .map((l) => l.textContent?.trim()),
    ).toEqual(['Minha conta', 'Preferências de notificações', 'Atalhos'])
    expect(screen.getByText(/Seções administrativas não aparecem/)).toBeInTheDocument()
  })

  it('perfis do backend com descrição, permissões e telas reais, sem propostos (CF-XX)', async () => {
    const { fetchFn, chamadas } = api()
    await montarApp(fetchFn, '/configuracoes/perfis')

    const linha = (await screen.findByText('Administrador')).closest('tr')!
    expect(within(linha).getByText('No sistema')).toBeInTheDocument()
    expect(chamadas).toContain('GET /api/v1/perfis')
    expect(screen.getByRole('button', { name: /Novo Perfil/ })).toBeDisabled()

    await fireEvent.click(within(linha).getByRole('button', { name: 'Ver permissões' }))
    const janela = await screen.findByRole('dialog', { name: 'Perfil Administrador · permissões' })
    expect(within(janela).getByText('usinas:editar')).toBeInTheDocument()
    // Telas da rota que exige a permissão (meta.permissao, conferida pelos guardas).
    expect(within(janela).getByText(/Histórico geral/)).toBeInTheDocument()

    const fechar = within(janela).getAllByRole('button', { name: 'Fechar' })
    await fireEvent.click(fechar[fechar.length - 1]!)
    const financeiro = screen.getByRole('row', { name: /Emite, disponibiliza, cancela/ })
    expect(within(financeiro).getByText(/Emite, disponibiliza, cancela/)).toBeInTheDocument()
    expect(within(financeiro).getByText(/2 permissões/)).toBeInTheDocument()
    expect(screen.queryByText('Proposta')).toBeNull()
    expect(screen.queryByText('Comercial')).toBeNull()
  })

  it('revisão financeira filtra por período, usuário e tipo e exporta (auditoria:consultar-financeiro)', async () => {
    const { fetchFn, chamadas } = api(
      [...ADMIN, 'auditoria:consultar-financeiro', 'equipe:consultar'],
      {
        'GET /api/v1/equipe': () =>
          jsonResponse([{ id: 9, nome: 'Fernanda Lima', perfis: ['Financeiro'] }]),
        'GET /api/v1/auditoria/financeiro': () =>
          jsonResponse({
            itens: [
              {
                tipo: 'CANCELAMENTO_COBRANCA',
                ocorridoEm: '2026-12-10T13:00:00Z',
                autor: { id: 9, nome: 'Fernanda Lima' },
                associadoId: 7,
                associadoNome: 'Agropecuária Aurora Ltda.',
                referencia: 'EC-000123',
                valor: 412.3,
                motivo: 'Duplicada no lote',
              },
            ],
            total: 1,
          }),
      },
    )
    await montarApp(fetchFn, '/configuracoes/revisao-financeira')

    const linha = (await screen.findByText('Duplicada no lote')).closest('tr')!
    expect(within(linha).getByText('Cancelamento de cobrança')).toBeInTheDocument()
    expect(within(linha).getByText('Fernanda Lima')).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Seções de configurações' })
    expect(within(nav).getByRole('link', { name: /Revisão financeira/ })).toBeInTheDocument()

    await waitFor(() => expect(screen.getByRole('option', { name: 'Fernanda Lima' })).toBeTruthy())
    await fireEvent.update(screen.getByLabelText('Usuário'), '9')
    await fireEvent.update(screen.getByLabelText('Tipo'), 'BAIXA_MANUAL_GDASH')
    await waitFor(() =>
      expect(
        chamadas.some((c) => c.includes('usuarioId=9') && c.includes('tipo=BAIXA_MANUAL_GDASH')),
      ).toBe(true),
    )
  })

  it('feriados: lista o ano e inclui com justificativa (configuracoes:editar)', async () => {
    const corpos: Record<string, unknown>[] = []
    const { fetchFn } = api([...ADMIN, 'configuracoes:consultar', 'configuracoes:editar'], {
      'GET /api/v1/feriados': () =>
        jsonResponse([
          {
            id: 1,
            data: '2027-08-26',
            nome: 'Aniversário de Campo Grande',
            abrangencia: 'CAMPO_GRANDE',
            abrangenciaRotulo: 'Municipal (Campo Grande)',
            atualizadoEm: '2026-12-11T10:00:00Z',
            versao: 0,
          },
        ]),
      'POST /api/v1/feriados': (init) => {
        const corpo = JSON.parse(String(init?.body))
        corpos.push(corpo)
        return jsonResponse({ ...corpo, id: 2, abrangenciaRotulo: 'Nacional', versao: 0 }, 201)
      },
    })
    await montarApp(fetchFn, '/configuracoes/feriados')

    const linha = (await screen.findByText('Aniversário de Campo Grande')).closest('tr')!
    expect(within(linha).getByText('Municipal (Campo Grande)')).toBeInTheDocument()
    expect(within(linha).getByText(/26\/08\/2027/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Incluir feriado' }))
    const janela = await screen.findByRole('dialog', { name: 'Incluir feriado' })
    await fireEvent.update(within(janela).getByLabelText(/^Data/), '2027-02-09')
    await fireEvent.update(within(janela).getByLabelText(/^Nome/), 'Carnaval')
    const salvar = within(janela).getByRole('button', { name: 'Salvar' })
    await fireEvent.update(within(janela).getByLabelText(/^Justificativa/), 'curta')
    expect(salvar).toBeDisabled()
    await fireEvent.update(
      within(janela).getByLabelText(/^Justificativa/),
      'Decreto municipal de 2027',
    )
    await fireEvent.click(salvar)
    await waitFor(() => expect(corpos).toHaveLength(1))
    expect(corpos[0]).toMatchObject({
      data: '2027-02-09',
      nome: 'Carnaval',
      abrangencia: 'NACIONAL',
      justificativa: 'Decreto municipal de 2027',
    })
  })

  it('revisão financeira não aparece sem auditoria:consultar-financeiro', async () => {
    await montarApp(api().fetchFn, '/configuracoes/conta')
    const nav = await screen.findByRole('navigation', { name: 'Seções de configurações' })
    expect(within(nav).queryByRole('link', { name: /Revisão financeira/ })).toBeNull()
  })

  it('parâmetro exige valor nos limites e justificativa e entra na auditoria (CF-11, ST-08, CF-12)', async () => {
    let valor = 24
    const corpos: Record<string, unknown>[] = []
    const { fetchFn } = api(ADMIN, {
      'GET /api/v1/parametros': () =>
        jsonResponse([lembrete(valor, valor === 24 ? 0 : 1), limitacao]),
      'PUT /api/v1/parametros/LEMBRETE_ASSINATURA_HORAS': (init) => {
        const corpo = JSON.parse(String(init?.body))
        corpos.push(corpo)
        valor = corpo.valor
        return jsonResponse(lembrete(valor, 1))
      },
      'GET /api/v1/auditoria': () =>
        paginaAuditoria([
          {
            tipo: 'SEGURANCA',
            id: 9,
            ocorridoEm: '2026-12-05T14:00:00Z',
            autor,
            area: 'SEGURANCA',
            acao: 'PERFIS_ALTERADOS',
            referencia: 'USUARIO:7',
            referenciaRotulo: 'Pessoa b@x.br',
            detalhes: 'ADMINISTRADOR',
          },
          {
            tipo: 'CONFIGURACOES',
            id: 9,
            ocorridoEm: '2026-12-05T13:00:00Z',
            autor,
            area: 'PARAMETROS',
            acao: 'ALTERACAO',
            referencia: 'LEMBRETE_ASSINATURA_HORAS',
            referenciaRotulo: 'Lembrete de assinatura pendente',
            campo: 'valor',
            antes: '24',
            depois: '48',
            justificativa: 'Ajuste da coordenação',
          },
          {
            tipo: 'CONFIGURACOES',
            id: 1,
            ocorridoEm: '2026-12-05T12:00:00Z',
            area: 'PARAMETROS',
            acao: 'VALOR_INICIAL',
            referencia: 'LEMBRETE_ASSINATURA_HORAS',
            referenciaRotulo: 'Lembrete de assinatura pendente',
            depois: '24',
            justificativa: 'Valor inicial da Especificação funcional v1.3 (RN-CON-06).',
          },
        ]),
    })
    await montarApp(fetchFn, '/configuracoes/parametros')
    // Sem valor no documento: pendente, com aviso e botão "Preencher".
    expect(await screen.findByText(/Um parâmetro está/)).toBeInTheDocument()
    const pendente = screen.getByRole('region', { name: 'Atraso que limita o rateio' })
    expect(within(pendente).getByText('Não definido')).toBeInTheDocument()
    expect(within(pendente).getByRole('button', { name: /Preencher/ })).toBeInTheDocument()

    const cartao = screen.getByRole('region', { name: 'Lembrete de assinatura pendente' })
    expect(within(cartao).getByText('24 horas')).toBeInTheDocument()
    expect(within(cartao).getByText('Especificação RN-CON-06')).toBeInTheDocument()
    await fireEvent.click(within(cartao).getByRole('button', { name: /Editar/ }))
    const janela = await screen.findByRole('dialog')
    const confirmar = within(janela).getByRole('button', { name: 'Revisar e confirmar' })
    await fireEvent.update(within(janela).getByLabelText(/Novo valor/), '800')
    expect(await within(janela).findByText('Informe um número inteiro entre 1 e 720.')).toBeTruthy()
    await fireEvent.update(within(janela).getByLabelText(/Novo valor/), '48')
    await fireEvent.update(within(janela).getByLabelText(/Justificativa/), 'curta')
    expect(confirmar).toBeDisabled()
    await fireEvent.update(within(janela).getByLabelText(/Justificativa/), 'Ajuste da coordenação')
    await fireEvent.click(confirmar)
    expect(await screen.findByText('Parâmetro atualizado')).toBeInTheDocument()
    expect(corpos[0]).toEqual({ valor: 48, versao: 0, justificativa: 'Ajuste da coordenação' })
    expect(await within(cartao).findByText('48 horas')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('link', { name: 'Auditoria' }))
    expect(await screen.findByText('Alterou lembrete de assinatura pendente')).toBeInTheDocument()
    expect(screen.getByText('Definiu o valor inicial')).toBeInTheDocument()
    expect(screen.getByText('Sistema')).toBeInTheDocument()
    // Auditoria unificada: o evento de segurança aparece junto, com o rótulo da tela.
    expect(screen.getByText('Alterou perfis')).toBeInTheDocument()
    expect(screen.getByText('Pessoa b@x.br')).toBeInTheDocument()
    expect(screen.getByRole('combobox')).toHaveDisplayValue('Todos os tipos')
  })

  it('empresa vazia pede preenchimento e mostra o erro de campo da API (CF-06, CF-07)', async () => {
    const corpos: Record<string, unknown>[] = []
    const { fetchFn } = api(ADMIN, {
      'GET /api/v1/empresa': () => jsonResponse({ versao: 0 }),
      'PUT /api/v1/empresa': (init) => {
        const corpo = JSON.parse(String(init?.body))
        corpos.push(corpo)
        if (corpos.length === 1) return erroCampo('cnpj', 'Informe um CNPJ válido.')
        return jsonResponse({ ...corpo, cnpj: '11222333000181', versao: 1, atualizadoPor: autor })
      },
    })
    await montarApp(fetchFn, '/configuracoes/empresa')
    expect(await screen.findByText(/ainda não foram preenchidos/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /Editar/ }))
    await fireEvent.update(screen.getByLabelText(/Razão social/), 'Em Conta Energia Ltda')
    await fireEvent.update(screen.getByLabelText(/^CNPJ/), '11.222.333/0001-80')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
    expect(await screen.findByText('Informe um CNPJ válido.')).toBeInTheDocument()
    expect(corpos[0]).toMatchObject({ versao: 0, razaoSocial: 'Em Conta Energia Ltda' })

    await fireEvent.update(screen.getByLabelText(/^CNPJ/), '11.222.333/0001-81')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
    expect(await screen.findByText('Dados da empresa salvos')).toBeInTheDocument()
    expect(await screen.findByText('11.222.333/0001-81')).toBeInTheDocument()
  })

  it('sem configuracoes:editar a empresa é só leitura', async () => {
    const { fetchFn } = api(['configuracoes:consultar'], {
      'GET /api/v1/empresa': () => jsonResponse({ razaoSocial: 'Em Conta', versao: 3 }),
    })
    await montarApp(fetchFn, '/configuracoes/empresa')
    expect(await screen.findByText('Em Conta')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Editar/ })).not.toBeInTheDocument()
  })

  it('minha conta: qualquer usuário informa o telefone; erro da API fica no campo', async () => {
    let tentativas = 0
    const { fetchFn } = api([], {
      'PATCH /api/v1/usuarios/eu': (init) => {
        tentativas++
        if (tentativas === 1)
          return erroCampo('telefone', 'Informe o telefone com DDD (10 ou 11 dígitos).')
        const corpo = JSON.parse(String(init?.body))
        return jsonResponse({
          id: 1,
          nome: 'Pessoa adm@x.br',
          email: 'adm@x.br',
          temFoto: false,
          telefone: String(corpo.telefone).replace(/[^0-9]/g, ''),
        })
      },
    })
    await montarApp(fetchFn, '/configuracoes/conta')
    await fireEvent.click(await screen.findByRole('button', { name: /Informar telefone/ }))
    await fireEvent.update(screen.getByLabelText('Telefone com DDD'), '123')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText(/10 ou 11 dígitos/)).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Telefone com DDD'), '(67) 99999-0000')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('(67) 99999-0000')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Enviar foto/ })).toBeInTheDocument()
  })

  it('preferência obrigatória não desliga; as demais salvam na hora pela API (CF-10)', async () => {
    const tipos = [
      ['ATENDIMENTO_TRANSFERIDO', 'Atendimento transferido para você', false],
      ['MENCAO_EM_NOTA', 'Menção em nota', true],
      ['PENDENCIA_ATRIBUIDA', 'Pendência atribuída a você', true],
      ['CONTRATO_ASSINADO', 'Contrato assinado', false],
      ['CONTRATO_RECUSADO', 'Contrato recusado', false],
      ['IMPORTACAO_FATURA_COM_ERRO', 'Importação de fatura com erro', false],
    ] as const
    const desligados = new Set<string>(['CONTRATO_ASSINADO'])
    const lista = () =>
      jsonResponse(
        tipos.map(([tipo, rotulo, obrigatoria]) => ({
          tipo,
          rotulo,
          obrigatoria,
          ativa: obrigatoria || !desligados.has(tipo),
        })),
      )
    const corpos: unknown[] = []
    const { fetchFn } = api(ADMIN, {
      'GET /api/v1/notificacoes/preferencias': lista,
      'PUT /api/v1/notificacoes/preferencias/CONTRATO_ASSINADO': (init) => {
        corpos.push(JSON.parse(String(init?.body)))
        desligados.delete('CONTRATO_ASSINADO')
        return lista()
      },
    })
    await montarApp(fetchFn, '/configuracoes/preferencias')
    expect(await screen.findByRole('switch', { name: 'Menção em nota' })).toBeDisabled()
    expect(screen.getByRole('switch', { name: 'Pendência atribuída a você' })).toBeDisabled()
    const assinado = screen.getByRole('switch', { name: 'Contrato assinado' })
    expect(assinado.getAttribute('aria-checked')).toBe('false')
    await fireEvent.click(assinado)
    expect(await screen.findByText('Preferências salvas')).toBeInTheDocument()
    await waitFor(() => expect(assinado.getAttribute('aria-checked')).toBe('true'))
    expect(corpos).toEqual([{ ativa: true }])
  })
})

describe('Sino, notificações e tema (NT, REV-NT, UM)', () => {
  it('marcar todas zera as não lidas e a aba Não lidas mostra o filtro vazio (REV-NT)', async () => {
    let lidas = false
    const notificacao = (id: number, titulo: string, referencia?: number) => ({
      id,
      tipo: 'ATENDIMENTO_TRANSFERIDO',
      titulo,
      detalhe: 'Contato · transferido por Ana',
      referenciaTipo: referencia ? 'ATENDIMENTO' : undefined,
      referenciaId: referencia,
      criadaEm: new Date(Date.now() - 5 * 60_000).toISOString(),
      lidaEm: lidas ? new Date().toISOString() : undefined,
    })
    const { fetchFn, chamadas } = api(ADMIN, {
      'GET /api/v1/notificacoes': (_init, url) => {
        const itens = [
          notificacao(2, 'Atendimento transferido para você', 31),
          notificacao(1, 'Aviso sem registro'),
        ]
        const visiveis = url?.includes('naoLidas=true') && lidas ? [] : itens
        return jsonResponse({
          itens: visiveis,
          pagina: 0,
          tamanho: 30,
          totalItens: visiveis.length,
          totalPaginas: 1,
          naoLidas: lidas ? 0 : 2,
        })
      },
      'POST /api/v1/notificacoes/leitura': () => {
        lidas = true
        return new Response(null, { status: 204 })
      },
      'POST /api/v1/notificacoes/1/leitura': () => new Response(null, { status: 204 }),
    })
    await montarApp(fetchFn, '/configuracoes/conta')
    await fireEvent.click(await screen.findByRole('button', { name: 'Notificações: 2 não lidas' }))
    const painel = await screen.findByRole('dialog', { name: 'Notificações' })
    expect(await within(painel).findByText('2 não lidas')).toBeInTheDocument()
    expect(within(painel).getAllByText('há 5 min')).toHaveLength(2)

    // Sem registro conhecido: marca como lida e avisa que não há para onde ir.
    await fireEvent.click(within(painel).getByText('Aviso sem registro'))
    expect(await within(painel).findByText(/não está mais disponível/)).toBeInTheDocument()
    await waitFor(() => expect(chamadas).toContain('POST /api/v1/notificacoes/1/leitura'))

    await fireEvent.click(within(painel).getByRole('button', { name: 'Marcar todas como lidas' }))
    await waitFor(() => expect(within(painel).queryByText('2 não lidas')).toBeNull())
    await fireEvent.click(within(painel).getByRole('tab', { name: /Não lidas/ }))
    expect(await within(painel).findByText('Nenhuma notificação não lida')).toBeInTheDocument()
  })

  it('menu do usuário troca o tema e grava a escolha na conta (UM-02..UM-04)', async () => {
    const { fetchFn, chamadas } = api()
    await montarApp(fetchFn, '/configuracoes/conta')
    await fireEvent.click(await screen.findByRole('button', { name: /menu da conta/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Tema/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Escuro/ }))
    expect(document.documentElement.dataset.tema).toBe('escuro')
    expect(localStorage.getItem('em-conta:tema')).toBe('escuro')
    await waitFor(() => expect(chamadas).toContain('PUT /api/v1/usuarios/eu/preferencias'))
    await fireEvent.click(screen.getByRole('button', { name: /Tema/ }))
    await fireEvent.click(screen.getByRole('button', { name: /^Claro/ }))
    expect(document.documentElement.dataset.tema).toBe('claro')
  })
})

describe('Configuração do simulador (simulador:configurar)', () => {
  const tarifa = (semImposto: number) => ({ semImposto, pisCofins: 0.0925 })
  const configuracao = {
    vigenciaTarifas: '2026-04-08',
    impostos: { icms: 0.17, pis: 0.0165, cofins: 0.076, pisCofinsDemanda: 0.0608 },
    tarifas: {
      baixaTensao: tarifa(0.9866),
      baixaTensaoB4: tarifa(0.7204),
      foraPonta: tarifa(0.48504),
      ponta: tarifa(2.38151),
      demanda: { semImposto: 35.79 },
    },
    bandeiras: { VERDE: 0, AMARELA: 0.01885, VERMELHA_P1: 0.04463, VERMELHA_P2: 0.07877 },
    cosipResidencial: [{ minimo: 0, maximo: 100, valor: 0 }],
    cosipDemais: [{ minimo: 0, maximo: 100, valor: 3.07 }],
    consumoMinimo: { MONOFASICO: 30, BIFASICO: 50, TRIFASICO: 100, MEDIA_TENSAO: 0 },
    usina: { capacidadeReferenciaKwhMes: 24000, potenciaReferenciaKwp: 198 },
    projecao: { reajusteAnual: 1.05, anos: 5 },
    descontoPadrao: 0.2,
    validadePropostaDias: 30,
    institucional: {
      nomeEmpresa: 'Em Conta',
      distribuidora: 'Energisa MS',
      whatsapp: '(67) 0000-0000',
      whatsappLink: 'https://wa.me/550000000000',
      site: 'exemplo.com.br',
    },
    observacoesProposta: ['Valores estimados.'],
  }
  const versao1 = {
    versao: 1,
    vigenteDesde: '2026-04-08',
    configuracao,
    criadaEm: '2026-12-15T10:00:00Z',
    justificativa: 'Valores da planilha do simulador',
    vigente: true,
  }

  it('salva uma versão nova com a tarifa editada e a justificativa', async () => {
    const corpos: Record<string, unknown>[] = []
    const { fetchFn } = api([...ADMIN, 'simulador:usar', 'simulador:configurar'], {
      'GET /api/v1/configuracoes/simulador': () => jsonResponse(versao1),
      'GET /api/v1/configuracoes/simulador/versoes': () =>
        jsonResponse([
          {
            versao: 1,
            vigenteDesde: '2026-04-08',
            criadaEm: '2026-12-15T10:00:00Z',
            justificativa: 'Valores da planilha do simulador',
            vigente: true,
          },
        ]),
      'GET /api/v1/configuracoes/simulador/versoes/1': () => jsonResponse(versao1),
      'PUT /api/v1/configuracoes/simulador': (init) => {
        const corpo = JSON.parse(String(init?.body))
        corpos.push(corpo)
        return jsonResponse({
          ...versao1,
          versao: 2,
          vigenteDesde: corpo.vigenteDesde,
          configuracao: corpo.configuracao,
          criadaPor: { id: 1, nome: 'Pessoa adm@x.br' },
          vigente: false,
          justificativa: corpo.justificativa,
        })
      },
    })
    await montarApp(fetchFn, '/configuracoes/simulador')

    const campo = await screen.findByLabelText(/^Baixa tensão \(B1, B2, B3, MT\)/)
    expect(campo).toHaveValue('0,9866')
    const salvar = screen.getByRole('button', { name: 'Salvar nova versão' })
    await fireEvent.update(campo, 'abc')
    await fireEvent.update(screen.getByLabelText(/^Justificativa/), 'Reajuste da Aneel 2027')
    expect(screen.getByText('Informe um número.')).toBeInTheDocument()
    expect(salvar).toBeDisabled()

    await fireEvent.update(campo, '1,0123')
    await fireEvent.update(screen.getByLabelText(/^Vigente a partir de/), '2027-04-08')
    await fireEvent.click(salvar)
    await waitFor(() => expect(corpos).toHaveLength(1))
    expect(corpos[0]).toMatchObject({
      versao: 1,
      vigenteDesde: '2027-04-08',
      justificativa: 'Reajuste da Aneel 2027',
      configuracao: { tarifas: { baixaTensao: { semImposto: 1.0123, pisCofins: 0.0925 } } },
    })
    expect(await screen.findByText('Versão 2 gravada')).toBeInTheDocument()
  })

  it('não aparece no menu sem simulador:configurar', async () => {
    await montarApp(api().fetchFn, '/configuracoes/conta')
    const nav = await screen.findByRole('navigation', { name: 'Seções de configurações' })
    expect(within(nav).queryByRole('link', { name: /Simulador e tarifas/ })).toBeNull()
  })
})
