import type { HttpClient } from '@/shared/api/http-client'

import {
  adicionarContato,
  editarContato,
  formatarTelefone,
  removerContato,
  type Associado,
  type Concessionaria,
  type DadosContato,
  type TipoPessoa,
} from '../associados-api'
import { contatosDoCadastro, NOME_CONTATO_FINANCEIRO } from '../contatos-cadastro'
import { complementoDo } from '../detalhe/associado-demo.mock'
import { cnpjValido, cpfValido } from '../documento'
import {
  dataBr,
  dataIso,
  type CampoPersonalizado,
  type EstadoCivil,
  type Genero,
  type Nacionalidade,
  type OrigemContato,
} from './cadastro-api'

/**
 * Estado do formulário de associado (NA-01 a NA-05 e ED-01) e a ponte com a API. Dados, complemento
 * cadastral, equipe, tags e campos personalizados vão no POST/PUT de /associados; os contatos
 * principal e do financeiro, um a um. Só a usina do vínculo inicial continua demonstrativa
 * (cadastro-demo.mock.ts): o vínculo com usina é feito por UC.
 */
export interface DadosPessoaisFormulario {
  /** DD/MM/AAAA, como digitado. */
  nascimento: string
  genero: Genero | ''
  estadoCivil: EstadoCivil | ''
  nacionalidade: Nacionalidade | ''
  naturalidade: string
}

export interface DadosCadastro {
  tipo: TipoPessoa
  nome: string
  documento: string
  numeroCliente: string
  origem: OrigemContato | ''
  /** Ids do catálogo de tags. */
  tags: number[]
  telefone: string
  email: string
  representante: string
  emailFinanceiro: string
  /** Ids de usuários da equipe. */
  vendedor: number | null
  responsaveis: number[]
  compartilhadoCom: number[]
  cep: string
  logradouro: string
  numero: string
  complemento: string
  bairro: string
  cidadeUf: string
  pessoais: DadosPessoaisFormulario
  usina: string
  concessionaria: Concessionaria | ''
  relatorioEmail: boolean
  relatorioWhatsapp: boolean
  portal: boolean
  /** Valor de cada campo personalizado ativo, pelo id: texto, DD/MM/AAAA ou SIM/NAO. */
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
    vendedor: null,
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

/** ED-01: o formulário preenchido com o cadastro da API (e a usina demonstrativa). */
export function dadosDoAssociado(a: Associado): DadosCadastro {
  const { principal, financeiro } = contatosDoCadastro(a)
  const e = a.endereco
  const p = a.dadosPessoais
  const personalizados: Record<number, string> = {}
  for (const valor of a.camposPersonalizados) {
    if (valor.ativo) {
      personalizados[valor.campoId] = valor.tipo === 'DATA' ? dataBr(valor.valor) : valor.valor
    }
  }
  return {
    ...dadosVazios(a.tipo),
    nome: a.nome,
    documento: a.documento,
    numeroCliente: a.numeroCliente ?? '',
    origem: a.origem ?? '',
    tags: a.tags.map((t) => t.id),
    telefone: principal?.telefone ? formatarTelefone(principal.telefone) : '',
    email: principal?.email ?? '',
    representante: a.tipo === 'PJ' ? (principal?.nome ?? '') : '',
    emailFinanceiro: financeiro?.email ?? '',
    vendedor: a.vendedor?.id ?? null,
    responsaveis: a.responsaveis.map((u) => u.id),
    compartilhadoCom: a.compartilhadoCom.map((u) => u.id),
    cep: e.cep ?? '',
    logradouro: e.logradouro ?? '',
    numero: e.numero ?? '',
    complemento: e.complemento ?? '',
    bairro: e.bairro ?? '',
    cidadeUf: e.cidade ? `${e.cidade}${e.uf ? ` / ${e.uf}` : ''}` : '',
    pessoais: {
      nascimento: dataBr(p?.nascimento),
      genero: p?.genero ?? '',
      estadoCivil: p?.estadoCivil ?? '',
      nacionalidade: p?.nacionalidade ?? '',
      naturalidade: p?.naturalidade ?? '',
    },
    usina: complementoDo(a.id, a.nome).geradoras[0]?.titulo ?? '',
    concessionaria: a.concessionaria ?? '',
    relatorioEmail: a.comunicacao.relatorioEmail,
    relatorioWhatsapp: a.comunicacao.relatorioWhatsapp,
    portal: a.comunicacao.acessoPortal,
    personalizados,
  }
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const CEP = /^\d{5}-?\d{3}$/

/** Conferência no navegador (NA-03); o servidor revalida com as mesmas regras. */
export function validar(
  d: DadosCadastro,
  edicao: boolean,
  campos: readonly CampoPersonalizado[] = [],
): Record<string, string> {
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
  if (d.cep.trim() && !CEP.test(d.cep.trim())) erros.cep = 'CEP deve ter 8 dígitos.'
  if (pf && dataIso(d.pessoais.nascimento) === null) {
    erros.nascimento = 'Informe a data como DD/MM/AAAA.'
  }
  for (const campo of campos) {
    if (!campo.ativo) continue
    const valor = d.personalizados[campo.id]?.trim() ?? ''
    if (campo.obrigatorio && !valor) {
      erros[`personalizado-${campo.id}`] = `Informe ${campo.nome.toLowerCase()}.`
    } else if (campo.tipo === 'DATA' && dataIso(valor) === null) {
      erros[`personalizado-${campo.id}`] = 'Informe a data como DD/MM/AAAA.'
    }
  }
  return erros
}

const soDigitos = (valor: string) => valor.replace(/\D/g, '')
const ouNada = (valor: string) => valor.trim() || undefined

/**
 * Complemento cadastral e atribuições, comuns ao POST e ao PUT. O PUT substitui tudo: o que não vem
 * fica vazio no servidor, por isso o formulário manda sempre todos os campos.
 */
export function complementoDoFormulario(d: DadosCadastro, campos: readonly CampoPersonalizado[]) {
  const [cidade = '', uf = ''] = d.cidadeUf.split('/').map((p) => p.trim())
  const pf = d.tipo === 'PF'
  const camposPersonalizados = campos
    .filter((c) => c.ativo && d.personalizados[c.id]?.trim())
    .map((c) => {
      const valor = d.personalizados[c.id]?.trim() ?? ''
      return { campoId: c.id, valor: c.tipo === 'DATA' ? (dataIso(valor) ?? valor) : valor }
    })
  return {
    numeroCliente: ouNada(d.numeroCliente),
    origem: d.origem || undefined,
    concessionaria: d.concessionaria || undefined,
    endereco: {
      cep: ouNada(d.cep),
      logradouro: ouNada(d.logradouro),
      numero: ouNada(d.numero),
      complemento: ouNada(d.complemento),
      bairro: ouNada(d.bairro),
      cidade: ouNada(cidade),
      uf: ouNada(uf),
    },
    dadosPessoais: pf
      ? {
          nascimento: dataIso(d.pessoais.nascimento) || undefined,
          genero: d.pessoais.genero || undefined,
          estadoCivil: d.pessoais.estadoCivil || undefined,
          nacionalidade: d.pessoais.nacionalidade || undefined,
          naturalidade: ouNada(d.pessoais.naturalidade),
        }
      : undefined,
    comunicacao: {
      relatorioEmail: d.relatorioEmail,
      relatorioWhatsapp: d.relatorioWhatsapp,
      acessoPortal: d.portal,
    },
    vendedorId: d.vendedor ?? undefined,
    responsaveisIds: d.responsaveis,
    compartilhadoComIds: d.compartilhadoCom,
    tagIds: d.tags,
    camposPersonalizados,
  }
}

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

// Campos do servidor que têm outro nome no formulário.
const CAMPO_DO_FORMULARIO: Record<string, string> = {
  'endereco.cep': 'cep',
  'endereco.logradouro': 'logradouro',
  'endereco.numero': 'numero',
  'endereco.complemento': 'complemento',
  'endereco.bairro': 'bairro',
  'endereco.cidade': 'cidadeUf',
  'endereco.uf': 'cidadeUf',
  dadosPessoais: 'nascimento',
  'dadosPessoais.nascimento': 'nascimento',
  'dadosPessoais.naturalidade': 'naturalidade',
  vendedorId: 'vendedor',
  responsaveisIds: 'responsaveis',
  compartilhadoComIds: 'compartilhadoCom',
  tagIds: 'tags',
}

/**
 * Erros do servidor nos campos do formulário: `contatos[i].campo` volta para o campo de origem,
 * `camposPersonalizados.<id>` para o campo personalizado e os do complemento para o seu campo.
 */
export function errosNosCampos(
  erros: Record<string, string>,
  contatos: { campos: Record<string, string> }[],
): Record<string, string> {
  const saida: Record<string, string> = {}
  for (const [chave, mensagem] of Object.entries(erros)) {
    const contato = /^contatos\[(\d+)\]\.(\w+)$/.exec(chave)
    const personalizado = /^camposPersonalizados\.(\d+)$/.exec(chave)
    const destino = contato
      ? contatos[Number(contato[1])]?.campos[contato[2] ?? '']
      : personalizado
        ? `personalizado-${personalizado[1]}`
        : (CAMPO_DO_FORMULARIO[chave] ?? chave)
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

/** A usina do vínculo inicial continua demonstrativa: fica nas geradoras do complemento. */
export function salvarUsinaDoCadastro(id: number, nome: string, d: DadosCadastro) {
  const c = complementoDo(id, nome)
  const geradoraAtual = c.geradoras[0]
  if (d.usina && d.usina !== geradoraAtual?.titulo) {
    c.geradoras = [{ titulo: d.usina, detalhe: 'vínculo cadastral' }, ...c.geradoras.slice(1)]
  } else if (!d.usina && geradoraAtual) {
    c.geradoras = c.geradoras.slice(1)
  }
}
