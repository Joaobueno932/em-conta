import { agoraDemo, modoSimulado, responder } from '@/features/associados/simulacao.mock'

/**
 * Documentos — modelos de contrato (DC, DE, PV, OD e SM), sem endpoint (docs/lacunas-backend.md).
 * Cada modelo tem versões: uma disponível (usada por Contratos e pelo Funil) e, no máximo, um
 * rascunho em edição. Disponibilizar uma versão não altera contratos já emitidos com a anterior.
 * O texto do modelo é uma lista de blocos com campos dinâmicos `{{chave}}`; o bloco de UCs repete uma
 * linha por UC do contrato.
 */
export type TipoContrato = 'Adesão' | 'Aditivo' | 'Cancelamento'

export interface Campo {
  chave: string
  rotulo: string
  origem: string
  grupo: string
}
export const CAMPOS: Campo[] = [
  {
    chave: 'nome',
    rotulo: 'Nome / razão social',
    origem: 'Cadastro da pessoa contratante',
    grupo: 'Pessoa contratante',
  },
  {
    chave: 'documento',
    rotulo: 'CPF / CNPJ',
    origem: 'Cadastro da pessoa contratante',
    grupo: 'Pessoa contratante',
  },
  {
    chave: 'telefone',
    rotulo: 'Telefone (WhatsApp)',
    origem: 'Contatos',
    grupo: 'Pessoa contratante',
  },
  { chave: 'email', rotulo: 'E-mail', origem: 'Contatos', grupo: 'Pessoa contratante' },
  {
    chave: 'representante',
    rotulo: 'Representante legal',
    origem: 'Cadastro PJ',
    grupo: 'Pessoa contratante',
  },
  {
    chave: 'endereco',
    rotulo: 'Endereço completo',
    origem: 'Endereço do cadastro',
    grupo: 'Endereço',
  },
  { chave: 'cep', rotulo: 'CEP', origem: 'Endereço do cadastro', grupo: 'Endereço' },
  { chave: 'cidade', rotulo: 'Cidade / UF', origem: 'Endereço do cadastro', grupo: 'Endereço' },
  { chave: 'uc_numero', rotulo: 'Número da UC', origem: 'UC', grupo: 'Unidades consumidoras' },
  { chave: 'uc_endereco', rotulo: 'Endereço da UC', origem: 'UC', grupo: 'Unidades consumidoras' },
  {
    chave: 'uc_consumo',
    rotulo: 'Consumo médio',
    origem: 'Fatura da concessionária',
    grupo: 'Unidades consumidoras',
  },
  {
    chave: 'desconto',
    rotulo: 'Percentual de desconto',
    origem: 'Proposta aceita',
    grupo: 'Condições comerciais aprovadas',
  },
  {
    chave: 'valor_previsto',
    rotulo: 'Valor previsto a pagar',
    origem: 'Simulação da proposta',
    grupo: 'Condições comerciais aprovadas',
  },
  {
    chave: 'vencimento',
    rotulo: 'Dia de vencimento preferencial',
    origem: 'Proposta aceita',
    grupo: 'Condições comerciais aprovadas',
  },
  {
    chave: 'proposta',
    rotulo: 'Proposta aceita (nº e versão)',
    origem: 'Funil de vendas',
    grupo: 'Condições comerciais aprovadas',
  },
  {
    chave: 'contratada',
    rotulo: 'Razão social da contratada',
    origem: 'Configuração da empresa',
    grupo: 'Dados do contrato',
  },
  {
    chave: 'cnpj_contratada',
    rotulo: 'CNPJ da contratada',
    origem: 'Configuração da empresa',
    grupo: 'Dados do contrato',
  },
  {
    chave: 'contrato_numero',
    rotulo: 'Número do contrato',
    origem: 'Gerado na emissão',
    grupo: 'Dados do contrato',
  },
]
export const campo = (chave: string) => CAMPOS.find((c) => c.chave === chave)

/** Bloco do documento: título, parágrafo com campos `{{chave}}` ou a tabela repetível de UCs. */
export type Bloco =
  | { tipo: 'titulo'; texto: string }
  | { tipo: 'paragrafo'; texto: string }
  | { tipo: 'ucs'; colunas: string[] }

export interface Versao {
  numero: number
  situacao: 'DISPONIVEL' | 'RASCUNHO' | 'ANTERIOR'
  data: string
  autor: string
  blocos: Bloco[]
  nota?: string
}

export interface Modelo {
  id: number
  nome: string
  tipo: TipoContrato
  atualizado: string
  autor: string
  versoes: Versao[]
}

const TERMO_PF: Bloco[] = [
  { tipo: 'titulo', texto: '1. PARTES' },
  {
    tipo: 'paragrafo',
    texto:
      'Pelo presente instrumento, {{nome}}, inscrito(a) no CPF sob o nº {{documento}}, residente em {{endereco}}, doravante ASSOCIADO(A), e {{contratada}}, inscrita no CNPJ {{cnpj_contratada}}, doravante EM CONTA.',
  },
  { tipo: 'titulo', texto: '2. UNIDADES CONSUMIDORAS' },
  {
    tipo: 'paragrafo',
    texto: 'As unidades consumidoras abrangidas por este termo estão relacionadas abaixo:',
  },
  { tipo: 'ucs', colunas: ['uc_numero', 'uc_endereco', 'uc_consumo', 'desconto'] },
  { tipo: 'titulo', texto: '3. CONDIÇÕES COMERCIAIS' },
  {
    tipo: 'paragrafo',
    texto:
      'Aplica-se o desconto de {{desconto}} conforme a proposta {{proposta}}, com vencimento preferencial no dia {{vencimento}} de cada mês.',
  },
  {
    tipo: 'paragrafo',
    texto:
      'Texto demonstrativo da cláusula de condições comerciais, a ser substituído pela redação aprovada pela Em Conta.',
  },
]
const TERMO_PJ: Bloco[] = TERMO_PF.map((b) =>
  b.tipo === 'paragrafo' && b.texto.startsWith('Pelo presente')
    ? {
        tipo: 'paragrafo',
        texto:
          'Pelo presente instrumento, {{nome}}, inscrita no CNPJ sob o nº {{documento}}, neste ato representada por {{representante}}, com sede em {{endereco}}, doravante ASSOCIADA, e {{contratada}}, inscrita no CNPJ {{cnpj_contratada}}, doravante EM CONTA.',
      }
    : b,
)
const CANCELAMENTO: Bloco[] = [
  { tipo: 'titulo', texto: '1. PARTES' },
  {
    tipo: 'paragrafo',
    texto: '{{nome}}, CPF/CNPJ {{documento}}, solicita o cancelamento da adesão ao Em Conta.',
  },
  { tipo: 'titulo', texto: '2. UNIDADES CONSUMIDORAS' },
  { tipo: 'ucs', colunas: ['uc_numero', 'uc_endereco'] },
]
const ADITIVO_SUBSTITUICAO: Bloco[] = [
  { tipo: 'titulo', texto: '1. OBJETO' },
  {
    tipo: 'paragrafo',
    texto: 'Substituição de unidade consumidora no contrato {{contrato_numero}} de {{nome}}.',
  },
  { tipo: 'ucs', colunas: ['uc_numero', 'uc_endereco', 'uc_consumo'] },
]
const ADITIVO_EXCLUSAO: Bloco[] = [
  { tipo: 'titulo', texto: '1. OBJETO' },
  {
    tipo: 'paragrafo',
    texto:
      'Exclusão de unidade consumidora do contrato {{contrato_numero}} de {{nome}}, a partir de {{data_exclusao}}.',
  },
  { tipo: 'ucs', colunas: ['uc_numero', 'uc_endereco'] },
]

const versao = (
  numero: number,
  situacao: Versao['situacao'],
  data: string,
  autor: string,
  blocos: Bloco[],
  nota?: string,
): Versao => ({
  numero,
  situacao,
  data,
  autor,
  blocos,
  nota,
})

type Semente = Omit<Modelo, 'id'>
const SEMENTES: Semente[] = [
  {
    nome: 'Termo de Adesão — Pessoa Física',
    tipo: 'Adesão',
    atualizado: '18/10/2026 15:20',
    autor: 'Ana Lima',
    versoes: [
      versao(
        3,
        'DISPONIVEL',
        '18/10/2026 15:20',
        'Ana Lima',
        TERMO_PF,
        'Ajuste da cláusula de vencimento',
      ),
      versao(2, 'ANTERIOR', '05/09/2026 11:02', 'Ana Lima', TERMO_PF, 'Inclusão do bloco de UCs'),
      versao(1, 'ANTERIOR', '12/07/2026 09:30', 'Pedro Costa', TERMO_PF, 'Primeira versão'),
    ],
  },
  {
    nome: 'Termo de Adesão — Pessoa Jurídica',
    tipo: 'Adesão',
    atualizado: '02/10/2026 10:05',
    autor: 'Ana Lima',
    versoes: [
      versao(3, 'DISPONIVEL', '02/10/2026 10:05', 'Ana Lima', TERMO_PJ),
      versao(2, 'ANTERIOR', '20/08/2026 14:00', 'Ana Lima', TERMO_PJ),
      versao(1, 'ANTERIOR', '12/07/2026 09:40', 'Pedro Costa', TERMO_PJ),
    ],
  },
  {
    nome: 'Termo de Cancelamento',
    tipo: 'Cancelamento',
    atualizado: '15/09/2026 16:40',
    autor: 'Pedro Costa',
    versoes: [
      versao(2, 'DISPONIVEL', '15/09/2026 16:40', 'Pedro Costa', CANCELAMENTO),
      versao(1, 'ANTERIOR', '01/08/2026 10:00', 'Pedro Costa', CANCELAMENTO),
    ],
  },
  {
    nome: 'Aditivo de substituição de UC',
    tipo: 'Aditivo',
    atualizado: '28/08/2026 11:12',
    autor: 'Ana Lima',
    versoes: [versao(1, 'DISPONIVEL', '28/08/2026 11:12', 'Ana Lima', ADITIVO_SUBSTITUICAO)],
  },
  {
    nome: 'Aditivo de exclusão de UC',
    tipo: 'Aditivo',
    atualizado: '20/10/2026 08:55',
    autor: 'João Lucas',
    versoes: [versao(1, 'RASCUNHO', '20/10/2026 08:55', 'João Lucas', ADITIVO_EXCLUSAO)],
  },
]

let modelos: Modelo[] = []
let proximoId = 1

export function reiniciarDocumentosDemo() {
  proximoId = 1
  modelos = SEMENTES.map((s) => ({
    ...s,
    id: proximoId++,
    versoes: s.versoes.map((v) => ({ ...v })),
  }))
}
reiniciarDocumentosDemo()

export const disponivel = (m: Modelo) => m.versoes.find((v) => v.situacao === 'DISPONIVEL')
export const rascunho = (m: Modelo) => m.versoes.find((v) => v.situacao === 'RASCUNHO')

const normalizar = (t: string) =>
  t
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()

export function listarModelos(f: { busca: string; tipos: TipoContrato[]; situacao: string }) {
  return responder(() => {
    if (modoSimulado() === 'vazio') return []
    const termo = normalizar(f.busca.trim())
    return modelos.filter(
      (m) =>
        (!termo || normalizar(m.nome).includes(termo)) &&
        (!f.tipos.length || f.tipos.includes(m.tipo)) &&
        (!f.situacao ||
          (f.situacao === 'DISPONIVEL'
            ? !!disponivel(m)
            : f.situacao === 'RASCUNHO'
              ? !!rascunho(m)
              : !disponivel(m))),
    )
  })
}
export const obterModelo = (id: number) => modelos.find((m) => m.id === id)

/** Campos `{{chave}}` sem correspondência (DE-04, OD-07, OD-08, PV-04). */
export function camposNaoReconhecidos(blocos: Bloco[]): string[] {
  const chaves = new Set<string>()
  for (const b of blocos) {
    const textos = b.tipo === 'ucs' ? b.colunas.map((c) => `{{${c}}}`) : [b.texto]
    for (const t of textos)
      for (const m of t.matchAll(/\{\{(\w+)\}\}/g)) if (!campo(m[1]!)) chaves.add(m[1]!)
  }
  return [...chaves]
}

const agora = () =>
  `${agoraDemo().slice(8, 10)}/${agoraDemo().slice(5, 7)}/${agoraDemo().slice(0, 4)} ${agoraDemo().slice(11, 16)}`

/** OD-01: o novo modelo começa com um rascunho v1 em branco (DE-01). */
export function criarModelo(nome: string, tipo: TipoContrato): Modelo {
  const m: Modelo = {
    id: proximoId++,
    nome,
    tipo,
    atualizado: agora(),
    autor: 'João Lucas',
    versoes: [versao(1, 'RASCUNHO', agora(), 'João Lucas', [{ tipo: 'paragrafo', texto: '' }])],
  }
  modelos = [m, ...modelos]
  return m
}
export function renomearModelo(id: number, nome: string) {
  modelos = modelos.map((m) => (m.id === id ? { ...m, nome } : m))
}

/** OD-05 "Editar versão disponível": cria o rascunho seguinte a partir dela. */
export function abrirRascunho(id: number): Versao | undefined {
  const m = obterModelo(id)
  if (!m) return
  const r = rascunho(m)
  if (r) return r
  const base = disponivel(m) ?? m.versoes[0]!
  const nova = versao(
    Math.max(...m.versoes.map((v) => v.numero)) + 1,
    'RASCUNHO',
    agora(),
    'João Lucas',
    base.blocos.map((b) => ({ ...b })),
  )
  modelos = modelos.map((x) => (x.id === id ? { ...x, versoes: [nova, ...x.versoes] } : x))
  return nova
}

/** DE-06 / DE-07: salvar o rascunho; `?simular=falha-salvar` faz falhar. */
export function salvarRascunho(id: number, blocos: Bloco[]): Promise<string> {
  return new Promise((resolve, reject) =>
    setTimeout(() => {
      if (modoSimulado() === 'falha-salvar') return reject(new Error('Falha ao salvar'))
      const quando = agora()
      modelos = modelos.map((m) =>
        m.id === id
          ? {
              ...m,
              atualizado: quando,
              autor: 'João Lucas',
              versoes: m.versoes.map((v) =>
                v.situacao === 'RASCUNHO' ? { ...v, blocos, data: quando } : v,
              ),
            }
          : m,
      )
      resolve(quando.slice(11))
    }, 400),
  )
}

/** OD-06: o rascunho vira a versão disponível; a anterior fica preservada. */
export function disponibilizar(id: number, nota: string) {
  const quando = agora()
  modelos = modelos.map((m) =>
    m.id === id
      ? {
          ...m,
          atualizado: quando,
          autor: 'João Lucas',
          versoes: m.versoes.map((v) =>
            v.situacao === 'RASCUNHO'
              ? { ...v, situacao: 'DISPONIVEL' as const, data: quando, nota: nota || undefined }
              : v.situacao === 'DISPONIVEL'
                ? { ...v, situacao: 'ANTERIOR' as const }
                : v,
          ),
        }
      : m,
  )
}

/**
 * Modelos com versão disponível para gerar contratos (SM-01): Funil (OV-V05) e Associados — Novo
 * contrato usam a versão disponível; sem ela, o modelo não pode ser usado.
 */
export function modelosParaContrato() {
  return modelos
    .filter((m) => disponivel(m))
    .map((m) => ({
      valor: String(m.id),
      rotulo: `${m.nome.replace(' — Pessoa Física', ' PF').replace(' — Pessoa Jurídica', ' PJ')} · v${disponivel(m)!.numero}`,
    }))
}
export const modelosDemo = (): readonly Modelo[] => modelos

/** Dados de exemplo da prévia (PV-01 a PV-04). */
export const EXEMPLO_PREVIA: Record<string, string> = {
  nome: 'Larissa Moreira Santos',
  documento: '***.***.448-**',
  telefone: '(67) 9****-7731',
  email: 'lar***@email.com',
  representante: '—',
  endereco: 'Rua das Acácias, 120 · Campo Grande/MS',
  cep: '79000-000',
  cidade: 'Campo Grande/MS',
  desconto: '15%',
  valor_previsto: 'R$ 196,30',
  vencimento: '10',
  proposta: 'PC-2026-0412 v2',
  contratada: 'Em Conta — Energia Renovável',
  cnpj_contratada: '**.***.***/0001-**',
  contrato_numero: 'CT-2026-0188',
}
export const UCS_EXEMPLO = [
  {
    uc_numero: '6***8840',
    uc_endereco: 'Rua das Acácias, 120 · Campo Grande/MS',
    uc_consumo: '410 kWh',
    desconto: '15%',
  },
  {
    uc_numero: '6***8851',
    uc_endereco: 'Rua das Acácias, 122 · Campo Grande/MS',
    uc_consumo: '238 kWh',
    desconto: '15%',
  },
  {
    uc_numero: '6***9102',
    uc_endereco: 'Av. Afonso Pena, 900 · Campo Grande/MS',
    uc_consumo: '512 kWh',
    desconto: '15%',
  },
]

export const chavesDocumentos = {
  todas: ['documentos-demo'] as const,
  lista: (f: object) => ['documentos-demo', 'lista', f] as const,
}
