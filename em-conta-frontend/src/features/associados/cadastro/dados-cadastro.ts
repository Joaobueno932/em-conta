import type { HttpClient } from '@/shared/api/http-client'

import {
  adicionarContato,
  editarContato,
  formatarTelefone,
  removerContato,
  type Associado,
  type DadosContato,
  type TipoPessoa,
} from '../associados-api'
import { contatosDoCadastro, NOME_CONTATO_FINANCEIRO } from '../contatos-cadastro'
import {
  complementoDo,
  type ComplementoAssociado,
  type DadosPessoais,
  type EnderecoSede,
} from '../detalhe/associado-demo.mock'
import { cnpjValido, cpfValido } from '../documento'
import { camposPersonalizados } from './cadastro-demo.mock'

/**
 * Estado do formulário de associado (NA-01 a NA-05 e ED-01) e a ponte com a API. Tipo, documento,
 * nome e contatos vão para o backend; o restante (número do cliente, origem, tags, equipe, endereço,
 * dados pessoais, vínculos iniciais, comunicação e campos personalizados) fica no complemento
 * demonstrativo do associado, porque a API ainda não tem esses campos (docs/lacunas-backend.md).
 */
export interface DadosCadastro {
  tipo: TipoPessoa
  nome: string
  documento: string
  numeroCliente: string
  origem: string
  tags: string[]
  telefone: string
  email: string
  representante: string
  emailFinanceiro: string
  vendedor: string
  responsaveis: string[]
  compartilhadoCom: string[]
  cep: string
  logradouro: string
  numero: string
  complemento: string
  bairro: string
  cidadeUf: string
  pessoais: DadosPessoais
  usina: string
  concessionaria: string
  relatorioEmail: boolean
  relatorioWhatsapp: boolean
  portal: boolean
  /** Valor de cada campo personalizado ativo, pelo id do campo. */
  personalizados: Record<number, string>
}

export function dadosVazios(tipo: TipoPessoa = 'PF'): DadosCadastro {
  return {
    tipo,
    nome: '',
    documento: '',
    numeroCliente: '',
    origem: '',
    tags: [],
    telefone: '',
    email: '',
    representante: '',
    emailFinanceiro: '',
    vendedor: '',
    responsaveis: [],
    compartilhadoCom: [],
    cep: '',
    logradouro: '',
    numero: '',
    complemento: '',
    bairro: '',
    cidadeUf: '',
    pessoais: { nascimento: '', genero: '', estadoCivil: '', nacionalidade: '', naturalidade: '' },
    usina: '',
    concessionaria: '',
    relatorioEmail: false,
    relatorioWhatsapp: false,
    portal: false,
    personalizados: {},
  }
}

/** ED-01: o formulário preenchido com o cadastro da API e o complemento demonstrativo. */
export function dadosDoAssociado(a: Associado, c: ComplementoAssociado): DadosCadastro {
  const { principal, financeiro } = contatosDoCadastro(a)
  const e = c.endereco
  const personalizados: Record<number, string> = {}
  for (const campo of camposPersonalizados()) {
    const valor = c.camposPersonalizados.find((p) => p.nome === campo.nome)?.valor
    if (valor) personalizados[campo.id] = valor
  }
  return {
    ...dadosVazios(a.tipo),
    nome: a.nome,
    documento: a.documento,
    numeroCliente: c.numeroCliente,
    origem: c.origem,
    tags: [...c.tags],
    telefone: principal?.telefone ? formatarTelefone(principal.telefone) : c.telefone,
    email: principal?.email ?? c.email,
    representante: a.tipo === 'PJ' ? (principal?.nome ?? c.representante) : '',
    emailFinanceiro: financeiro?.email ?? c.emailFinanceiro,
    vendedor: c.vendedor,
    responsaveis: [...c.responsaveis],
    compartilhadoCom: [...c.compartilhadoCom],
    cep: e.cep,
    logradouro: e.logradouro,
    numero: e.numero,
    complemento: e.complemento,
    bairro: e.bairro,
    cidadeUf: e.cidade ? `${e.cidade}${e.uf ? ` / ${e.uf}` : ''}` : '',
    pessoais: { ...c.pessoais },
    usina: c.geradoras[0]?.titulo ?? '',
    concessionaria: c.concessionaria,
    relatorioEmail: c.comunicacao.relatorioEmail,
    relatorioWhatsapp: c.comunicacao.relatorioWhatsapp,
    portal: c.comunicacao.portal,
    personalizados,
  }
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** Conferência no navegador (NA-03); o servidor revalida com as mesmas regras. */
export function validar(d: DadosCadastro, edicao: boolean): Record<string, string> {
  const erros: Record<string, string> = {}
  const pf = d.tipo === 'PF'
  if (!d.nome.trim()) erros.nome = pf ? 'Informe o nome completo.' : 'Informe a razão social.'
  if (!edicao) {
    if (!d.documento.trim()) erros.documento = pf ? 'Informe o CPF.' : 'Informe o CNPJ.'
    else if (!(pf ? cpfValido(d.documento) : cnpjValido(d.documento))) {
      erros.documento = pf ? 'CPF inválido.' : 'CNPJ inválido.'
    }
  }
  if (d.email.trim() && !EMAIL.test(d.email.trim())) erros.email = 'Formato de e-mail inválido.'
  if (!pf && d.emailFinanceiro.trim() && !EMAIL.test(d.emailFinanceiro.trim())) {
    erros.emailFinanceiro = 'Formato de e-mail inválido.'
  }
  for (const campo of camposPersonalizados()) {
    if (campo.ativo && campo.obrigatorio && !d.personalizados[campo.id]?.trim()) {
      erros[`personalizado-${campo.id}`] = `Informe ${campo.nome.toLowerCase()}.`
    }
  }
  return erros
}

const soDigitos = (valor: string) => valor.replace(/\D/g, '')

function contatoPrincipal(d: DadosCadastro, nomeAssociado: string): DadosContato | null {
  const telefone = soDigitos(d.telefone)
  const email = d.email.trim()
  if (!telefone && !email) return null
  const nome = (d.tipo === 'PJ' ? d.representante.trim() : '') || nomeAssociado.trim()
  return { nome, ...(email ? { email } : {}), ...(telefone ? { telefone } : {}) }
}

function contatoFinanceiro(d: DadosCadastro): DadosContato | null {
  const email = d.emailFinanceiro.trim()
  return d.tipo === 'PJ' && email ? { nome: NOME_CONTATO_FINANCEIRO, email } : null
}

/**
 * Contatos do POST de cadastro, com o campo do formulário de cada posição: o servidor devolve os
 * erros como `contatos[0].email`, e cada posição volta para o campo de onde veio.
 */
export function contatosDoCadastroNovo(d: DadosCadastro) {
  const lista: { contato: DadosContato; campos: Record<string, string> }[] = []
  const principal = contatoPrincipal(d, d.nome)
  if (principal) {
    lista.push({
      contato: principal,
      campos: {
        email: 'email',
        telefone: 'telefone',
        nome: d.tipo === 'PJ' ? 'representante' : 'nome',
      },
    })
  }
  const financeiro = contatoFinanceiro(d)
  if (financeiro)
    lista.push({
      contato: financeiro,
      campos: { email: 'emailFinanceiro', nome: 'emailFinanceiro' },
    })
  return lista
}

/** Erros do servidor nos campos do formulário (`contatos[i].campo` vira o campo de origem). */
export function errosNosCampos(
  erros: Record<string, string>,
  contatos: { campos: Record<string, string> }[],
): Record<string, string> {
  const saida: Record<string, string> = {}
  for (const [chave, mensagem] of Object.entries(erros)) {
    const m = /^contatos\[(\d+)\]\.(\w+)$/.exec(chave)
    const destino = m ? contatos[Number(m[1])]?.campos[m[2] ?? ''] : chave
    if (destino && !saida[destino]) saida[destino] = mensagem
  }
  return saida
}

/**
 * ED-01: aplica no backend as mudanças de contato (cria, altera ou remove o principal e o do
 * financeiro), um por vez, com a versão de cada um. Os demais contatos ficam como estão.
 */
export async function sincronizarContatos(http: HttpClient, a: Associado, d: DadosCadastro) {
  const atuais = contatosDoCadastro(a)
  const pares: [DadosContato | null, (typeof atuais)['principal']][] = [
    [contatoPrincipal(d, d.nome), atuais.principal],
    [contatoFinanceiro(d), atuais.financeiro],
  ]
  for (const [desejado, atual] of pares) {
    if (desejado && atual) {
      const igual =
        desejado.nome === atual.nome &&
        (desejado.email ?? '') === (atual.email ?? '') &&
        (desejado.telefone ?? '') === soDigitos(atual.telefone ?? '')
      if (!igual) await editarContato(http, a.id, atual.id, { ...desejado, versao: atual.versao })
    } else if (desejado) {
      await adicionarContato(http, a.id, desejado)
    } else if (atual) {
      await removerContato(http, a.id, atual.id, atual.versao)
    }
  }
}

function enderecoDoFormulario(d: DadosCadastro): EnderecoSede {
  const [cidade = '', uf = ''] = d.cidadeUf.split('/').map((p) => p.trim())
  return {
    cep: d.cep.trim(),
    logradouro: d.logradouro.trim(),
    numero: d.numero.trim(),
    complemento: d.complemento.trim(),
    bairro: d.bairro.trim(),
    cidade,
    uf,
  }
}

/** Guarda no complemento demonstrativo o que a API não recebe. */
export function salvarComplementoDoCadastro(id: number, nome: string, d: DadosCadastro) {
  const c = complementoDo(id, nome)
  const geradoraAtual = c.geradoras[0]
  Object.assign(c, {
    numeroCliente: d.numeroCliente.trim(),
    origem: d.origem,
    tags: [...d.tags],
    representante: d.tipo === 'PJ' ? d.representante.trim() : '',
    emailFinanceiro: d.tipo === 'PJ' ? d.emailFinanceiro.trim() : '',
    telefone: '',
    email: '',
    vendedor: d.vendedor,
    responsaveis: [...d.responsaveis],
    compartilhadoCom: [...d.compartilhadoCom],
    endereco: enderecoDoFormulario(d),
    pessoais: d.tipo === 'PF' ? { ...d.pessoais } : c.pessoais,
    concessionaria: d.concessionaria,
    comunicacao: {
      relatorioEmail: d.relatorioEmail,
      relatorioWhatsapp: d.relatorioWhatsapp,
      portal: d.portal,
    },
    camposPersonalizados: camposPersonalizados()
      .filter((campo) => campo.ativo && d.personalizados[campo.id]?.trim())
      .map((campo) => ({ nome: campo.nome, valor: d.personalizados[campo.id]?.trim() ?? '' })),
  })
  if (d.usina && d.usina !== geradoraAtual?.titulo) {
    c.geradoras = [{ titulo: d.usina, detalhe: 'vínculo cadastral' }, ...c.geradoras.slice(1)]
  } else if (!d.usina && geradoraAtual) {
    c.geradoras = c.geradoras.slice(1)
  }
}
