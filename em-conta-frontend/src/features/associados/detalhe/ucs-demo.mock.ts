/**
 * Dados da UC que a tabela de AD-02 mostra e a API ainda não guarda (docs/lacunas-backend.md):
 * situação, geradora, novo número, tipo, modalidade, conexão, consumo, desconto, início do contrato,
 * economia, vencimento e saldo. A API devolve número, denominação, endereço e concessionária; o
 * complemento entra pelo número da UC e só existe para as UCs das pranchas (Agropecuária Aurora).
 * As outras UCs mostram "—" nessas colunas. Nada daqui fala com a API.
 */
export type SituacaoUc = 'FATURANDO' | 'CONTRATADA' | 'EM_CONTRATACAO' | 'VINCULO_CADASTRAL'

export interface ComplementoUc {
  situacao: SituacaoUc
  geradora: string
  novoNumero: string
  tipo: 'Recebedora' | 'Geradora'
  modalidade: string
  conexao: string
  consumo: string
  desconto: string
  inicio: string
  economiaTotal: string
  economiaMes: string
  vencimento: string
  saldo: string
}

export const SELO_SITUACAO_UC: Record<
  SituacaoUc,
  { rotulo: string; tom: 'destaque' | 'info' | 'neutro' | 'alerta' }
> = {
  FATURANDO: { rotulo: 'Faturando', tom: 'destaque' },
  CONTRATADA: { rotulo: 'Contratada', tom: 'info' },
  EM_CONTRATACAO: { rotulo: 'Em contratação', tom: 'neutro' },
  VINCULO_CADASTRAL: { rotulo: 'Vínculo cadastral', tom: 'alerta' },
}

type Linha = [
  string,
  SituacaoUc,
  string,
  string,
  ComplementoUc['tipo'],
  string,
  string,
  string,
  string,
  string,
  string,
  string,
  string,
  string,
]

// AD-02 (75:8183): nº, situação, geradora, novo nº, tipo, modalidade, conexão, consumo, desconto,
// início, economia total, economia do mês, vencimento e saldo.
const LINHAS: Linha[] = [
  [
    '6***1738',
    'FATURANDO',
    'Serra Solar',
    '',
    'Recebedora',
    'Convencional B3',
    'Trifásico',
    '1.850 kWh',
    '15%',
    '25/03/2026',
    'R$ 2.184,30',
    'R$ 412,30',
    'Dia 10',
    '1.240 kWh',
  ],
  [
    '6***1802',
    'FATURANDO',
    'Serra Solar',
    '',
    'Recebedora',
    'Verde A4',
    'Trifásico',
    '4.120 kWh',
    '15%',
    '25/03/2026',
    'R$ 4.870,10',
    'R$ 918,40',
    'Dia 10',
    '2.110 kWh',
  ],
  [
    '6***1803',
    'FATURANDO',
    'Serra Solar',
    '',
    'Recebedora',
    'Verde A4',
    'Trifásico',
    '3.980 kWh',
    '15%',
    '25/03/2026',
    'R$ 4.702,60',
    'R$ 887,10',
    'Dia 10',
    '1.980 kWh',
  ],
  [
    '6***1911',
    'FATURANDO',
    'Serra Solar',
    '',
    'Geradora',
    'Convencional B3',
    'Trifásico',
    '2.210 kWh',
    '15%',
    '25/03/2026',
    'R$ 2.611,40',
    'R$ 492,60',
    'Dia 15',
    '860 kWh',
  ],
  [
    '6***1920',
    'FATURANDO',
    'Serra Solar',
    '',
    'Recebedora',
    'Convencional B3',
    'Bifásico',
    '640 kWh',
    '15%',
    '25/03/2026',
    'R$ 756,20',
    'R$ 142,70',
    'Dia 10',
    '310 kWh',
  ],
  [
    '6***2004',
    'FATURANDO',
    'Serra Solar',
    '',
    'Recebedora',
    'Convencional B2 rural',
    'Trifásico',
    '6.300 kWh',
    '12%',
    '10/08/2026',
    'R$ 2.811,80',
    'R$ 1.403,90',
    'Dia 15',
    '3.020 kWh',
  ],
  [
    '6***2005',
    'FATURANDO',
    'Serra Solar',
    '',
    'Recebedora',
    'Convencional B2 rural',
    'Trifásico',
    '6.150 kWh',
    '12%',
    '10/08/2026',
    'R$ 2.744,50',
    'R$ 1.370,50',
    'Dia 15',
    '2.870 kWh',
  ],
  [
    '6***2101',
    'FATURANDO',
    'Serra Solar',
    '6***2988',
    'Recebedora',
    'Convencional B1',
    'Bifásico',
    '520 kWh',
    '15%',
    '25/03/2026',
    'R$ 612,70',
    'R$ 115,90',
    'Dia 10',
    '190 kWh',
  ],
  [
    '6***2210',
    'CONTRATADA',
    'Serra Solar',
    '',
    'Recebedora',
    'Verde A4',
    'Trifásico',
    '2.900 kWh',
    '15%',
    '10/08/2026',
    '',
    '',
    'Dia 10',
    '',
  ],
  [
    '6***2211',
    'CONTRATADA',
    'Serra Solar',
    '',
    'Recebedora',
    'Verde A4',
    'Trifásico',
    '2.760 kWh',
    '15%',
    '10/08/2026',
    '',
    '',
    'Dia 10',
    '',
  ],
  [
    '6***2390',
    'EM_CONTRATACAO',
    '',
    '',
    'Recebedora',
    'Convencional B2 rural',
    'Bifásico',
    '780 kWh',
    '',
    '',
    '',
    '',
    'Dia 20',
    '',
  ],
  [
    '6***2412',
    'VINCULO_CADASTRAL',
    'Serra Solar',
    '',
    'Recebedora',
    'Convencional B2 rural',
    'Bifásico',
    '1.140 kWh',
    '',
    '16/10/2026 (aditivo pendente)',
    '',
    '',
    'Dia 20',
    '',
  ],
]

const COMPLEMENTOS = new Map<string, ComplementoUc>(
  LINHAS.map(
    ([
      numero,
      situacao,
      geradora,
      novoNumero,
      tipo,
      modalidade,
      conexao,
      consumo,
      desconto,
      inicio,
      economiaTotal,
      economiaMes,
      vencimento,
      saldo,
    ]) => [
      numero,
      {
        situacao,
        geradora,
        novoNumero,
        tipo,
        modalidade,
        conexao,
        consumo,
        desconto,
        inicio,
        economiaTotal,
        economiaMes,
        vencimento,
        saldo,
      },
    ],
  ),
)

export function complementoDaUc(numero: string): ComplementoUc | undefined {
  return COMPLEMENTOS.get(numero)
}

export function situacaoDaUc(numero: string) {
  const c = COMPLEMENTOS.get(numero)
  return c ? SELO_SITUACAO_UC[c.situacao] : null
}
