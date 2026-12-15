import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Configuração do simulador de economia (/configuracoes/simulador): tarifas, impostos, bandeiras, COSIP, consumo
 * mínimo, usina, projeção e textos da proposta. Cada alteração grava uma versão nova, com data de início de vigência,
 * justificativa e auditoria campo a campo. O simulador usa a versão vigente hoje; a cobrança, a vigente na competência.
 */
export type VersaoConfiguracao = components['schemas']['VersaoConfiguracaoSimulador']
export type ResumoVersao = components['schemas']['ResumoVersaoConfiguracaoSimulador']
/** O backend sempre envia todos os campos; o contrato os marca como opcionais. */
type Completo<T> = T extends (infer U)[]
  ? Completo<U>[]
  : T extends object
    ? { [K in keyof T]-?: Completo<NonNullable<T[K]>> }
    : T
export type ConfiguracaoSimulador = Completo<VersaoConfiguracao['configuracao']>
export type FaixaCosip = ConfiguracaoSimulador['cosipResidencial'][number]

export const chavesSimulador = {
  todas: ['configuracao-simulador'] as const,
  vigente: ['configuracao-simulador', 'vigente'] as const,
  versoes: ['configuracao-simulador', 'versoes'] as const,
  versao: (n: number) => ['configuracao-simulador', 'versao', n] as const,
}

const BASE = '/v1/configuracoes/simulador'

export const configuracaoVigente = (http: HttpClient) => http.get<VersaoConfiguracao>(BASE)
export const versoesConfiguracao = (http: HttpClient) => http.get<ResumoVersao[]>(`${BASE}/versoes`)
export const versaoConfiguracao = (http: HttpClient, n: number) =>
  http.get<VersaoConfiguracao>(`${BASE}/versoes/${n}`)

export const alterarConfiguracao = (
  http: HttpClient,
  versao: number,
  vigenteDesde: string,
  configuracao: ConfiguracaoSimulador,
  justificativa: string,
) =>
  http.request<VersaoConfiguracao>('PUT', BASE, {
    body: { versao, vigenteDesde, configuracao, justificativa },
  })

/** Campo numérico simples do formulário: caminho na configuração e rótulo. */
export interface CampoNumerico {
  caminho: string
  rotulo: string
  ajuda?: string
  inteiro?: boolean
}

export const GRUPOS_NUMERICOS: { titulo: string; subtitulo: string; campos: CampoNumerico[] }[] = [
  {
    titulo: 'Tarifas sem tributos (R$/kWh)',
    subtitulo:
      'A cobrança usa a de baixa tensão (B1, B2, B3 e MT) ou a de B4, pela classificação da UC. PIS/COFINS em fração.',
    campos: [
      { caminho: 'tarifas.baixaTensao.semImposto', rotulo: 'Baixa tensão (B1, B2, B3, MT)' },
      { caminho: 'tarifas.baixaTensao.pisCofins', rotulo: 'PIS/COFINS da baixa tensão' },
      { caminho: 'tarifas.baixaTensaoB4.semImposto', rotulo: 'Baixa tensão B4' },
      { caminho: 'tarifas.baixaTensaoB4.pisCofins', rotulo: 'PIS/COFINS da B4' },
      { caminho: 'tarifas.foraPonta.semImposto', rotulo: 'Fora ponta' },
      { caminho: 'tarifas.foraPonta.pisCofins', rotulo: 'PIS/COFINS fora ponta' },
      { caminho: 'tarifas.ponta.semImposto', rotulo: 'Ponta' },
      { caminho: 'tarifas.ponta.pisCofins', rotulo: 'PIS/COFINS ponta' },
      { caminho: 'tarifas.demanda.semImposto', rotulo: 'Demanda (R$/kW)' },
    ],
  },
  {
    titulo: 'Impostos (fração: 0,17 = 17%)',
    subtitulo: 'PIS/COFINS da demanda só entra no cálculo da tarifa de demanda.',
    campos: [
      { caminho: 'impostos.icms', rotulo: 'ICMS' },
      { caminho: 'impostos.pis', rotulo: 'PIS' },
      { caminho: 'impostos.cofins', rotulo: 'COFINS' },
      { caminho: 'impostos.pisCofinsDemanda', rotulo: 'PIS/COFINS da demanda' },
    ],
  },
  {
    titulo: 'Bandeiras (R$/kWh adicional)',
    subtitulo: 'Adicional por bandeira tarifária.',
    campos: [
      { caminho: 'bandeiras.VERDE', rotulo: 'Verde' },
      { caminho: 'bandeiras.AMARELA', rotulo: 'Amarela' },
      { caminho: 'bandeiras.VERMELHA_P1', rotulo: 'Vermelha P1' },
      { caminho: 'bandeiras.VERMELHA_P2', rotulo: 'Vermelha P2' },
    ],
  },
  {
    titulo: 'Consumo mínimo por ligação (kWh)',
    subtitulo: 'Consumo mínimo faturável pela concessionária.',
    campos: [
      { caminho: 'consumoMinimo.MONOFASICO', rotulo: 'Monofásico' },
      { caminho: 'consumoMinimo.BIFASICO', rotulo: 'Bifásico' },
      { caminho: 'consumoMinimo.TRIFASICO', rotulo: 'Trifásico' },
      { caminho: 'consumoMinimo.MEDIA_TENSAO', rotulo: 'Média tensão' },
    ],
  },
  {
    titulo: 'Usina, projeção e proposta',
    subtitulo: 'Reajuste anual composto: 1,05 = 5% ao ano. Desconto padrão em fração (0,2 = 20%).',
    campos: [
      { caminho: 'usina.capacidadeReferenciaKwhMes', rotulo: 'Capacidade da usina (kWh/mês)' },
      { caminho: 'usina.potenciaReferenciaKwp', rotulo: 'Potência da usina (kWp)' },
      { caminho: 'projecao.reajusteAnual', rotulo: 'Reajuste anual' },
      { caminho: 'projecao.anos', rotulo: 'Anos da projeção', inteiro: true },
      { caminho: 'descontoPadrao', rotulo: 'Desconto padrão' },
      { caminho: 'validadePropostaDias', rotulo: 'Validade da proposta (dias)', inteiro: true },
    ],
  },
]

export const CAMPOS_INSTITUCIONAIS: { caminho: string; rotulo: string }[] = [
  { caminho: 'institucional.nomeEmpresa', rotulo: 'Nome da empresa' },
  { caminho: 'institucional.distribuidora', rotulo: 'Distribuidora' },
  { caminho: 'institucional.whatsapp', rotulo: 'WhatsApp' },
  { caminho: 'institucional.whatsappLink', rotulo: 'Link do WhatsApp' },
  { caminho: 'institucional.site', rotulo: 'Site' },
]

/** Lê um caminho com pontos (`tarifas.baixaTensao.semImposto`). */
export function ler(obj: unknown, caminho: string): unknown {
  return caminho
    .split('.')
    .reduce<unknown>((o, k) => (o as Record<string, unknown> | undefined)?.[k], obj)
}

/** Grava num caminho com pontos, criando os objetos do meio. */
export function gravar(obj: Record<string, unknown>, caminho: string, valor: unknown) {
  const partes = caminho.split('.')
  let o = obj
  for (const k of partes.slice(0, -1)) {
    o[k] ??= {}
    o = o[k] as Record<string, unknown>
  }
  o[partes[partes.length - 1]!] = valor
}

/** Número digitado com vírgula ou ponto; vazio ou inválido vira NaN (o backend recusa). */
export const paraNumero = (texto: string) =>
  texto.trim() === '' ? Number.NaN : Number(texto.trim().replace(',', '.'))

export const paraTexto = (v: unknown) =>
  typeof v === 'number' ? String(v).replace('.', ',') : String(v ?? '')
