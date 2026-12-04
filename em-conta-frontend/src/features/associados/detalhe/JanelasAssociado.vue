<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoBuscaJanela from '@/shared/components/CampoBuscaJanela.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import LinhaInterruptor from '@/shared/components/LinhaInterruptor.vue'
import ListaDados from '@/shared/components/ListaDados.vue'
import { avisar } from '@/shared/components/use-avisos'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import fatura19 from '@/shared/assets/figma/fatura-19-branco.svg'
import link19 from '@/shared/assets/figma/link-19-branco.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'

import { normalizar } from '../simulacao.mock'
import type { Associado, UnidadeConsumidora } from '../associados-api'
import {
  definirCapturaAutomatica,
  EQUIPE_DEMO,
  GERADORAS_DEMO,
  NEGOCIOS_DEMO,
  PRODUTOS_DEMO,
  PROPOSTAS_DEMO,
  registrarAtividade,
  registrarChamado,
  UCS_LIVRES_DEMO,
  type ComplementoAssociado,
  type ItemLateral,
} from './associado-demo.mock'
import { cadastroDe } from './cadastro-associado'
import { complementoDaUc } from './ucs-demo.mock'

export type JanelaAssociado =
  | 'vincular-geradora'
  | 'vincular-negocio'
  | 'vincular-produto'
  | 'vincular-uc'
  | 'criar-atividade'
  | 'criar-chamado'
  | 'gerar-cobranca'
  | 'captura'
  | 'enviar-proposta'

/**
 * Janelas da página do associado ("🪟 Associados — Página do associado: overlays", OV-D02 a
 * OV-D10, lidas pelo MCP figma em OV-D02, OV-D06, OV-D08 e OV-D09; as outras repetem os mesmos
 * componentes e vieram do PNG e do texto do PDF). Tudo é demonstrativo: a escolha fica no
 * complemento do associado (associado-demo.mock.ts) e o toast "Registrado com sucesso" (OV-D12)
 * confirma. O backend não tem negócios, produtos, atividades, chamados nem captura automática.
 */
const props = defineProps<{
  aberta: JanelaAssociado | null
  associado: Associado
  complemento: ComplementoAssociado
  ucs: UnidadeConsumidora[] | undefined
  podeCadastrarUc: boolean
}>()
const emit = defineEmits<{ fechar: [] }>()

const REGISTRADO = 'A alteração foi registrada na linha do tempo do associado.'

interface ConfigVinculo {
  titulo: string
  busca: string
  opcoes: ItemLateral[]
  aviso?: string
  botao: string
  largura: number
}

const VINCULOS: Record<string, ConfigVinculo> = {
  'vincular-geradora': {
    titulo: 'Vincular geradora',
    busca: 'Buscar geradora por nome',
    opcoes: GERADORAS_DEMO,
    aviso: 'Vínculo cadastral: não comprova rateio efetivado nem altera a situação do associado.',
    botao: 'Vincular',
    largura: 520,
  },
  'vincular-negocio': {
    titulo: 'Vincular negócio',
    busca: 'Buscar negócio',
    opcoes: NEGOCIOS_DEMO,
    botao: 'Vincular',
    largura: 520,
  },
  'vincular-produto': {
    titulo: 'Vincular produto ou serviço',
    busca: 'Buscar produto ou serviço',
    opcoes: PRODUTOS_DEMO,
    botao: 'Vincular',
    largura: 520,
  },
  'vincular-uc': {
    titulo: 'Vincular unidade consumidora',
    busca: 'Buscar por nº da UC, instalação ou endereço',
    opcoes: UCS_LIVRES_DEMO,
    aviso:
      'Os dados de energia (consumo, desconto, investidor, locação) são preenchidos na própria UC depois do vínculo.',
    botao: 'Vincular UC',
    largura: 560,
  },
}

const vinculo = computed(() => (props.aberta ? VINCULOS[props.aberta] : undefined))
// A última configuração fica na janela enquanto ela fecha, para o conteúdo não sumir antes.
const ultimoVinculo = ref<ConfigVinculo>(VINCULOS['vincular-geradora'] as ConfigVinculo)
watch(vinculo, (v) => {
  if (v) ultimoVinculo.value = v
})
const jaVinculados = computed(() => {
  const c = props.complemento
  if (props.aberta === 'vincular-geradora') return c.geradoras.map((g) => g.titulo)
  if (props.aberta === 'vincular-negocio') return c.negocios.map((n) => n.titulo)
  if (props.aberta === 'vincular-produto') return c.produtos.map((p) => p.titulo)
  return []
})
const busca = ref('')
const escolhido = ref('')
const opcoes = computed(() => {
  const termo = normalizar(busca.value.trim())
  return (vinculo.value?.opcoes ?? []).filter(
    (o) =>
      !jaVinculados.value.includes(o.titulo) &&
      (!termo || normalizar(`${o.titulo} ${o.detalhe}`).includes(termo)),
  )
})

// Formulários das janelas, zerados a cada abertura.
const atividade = reactive({
  tipo: 'Ligação',
  prioridade: 'Média',
  titulo: '',
  responsavel: '',
  data: '',
  observacoes: '',
})
const chamado = reactive({
  titulo: '',
  categoria: 'Faturamento',
  prioridade: 'Média',
  uc: '',
  descricao: '',
})
const cobranca = reactive({ mes: '10/2026', envio: 'E-mail e WhatsApp' })
const proposta = reactive({ proposta: PROPOSTAS_DEMO[0] ?? '', canal: '' })
const captura = ref(false)
const tituloVazio = ref(false)

watch(
  opcoes,
  (lista) => {
    if (!lista.some((o) => o.titulo === escolhido.value)) escolhido.value = lista[0]?.titulo ?? ''
  },
  { immediate: true },
)

const opcoesSimples = (lista: string[]) => lista.map((v) => ({ valor: v, rotulo: v }))
const TIPOS_ATIVIDADE = opcoesSimples(['Ligação', 'Reunião', 'Visita', 'E-mail', 'Tarefa'])
const PRIORIDADES = opcoesSimples(['Baixa', 'Média', 'Alta'])
const CATEGORIAS = opcoesSimples(['Faturamento', 'Cadastro', 'Técnico', 'Atendimento'])
const MESES = opcoesSimples(['10/2026', '09/2026', '08/2026'])
const ENVIOS = opcoesSimples(['E-mail e WhatsApp', 'E-mail', 'WhatsApp'])
const equipe = computed(() => opcoesSimples(EQUIPE_DEMO))
const ucsChamado = computed(() => [
  { valor: '', rotulo: 'Nenhuma' },
  ...(props.ucs ?? []).map((uc) => {
    const rotulo = uc.denominacao ? `${uc.denominacao} · UC ${uc.numero}` : `UC ${uc.numero}`
    return { valor: rotulo, rotulo }
  }),
])
const concessionaria = computed(
  () =>
    cadastroDe(props.associado).concessionaria ||
    props.ucs?.[0]?.concessionariaNome ||
    'concessionária',
)
const canais = computed(() => {
  const email = props.associado.contatos[0]?.email
  const telefone = props.associado.contatos[0]?.telefone
  return [
    ...(email ? [`E-mail para ${email}`] : []),
    ...(telefone ? [`WhatsApp para ${telefone}`] : []),
  ].map((v) => ({ valor: v, rotulo: v }))
})
const resumoCobranca = computed(() => {
  const faturando = (props.ucs ?? []).filter(
    (uc) => complementoDaUc(uc.numero)?.situacao === 'FATURANDO',
  ).length
  const semFatura = props.complemento.faturasCapturadas
    ? props.complemento.faturasCapturadas.total - props.complemento.faturasCapturadas.capturadas
    : 0
  return [
    {
      rotulo: 'UCs incluídas',
      valor: faturando
        ? `${faturando} faturando${semFatura ? ` (${semFatura} sem fatura capturada)` : ''}`
        : '—',
    },
    { rotulo: 'Valor estimado', valor: props.complemento.cobrancaAberta?.valor ?? '—' },
    { rotulo: 'Vencimento', valor: props.complemento.cobrancaAberta?.vencimento ?? '—' },
  ]
})

watch(
  () => props.aberta,
  (janela) => {
    if (!janela) return
    busca.value = ''
    // A primeira opção já vem marcada, como em OV-D02 a OV-D05.
    escolhido.value = opcoes.value[0]?.titulo ?? ''
    tituloVazio.value = false
    Object.assign(atividade, {
      tipo: 'Ligação',
      prioridade: 'Média',
      titulo: '',
      responsavel: props.associado.vendedor?.nome || (EQUIPE_DEMO[0] ?? ''),
      data: '',
      observacoes: '',
    })
    Object.assign(chamado, {
      titulo: '',
      categoria: 'Faturamento',
      prioridade: 'Média',
      uc: '',
      descricao: '',
    })
    Object.assign(cobranca, { mes: '10/2026', envio: 'E-mail e WhatsApp' })
    Object.assign(proposta, {
      proposta: PROPOSTAS_DEMO[0] ?? '',
      canal: canais.value[0]?.valor ?? '',
    })
    captura.value = props.complemento.capturaAutomatica
  },
  { immediate: true },
)

function concluir(titulo = 'Registrado com sucesso', texto = REGISTRADO) {
  avisar(titulo, texto)
  emit('fechar')
}

function vincular() {
  const item = vinculo.value?.opcoes.find((o) => o.titulo === escolhido.value)
  if (!item) return
  const c = props.complemento
  if (props.aberta === 'vincular-geradora') {
    c.geradoras.push({
      titulo: item.titulo,
      detalhe: `Potência: ${item.detalhe.split(' · ')[0]} · vínculo cadastral`,
    })
  } else if (props.aberta === 'vincular-negocio') c.negocios.push({ ...item })
  else if (props.aberta === 'vincular-produto') c.produtos.push({ ...item })
  concluir()
}

function criarAtividade() {
  if (!atividade.titulo.trim()) {
    tituloVazio.value = true
    return
  }
  registrarAtividade(props.complemento)
  concluir()
}

function criarChamado() {
  if (!chamado.titulo.trim()) {
    tituloVazio.value = true
    return
  }
  registrarChamado(props.complemento, {
    titulo: chamado.titulo.trim(),
    detalhe: `${chamado.categoria} · prioridade ${chamado.prioridade.toLowerCase()}`,
  })
  concluir()
}

function gerarCobranca() {
  concluir('Registrado com sucesso', `Cobrança de ${cobranca.mes} registrada (demonstração).`)
}

function salvarCaptura() {
  definirCapturaAutomatica(props.complemento, captura.value)
  concluir()
}

function enviarProposta() {
  concluir(
    'Registrado com sucesso',
    `Proposta ${proposta.proposta.split(' · ')[0]} enviada (demonstração).`,
  )
}

const erroTitulo = computed(() => (tituloVazio.value ? 'Informe o título.' : null))
</script>

<template>
  <JanelaFigma
    :aberta="!!vinculo"
    :titulo="ultimoVinculo.titulo"
    :largura="ultimoVinculo.largura"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoBuscaJanela v-model="busca" :placeholder="ultimoVinculo.busca" />
    <CartaoOpcao
      v-for="o in opcoes"
      :key="o.titulo"
      v-model="escolhido"
      :valor="o.titulo"
      nome="opcao-vinculo"
      :titulo="o.titulo"
      :descricao="o.detalhe"
    />
    <p v-if="!opcoes.length" class="vazio">
      Nenhuma opção encontrada.
      <RouterLink
        v-if="aberta === 'vincular-uc' && podeCadastrarUc"
        :to="{ name: 'uc-nova', params: { id: associado.id } }"
      >
        Cadastrar nova UC
      </RouterLink>
    </p>
    <AvisoCaixa v-if="ultimoVinculo.aviso" tom="info" suave>{{ ultimoVinculo.aviso }}</AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="link19" :desabilitado="!escolhido" @click="vincular">
        {{ ultimoVinculo.botao }}
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta === 'criar-atividade'"
    titulo="Criar atividade"
    :largura="560"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <div class="par">
      <CampoEscolhaFiltro
        v-model="atividade.tipo"
        rotulo="Tipo"
        :opcoes="TIPOS_ATIVIDADE"
        formulario
      />
      <CampoEscolhaFiltro
        v-model="atividade.prioridade"
        rotulo="Prioridade"
        :opcoes="PRIORIDADES"
        formulario
      />
    </div>
    <CampoEntrada v-model="atividade.titulo" rotulo="Título" obrigatorio :erro="erroTitulo" />
    <div class="par">
      <CampoEscolhaFiltro
        v-model="atividade.responsavel"
        rotulo="Responsável"
        :opcoes="equipe"
        formulario
      />
      <CampoEscolhaFiltro
        v-model="atividade.data"
        rotulo="Data prevista"
        :icone="calendario19"
        formulario
        data
      />
    </div>
    <CampoEntrada v-model="atividade.observacoes" rotulo="Observações" />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="mais19" @click="criarAtividade"
        >Criar atividade</BotaoAcao
      >
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta === 'criar-chamado'"
    titulo="Criar chamado"
    :largura="560"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEntrada v-model="chamado.titulo" rotulo="Título" obrigatorio :erro="erroTitulo" />
    <div class="par">
      <CampoEscolhaFiltro
        v-model="chamado.categoria"
        rotulo="Categoria"
        :opcoes="CATEGORIAS"
        formulario
      />
      <CampoEscolhaFiltro
        v-model="chamado.prioridade"
        rotulo="Prioridade"
        :opcoes="PRIORIDADES"
        formulario
      />
    </div>
    <CampoEscolhaFiltro
      v-model="chamado.uc"
      rotulo="UC relacionada"
      :opcoes="ucsChamado"
      formulario
    />
    <CampoEntrada v-model="chamado.descricao" rotulo="Descrição" :linhas="2" />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="mais19" @click="criarChamado">Criar chamado</BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta === 'gerar-cobranca'"
    titulo="Gerar cobrança"
    :largura="560"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <div class="par">
      <CampoEscolhaFiltro
        v-model="cobranca.mes"
        rotulo="Mês de referência"
        :opcoes="MESES"
        formulario
      />
      <CampoEscolhaFiltro v-model="cobranca.envio" rotulo="Envio" :opcoes="ENVIOS" formulario />
    </div>
    <ListaDados :itens="resumoCobranca" :largura="160" caixa />
    <AvisoCaixa tom="alerta" suave>
      Representação demonstrativa: regras de cálculo e emissão pertencem ao módulo Financeiro.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="fatura19" @click="gerarCobranca"
        >Gerar cobrança</BotaoAcao
      >
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta === 'captura'"
    titulo="Captura automática de faturas"
    :largura="540"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <p class="texto">
      Quando ativada, as faturas da concessionária das UCs deste associado são capturadas
      mensalmente pela integração configurada em Integrações.
    </p>
    <LinhaInterruptor
      v-model="captura"
      :rotulo="`Capturar faturas da ${concessionaria} automaticamente`"
    />
    <AvisoCaixa tom="info" suave>
      Credenciais de acesso à concessionária não são exibidas nem editadas aqui; ficam em
      Integrações, para perfis autorizados.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="check19" @click="salvarCaptura">Salvar</BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta === 'enviar-proposta'"
    titulo="Enviar proposta"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="proposta.proposta"
      rotulo="Proposta"
      :opcoes="opcoesSimples(PROPOSTAS_DEMO)"
      formulario
    />
    <CampoEscolhaFiltro v-model="proposta.canal" rotulo="Canal" :opcoes="canais" formulario />
    <AvisoCaixa tom="alerta" suave>
      Envio demonstrativo — o modelo e o fluxo de propostas pertencem ao Funil Comercial.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="enviar19"
        :desabilitado="!proposta.canal"
        @click="enviarProposta"
      >
        Enviar proposta
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
/* Campos lado a lado das janelas (OV-D06 a OV-D08): 14 px entre eles. */
.par {
  display: flex;
  gap: 14px;
}

.par > * {
  flex: 1 0 0;
  min-width: 0;
}

.espaco {
  flex: 1 0 0;
}

.texto {
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.vazio a {
  color: var(--cor-destaque);
  font-weight: 500;
}
</style>
