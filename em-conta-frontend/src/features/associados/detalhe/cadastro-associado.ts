import { CONCESSIONARIAS, type Associado } from '../associados-api'
import {
  dataBr,
  ROTULO_ESTADO_CIVIL,
  ROTULO_GENERO,
  ROTULO_NACIONALIDADE,
  ROTULO_ORIGEM,
  valorExibido,
} from '../cadastro/cadastro-api'

/**
 * O complemento cadastral do associado como a página mostra (AD-01, AD-07): número do cliente,
 * origem, concessionária, equipe, tags, endereço, dados pessoais, comunicação e campos
 * personalizados, todos lidos de GET /associados/{id}. Valores ausentes ficam vazios e a tela mostra
 * "—".
 */
export interface EnderecoSede {
  cep: string
  logradouro: string
  numero: string
  complemento: string
  bairro: string
  cidade: string
  uf: string
}

export interface DadosPessoais {
  nascimento: string
  genero: string
  estadoCivil: string
  nacionalidade: string
  naturalidade: string
}

export interface CadastroComplementar {
  numeroCliente: string
  origem: string
  concessionaria: string
  vendedor: string
  responsaveis: string[]
  compartilhadoCom: string[]
  tags: string[]
  endereco: EnderecoSede
  pessoais: DadosPessoais
  comunicacao: { relatorioEmail: boolean; relatorioWhatsapp: boolean; portal: boolean }
  camposPersonalizados: { nome: string; valor: string }[]
}

function cepFormatado(cep: string | undefined): string {
  return cep && cep.length === 8 ? `${cep.slice(0, 5)}-${cep.slice(5)}` : (cep ?? '')
}

export function cadastroDe(a: Associado): CadastroComplementar {
  const e = a.endereco
  const p = a.dadosPessoais
  return {
    numeroCliente: a.numeroCliente ?? '',
    origem: a.origem ? ROTULO_ORIGEM[a.origem] : '',
    concessionaria: CONCESSIONARIAS.find((c) => c.valor === a.concessionaria)?.rotulo ?? '',
    vendedor: a.vendedor?.nome ?? '',
    responsaveis: a.responsaveis.map((u) => u.nome),
    compartilhadoCom: a.compartilhadoCom.map((u) => u.nome),
    tags: a.tags.map((t) => t.nome),
    endereco: {
      cep: cepFormatado(e.cep),
      logradouro: e.logradouro ?? '',
      numero: e.numero ?? '',
      complemento: e.complemento ?? '',
      bairro: e.bairro ?? '',
      cidade: e.cidade ?? '',
      uf: e.uf ?? '',
    },
    pessoais: {
      nascimento: dataBr(p?.nascimento),
      genero: p?.genero ? ROTULO_GENERO[p.genero] : '',
      estadoCivil: p?.estadoCivil ? ROTULO_ESTADO_CIVIL[p.estadoCivil] : '',
      nacionalidade: p?.nacionalidade ? ROTULO_NACIONALIDADE[p.nacionalidade] : '',
      naturalidade: p?.naturalidade ?? '',
    },
    comunicacao: {
      relatorioEmail: a.comunicacao.relatorioEmail,
      relatorioWhatsapp: a.comunicacao.relatorioWhatsapp,
      portal: a.comunicacao.acessoPortal,
    },
    camposPersonalizados: a.camposPersonalizados.map((c) => ({
      nome: c.nome,
      valor: valorExibido(c.tipo, c.valor),
    })),
  }
}

/** "Campo Grande / MS" ou "—". */
export function cidadeUf(e: EnderecoSede, separador = ' / '): string {
  return e.cidade ? `${e.cidade}${e.uf ? `${separador}${e.uf}` : ''}` : '—'
}

/** "Rodovia MS-080, km 12 · Zona Rural · Campo Grande/MS", só com as partes preenchidas. */
export function enderecoResumido(e: EnderecoSede): string {
  const partes = [e.logradouro, e.bairro, e.cidade ? cidadeUf(e, '/') : ''].filter(Boolean)
  return partes.join(' · ') || '—'
}
