<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import alerta13 from '@/shared/assets/figma/alerta-13-alerta.svg'
import alerta14 from '@/shared/assets/figma/alerta-14-erro.svg'
import indicacao13 from '@/shared/assets/figma/indicacao-13-texto.svg'
import mais18 from '@/shared/assets/figma/mais-circulo-19-texto.svg'
import mover18 from '@/shared/assets/figma/mover-19-texto.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import origemLp13 from '@/shared/assets/figma/origem-lp-13-texto2.svg'
import reticencias18 from '@/shared/assets/figma/reticencias-18-texto2.svg'
import tarefa14 from '@/shared/assets/figma/tarefa-14-texto2.svg'
import whatsapp13 from '@/shared/assets/figma/whatsapp-13-texto.svg'
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

import {
  diasDesde,
  ETAPAS,
  motivoBloqueio,
  rotuloEtapa,
  tarefaAberta,
  vencida,
  type Etapa,
  type Oportunidade,
  type Origem,
} from './funil-api'

/**
 * Card do quadro de oportunidades (OP-01, lido pelo MCP figma): nome de 14 px SemiBold com o código,
 * a origem em pílula, o responsável com o avatar de 25 px, o tempo na etapa e, embaixo, a próxima
 * tarefa (vencida em vermelho) e a pendência em âmbar. Arrastável; o menu "⋯" (OV-V09) traz
 * ver detalhes, nova tarefa e "Mover para" com o que cada destino exige.
 */
const props = defineProps<{ oportunidade: Oportunidade }>()
const emit = defineEmits<{ abrir: []; tarefa: []; mover: [destino: Etapa]; contrato: [] }>()
const menuAberto = ref(false)

const o = computed(() => props.oportunidade)
const ORIGEM_ICONE: Record<Origem, string> = {
  WhatsApp: whatsapp13,
  'LP NOVO': origemLp13,
  Indicação: indicacao13,
  GDASH: origemLp13,
}
const iniciais = (n: string) =>
  n
    .split(' ')
    .slice(0, 2)
    .map((p) => p[0])
    .join('')
const tempo = computed(() => {
  const x = o.value
  const dias = diasDesde(x.desde)
  const d = (n: number) => `${n} ${n === 1 ? 'dia' : 'dias'}`
  if (x.etapa === 'OPORTUNIDADE')
    return `Entrada ${x.entrada} · ${d(diasDesde(x.entrada))} na etapa`
  if (x.etapa === 'NEGOCIACAO') return `Em negociação há ${d(dias)}`
  if (x.etapa === 'PENDENTE') return `Pendente há ${d(dias)}`
  if (x.etapa === 'ASSOCIADO')
    return `${x.feminino ? 'Convertida' : 'Convertido'} em ${x.resultado?.data}`
  if (x.etapa === 'PERDIDO') return `Perdido em ${x.resultado?.data}`
  return `Encerrado em ${x.resultado?.data}`
})
const tarefa = computed(() => tarefaAberta(o.value))
// Quem estava "PENDENTE ASSINATURA" no GDASH chega em Pendente sem contrato ligado no sistema.
const gdashSemContrato = computed(
  () => o.value.origem === 'GDASH' && o.value.etapa === 'PENDENTE' && !o.value.contrato,
)
const DESTINOS: Record<Etapa, string> = {
  OPORTUNIDADE: 'Retrocesso de etapa: não permitido',
  NEGOCIACAO: 'Exige responsável → Atribuir e iniciar negociação',
  PENDENTE: 'Exige contrato gerado em Contratos → Ligar contrato',
  ASSOCIADO: 'Exige assinaturas concluídas',
  PERDIDO: 'Exige motivo',
  NAO_ENCAIXA: 'Exige critério, motivo e evidência',
}
const destinos = computed(() =>
  ETAPAS.filter((e) => e.valor !== o.value.etapa).map((e) => ({
    ...e,
    bloqueio: motivoBloqueio(o.value, e.valor),
    dica: DESTINOS[e.valor],
  })),
)
function escolher(acao: () => void) {
  menuAberto.value = false
  acao()
}
function arrastar(e: DragEvent) {
  e.dataTransfer?.setData('text/oportunidade', String(o.value.id))
  if (e.dataTransfer) e.dataTransfer.effectAllowed = 'move'
}
</script>

<template>
  <article
    class="card"
    draggable="true"
    :aria-label="`${o.nome}, ${o.codigo}, ${rotuloEtapa(o.etapa)}`"
    @dragstart="arrastar"
  >
    <div class="cabeca">
      <button type="button" class="nome" @click="emit('abrir')">
        <strong>{{ o.nome }}</strong>
        <span>{{ o.codigo }} · PF</span>
      </button>
      <PainelFlutuante
        v-model:aberto="menuAberto"
        :rotulo="`Ações de ${o.nome}`"
        tipo="menu"
        :largura="300"
        :espaco="0"
        fixo
      >
        <template #gatilho>
          <button
            type="button"
            class="menu"
            aria-haspopup="menu"
            :aria-expanded="menuAberto"
            :aria-label="`Ações de ${o.nome}`"
            @click.stop="menuAberto = !menuAberto"
          >
            <img :src="reticencias18" alt="" width="18" height="18" />
          </button>
        </template>
        <ItemMenu :icone="olho18" @click="escolher(() => emit('abrir'))">Ver detalhes</ItemMenu>
        <ItemMenu :icone="mais18" @click="escolher(() => emit('tarefa'))">Nova tarefa</ItemMenu>
        <p class="titulo-menu"><img :src="mover18" alt="" width="18" height="18" /> Mover para</p>
        <button
          v-for="d in destinos"
          :key="d.valor"
          type="button"
          role="menuitem"
          class="destino"
          :aria-disabled="!!d.bloqueio"
          @click="escolher(() => emit('mover', d.valor))"
        >
          <strong>{{ d.rotulo }}</strong>
          <span>{{ d.bloqueio ?? d.dica }}</span>
        </button>
      </PainelFlutuante>
    </div>
    <span class="origem">
      <img :src="ORIGEM_ICONE[o.origem]" alt="" width="13.2" height="13.2" />
      {{ o.origem }}
    </span>
    <span class="responsavel" :class="{ vazio: !o.responsavel }">
      <span class="avatar" aria-hidden="true">{{
        o.responsavel ? iniciais(o.responsavel) : '?'
      }}</span>
      {{ o.responsavel ?? 'Sem responsável' }}
    </span>
    <span class="tempo">{{ tempo }}</span>
    <span v-if="tarefa" class="tarefa" :class="{ vencida: vencida(tarefa) }">
      <img :src="vencida(tarefa) ? alerta14 : tarefa14" alt="" width="14.4" height="14.4" />
      {{ vencida(tarefa) ? 'Vencida' : 'Próxima:' }}{{ vencida(tarefa) ? ' ·' : '' }}
      {{ tarefa.titulo }} · {{ tarefa.prazo.slice(0, 5) }}
    </span>
    <div v-if="gdashSemContrato" class="gdash">
      <span class="pendencia">
        <img :src="alerta13" alt="" width="13.2" height="13.2" />
        Importado do GDASH, sem contrato no sistema
      </span>
      <button type="button" class="gerar" @click.stop="emit('contrato')">Gerar contrato</button>
    </div>
    <span v-if="o.pendencia" class="pendencia">
      <img :src="alerta13" alt="" width="13.2" height="13.2" />
      {{ o.pendencia }}
    </span>
    <RouterLink
      v-else-if="o.etapa === 'ASSOCIADO' && o.associadoId"
      :to="{ name: 'associado', params: { id: o.associadoId } }"
      class="pendencia resultado"
    >
      <img :src="alerta13" alt="" width="13.2" height="13.2" />
      {{ o.resultado?.texto }}
    </RouterLink>
    <span v-else-if="o.resultado" class="pendencia">
      <img :src="alerta13" alt="" width="13.2" height="13.2" />
      {{ o.resultado.texto }}
    </span>
  </article>
</template>

<style scoped>
/* Card (OP-01): borda, raio de 10 px, sombra 0 2 4 .06, 12/12/10/14 px de respiro e 8 px entre as linhas. */
.card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  padding: 12px 12px 10px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  box-shadow: 0 2px 4px rgb(20 64 31 / 6%);
  line-height: normal;
  cursor: grab;
}

.cabeca {
  display: flex;
  align-items: center;
  gap: 8px;
  align-self: stretch;
}

.nome {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.nome strong {
  font-size: 14px;
  font-weight: 600;
}

.nome span,
.tempo {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.gdash {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  align-self: stretch;
}

.gerar {
  padding: 4px 10px;
  border: 1px solid var(--cor-destaque);
  border-radius: 6px;
  background: var(--cor-superficie);
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
}

.menu {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

img {
  display: block;
  flex-shrink: 0;
}

.origem {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 8px;
  border-radius: 6px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 11px;
  font-weight: 500;
}

.responsavel {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--cor-texto);
  font-size: 12px;
  font-weight: 500;
}

.responsavel.vazio {
  color: var(--cor-texto-2);
  font-style: italic;
  font-weight: 400;
}

.avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 25px;
  height: 25px;
  border-radius: 12.5px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 8.5px;
  font-weight: 500;
}

.vazio .avatar {
  opacity: 0.5;
}

.tarefa {
  display: flex;
  align-items: center;
  gap: 6px;
  align-self: stretch;
  padding: 5px 8px;
  border-radius: 6px;
  background: var(--cor-fundo);
  font-size: 11px;
  font-weight: 500;
}

.tarefa.vencida {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.pendencia {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--cor-alerta);
  font-size: 11px;
  font-weight: 500;
  text-decoration: none;
}

.pendencia.resultado {
  color: var(--cor-destaque);
}

.titulo-menu {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 4px 0 0;
  padding: 9px 16px 4px 12px;
  border-top: 1px solid var(--cor-borda);
  font-size: 14px;
}

.destino {
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 7px 16px 7px 42px;
  border: none;
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.destino:hover,
.destino:focus-visible {
  background: var(--cor-fundo);
}

.destino strong {
  font-size: 13px;
  font-weight: 500;
}

.destino span {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.destino[aria-disabled='true'] strong {
  color: var(--cor-texto-3);
}
</style>
