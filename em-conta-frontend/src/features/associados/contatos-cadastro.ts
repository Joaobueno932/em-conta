import type { Associado, Contato } from './associados-api'
import { normalizar } from './simulacao.mock'

/**
 * As pranchas mostram contato como campos fixos (telefone, e-mail, representante legal e e-mail do
 * financeiro); a API guarda uma lista de contatos. A ponte: o contato chamado "Financeiro" leva o
 * e-mail do financeiro; o primeiro dos outros é o principal (nome = representante legal na PJ, o
 * próprio associado na PF, com telefone e e-mail); os demais continuam na lista e aparecem como
 * "Outro contato".
 */
export const NOME_CONTATO_FINANCEIRO = 'Financeiro'

export interface ContatosDoCadastro {
  principal: Contato | undefined
  financeiro: Contato | undefined
  outros: Contato[]
}

export function contatosDoCadastro(associado: Pick<Associado, 'contatos'>): ContatosDoCadastro {
  const financeiro = associado.contatos.find(
    (c) => normalizar(c.nome.trim()) === normalizar(NOME_CONTATO_FINANCEIRO),
  )
  const restantes = associado.contatos.filter((c) => c !== financeiro)
  return { principal: restantes[0], financeiro, outros: restantes.slice(1) }
}
