/**
 * Dados de demonstração do assistente "✍️ Associados — Novo contrato" (NC-01 a NC-08). Não há no
 * backend modelos internos, proposta comercial, checklist de documentos nem integração com o
 * sistema de assinatura (docs/lacunas-backend.md); os valores são os dos quadros do protótipo.
 */
import { disponivel, modelosDemo } from '@/features/documentos/documentos.mock'

import { modoSimulado, responder } from '../simulacao.mock'
import { registrarContrato, type ContratoResumo } from './contratos.mock'

export interface UcCandidata {
  id: string
  nome: string
  numero: string
  situacao: 'EM_CONTRATACAO' | 'FATURANDO'
  /** Falso quando a UC já tem contrato assinado. */
  disponivel: boolean
}

export interface ModeloInterno {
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

/**
 * Os modelos internos são os de Documentos (SM-01): cada tipo de contrato usa a versão disponível do
 * modelo correspondente, e um modelo sem versão disponível não aparece. Disponibilizar uma versão nova
 * em Documentos muda a versão oferecida aqui; contratos já emitidos preservam a deles.
 */
const MODELO_DO_TIPO = [
  {
    valor: 'TERMO_ADESAO',
    titulo: 'Termo de Adesão',
    documento: 'Termo de Adesão — Pessoa Física',
    uso: 'primeira contratação do associado',
  },
  {
    valor: 'ADITIVO_UC',
    titulo: 'Aditivo de UC',
    documento: 'Aditivo de substituição de UC',
    uso: 'inclusão de UC para associado existente',
  },
  {
    valor: 'TERMO_CANCELAMENTO',
    titulo: 'Termo de Cancelamento',
    documento: 'Termo de Cancelamento',
    uso: 'encerramento contratual',
  },
]

export function modelosInternos(): ModeloInterno[] {
  return MODELO_DO_TIPO.flatMap((t) => {
    const m = modelosDemo().find((x) => x.nome === t.documento)
    const v = m && disponivel(m)
    return v
      ? [
          {
            valor: t.valor,
            titulo: t.titulo,
            versao: v.numero,
            descricao: `Versão ${v.numero} · ${t.uso}`,
          },
        ]
      : []
  })
}

const ASSOCIADOS: AssociadoContratacao[] = [
  {
    id: 'fabio-henrique-matos',
    nome: 'Fábio Henrique Matos',
    tipo: 'PF',
    documento: '278.***.142-16',
    clienteDesde: '08/2026',
    situacaoCliente: 'Ativo',
    temAdesaoAssinada: true,
    distribuidora: 'Energisa MS',
    ucs: [
      {
        id: 'uc-9021',
        nome: 'Sítio Boa Vista',
        numero: '6***9021',
        situacao: 'EM_CONTRATACAO',
        disponivel: true,
      },
      {
        id: 'uc-5530',
        nome: 'Residência',
        numero: '6***5530',
        situacao: 'FATURANDO',
        disponivel: false,
      },
      {
        id: 'uc-5544',
        nome: 'Comércio — loja',
        numero: '6***5544',
        situacao: 'FATURANDO',
        disponivel: false,
      },
    ],
    condicoes: {
      usina: 'Boa Energia — não comprova rateio efetivado',
      desconto: '15%',
      proposta: 'PC-2026-0311',
      vigencia: '12 meses, renovação automática',
      responsavel: 'Mariana Alves',
    },
    documentos: [
      { rotulo: 'Documento de identificação do titular', concluido: true },
      { rotulo: 'Conta de energia da UC Sítio Boa Vista', concluido: true },
      { rotulo: 'Comprovante de titularidade da UC', concluido: false },
    ],
    signatarios: [
      { nome: 'Fábio Henrique Matos', papel: 'Titular · fab***@email.com' },
      { nome: 'Mariana Alves', papel: 'Responsável · Em Conta' },
    ],
  },
]

export function listarAssociadosParaContrato(): Promise<AssociadoContratacao[]> {
  return responder(() => ASSOCIADOS)
}

export interface Envio {
  contrato: ContratoResumo
  enviadoEm: Date
}

/** Envia ao sistema de assinatura (simulado): o contrato entra em Contratos aguardando assinatura. */
export function enviarParaAssinatura(
  associado: AssociadoContratacao,
  modelo: ModeloInterno,
  ucs: UcCandidata[],
): Promise<Envio> {
  if (modoSimulado() === 'falha-envio') {
    return Promise.reject(new Error('Não foi possível enviar ao sistema de assinatura.'))
  }
  return responder(() => {
    const enviadoEm = new Date()
    const contrato = registrarContrato({
      documento: `${modelo.titulo} — ${ucs.map((u) => u.nome).join(', ')}`,
      associado: associado.nome,
      situacao: 'AGUARDANDO',
      assinaturas: 0,
      signatarios: associado.signatarios.length,
      criadoEm: enviadoEm.toISOString().slice(0, 10),
      concluidoEm: null,
    })
    return { contrato, enviadoEm }
  })
}

export const chavesNovoContrato = {
  associados: ['contratos-demo', 'associados-para-contrato'] as const,
}
