import { reactive } from 'vue'

/**
 * Dados da usina que o protótipo mostra e o backend ainda não guarda (docs/lacunas-backend.md):
 * responsável interno, tags, coordenadas, instituição, dados técnicos, disponibilidade e estimativas
 * de geração. Ficam só na memória do navegador, por usina, e começam vazios — nenhuma usina real
 * ganha valor inventado; a tela mostra "—" até alguém preencher na aba Informações ou no cadastro.
 * Quando a API tiver esses campos, este arquivo dá lugar a eles em usinas-api.ts.
 */
export interface ComplementoUsina {
  responsavel: string
  tags: string
  coordenadas: string
  instituicao: string
  potenciaKwp: string
  marcaInversores: string
  quantidadeInversores: string
  recebeNovosClientes: boolean
  /** Estimativa de geração por mês, de janeiro a dezembro, em kWh (texto como digitado). */
  estimativas: string[]
}

/** Equipe interna que o protótipo usa como responsável pelas usinas. */
export const RESPONSAVEIS_DEMO = ['Mariana Alves', 'Pedro Costa', 'João Lucas']

export function complementoVazio(): ComplementoUsina {
  return {
    responsavel: '',
    tags: '',
    coordenadas: '',
    instituicao: '',
    potenciaKwp: '',
    marcaInversores: '',
    quantidadeInversores: '',
    recebeNovosClientes: true,
    estimativas: Array.from({ length: 12 }, () => ''),
  }
}

const complementos = reactive(new Map<number, ComplementoUsina>())

export function complementoDa(id: number): ComplementoUsina {
  return complementos.get(id) ?? complementoVazio()
}

export function salvarComplemento(id: number, dados: ComplementoUsina) {
  complementos.set(id, { ...dados, estimativas: [...dados.estimativas] })
}

/** "1.200 kWp" a partir do que foi digitado; vazio vira "—". */
export function potenciaFormatada(c: ComplementoUsina): string {
  const n = Number(c.potenciaKwp.replace(/\./g, '').replace(',', '.'))
  return c.potenciaKwp.trim() && Number.isFinite(n)
    ? `${n.toLocaleString('pt-BR')} kWp`
    : c.potenciaKwp.trim() || '—'
}

/** Para os testes: volta ao estado inicial, sem complemento em nenhuma usina. */
export function reiniciarComplementosDemo() {
  complementos.clear()
}
