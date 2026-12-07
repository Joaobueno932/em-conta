<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import check20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import contrato19 from '@/shared/assets/figma/contrato-19-branco.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'
import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { useHttpClient } from '@/app/injection'
import { listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import { listarContratos } from '@/features/associados/contratos/contratos-api'

import {
  chavesFunil,
  obterConfiguracao,
  rotuloEtapa,
  type Etapa,
  type Oportunidade,
} from './funil-api'

/**
 * As janelas que mudam a etapa de uma oportunidade (OV-V04 a OV-V08 e OV-V10, pelo PDF com os
 * componentes de janela já lidos): atribuir e iniciar negociação, ligar o contrato gerado em
 * Contratos, marcar como perdido, registrar "Não se encaixa", nova tarefa e a movimentação
 * bloqueada. Uma janela por vez, escolhida por `janela`. Responsáveis da equipe, motivos e critérios
 * da configuração do funil (API).
 */
export type JanelaEtapa =
  'atribuir' | 'contrato' | 'perdido' | 'nao-encaixa' | 'tarefa' | 'bloqueio'

const props = defineProps<{
  janela: JanelaEtapa | null
  oportunidade: Oportunidade | null
  destino?: Etapa
  motivo?: string | null
}>()
const emit = defineEmits<{
  fechar: []
  atribuir: [responsavelId: number]
  contrato: [contratoId: number]
  perdido: [motivoId: number, observacao: string]
  naoEncaixa: [criterioId: number, evidencia: string]
  tarefa: [t: { titulo: string; responsavelId: number | null; prazo: string; descricao: string }]
  gerarContrato: []
}>()

const http = useHttpClient()
const equipe = useQuery({ queryKey: ['funil', 'equipe'], queryFn: () => listarEquipe(http) })
const configuracao = useQuery({
  queryKey: chavesFunil.configuracao,
  queryFn: () => obterConfiguracao(http),
})
const responsaveis = computed(() =>
  (equipe.data.value ?? []).map((u) => ({ valor: String(u.id), rotulo: u.nome })),
)
const motivos = computed(() =>
  (configuracao.data.value?.motivosPerda ?? []).map((m) => ({
    valor: String(m.id),
    rotulo: m.rotulo,
  })),
)
const criterios = computed(() =>
  (configuracao.data.value?.criterios ?? []).map((c) => ({
    valor: String(c.id),
    rotulo: c.rotulo,
  })),
)

const responsavel = ref('')
const contratoId = ref('')
const buscaContrato = ref('')
const motivoPerda = ref('')
const observacao = ref('')
const criterio = ref('')
const evidencia = ref('')
const titulo = ref('')
const prazo = ref('')
const descricao = ref('')
const tentou = ref(false)

// Contratos aguardando assinatura (gerados em Contratos para um associado já cadastrado).
const aguardando = useQuery({
  queryKey: computed(() => ['contratos', 'funil', buscaContrato.value] as const),
  queryFn: () =>
    listarContratos(http, {
      aba: 'aguardando',
      situacoes: [],
      documentos: [],
      de: '',
      ate: '',
      busca: buscaContrato.value,
      ordem: '',
      pagina: 0,
      tamanho: 20,
    }),
  enabled: computed(() => props.janela === 'contrato'),
})
const contratos = computed(() =>
  (aguardando.data.value?.itens ?? []).map((c) => ({
    valor: String(c.id),
    rotulo: `${c.numero} · ${c.associado} · ${c.assinaturas} de ${c.signatarios}`,
  })),
)
watch(contratos, (lista) => {
  if (!lista.some((c) => c.valor === contratoId.value)) contratoId.value = lista[0]?.valor ?? ''
})

const amanha = () => {
  const d = new Date()
  d.setDate(d.getDate() + 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
watch(
  () => props.janela,
  (j) => {
    if (!j) return
    tentou.value = false
    responsavel.value = String(
      props.oportunidade?.responsavelId ?? responsaveis.value[0]?.valor ?? '',
    )
    motivoPerda.value = motivos.value[0]?.valor ?? ''
    criterio.value = criterios.value[0]?.valor ?? ''
    buscaContrato.value = props.oportunidade?.nome.split(' ')[0] ?? ''
    observacao.value = evidencia.value = titulo.value = descricao.value = ''
    prazo.value = amanha()
  },
)

const o = computed(() => props.oportunidade)

function atribuir() {
  tentou.value = true
  if (responsavel.value) emit('atribuir', Number(responsavel.value))
}
function confirmarNaoEncaixa() {
  tentou.value = true
  if (evidencia.value.trim().length < 5 || !criterio.value) return
  emit('naoEncaixa', Number(criterio.value), evidencia.value.trim())
}
function salvarTarefa() {
  tentou.value = true
  if (!titulo.value.trim() || !prazo.value) return
  emit('tarefa', {
    titulo: titulo.value.trim(),
    responsavelId: responsavel.value ? Number(responsavel.value) : null,
    prazo: prazo.value,
    descricao: descricao.value.trim(),
  })
}
const contexto = computed(() =>
  o.value ? `${o.value.nome} · ${o.value.codigo} · ${rotuloEtapa(o.value.etapa)}` : '',
)
</script>

<template>
  <!-- OV-V04 -->
  <JanelaFigma
    :aberta="janela === 'atribuir'"
    titulo="Atribuir e iniciar negociação"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="responsavel"
      rotulo="Responsável comercial"
      formulario
      :opcoes="responsaveis.length ? responsaveis : [{ valor: '', rotulo: 'Carregando…' }]"
    />
    <p class="nota">Será registrado: autoria, data/hora e mudança para Em negociação.</p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="atribuir">Iniciar negociação</BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V05 -->
  <JanelaFigma
    :aberta="janela === 'contrato'"
    titulo="Ligar contrato"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="560"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEntrada
      v-model="buscaContrato"
      rotulo="Buscar contrato aguardando assinatura"
      placeholder="Nome do associado ou número do contrato"
    />
    <CampoEscolhaFiltro
      v-model="contratoId"
      rotulo="Contrato"
      formulario
      :opcoes="
        contratos.length
          ? contratos
          : [{ valor: '', rotulo: 'Nenhum contrato aguardando assinatura' }]
      "
    />
    <RouterLink :to="{ name: 'contrato-novo' }" class="link">
      Gerar o contrato em Contratos (Novo contrato)
    </RouterLink>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      O contrato é gerado em Contratos, pelo modelo disponível em Documentos, para o associado já
      cadastrado. Ligado aqui, a oportunidade vai para Pendente assinatura e é convertida quando
      todos assinarem.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="contrato19"
        :desabilitado="!contratoId"
        @click="emit('contrato', Number(contratoId))"
      >
        Ligar contrato
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V06 -->
  <JanelaFigma
    :aberta="janela === 'perdido'"
    titulo="Marcar como perdido"
    :subtitulo="contexto"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="motivoPerda"
      rotulo="Motivo"
      formulario
      obrigatorio
      :opcoes="motivos"
    />
    <CampoEntrada
      v-model="observacao"
      rotulo="Observação"
      placeholder="Cliente informou proposta de concorrente."
    />
    <AvisoCaixa tom="alerta" suave>
      Conversas e histórico são preservados. Se houver solicitação de assinatura pendente, ela é
      cancelada pelo fluxo de contratos (com motivo). Contrato já assinado não pode ser tratado como
      desistência.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="perigo"
        :desabilitado="!motivoPerda"
        @click="emit('perdido', Number(motivoPerda), observacao.trim())"
      >
        Confirmar perda
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V07 -->
  <JanelaFigma
    :aberta="janela === 'nao-encaixa'"
    titulo="Registrar “Não se encaixa”"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="criterio"
      rotulo="Critério não atendido"
      formulario
      obrigatorio
      :opcoes="criterios"
    />
    <CampoEntrada
      v-model="evidencia"
      rotulo="Evidência"
      obrigatorio
      placeholder="Consumo médio de 120 kWh/mês nas últimas faturas."
      :erro="
        tentou && evidencia.trim().length < 5
          ? 'Descreva a evidência (ao menos 5 caracteres).'
          : null
      "
    />
    <AvisoCaixa tom="info" suave :icone="informacao18">
      O contato e o histórico são preservados. Informação ausente não deve ser registrada como
      reprovação.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="confirmarNaoEncaixa">Confirmar</BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V08 -->
  <JanelaFigma
    :aberta="janela === 'tarefa'"
    titulo="Nova tarefa"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEntrada
      v-model="titulo"
      rotulo="Título"
      obrigatorio
      placeholder="Confirmar data preferencial de vencimento"
      :erro="tentou && !titulo.trim() ? 'Informe o título da tarefa.' : null"
    />
    <div class="dupla">
      <CampoEscolhaFiltro
        v-model="responsavel"
        rotulo="Responsável"
        formulario
        :opcoes="responsaveis.length ? responsaveis : [{ valor: '', rotulo: 'Quem cria' }]"
      />
      <CampoEntrada
        v-model="prazo"
        rotulo="Prazo"
        tipo="date"
        obrigatorio
        :erro="tentou && !prazo ? 'Informe o prazo.' : null"
      />
    </div>
    <CampoEntrada v-model="descricao" rotulo="Descrição" />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="salvarTarefa">Salvar tarefa</BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V10 -->
  <JanelaFigma
    :aberta="janela === 'bloqueio'"
    :titulo="`Não é possível mover para ${destino ? rotuloEtapa(destino) : ''}`"
    :largura="480"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <template v-if="destino === 'ASSOCIADO' && o">
      <p class="texto">
        {{ o.nome }} ainda não tem contrato assinado. A conversão em associado acontece
        automaticamente quando todas as assinaturas exigidas são concluídas — não por arraste.
      </p>
      <ul class="checklist">
        <li :class="{ pendente: !o.contrato }">
          <img :src="o.contrato ? check20 : relogio20" alt="" width="20.4" height="20.4" />
          <span>Contrato ligado</span>
          <strong>{{ o.contrato ? 'Concluído' : 'Pendente' }}</strong>
        </li>
        <li class="pendente">
          <img :src="relogio20" alt="" width="20.4" height="20.4" />
          <span>Assinaturas concluídas</span>
          <strong>Pendente</strong>
        </li>
      </ul>
    </template>
    <p v-else class="texto">{{ motivo }}</p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Fechar</BotaoAcao>
      <BotaoAcao
        v-if="destino === 'ASSOCIADO' && o && !o.contrato && o.etapa === 'NEGOCIACAO'"
        variante="primario"
        :icone="contrato19"
        @click="emit('gerarContrato')"
      >
        Ligar contrato
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.dupla {
  display: flex;
  gap: 14px;
}

.dupla > * {
  flex: 1 0 0;
  min-width: 0;
}

.nota,
.texto {
  margin: 0;
  font-size: 13px;
  line-height: normal;
}

.nota {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.texto {
  font-size: 14px;
}

.checklist {
  margin: 0;
  padding: 0;
  list-style: none;
}

.checklist li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  font-size: 14px;
}

.checklist img {
  display: block;
  flex-shrink: 0;
}

.checklist span {
  flex: 1 0 0;
}

.checklist strong {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
}

.checklist .pendente span,
.checklist .pendente strong {
  color: var(--cor-texto-2);
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.espaco {
  flex: 1 0 0;
}
</style>
