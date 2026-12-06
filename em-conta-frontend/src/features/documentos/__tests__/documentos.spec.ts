import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { describe, expect, it } from 'vitest'

import { apiFalsa, csrf, montarApp, usuarioAtual } from '@/test/api-falsa'
import { resumoModelo } from '@/test/documentos-falsos'
import { jsonResponse } from '@/test/render-with-providers'

const TODAS = ['documentos:consultar', 'documentos:editar', 'documentos:disponibilizar']
const autor = { id: 1, nome: 'Pessoa adm@x.br' }

const CAMPOS = [
  ['nome', 'Nome / razão social', 'Pessoa contratante', 'Larissa Moreira Santos'],
  ['documento', 'CPF / CNPJ', 'Pessoa contratante', '***.***.448-**'],
  ['endereco', 'Endereço completo', 'Endereço', 'Rua das Acácias, 120 · Campo Grande/MS'],
  ['uc_numero', 'Número da UC', 'Unidades consumidoras', '6***8840'],
  ['desconto', 'Percentual de desconto', 'Condições comerciais aprovadas', '15%'],
].map(([chave, rotulo, grupo, exemplo]) => ({
  chave,
  rotulo,
  origem: 'Cadastro',
  grupo,
  daTabelaDeUcs: grupo === 'Unidades consumidoras',
  exemplo,
}))

const BLOCOS = [
  { tipo: 'TITULO', texto: '1. PARTES' },
  {
    tipo: 'PARAGRAFO',
    texto: 'Pelo presente, {{nome}}, CPF {{documento}}, residente em {{endereco}}.',
  },
  { tipo: 'UCS', colunas: ['uc_numero', 'desconto'] },
]

const versao = (
  numero: number,
  situacao: 'RASCUNHO' | 'DISPONIVEL' | 'ANTERIOR',
  blocos: unknown[] = BLOCOS,
  naoReconhecidos: string[] = [],
) => ({
  numero,
  situacao,
  blocos,
  atualizadoEm: '2026-12-05T12:00:00Z',
  atualizadoPor: autor,
  disponibilizadoEm: situacao === 'RASCUNHO' ? undefined : '2026-12-05T12:00:00Z',
  disponibilizadoPor: situacao === 'RASCUNHO' ? undefined : autor,
  camposNaoReconhecidos: naoReconhecidos,
  versao: numero,
})

const pagina = (itens: unknown[]) =>
  jsonResponse({ itens, pagina: 0, tamanho: 100, totalItens: itens.length, totalPaginas: 1 })

function api(permissoes = TODAS) {
  const corpos: Record<string, unknown>[] = []
  // Modelo 1: v3 disponível; o rascunho v4 nasce em "Editar versão disponível".
  let comRascunho = false
  let disponivelV4 = false
  const modelo1 = () => ({
    modelo: resumoModelo(
      1,
      'Termo de Adesão — Pessoa Física',
      'ADESAO',
      disponivelV4 ? 4 : 3,
      comRascunho && !disponivelV4 ? 4 : undefined,
    ),
    versoes: [
      ...(comRascunho ? [versao(4, disponivelV4 ? 'DISPONIVEL' : 'RASCUNHO')] : []),
      versao(3, disponivelV4 ? 'ANTERIOR' : 'DISPONIVEL'),
      versao(2, 'ANTERIOR'),
    ],
  })
  const blocosRascunho = [
    { tipo: 'PARAGRAFO', texto: 'Exclusão no contrato de {{nome}} em {{inventado}}.' },
  ]
  const modelo2 = {
    modelo: resumoModelo(2, 'Aditivo de exclusão de UC', 'ADITIVO', undefined, 1),
    versoes: [versao(1, 'RASCUNHO', blocosRascunho, ['inventado'])],
  }
  const falsa = apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', permissoes)),
    'GET /api/v1/documentos/campos': () => jsonResponse(CAMPOS),
    'GET /api/v1/documentos/modelos': () => pagina([modelo1().modelo, modelo2.modelo]),
    'GET /api/v1/documentos/modelos/1': () => jsonResponse(modelo1()),
    'GET /api/v1/documentos/modelos/2': () => jsonResponse(modelo2),
    'POST /api/v1/documentos/modelos/1/rascunho': () => {
      comRascunho = true
      return jsonResponse(modelo1())
    },
    'POST /api/v1/documentos/modelos/1/disponibilizacao': (init) => {
      corpos.push(JSON.parse(String(init?.body)))
      disponivelV4 = true
      return jsonResponse(modelo1())
    },
    'POST /api/v1/documentos/previa': (init) => {
      corpos.push(JSON.parse(String(init?.body)))
      return new Response(new Blob(['%PDF-1.4']), {
        status: 200,
        headers: { 'Content-Type': 'application/pdf' },
      })
    },
  })
  return { ...falsa, corpos }
}

describe('Documentos (DC, DE, PV, OD)', () => {
  it('lista os modelos da API com a versão disponível (DC-01)', async () => {
    await montarApp(api().fetchFn, '/documentos')

    const linha = (await screen.findByText('Termo de Adesão — Pessoa Física')).closest('tr')!
    expect(within(linha).getByText('v3 disponível')).toBeInTheDocument()
    const exclusao = screen.getByText('Aditivo de exclusão de UC').closest('tr')!
    expect(within(exclusao).getByText('Sem versão disponível')).toBeInTheDocument()
    expect(within(exclusao).getByText(/rascunho v1 em edição/)).toBeInTheDocument()
    expect(screen.queryByText('Dados ilustrativos')).not.toBeInTheDocument()
  })

  it('sem documentos:editar a lista é só para consulta (DC-06)', async () => {
    await montarApp(api(['documentos:consultar']).fetchFn, '/documentos')
    await screen.findByText('Termo de Adesão — Pessoa Física')
    expect(screen.queryByRole('button', { name: 'Novo modelo' })).not.toBeInTheDocument()
  })

  it('campo não reconhecido impede disponibilizar (DE-04, OD-07)', async () => {
    await montarApp(api().fetchFn, '/documentos/modelos/2/editar')

    expect(await screen.findByText(/Há 1 campo não reconhecido/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Disponibilizar versão' }))
    expect(await screen.findByText('Não é possível disponibilizar')).toBeInTheDocument()
  })

  it('edita a versão disponível e disponibiliza a nova pela API (OD-05, OD-06)', async () => {
    const { fetchFn, corpos, chamadas } = api()
    const { router } = await montarApp(fetchFn, '/documentos/modelos/1/editar')

    await fireEvent.click(await screen.findByRole('button', { name: 'Editar versão disponível' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Criar rascunho' }))
    expect(await screen.findByText(/Você está editando a v4 \(rascunho\)/)).toBeInTheDocument()
    expect(chamadas).toContain('POST /api/v1/documentos/modelos/1/rascunho')

    await fireEvent.click(screen.getByRole('button', { name: 'Disponibilizar versão' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Disponibilizar' }))

    await waitFor(() => expect(router.currentRoute.value.name).toBe('documentos'))
    expect(await screen.findByText('Versão v4 disponibilizada')).toBeInTheDocument()
    expect(corpos[0]).toMatchObject({ versao: 4 })
  })

  it('prévia com o documento preenchido pelo catálogo e PDF do backend (PV-02, PV-03)', async () => {
    const { fetchFn, corpos } = api()
    window.open = () => null
    await montarApp(fetchFn, '/documentos/modelos/1/previa')

    await fireEvent.click(await screen.findByRole('radio', { name: 'Documento preenchido' }))
    expect(await screen.findByText(/Larissa Moreira Santos/)).toBeInTheDocument()
    expect(screen.getByText('Todos os campos preenchidos')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Cenário'), 'ausente')
    expect(await screen.findByText('1 campo sem dado')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Baixar PDF' }))
    await waitFor(() => expect(corpos).toHaveLength(1))
    expect(corpos[0]).toMatchObject({ titulo: 'Termo de Adesão — Pessoa Física · v3' })
  })
})
