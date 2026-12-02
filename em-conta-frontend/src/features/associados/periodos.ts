import { dataCurta, HOJE_DEMO } from './simulacao.mock'

/**
 * Campo de período dos popovers de filtro (OV-P01 e OV-C01): o quadro mostra o intervalo do mês
 * ("01/10/2026 – 19/10/2026"), mas sem escolha a lista não é limitada ("Todo o período"). O valor
 * do campo é "de|ate" em ISO; vazio é sem limite.
 */
export function rotuloPeriodo(de: string, ate: string): string {
  if (de === ate) return dataCurta(de)
  return `${de ? dataCurta(de) : '…'} – ${ate ? dataCurta(ate) : '…'}`
}

function diasAntes(dias: number) {
  const d = new Date(`${HOJE_DEMO}T12:00:00Z`)
  d.setUTCDate(d.getUTCDate() - dias)
  return d.toISOString().slice(0, 10)
}

const PERIODOS = [
  { de: '', ate: '' },
  { de: HOJE_DEMO, ate: HOJE_DEMO },
  { de: diasAntes(6), ate: HOJE_DEMO },
  { de: `${HOJE_DEMO.slice(0, 8)}01`, ate: HOJE_DEMO },
]

/** Opções do campo; o período atual entra na lista quando veio de outro lugar (a URL). */
export function opcoesDePeriodo(de: string, ate: string) {
  const opcoes = PERIODOS.map((p) => ({
    valor: `${p.de}|${p.ate}`,
    rotulo: p.de ? rotuloPeriodo(p.de, p.ate) : 'Todo o período',
  }))
  const atual = `${de}|${ate}`
  return opcoes.some((o) => o.valor === atual)
    ? opcoes
    : [...opcoes, { valor: atual, rotulo: rotuloPeriodo(de, ate) }]
}

export function periodoDoValor(valor: string): { de: string; ate: string } {
  const [de = '', ate = ''] = valor.split('|')
  return { de, ate }
}
