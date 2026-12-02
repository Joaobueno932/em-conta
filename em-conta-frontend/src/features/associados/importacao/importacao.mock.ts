import { modoSimulado, responder } from '../simulacao.mock'

/**
 * Importação de associados por planilha (OV-A04 a OV-A08). O backend ainda não recebe arquivos
 * (docs/lacunas-backend.md): no navegador só se confere a extensão e o tamanho do arquivo; a
 * contagem de linhas, as ocorrências e o resultado são os do protótipo, e nenhum cadastro é criado.
 *
 * Com `?simular=carregando`, a validação para em 78 de 124 linhas (o estado do quadro OV-A05).
 */
export const LIMITE_BYTES = 5 * 1024 * 1024
const EXTENSOES = ['.csv', '.xlsx']

export type TipoOcorrencia = 'ERRO' | 'DUPLICIDADE'

export interface Ocorrencia {
  linha: number
  descricao: string
  tipo: TipoOcorrencia
}

export interface PreviaImportacao {
  registros: number
  validos: number
  erros: number
  duplicidades: number
  ocorrencias: Ocorrencia[]
}

export interface ResultadoImportacao {
  importados: number
  naoImportados: number
  duplicidades: number
}

const REGISTROS = 124
const PARADA_SIMULADA = 78

const OCORRENCIAS: Ocorrencia[] = [
  { linha: 12, descricao: 'CPF inválido', tipo: 'ERRO' },
  { linha: 27, descricao: 'CNPJ já cadastrado — Prefeitura de Amambai', tipo: 'DUPLICIDADE' },
  { linha: 44, descricao: 'Responsável “Joana Reis” não encontrado', tipo: 'ERRO' },
  { linha: 61, descricao: 'E-mail em formato inválido', tipo: 'ERRO' },
  { linha: 88, descricao: 'CPF já cadastrado — Maria Eduarda Lopes', tipo: 'DUPLICIDADE' },
  { linha: 102, descricao: 'Nome/razão social vazio', tipo: 'ERRO' },
]

/** Só .csv ou .xlsx de até 5 MB passam para a validação (OV-A06 mostra a recusa). */
export function arquivoAceito(arquivo: { name: string; size: number }): boolean {
  const nome = arquivo.name.toLowerCase()
  return EXTENSOES.some((e) => nome.endsWith(e)) && arquivo.size <= LIMITE_BYTES
}

/** Quantas linhas a planilha tem; na demonstração, as 124 do protótipo. */
export function contarRegistros(): number {
  return REGISTROS
}

/**
 * Valida linha a linha, avisando o progresso, e devolve a prévia da etapa 3. Cancela quando o
 * sinal é abortado (fechar a janela ou remover o arquivo no meio da validação).
 */
export function validarImportacao(
  aoProgredir: (linhas: number) => void,
  sinal: AbortSignal,
): Promise<PreviaImportacao> {
  const parar = modoSimulado() === 'carregando' ? PARADA_SIMULADA : REGISTROS
  return new Promise((resolver, rejeitar) => {
    let linhas = 0
    const relogio = setInterval(() => {
      linhas = Math.min(parar, linhas + 13)
      aoProgredir(linhas)
      if (linhas < REGISTROS) return
      clearInterval(relogio)
      const erros = OCORRENCIAS.filter((o) => o.tipo === 'ERRO').length
      const duplicidades = OCORRENCIAS.length - erros
      resolver({
        registros: REGISTROS,
        validos: REGISTROS - OCORRENCIAS.length,
        erros,
        duplicidades,
        ocorrencias: OCORRENCIAS,
      })
    }, 80)
    sinal.addEventListener('abort', () => {
      clearInterval(relogio)
      rejeitar(new DOMException('Validação cancelada', 'AbortError'))
    })
  })
}

/** Linhas válidas entram com a situação inicial "Em contratação"; o resto fica de fora. */
export function confirmarImportacao(previa: PreviaImportacao): Promise<ResultadoImportacao> {
  return responder(() => ({
    importados: previa.validos,
    naoImportados: previa.erros,
    duplicidades: previa.duplicidades,
  }))
}
