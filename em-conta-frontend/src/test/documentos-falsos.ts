import { jsonResponse } from './render-with-providers'

const autor = { id: 1, nome: 'Pessoa adm@x.br' }

/** Resumo de modelo como GET /documentos/modelos devolve. */
export function resumoModelo(
  id: number,
  nome: string,
  tipo: 'ADESAO' | 'ADITIVO' | 'CANCELAMENTO',
  disponivel?: number,
  rascunho?: number,
) {
  return {
    id,
    nome,
    tipo,
    versaoDisponivel: disponivel,
    versaoRascunho: rascunho,
    atualizadoEm: '2026-12-05T12:00:00Z',
    atualizadoPor: autor,
    versao: 0,
  }
}

/** Um modelo disponível de cada tipo, para as telas que só escolhem o modelo (Funil, Novo contrato). */
export const modelosDisponiveis = () =>
  jsonResponse({
    itens: [
      resumoModelo(1, 'Termo de Adesão — Pessoa Física', 'ADESAO', 3),
      resumoModelo(2, 'Aditivo de UC', 'ADITIVO', 1),
      resumoModelo(3, 'Termo de Cancelamento', 'CANCELAMENTO', 2),
    ],
    pagina: 0,
    tamanho: 100,
    totalItens: 3,
    totalPaginas: 1,
  })
