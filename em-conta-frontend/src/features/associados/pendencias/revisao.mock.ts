/**
 * Tratamento das pendências nos painéis de revisão (prancha "🪟 Associados — Pendências: painéis de
 * revisão", RV-C1 a RV-X3). Sem endpoint no backend (docs/lacunas-backend.md): as correções, os
 * arquivos e as conferências ficam só nesta página, e resolver a pendência a move para as
 * resolvidas em pendencias.mock.ts. `?simular=falha-revisao` faz a gravação falhar (RV-C5).
 */
import { dataHora, modoSimulado, responder } from '../simulacao.mock'
import { obterPendencia, resolverPendencia, type Pendencia } from './pendencias.mock'

export type TipoTratamento =
  'IDENTIFICADA' | 'ATRIBUIDA' | 'ARQUIVO' | 'CONFERIDO' | 'COMPLEMENTO' | 'ATUALIZADO'

export interface EventoTratamento {
  tipo: TipoTratamento
  titulo: string
  detalhe: string
  em: string
}

export interface CampoCorrecao {
  chave: 'telefone' | 'email' | 'endereco'
  rotulo: string
  ajuda: string
  valorAtual: string | null
}

export interface ArquivoRecebido {
  nome: string
  tamanho: string
  enviadoPor: string
  em: string
  url: string | null
}

export type SituacaoDocumento = 'SOLICITADO' | 'RECEBIDO' | 'CONFERIDO' | 'COMPLEMENTO'

export interface DocumentoSolicitado {
  titulo: string
  descricao: string
  situacao: SituacaoDocumento
  arquivo: ArquivoRecebido | null
  aviso: string | null
}

export interface UcRevisao {
  nome: string
  numero: string
  situacao: 'EM_CONTRATACAO' | 'FATURANDO'
  afetada: boolean
}

export interface CadastroConflito {
  titulo: string
  nome: string
  cpf: string
  conflito: boolean
  cadastradoEm: string
  situacao: 'Ativo' | 'Em contratação'
  ucs: number
}

export interface DetalheRevisao {
  pendencia: Pendencia
  associadoResumo: string
  registroAfetado: string
  identificacao: string
  eventos: EventoTratamento[]
  campo?: CampoCorrecao
  documento?: DocumentoSolicitado
  ucs?: UcRevisao[]
  dadosUc?: { distribuidora: string; endereco: string; cep: string }
  conflito?: CadastroConflito[]
  aviso?: string
}

const estados = new Map<number, DetalheRevisao>()

/** Volta os tratamentos ao estado inicial (testes). */
export function reiniciarRevisoesDemo() {
  estados.clear()
}

const agora = () => {
  const d = new Date()
  const doisDigitos = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}-${doisDigitos(d.getDate())}T${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`
}

function campoDa(p: Pendencia): CampoCorrecao {
  if (/e-?mail/i.test(p.descricao) && !/telefone/i.test(p.descricao))
    return {
      chave: 'email',
      rotulo: 'E-mail',
      ajuda: 'Será usado como e-mail principal do associado.',
      valorAtual: null,
    }
  if (/endere/i.test(p.descricao))
    return {
      chave: 'endereco',
      rotulo: 'Endereço',
      ajuda: 'Logradouro, número e bairro, como no comprovante de endereço.',
      valorAtual: 'incompleto',
    }
  return {
    chave: 'telefone',
    rotulo: 'Telefone',
    ajuda: 'Será usado como contato principal do associado.',
    valorAtual: null,
  }
}

// Detalhes dos quatro casos desenhados nas pranchas; os demais seguem o mesmo molde.
function criarDetalhe(p: Pendencia): DetalheRevisao {
  const identificada = {
    tipo: 'IDENTIFICADA' as const,
    titulo: 'Pendência identificada',
    detalhe: p.descricao,
    em: `${p.identificadaEm}T10:05`,
  }
  const base = {
    pendencia: p,
    associadoResumo: `${p.associado} · ${p.tipo}`,
    registroAfetado: 'Cadastro',
    identificacao: p.identificadaEm.split('-').reverse().join('/'),
    eventos: [identificada],
  }
  if (p.associado === 'Maria Eduarda Lopes' && p.categoria === 'CONTATO')
    return {
      ...base,
      associadoResumo: 'Maria Eduarda Lopes · PF · CPF ***.***.789-**',
      registroAfetado: 'Contato principal',
      identificacao: '17/10/2026 · automaticamente na validação do cadastro',
      eventos: [
        { ...identificada, detalhe: 'Telefone obrigatório para contato não informado' },
        {
          tipo: 'ATRIBUIDA',
          titulo: 'Responsável atribuído',
          detalhe: p.responsavel,
          em: '2026-10-17T10:05',
        },
      ],
      campo: campoDa(p),
    }
  if (p.categoria === 'CONTATO' || p.categoria === 'CADASTRO')
    return { ...base, registroAfetado: 'Contato principal', campo: campoDa(p) }
  if (p.categoria === 'DOCUMENTACAO')
    return {
      ...base,
      ...(p.associado === 'João Pedro Almeida'
        ? {
            associadoResumo: 'João Pedro Almeida · PF · CPF ***.***.214-**',
            identificacao: '19/10/2026 · na conferência inicial do cadastro',
            eventos: [
              {
                ...identificada,
                detalhe: 'Documento de identificação não anexado',
                em: '2026-10-19T08:10',
              },
            ],
          }
        : {}),
      registroAfetado: 'Documentos do cadastro',
      documento: {
        titulo: /identifica/i.test(p.descricao)
          ? 'Documento de identificação com foto'
          : p.descricao,
        descricao: /identifica/i.test(p.descricao)
          ? 'RG, CNH ou documento oficial equivalente · ver notas'
          : 'PDF, JPG ou PNG legível',
        situacao: 'SOLICITADO',
        arquivo: null,
        aviso: null,
      },
    }
  if (p.categoria === 'UC')
    return {
      ...base,
      ...(p.associado === 'Rafael Augusto Lima'
        ? {
            associadoResumo: 'Rafael Augusto Lima · PF · CPF ***.***.537-**',
            eventos: [
              {
                ...identificada,
                detalhe: 'Endereço e CEP da instalação ausentes',
                em: '2026-10-17T15:02',
              },
            ],
          }
        : {}),
      registroAfetado: 'UC 6***2210 · Chácara',
      ucs: [
        { nome: 'Residência', numero: '6***2190', situacao: 'FATURANDO', afetada: false },
        { nome: 'Chácara', numero: '6***2210', situacao: 'EM_CONTRATACAO', afetada: true },
      ],
      dadosUc: { distribuidora: 'Energisa MS', endereco: '', cep: '' },
    }
  return {
    ...base,
    registroAfetado: 'Cadastro · CPF',
    identificacao: `${base.identificacao} · automaticamente`,
    eventos: [
      {
        tipo: 'IDENTIFICADA',
        titulo: 'Possível duplicidade identificada',
        detalhe: 'CPF igual ao de outro cadastro',
        em: `${p.identificadaEm}T17:30`,
      },
    ],
    conflito: [
      {
        titulo: 'Este cadastro',
        nome: p.associado,
        cpf: '***.456.789-**',
        conflito: true,
        cadastradoEm: '16/10/2026 · importação',
        situacao: 'Em contratação',
        ucs: 0,
      },
      {
        titulo: 'Cadastro existente',
        nome: 'Beatriz S. Martins',
        cpf: '***.456.789-**',
        conflito: true,
        cadastradoEm: '02/03/2026 · manual',
        situacao: 'Ativo',
        ucs: 1,
      },
    ],
  }
}

export function obterRevisao(id: number): Promise<DetalheRevisao | null> {
  return obterPendencia(id).then((p) => {
    if (!p) return null
    if (!estados.has(id)) estados.set(id, criarDetalhe(p))
    return structuredClone(estados.get(id)!)
  })
}

function gravar<T>(acao: () => T): Promise<T> {
  if (modoSimulado() === 'falha-revisao')
    return Promise.reject(new Error('Não foi possível salvar a correção.'))
  return responder(acao)
}

function detalhe(id: number) {
  const d = estados.get(id)
  if (!d) throw new Error('Pendência não encontrada.')
  return d
}

/** Correção de contato ou cadastro (RV-C): grava o valor e resolve a pendência. */
export function salvarCorrecao(id: number, valor: string, quem: string) {
  return gravar(() => detalhe(id)).then(async (d) => {
    await resolverPendencia(id, quem)
    d.campo!.valorAtual = valor
    return d
  })
}

const tamanhoLegivel = (bytes: number) =>
  bytes >= 1024 * 1024
    ? `${(bytes / 1024 / 1024).toFixed(1).replace('.', ',')} MB`
    : `${Math.max(1, Math.round(bytes / 1024))} KB`

/** Endereço local do arquivo para "Abrir prévia"; sem suporte (ex.: testes), não há prévia. */
function enderecoLocal(arquivo: File): string | null {
  try {
    return URL.createObjectURL(arquivo)
  } catch {
    return null
  }
}

export const TIPOS_ACEITOS = ['application/pdf', 'image/jpeg', 'image/png']
export const LIMITE_BYTES = 10 * 1024 * 1024

/** Arquivo do documento solicitado (RV-D1 → RV-D3). O arquivo fica só neste navegador. */
export function enviarArquivo(id: number, arquivo: File, quem: string) {
  return gravar(() => {
    const d = detalhe(id)
    const em = agora()
    d.documento = {
      ...d.documento!,
      situacao: 'RECEBIDO',
      aviso: null,
      arquivo: {
        nome: arquivo.name,
        tamanho: tamanhoLegivel(arquivo.size),
        enviadoPor: quem,
        em,
        url: enderecoLocal(arquivo),
      },
    }
    d.eventos = [
      {
        tipo: 'ARQUIVO',
        titulo: 'Arquivo recebido',
        detalhe: `${arquivo.name} · aguardando conferência`,
        em,
      },
      ...d.eventos,
    ]
    return structuredClone(d)
  })
}

/** Conferência aprovada (RV-D5): resolve a pendência. */
export function aprovarDocumento(id: number, quem: string) {
  return gravar(() => detalhe(id)).then(async (d) => {
    await resolverPendencia(id, quem)
    const em = agora()
    d.documento = {
      ...d.documento!,
      situacao: 'CONFERIDO',
      aviso: `Documento conferido por ${quem} em ${dataHora(em)}. Pendência resolvida por conferência — resultado demonstrativo.`,
    }
    d.eventos = [
      { tipo: 'CONFERIDO', titulo: 'Documento conferido', detalhe: `Aprovado por ${quem}`, em },
      ...d.eventos,
    ]
    return structuredClone(d)
  })
}

/** Complemento solicitado (RV-D6): a pendência continua em aberto. */
export function solicitarComplemento(id: number, justificativa: string, quem: string) {
  return gravar(() => {
    const d = detalhe(id)
    const em = agora()
    const resumo =
      justificativa.length > 24 ? `${justificativa.slice(0, 24).trimEnd()}…` : justificativa
    d.documento = {
      ...d.documento!,
      situacao: 'COMPLEMENTO',
      aviso:
        'Complemento solicitado ao associado. A pendência continua em aberto até o envio e a conferência do novo arquivo.',
    }
    d.eventos = [
      {
        tipo: 'COMPLEMENTO',
        titulo: 'Complemento solicitado',
        detalhe: `“${resumo}” · ${quem}`,
        em,
      },
      ...d.eventos,
    ]
    return structuredClone(d)
  })
}

/** Dados da UC afetada (RV-U2): só ela muda; resolve a pendência. */
export function salvarDadosUc(
  id: number,
  dados: { distribuidora: string; endereco: string; cep: string },
  quem: string,
) {
  return gravar(() => detalhe(id)).then(async (d) => {
    await resolverPendencia(id, quem)
    d.dadosUc = { ...dados }
    const afetada = d.ucs?.find((u) => u.afetada)
    const outra = d.ucs?.find((u) => !u.afetada)
    d.aviso = `Dados da UC ${afetada?.numero} salvos.${outra ? ` A UC ${outra.numero} não foi alterada.` : ''} Pendência resolvida — resultado demonstrativo.`
    d.eventos = [
      {
        tipo: 'ATUALIZADO',
        titulo: 'Dados da UC atualizados',
        detalhe: `Endereço e CEP · ${quem}`,
        em: agora(),
      },
      ...d.eventos,
    ]
    return structuredClone(d)
  })
}

/** CPF corrigido (RV-X3): nada é mesclado; resolve a pendência. */
export function corrigirCpf(id: number, cpf: string, quem: string) {
  return gravar(() => detalhe(id)).then(async (d) => {
    await resolverPendencia(id, quem)
    const anterior = d.conflito![0]!.cpf
    d.conflito = d.conflito!.map((c, i) => ({
      ...c,
      ...(i === 0 ? { cpf, conflito: false } : {}),
    }))
    d.aviso = `CPF corrigido por ${quem}. O conflito deixou de existir e a pendência foi resolvida. Nenhum registro foi mesclado ou excluído — resultado demonstrativo.`
    d.eventos = [
      {
        tipo: 'ATUALIZADO',
        titulo: 'CPF corrigido',
        detalhe: `${anterior} → ${cpf} · ${quem}`,
        em: agora(),
      },
      ...d.eventos,
    ]
    return structuredClone(d)
  })
}

export const chavesRevisao = {
  detalhe: (id: number) => ['pendencias-demo', 'revisao', id] as const,
}
