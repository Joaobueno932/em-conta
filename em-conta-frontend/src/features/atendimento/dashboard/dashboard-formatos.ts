/** Formatos e meses do Dashboard de atendimento (o bloco Comercial vem de /comercial/resultado, M13). */

export const MESES = [
  'Janeiro',
  'Fevereiro',
  'Março',
  'Abril',
  'Maio',
  'Junho',
  'Julho',
  'Agosto',
  'Setembro',
  'Outubro',
  'Novembro',
  'Dezembro',
]

/** Mês corrente (0 = janeiro); meses depois dele ficam apagados no seletor. */
export const mesCorrente = () => {
  const hoje = new Date()
  return { ano: hoje.getFullYear(), mes: hoje.getMonth() }
}

export interface Barra {
  rotulo: string
  valor: number
}

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
export const reais = (valor: number) => moeda.format(valor).replace(/ /g, ' ')
export const porcento = (parte: number, total: number) =>
  total ? `${((parte / total) * 100).toFixed(1).replace('.', ',')}%` : '—'
export const arredondar = (valor: number) => Math.round(valor * 100) / 100
