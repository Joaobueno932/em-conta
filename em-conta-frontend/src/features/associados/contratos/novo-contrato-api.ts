import { disponivel, type Modelo, type TipoContrato } from '@/features/documentos/documentos-api'
import type { HttpClient } from '@/shared/api/http-client'

import {
  buscarCandidatos,
  criarContrato,
  reenviarContrato,
  type ContratoDetalhe,
} from './contratos-api'

/**
 * Assistente "✍️ Associados — Novo contrato" (NC-01 a NC-08) sobre a API (M9): candidatos, modelos
 * disponíveis de Documentos, a checklist dos documentos obrigatórios do associado e o envio, que gera o
 * documento real e o manda ao associado. As condições comerciais dependem da proposta (DP-02) e ficam
 * "a definir"; a assinatura segue a ordem associado → Em Conta.
 */
export interface UcCandidata {
  id: string
  nome: string
  numero: string
  situacao: 'EM_CONTRATACAO' | 'FATURANDO'
  /** Falso quando a UC já tem contrato assinado. */
  disponivel: boolean
}

export interface ModeloInterno {
  id: number
  valor: string
  titulo: string
  versao: number
  descricao: string
}

export interface AssociadoContratacao {
  id: string
  nome: string
  tipo: 'PF' | 'PJ'
  documento: string
  clienteDesde: string
  situacaoCliente: string
  temAdesaoAssinada: boolean
  distribuidora: string
  ucs: UcCandidata[]
  condicoes: {
    usina: string
    desconto: string
    proposta: string
    vigencia: string
    responsavel: string
  }
  documentos: { rotulo: string; concluido: boolean }[]
  signatarios: { nome: string; papel: string }[]
}

const MODELO_DO_TIPO: { valor: string; tipo: TipoContrato; uso: string }[] = [
  { valor: 'TERMO_ADESAO', tipo: 'Adesão', uso: 'primeira contratação do associado' },
  { valor: 'ADITIVO_UC', tipo: 'Aditivo', uso: 'inclusão de UC para associado existente' },
  { valor: 'TERMO_CANCELAMENTO', tipo: 'Cancelamento', uso: 'encerramento contratual' },
]

/** Cada tipo usa a versão disponível do primeiro modelo daquele tipo (SM-01). */
export function modelosInternos(modelos: readonly Modelo[]): ModeloInterno[] {
  return MODELO_DO_TIPO.flatMap((t) => {
    const m = modelos.find((x) => x.tipo === t.tipo && disponivel(x))
    const v = m && disponivel(m)
    return m && v
      ? [
          {
            id: m.id,
            valor: t.valor,
            titulo: m.nome,
            versao: v.numero,
            descricao: `Versão ${v.numero} · ${t.uso}`,
          },
        ]
      : []
  })
}

const A_DEFINIR = 'A definir (depende da proposta comercial)'
const OBRIGATORIOS: Record<'PF' | 'PJ', [string, string][]> = {
  PF: [
    ['IDENTIFICACAO', 'Documento de identificação do titular'],
    ['COMPROVANTE_ENDERECO', 'Comprovante de endereço'],
  ],
  PJ: [
    ['CONTRATO_SOCIAL', 'Contrato social'],
    ['CARTAO_CNPJ', 'Cartão CNPJ'],
  ],
}

/** Associados que casam com a busca (nome ou início do CPF/CNPJ), com as UCs e a checklist. */
export async function buscarAssociadosParaContrato(
  http: HttpClient,
  busca: string,
  responsavel: string,
): Promise<AssociadoContratacao[]> {
  if (busca.trim().length < 2) return []
  const candidatos = await buscarCandidatos(http, busca)
  return Promise.all(
    candidatos.map(async (c) => {
      const tipo = c.tipo as 'PF' | 'PJ'
      const docs = await http
        .get<{ tipo: string }[]>(`/v1/associados/${c.id}/documentos`)
        .catch(() => [] as { tipo: string }[])
      const tipos = new Set(docs.map((d) => d.tipo))
      return {
        id: String(c.id),
        nome: c.nome,
        tipo,
        documento: c.documentoMascarado,
        clienteDesde: '—',
        situacaoCliente: '—',
        temAdesaoAssinada: c.temAdesaoAssinada,
        distribuidora: 'Energisa MS',
        ucs: c.ucs.map((u) => ({
          id: String(u.id),
          nome: u.denominacao ?? 'UC',
          numero: u.numero,
          situacao: u.contratada ? 'FATURANDO' : 'EM_CONTRATACAO',
          disponivel: !u.contratada,
        })),
        condicoes: {
          usina: A_DEFINIR,
          desconto: A_DEFINIR,
          proposta: '—',
          vigencia: A_DEFINIR,
          responsavel,
        },
        documentos: OBRIGATORIOS[tipo].map(([t, rotulo]) => ({ rotulo, concluido: tipos.has(t) })),
        signatarios: [
          { nome: c.nome, papel: 'Titular · e-mail do contato no cadastro' },
          { nome: responsavel, papel: 'Responsável · Em Conta' },
        ],
      }
    }),
  )
}

export interface Envio {
  contrato: ContratoDetalhe
  enviadoEm: Date
}

/** O sistema de assinatura falhou: o contrato ficou em rascunho e pode ser reenviado. */
export class EnvioFalhou extends Error {
  constructor(readonly contratoId: number) {
    super('Não foi possível enviar ao sistema de assinatura.')
  }
}

export async function enviarParaAssinatura(
  http: HttpClient,
  associadoId: number,
  modeloId: number,
  ucIds: number[],
  rascunho: number | null,
): Promise<Envio> {
  const contrato = rascunho
    ? await reenviarContrato(http, rascunho)
    : await criarContrato(http, { associadoId, modeloId, ucIds })
  if (contrato.situacao === 'RASCUNHO') throw new EnvioFalhou(contrato.id)
  return { contrato, enviadoEm: new Date() }
}

export const chavesNovoContrato = {
  associados: (busca: string) => ['contratos', 'candidatos', busca] as const,
}
