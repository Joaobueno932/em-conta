/**
 * Apoio comum aos dados de demonstração de Associados (contratos, pendências e histórico geral),
 * que ainda não têm endpoint no backend (ver docs/lacunas-backend.md). Nada daqui fala com a API.
 *
 * `?simular=carregando` na URL deixa a consulta pendente e `?simular=erro` faz ela falhar: servem
 * para conferir os quadros de carregamento e de erro contra o protótipo enquanto não há servidor.
 * `?simular=falha-envio` faz só o envio para assinatura falhar (NC-08).
 */
export class FalhaSimulada extends Error {
  constructor() {
    super('Não foi possível carregar os dados agora. Tente novamente em instantes.')
    this.name = 'FalhaSimulada'
  }
}

export function modoSimulado(): string | null {
  if (typeof window === 'undefined') return null
  return new URLSearchParams(window.location.search).get('simular')
}

/** Resolve como uma chamada de rede, respeitando `?simular=`. */
export function responder<T>(valor: () => T): Promise<T> {
  const modo = modoSimulado()
  if (modo === 'carregando') return new Promise<T>(() => {})
  if (modo === 'erro') return Promise.reject(new FalhaSimulada())
  return Promise.resolve().then(valor)
}

/**
 * Dia em que as pranchas de Associados estão congeladas. Os dados ilustrativos vão até ele e o
 * período padrão do histórico termina nele; o que a demonstração registra (pendência resolvida,
 * alteração de contato) usa esse dia com a hora real, para cair no mesmo período.
 */
export const HOJE_DEMO = '2026-10-19'

/** Último registro ilustrativo do dia da demonstração (histórico, 08:42). */
const ULTIMO_REGISTRO_DEMO = '08:42'

/**
 * "2026-10-19T14:32": o dia da demonstração com a hora atual. Antes das 08:43 a hora fica em 08:43,
 * para o que a demonstração registra continuar depois dos dados ilustrativos do mesmo dia.
 */
export function agoraDemo(): string {
  const d = new Date()
  const doisDigitos = (n: number) => String(n).padStart(2, '0')
  const hora = `${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`
  return `${HOJE_DEMO}T${hora > ULTIMO_REGISTRO_DEMO ? hora : '08:43'}`
}

/** Comparação de busca sem acento e sem caixa. */
export function normalizar(texto: string): string {
  return texto
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
}

/** "2026-10-13" → "13/10/2026". */
export function dataCurta(iso: string): string {
  const [ano, mes, dia] = iso.slice(0, 10).split('-')
  return `${dia}/${mes}/${ano}`
}

/** "2026-10-18T16:42" → "18/10/2026, 16:42". */
export function dataHora(iso: string): string {
  return `${dataCurta(iso)}, ${iso.slice(11, 16)}`
}

export interface Pagina<T> {
  itens: T[]
  totalItens: number
  totalPaginas: number
}

export function paginar<T>(lista: T[], pagina: number, tamanho: number): Pagina<T> {
  const totalPaginas = Math.max(1, Math.ceil(lista.length / tamanho))
  const atual = Math.min(pagina, totalPaginas - 1)
  return {
    itens: lista.slice(atual * tamanho, atual * tamanho + tamanho),
    totalItens: lista.length,
    totalPaginas,
  }
}
