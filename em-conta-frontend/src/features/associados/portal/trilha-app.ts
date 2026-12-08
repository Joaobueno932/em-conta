import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

import type { EventoLinha } from '../detalhe/linha-do-tempo.mock'

/**
 * Trilha do que as pessoas fizeram pelo app/portal do cliente neste associado (GET /portal/associados/{id}/trilha,
 * permissão `portal:gerenciar-acessos`), convertida em eventos da linha do tempo com o filtro "App do cliente".
 */
export type RegistroTrilha = components['schemas']['PortalRegistroTrilha']

export function listarTrilha(http: HttpClient, associadoId: number) {
  return http.get<RegistroTrilha[]>(`/v1/portal/associados/${associadoId}/trilha`)
}

const ACOES: Record<string, string> = {
  LOGIN: 'entrou no app',
  LOGIN_RECUSADO: 'teve o login recusado no app',
  LOGOUT: 'saiu do app',
  TERMOS_ACEITOS: 'aceitou os termos de uso',
  CONTA_CRIADA: 'criou o acesso ao app',
  CONVITE_ACEITO: 'aceitou o convite do app',
  CONVITE_ENVIADO: 'convidou uma pessoa pelo app',
  AUTOCADASTRO_CONCLUIDO: 'concluiu o autocadastro no app',
  ACESSO_CONCEDIDO: 'recebeu acesso ao app',
  ACESSO_REVOGADO: 'teve o acesso ao app revogado',
  ACESSO_REVOGADO_POR_REPRESENTANTE: 'revogou o acesso de um membro pelo app',
  ASSOCIADO_ESCOLHIDO: 'passou a acompanhar este associado no app',
  SENHA_ALTERADA: 'trocou a senha do app',
  CHAMADO_ABERTO: 'abriu um chamado pelo app',
  CHAMADO_MENSAGEM: 'escreveu num chamado pelo app',
  CHAMADO_ANEXO: 'enviou um anexo num chamado pelo app',
  ALTERACAO_CADASTRAL_SOLICITADA: 'pediu alteração cadastral pelo app',
  FATURA_BAIXADA: 'baixou uma fatura pelo app',
  BOLETO_BAIXADO: 'baixou um boleto pelo app',
  CONTRATO_BAIXADO: 'baixou um contrato pelo app',
  DOCUMENTO_BAIXADO: 'baixou um documento pelo app',
  AUTOCADASTRO_CODIGO_ENVIADO: 'Código do autocadastro enviado ao contato do associado',
  AUTOCADASTRO_CODIGO_CONFERIDO: 'Código do autocadastro conferido',
  CODIGO_LOGIN_ENVIADO: 'pediu um código de acesso ao app',
  REFRESH_REUTILIZADO: 'teve a sessão do app encerrada por reutilização do token',
}

/** "2026-10-19T08:50" na hora local, como os demais eventos da linha do tempo. */
function quandoLocal(instante: string) {
  const d = new Date(instante)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}

export function eventoDaTrilha(r: RegistroTrilha, nomes: Map<number, string>): EventoLinha {
  const acao = ACOES[r.acao] ?? `registrou "${r.acao}" no app`
  // Ações sem pessoa (código do autocadastro) já vêm como frase completa.
  const semPessoa = r.contaId == null && /^[A-Z]/.test(acao)
  const pessoa = r.contaId == null ? 'Alguém' : (nomes.get(r.contaId) ?? `Pessoa #${r.contaId}`)
  const complemento = [r.referencia, r.detalhe].filter(Boolean).join(' · ')
  return {
    id: `app-${r.id}`,
    tipo: 'APP',
    texto: `${semPessoa ? acao : `${pessoa} ${acao}`}${complemento ? ` (${complemento})` : ''}`,
    quando: quandoLocal(r.ocorridoEm),
    filtros: ['app'],
  }
}
