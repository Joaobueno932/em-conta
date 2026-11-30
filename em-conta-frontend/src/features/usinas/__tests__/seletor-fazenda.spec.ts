import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiFalsa, csrf, montarApp, problema, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

const PERMISSOES = ['usinas:consultar', 'usinas:cadastrar', 'usinas:editar']
const autor = { id: 1, nome: 'Pessoa adm@x.br' }

/** 105 fazendas no "servidor", com busca e paginação como o backend. */
const FAZENDAS = Array.from({ length: 105 }, (_, i) => ({
  id: i + 1,
  codigo: `FZD-${String(i + 1).padStart(4, '0')}`,
  nome: `Fazenda ${String(i + 1).padStart(3, '0')}`,
  usinas: 0,
}))

function paginaFazendas(url: string) {
  const params = new URL(url, 'http://x').searchParams
  const busca = (params.get('busca') ?? '').toLowerCase()
  const pagina = Number(params.get('pagina') ?? 0)
  const tamanho = Number(params.get('tamanho') ?? 20)
  const filtradas = FAZENDAS.filter(
    (f) => !busca || f.nome.toLowerCase().includes(busca) || f.codigo.toLowerCase() === busca,
  )
  return jsonResponse({
    itens: filtradas.slice(pagina * tamanho, (pagina + 1) * tamanho),
    pagina,
    tamanho,
    totalItens: filtradas.length,
    totalPaginas: Math.ceil(filtradas.length / tamanho),
  })
}

function usina(fazenda?: { id: number; codigo: string; nome: string }) {
  return {
    id: 5,
    codigo: 'USN-0005',
    nome: 'Usina Teste',
    fazenda,
    ucsVinculadas: 0,
    associadosDistintos: 0,
    vinculosEncerrados: 0,
    criadoEm: '2026-10-29T12:00:00Z',
    criadoPor: autor,
    atualizadoEm: '2026-10-29T12:00:00Z',
    atualizadoPor: autor,
    versao: 0,
  }
}

/** API falsa em que /fazendas responde por `responderFazendas` (com acesso à URL). */
function api(responderFazendas: (url: string) => Response | Promise<Response> = paginaFazendas) {
  const corpos: Record<string, unknown>[] = []
  const urls: string[] = []
  const base = apiFalsa({
    ...csrf(),
    'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', PERMISSOES)),
    'GET /api/v1/usinas': () =>
      jsonResponse({ itens: [], pagina: 0, tamanho: 10, totalItens: 0, totalPaginas: 0 }),
    'GET /api/v1/usinas/5': () =>
      jsonResponse(usina({ id: 150, codigo: 'FZD-0150', nome: 'Fazenda Distante' })),
    'POST /api/v1/usinas': (init) => {
      corpos.push(JSON.parse(String(init?.body)))
      return jsonResponse(usina(), 201)
    },
    'PUT /api/v1/usinas/5': (init) => {
      corpos.push(JSON.parse(String(init?.body)))
      return jsonResponse(usina())
    },
  })
  const fetchFn = vi.fn<typeof fetch>(async (input, init) => {
    const url = String(input)
    if (url.startsWith('/api/v1/fazendas?')) {
      urls.push(url)
      return responderFazendas(url)
    }
    return base.fetchFn(input, init)
  })
  return { fetchFn, corpos, urls }
}

/** Digita no campo de fazenda da janela e espera a busca (que aguarda 250 ms sem digitação). */
async function digitarFazenda(termo: string) {
  const campo = screen.getByRole('combobox', { name: 'Fazenda (opcional)' })
  await fireEvent.focus(campo)
  await fireEvent.update(campo, termo)
  await new Promise((r) => setTimeout(r, 300))
}

async function buscar(termo: string) {
  await fireEvent.update(screen.getByRole('searchbox', { name: 'Buscar fazenda' }), termo)
  await fireEvent.click(screen.getByRole('button', { name: 'Buscar fazenda' }))
}

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
})

describe('seletor de fazendas', () => {
  it('na janela "Nova usina", busca enquanto se digita e envia a fazenda escolhida', async () => {
    const { fetchFn, corpos, urls } = api()
    await montarApp(fetchFn, '/usinas/nova')
    const janela = await screen.findByRole('dialog', { name: 'Nova usina' })

    await digitarFazenda('Fazenda 103')
    await fireEvent.mouseDown(
      await within(janela).findByRole('option', { name: /FZD-0103 · Fazenda 103/ }),
    )
    expect(within(janela).getByRole('combobox', { name: 'Fazenda (opcional)' })).toHaveValue(
      'FZD-0103 · Fazenda 103',
    )
    expect(urls[urls.length - 1]).toContain('busca=Fazenda+103')

    await fireEvent.update(within(janela).getByLabelText(/Nome da usina/), 'Nova usina')
    await fireEvent.click(within(janela).getByRole('button', { name: 'Salvar usina' }))
    await waitFor(() => expect(corpos[0]).toMatchObject({ nome: 'Nova usina', fazendaId: 103 }))
  })

  it('na edição mantém visível a fazenda vinculada que não está nos resultados e permite limpar', async () => {
    const { fetchFn, corpos } = api()
    const { router } = await montarApp(fetchFn, '/usinas/5/editar')

    await waitFor(() =>
      expect(screen.getByText(/Selecionada:/).textContent).toContain('FZD-0150 · Fazenda Distante'),
    )
    expect(screen.queryByRole('button', { name: /FZD-0150/ })).not.toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Remover fazenda/ }))
    expect(screen.getByText('Nenhuma fazenda selecionada.')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar usina' }))
    await waitFor(() => expect(router.currentRoute.value.name).toBe('usina'))
    expect(corpos[0]).not.toHaveProperty('fazendaId')
  })

  it('busca sem resultados e falha de carregamento mantêm a seleção', async () => {
    let falhar = false
    const { fetchFn } = api((url) => (falhar ? problema(503, 'X', 'x') : paginaFazendas(url)))
    await montarApp(fetchFn, '/usinas/5/editar')
    await waitFor(() => expect(screen.getByText(/Selecionada:/).textContent).toContain('FZD-0150'))

    await buscar('inexistente')
    expect(
      await screen.findByText('Nenhuma fazenda encontrada para “inexistente”.'),
    ).toBeInTheDocument()

    falhar = true
    await buscar('outra')
    const alerta = await screen.findByRole('alert')
    expect(within(alerta).getByText(/A API está indisponível/)).toBeInTheDocument()
    expect(alerta.textContent).toContain('A seleção atual foi mantida.')
    expect(screen.getByText(/Selecionada:/).textContent).toContain('FZD-0150 · Fazenda Distante')
  })

  it('resposta antiga que chega depois não substitui a busca atual', async () => {
    let liberarAntiga: () => void = () => {}
    const { fetchFn } = api((url) => {
      if (url.includes('busca=lenta')) {
        return new Promise<Response>((resolve) => {
          liberarAntiga = () =>
            resolve(
              jsonResponse({
                itens: [{ id: 999, codigo: 'FZD-0999', nome: 'Resultado antigo', usinas: 0 }],
                pagina: 0,
                tamanho: 8,
                totalItens: 1,
                totalPaginas: 1,
              }),
            )
        })
      }
      return paginaFazendas(url)
    })
    await montarApp(fetchFn, '/usinas/nova')
    await screen.findByRole('dialog', { name: 'Nova usina' })

    await digitarFazenda('lenta')
    await digitarFazenda('Fazenda 104')
    expect(
      await screen.findByRole('option', { name: /FZD-0104 · Fazenda 104/ }),
    ).toBeInTheDocument()
    liberarAntiga()
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByText(/Resultado antigo/)).not.toBeInTheDocument()
    expect(screen.getByRole('option', { name: /FZD-0104/ })).toBeInTheDocument()
  })

  it('sem permissão de consulta informa e não impede salvar sem fazenda', async () => {
    const { fetchFn } = api(() =>
      problema(403, 'ACESSO_NEGADO', 'Você não tem permissão para esta ação.'),
    )
    await montarApp(fetchFn, '/usinas/nova')
    await screen.findByRole('dialog', { name: 'Nova usina' })
    await digitarFazenda('qualquer')
    expect(
      await screen.findByText(/Você não tem permissão para consultar fazendas/),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar usina' })).toBeEnabled()
  })
})
