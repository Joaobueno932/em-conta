/**
 * Histórico geral de alterações de demonstração (prancha "🕘 Associados — Histórico de alterações",
 * HA-01 a HA-08, e os detalhes DT-01 a DT-11). O backend só guarda o histórico de cada associado,
 * sem busca geral, filtros nem os campos antes/depois: esta é a fonte da tela até o endpoint
 * existir (docs/lacunas-backend.md). As linhas visíveis nos quadros vêm do protótipo, na mesma
 * ordem; as demais completam os 146 registros do período com cadastros ilustrativos.
 */
import type { RouteLocationRaw } from 'vue-router'

import { HOJE_DEMO, normalizar, paginar, responder, type Pagina } from '../simulacao.mock'

export type CategoriaHistorico = 'CADASTRO' | 'CONTATOS' | 'UCS' | 'CONTRATOS' | 'DOCUMENTOS'
export type OrigemHistorico = 'MANUAL' | 'AUTOMATICA' | 'INTEGRACAO' | 'IMPORTACAO'
export type AcaoHistorico =
  'CRIACAO' | 'ALTERACAO' | 'SUBSTITUICAO' | 'RESOLUCAO' | 'MUDANCA_SITUACAO'

export interface CampoAlterado {
  campo: string
  antes: string
  depois: string
  alterado: boolean
}

export interface ReferenciaHistorico {
  icone: 'ARQUIVO' | 'LINK' | 'USUARIO' | 'HISTORICO' | 'UPLOAD'
  texto: string
  /** Link à direita: `evento` abre outro registro no mesmo painel; `para`, outra tela. */
  link?: { rotulo: string; para?: RouteLocationRaw; evento?: string }
}

export interface DetalheAlteracao {
  registroAfetado: string
  /** Autor como aparece no painel, quando difere da lista ("Sistema (regra de ativação)"). */
  autor?: string
  /** Ação como aparece no painel, quando difere do tipo filtrável ("Criação de pendência"). */
  acao?: string
  campos?: CampoAlterado[]
  dadosIniciais?: { rotulo: string; valor: string }[]
  motivo?: string
  referencia?: ReferenciaHistorico
  aviso?: { tom: 'alerta' | 'info'; texto: string }
}

export interface RegistroHistorico {
  id: number
  /** "EVT-20261019-0842-1187". */
  evento: string
  /** "2026-10-19T08:42", horário de Campo Grande. */
  em: string
  associado: string
  /** Iniciais do avatar, quando não são as das duas primeiras palavras do nome. */
  iniciais?: string
  tipo: 'PF' | 'PJ'
  titulo: string
  complemento: string
  categoria: CategoriaHistorico
  autor: string
  origem: OrigemHistorico
  acao: AcaoHistorico
  /** Pendência cadastral ligada ao registro (o "Ver detalhes" das resolvidas destaca estes). */
  pendencia: number | null
  detalhe?: DetalheAlteracao
}

export interface FiltroHistorico {
  busca: string
  categoria: CategoriaHistorico | ''
  associado: string
  autor: string
  acao: AcaoHistorico | ''
  origem: OrigemHistorico | ''
  /** Período, datas ISO inclusivas. */
  de: string
  ate: string
  /** Coluna da ordenação; com "-" na frente, decrescente. Vazio: mais recentes primeiro. */
  ordem: string
  pagina: number
  tamanho: number
}

export const TAMANHOS_PAGINA_HISTORICO = [9, 18, 36] as const
export const PERIODO_PADRAO = { de: '2026-10-01', ate: HOJE_DEMO }

type Base = Omit<RegistroHistorico, 'id' | 'evento'> & { numero?: number }

const reg = (
  em: string,
  associado: string,
  tipo: 'PF' | 'PJ',
  titulo: string,
  complemento: string,
  categoria: CategoriaHistorico,
  autor: string,
  origem: OrigemHistorico,
  acao: AcaoHistorico,
  extra: Partial<Base> = {},
): Base => ({
  em,
  associado,
  tipo,
  titulo,
  complemento,
  categoria,
  autor,
  origem,
  acao,
  pendencia: null,
  ...extra,
})

const SEM_ANTERIOR = 'não informado'

// Página 1 (HA-01) com os detalhes DT-01 a DT-08 e DT-11, e página 2 (HA-08).
const DOS_QUADROS: Base[] = [
  reg(
    '2026-10-19T08:42',
    'João Pedro Almeida',
    'PF',
    'Telefone atualizado',
    'Contatos',
    'CONTATOS',
    'Pedro Costa',
    'MANUAL',
    'ALTERACAO',
    {
      numero: 1187,
      detalhe: {
        registroAfetado: 'Contato principal',
        campos: [
          {
            campo: 'Telefone',
            antes: '(67) 9****-0031',
            depois: '(67) 9****-4477',
            alterado: true,
          },
        ],
        motivo: 'Associado informou novo número pelo atendimento.',
      },
    },
  ),
  reg(
    '2026-10-19T08:35',
    'Lucas Henrique Santos',
    'PF',
    'Endereço atualizado',
    'Cadastro · CEP ainda pendente',
    'CADASTRO',
    'Carlos Mendes',
    'MANUAL',
    'ALTERACAO',
    {
      numero: 1186,
      detalhe: {
        registroAfetado: 'Cadastro · endereço',
        campos: [
          {
            campo: 'Logradouro',
            antes: 'Rua das Acácias',
            depois: 'Rua das Acácias Amarelas',
            alterado: true,
          },
          { campo: 'Número', antes: SEM_ANTERIOR, depois: '215', alterado: true },
          { campo: 'Bairro', antes: 'Jardim Paulista', depois: 'Jardim Paulista', alterado: false },
          { campo: 'CEP', antes: SEM_ANTERIOR, depois: SEM_ANTERIOR, alterado: false },
        ],
        aviso: {
          tom: 'alerta',
          texto: 'O CEP continua ausente; a pendência “Endereço incompleto” permanece em aberto.',
        },
      },
    },
  ),
  reg(
    '2026-10-19T08:21',
    'Fernanda Oliveira Costa',
    'PF',
    'Documento substituído',
    'Documentos · aguardando conferência',
    'DOCUMENTOS',
    'Ana Lima',
    'MANUAL',
    'SUBSTITUICAO',
    {
      numero: 1185,
      detalhe: {
        registroAfetado: 'Documento · identificação com foto',
        campos: [
          {
            campo: 'Versão do arquivo',
            antes: 'v1 · enviada em 13/10/2026',
            depois: 'v2 · enviada em 19/10/2026',
            alterado: true,
          },
          { campo: 'Estado', antes: 'Ilegível', depois: 'Arquivo recebido', alterado: true },
        ],
        motivo: 'Versão anterior ilegível na conferência.',
        referencia: {
          icone: 'ARQUIVO',
          texto:
            'Documento de identificação · v2 (conteúdo visível apenas a perfis com acesso a documentos)',
          // O arquivo fica na revisão da pendência "Documento ilegível" (id 3).
          link: {
            rotulo: 'Abrir documento',
            para: { name: 'pendencias', query: { revisar: '3' } },
          },
        },
        aviso: {
          tom: 'info',
          texto: 'Arquivo recebido ainda não foi conferido; a pendência segue em aberto.',
        },
      },
    },
  ),
  reg(
    '2026-10-18T16:48',
    'Maria Eduarda Lopes',
    'PF',
    'Unidade consumidora cadastrada',
    'Unidades consumidoras',
    'UCS',
    'Mariana Alves',
    'MANUAL',
    'CRIACAO',
    {
      numero: 1180,
      detalhe: {
        registroAfetado: 'Unidade consumidora · UC 6***3301',
        dadosIniciais: [
          { rotulo: 'UC', valor: '6***3301 · Residência' },
          { rotulo: 'Distribuidora', valor: 'Energisa MS' },
          { rotulo: 'Situação da UC', valor: 'Em contratação' },
          { rotulo: 'Usina (vínculo cadastral)', valor: 'Sol Nascente — não comprova rateio' },
        ],
      },
    },
  ),
  reg(
    '2026-10-18T15:32',
    'Rafael Augusto Lima',
    'PF',
    'Situação alterada para Ativo',
    '1ª fatura Em Conta acima de R$ 0,00',
    'CADASTRO',
    'Sistema',
    'AUTOMATICA',
    'MUDANCA_SITUACAO',
    {
      numero: 1179,
      detalhe: {
        registroAfetado: 'Cadastro · situação do cliente',
        autor: 'Sistema (regra de ativação)',
        campos: [
          {
            campo: 'Situação do cliente',
            antes: 'Aguardando ativação',
            depois: 'Ativo',
            alterado: true,
          },
        ],
        referencia: {
          icone: 'ARQUIVO',
          texto:
            'Fatura FAT-2026-10-0412 · emitida em 18/10/2026 · R$ 186,40 (1ª fatura Em Conta acima de R$ 0,00)',
        },
        aviso: {
          tom: 'info',
          texto:
            'Ativação automática pela emissão da 1ª fatura acima de R$ 0,00, independentemente do pagamento.',
        },
      },
    },
  ),
  reg(
    '2026-10-17T11:54',
    'Ana Paula Figueiredo',
    'PF',
    'Assinaturas concluídas',
    'Contratos · Termo de Adesão',
    'CONTRATOS',
    'Sistema de assinatura',
    'INTEGRACAO',
    'MUDANCA_SITUACAO',
    {
      numero: 1173,
      detalhe: {
        registroAfetado: 'Contrato · Termo de Adesão',
        autor: 'Sistema de assinatura (integração)',
        campos: [
          {
            campo: 'Situação da assinatura',
            antes: 'Assinatura parcial (1 de 2)',
            depois: 'Assinado (2 de 2)',
            alterado: true,
          },
          { campo: 'Concluído em', antes: '—', depois: '17/10/2026', alterado: true },
        ],
        referencia: {
          icone: 'LINK',
          texto: 'Retorno do sistema externo de assinatura · ref. ass-ext-77F2…',
          link: {
            rotulo: 'Ver contrato',
            para: { name: 'contratos', query: { busca: 'Ana Paula Figueiredo' } },
          },
        },
        aviso: { tom: 'info', texto: 'Concluir assinaturas não altera a situação do cliente.' },
      },
    },
  ),
  reg(
    '2026-10-17T10:28',
    'Carlos Eduardo Ribeiro',
    'PF',
    'Responsável alterado',
    'Cadastro',
    'CADASTRO',
    'João Silva',
    'MANUAL',
    'ALTERACAO',
    {
      numero: 1172,
      detalhe: {
        registroAfetado: 'Cadastro · responsável Em Conta',
        campos: [{ campo: 'Responsável', antes: 'Ana Lima', depois: 'João Silva', alterado: true }],
        motivo: 'Redistribuição de carteira da equipe comercial.',
      },
    },
  ),
  reg(
    '2026-10-16T17:30',
    'Beatriz Souza Martins',
    'PF',
    'Possível duplicidade identificada',
    'Cadastro · CPF em conflito',
    'CADASTRO',
    'Sistema',
    'AUTOMATICA',
    'CRIACAO',
    {
      numero: 1161,
      pendencia: 6,
      detalhe: {
        registroAfetado: 'Cadastro · CPF',
        autor: 'Sistema (validação de cadastro)',
        acao: 'Criação de pendência',
        campos: [
          {
            campo: 'Pendências',
            antes: 'nenhuma',
            depois: 'CPF em conflito com outro cadastro',
            alterado: true,
          },
        ],
        referencia: {
          icone: 'USUARIO',
          texto: 'Cadastro conflitante: Beatriz S. Martins · cadastrado em 02/03/2026',
          link: {
            rotulo: 'Abrir cadastro',
            para: { name: 'associados', query: { busca: 'Beatriz S. Martins' } },
          },
        },
        aviso: { tom: 'info', texto: 'Nenhum registro foi mesclado, excluído ou sobrescrito.' },
      },
    },
  ),
  reg(
    '2026-10-16T17:05',
    'João Pedro Almeida',
    'PF',
    'Cadastro criado',
    'Cadastro · importação de planilha',
    'CADASTRO',
    'Pedro Costa',
    'IMPORTACAO',
    'CRIACAO',
    {
      numero: 1160,
      detalhe: {
        registroAfetado: 'Cadastro',
        autor: 'Pedro Costa (iniciou a importação)',
        dadosIniciais: [
          { rotulo: 'Tipo de pessoa', valor: 'Pessoa física (PF)' },
          { rotulo: 'Nome completo', valor: 'João Pedro Almeida' },
          { rotulo: 'CPF', valor: '***.***.214-**' },
          { rotulo: 'Responsável Em Conta', valor: 'Pedro Costa' },
          { rotulo: 'Situação inicial', valor: 'Em contratação' },
        ],
        referencia: {
          icone: 'UPLOAD',
          texto:
            'Importação IMP-20261016-03 · associados-outubro.xlsx · linha 37 · iniciada por Pedro Costa',
        },
      },
    },
  ),
  reg(
    '2026-10-16T15:20',
    'Hospital Vida',
    'PJ',
    'E-mail de contato alterado',
    'Contatos',
    'CONTATOS',
    'Ana Lima',
    'MANUAL',
    'ALTERACAO',
  ),
  reg(
    '2026-10-16T10:05',
    'Agropecuária Aurora',
    'PJ',
    'Contrato enviado para assinatura',
    'Contratos · Aditivo de UC',
    'CONTRATOS',
    'Pedro Costa',
    'MANUAL',
    'CRIACAO',
  ),
  reg(
    '2026-10-15T14:20',
    'Agropecuária Aurora',
    'PJ',
    'Pendência registrada',
    'Documentos · 2 documentos',
    'DOCUMENTOS',
    'Pedro Costa',
    'MANUAL',
    'CRIACAO',
  ),
  reg(
    '2026-10-15T09:12',
    'Prefeitura de Maracaju',
    'PJ',
    'Assinaturas concluídas',
    'Contratos · Termo de Adesão',
    'CONTRATOS',
    'Sistema de assinatura',
    'INTEGRACAO',
    'MUDANCA_SITUACAO',
  ),
  reg(
    '2026-10-14T16:30',
    'Juliana Martins Rocha',
    'PF',
    'Pendência resolvida',
    'Comprovante de endereço · conferido',
    'DOCUMENTOS',
    'Pedro Costa',
    'MANUAL',
    'RESOLUCAO',
    { pendencia: 25 },
  ),
  reg(
    '2026-10-14T11:02',
    'Carlos Eduardo Ramos',
    'PF',
    'Situação alterada para Aguardando ativação',
    'Contrato assinado · sem 1ª fatura',
    'CADASTRO',
    'Sistema',
    'AUTOMATICA',
    'MUDANCA_SITUACAO',
    { iniciais: 'CR' },
  ),
  reg(
    '2026-10-13T10:40',
    'Fernanda Oliveira Costa',
    'PF',
    'Documento enviado',
    'Documentos',
    'DOCUMENTOS',
    'Ana Lima',
    'MANUAL',
    'CRIACAO',
  ),
  reg(
    '2026-10-12T09:10',
    'Carlos Eduardo Ramos',
    'PF',
    'Telefone atualizado',
    'Contatos',
    'CONTATOS',
    'Mariana Alves',
    'MANUAL',
    'ALTERACAO',
    { iniciais: 'CR', pendencia: 26 },
  ),
  reg(
    '2026-10-11T17:55',
    'Gustavo Ferreira Lima',
    'PF',
    'Unidade consumidora cadastrada',
    'Unidades consumidoras',
    'UCS',
    'Ana Lima',
    'MANUAL',
    'CRIACAO',
  ),
]

// Linhas da categoria Contatos (HA-02) que ficam além da página 2.
const CONTATOS_ANTERIORES: Base[] = [
  reg(
    '2026-10-08T14:02',
    'Patrícia Gomes Lima',
    'PF',
    'E-mail incluído',
    'Contatos',
    'CONTATOS',
    'João Silva',
    'MANUAL',
    'ALTERACAO',
  ),
  reg(
    '2026-10-03T10:45',
    'Juliana Martins Rocha',
    'PF',
    'Telefone atualizado',
    'Contatos',
    'CONTATOS',
    'Pedro Costa',
    'MANUAL',
    'ALTERACAO',
  ),
]

const MOLDES: [string, string, CategoriaHistorico, AcaoHistorico][] = [
  ['Responsável alterado', 'Cadastro', 'CADASTRO', 'ALTERACAO'],
  ['Unidade consumidora cadastrada', 'Unidades consumidoras', 'UCS', 'CRIACAO'],
  ['Contrato enviado para assinatura', 'Contratos · Termo de Adesão', 'CONTRATOS', 'CRIACAO'],
  ['Documento enviado', 'Documentos', 'DOCUMENTOS', 'CRIACAO'],
]
const AUTORES = ['Ana Lima', 'Carlos Mendes', 'João Silva', 'Maria Souza', 'Mariana Alves']

/** Completa os 146 registros do período, de 11/10 para trás, fora da categoria Contatos. */
function ilustrativos(quantos: number): Base[] {
  const inicio = Date.UTC(2026, 9, 11, 17, 0)
  return Array.from({ length: quantos }, (_, i) => {
    const [titulo, complemento, categoria, acao] = MOLDES[i % MOLDES.length]!
    const em = new Date(inicio - i * 110 * 60_000).toISOString().slice(0, 16)
    return reg(
      em,
      `Associado ilustrativo H${i + 1}`,
      'PF',
      titulo,
      complemento,
      categoria,
      AUTORES[i % AUTORES.length]!,
      'MANUAL',
      acao,
    )
  })
}

const codigoEvento = (em: string, numero: number) =>
  `EVT-${em.slice(0, 10).replace(/-/g, '')}-${em.slice(11, 16).replace(':', '')}-${numero}`

let registros: RegistroHistorico[] = []
// Os quadros HA-07 e DT-09/DT-10 numeram os dois eventos da correção como 1189 e 1190.
let proximoNumero = 1189
let proximoId = 1

function criarBase() {
  const base = [...DOS_QUADROS, ...CONTATOS_ANTERIORES]
  const todos = [...base, ...ilustrativos(146 - base.length)].sort((a, b) =>
    b.em.localeCompare(a.em),
  )
  // Os sem número são todos anteriores ao mais antigo numerado (1160) e contam para trás dele.
  let anterior = 1160
  registros = todos.map(({ numero, ...resto }, i) => ({
    ...resto,
    id: i + 1,
    evento: codigoEvento(resto.em, numero ?? --anterior),
  }))
  proximoNumero = 1189
  proximoId = registros.length + 1
}
criarBase()

/** Volta os dados ao estado inicial (testes). */
export function reiniciarHistoricoDemo() {
  criarBase()
}

const CHAVE_ORDEM: Record<string, (x: RegistroHistorico) => string> = {
  em: (x) => x.em,
  associado: (x) => x.associado,
  alteracao: (x) => x.titulo,
  autor: (x) => x.autor,
  origem: (x) => x.origem,
}

function ordenar(lista: RegistroHistorico[], ordem: string): RegistroHistorico[] {
  const chave = CHAVE_ORDEM[ordem.replace(/^-/, '')] ?? CHAVE_ORDEM.em!
  const sinal = !ordem || ordem.startsWith('-') ? -1 : 1
  return [...lista].sort((a, b) => sinal * chave(a).localeCompare(chave(b), 'pt-BR'))
}

function filtrar(filtro: Omit<FiltroHistorico, 'ordem' | 'pagina' | 'tamanho'>) {
  const termo = normalizar(filtro.busca.trim())
  return registros.filter(
    (x) =>
      x.em.slice(0, 10) >= filtro.de &&
      x.em.slice(0, 10) <= filtro.ate &&
      (!filtro.categoria || x.categoria === filtro.categoria) &&
      (!filtro.associado || x.associado === filtro.associado) &&
      (!filtro.autor || x.autor === filtro.autor) &&
      (!filtro.acao || x.acao === filtro.acao) &&
      (!filtro.origem || x.origem === filtro.origem) &&
      (!termo ||
        normalizar(`${x.associado} ${x.autor} ${x.titulo} ${x.complemento}`).includes(termo)),
  )
}

export function listarHistorico(filtro: FiltroHistorico): Promise<Pagina<RegistroHistorico>> {
  return responder(() =>
    paginar(ordenar(filtrar(filtro), filtro.ordem), filtro.pagina, filtro.tamanho),
  )
}

/** Totais para a exportação: os resultados atuais e tudo o que o perfil pode consultar. */
export function contarParaExportacao(
  filtro: FiltroHistorico,
): Promise<{ atuais: number; todos: number }> {
  return responder(() => ({ atuais: filtrar(filtro).length, todos: registros.length }))
}

export function obterRegistro(id: number): Promise<RegistroHistorico | null> {
  return responder(() => registros.find((x) => x.id === id) ?? null)
}

export function idDoEvento(evento: string): number | null {
  return registros.find((x) => x.evento === evento)?.id ?? null
}

/** Opções dos campos "Associado" e "Usuário ou sistema" dos filtros. */
export function opcoesDeFiltro(): { associados: string[]; autores: string[] } {
  const unicos = (valores: string[]) =>
    [...new Set(valores)].sort((a, b) => a.localeCompare(b, 'pt-BR'))
  return {
    associados: unicos(registros.map((x) => x.associado)),
    autores: unicos(registros.map((x) => x.autor)),
  }
}

export type NovoRegistro = Omit<RegistroHistorico, 'id' | 'evento'>

/** Grava um registro feito na demonstração (correção de pendência) e devolve o código do evento. */
export function registrarAlteracao(novo: NovoRegistro): string {
  const evento = codigoEvento(novo.em, proximoNumero++)
  registros = [{ ...novo, id: proximoId++, evento }, ...registros]
  return evento
}

export const chavesHistorico = {
  todas: ['historico-demo'] as const,
  lista: (filtro: FiltroHistorico) => ['historico-demo', 'lista', filtro] as const,
  detalhe: (id: number) => ['historico-demo', 'detalhe', id] as const,
  exportacao: (filtro: FiltroHistorico) => ['historico-demo', 'exportacao', filtro] as const,
}
