<script setup lang="ts">
import { computed, ref, useId } from 'vue'

import calendario18 from '@/shared/assets/figma/calendario-18-texto.svg'
import calendario24 from '@/shared/assets/figma/calendario-24-texto.svg'
import check18 from '@/shared/assets/figma/check-18-texto.svg'
import setaAbaixo24 from '@/shared/assets/figma/seta-abaixo-24-texto.svg'

import BotaoAcao from './BotaoAcao.vue'
import PainelFlutuante from './PainelFlutuante.vue'

/**
 * Botão de período da barra do histórico (HA-01) e o popover "Período" (OV-H02, lidos pelo MCP
 * figma). Botão: borda, raio de 10 px, calendário de 24 px, 14 px Medium e a seta de 24 px.
 * Popover de 320 px: opções de 14 px com o calendário de 18 px (a escolhida em cinza, com check),
 * as datas "De" e "Até", a nota do fuso e "Aplicar período". `hoje` é o dia de referência; as
 * datas vão e voltam em ISO ("2026-10-19").
 */
const props = defineProps<{ de: string; ate: string; hoje: string; nota?: string }>()
const emit = defineEmits<{ aplicar: [periodo: { de: string; ate: string }] }>()

type Opcao = 'hoje' | '7dias' | 'mes' | 'personalizado'

const aberto = ref(false)
const escolhida = ref<Opcao>('mes')
const deTexto = ref('')
const ateTexto = ref('')
const erro = ref('')
const idDe = useId()
const idAte = useId()

const paraTela = (iso: string) => iso.split('-').reverse().join('/')
function paraIso(texto: string): string | null {
  const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(texto.trim())
  if (!m) return null
  const iso = `${m[3]}-${m[2]}-${m[1]}`
  const d = new Date(`${iso}T12:00:00Z`)
  return Number.isNaN(d.getTime()) || d.toISOString().slice(0, 10) !== iso ? null : iso
}
function diasAntes(iso: string, dias: number) {
  const d = new Date(`${iso}T12:00:00Z`)
  d.setUTCDate(d.getUTCDate() - dias)
  return d.toISOString().slice(0, 10)
}

const OPCOES = computed(() => ({
  hoje: { rotulo: 'Hoje', de: props.hoje, ate: props.hoje },
  '7dias': { rotulo: 'Últimos 7 dias', de: diasAntes(props.hoje, 6), ate: props.hoje },
  mes: { rotulo: 'Este mês', de: `${props.hoje.slice(0, 8)}01`, ate: props.hoje },
  personalizado: { rotulo: 'Personalizado', de: '', ate: '' },
}))
const ORDEM: Opcao[] = ['hoje', '7dias', 'mes', 'personalizado']

const rotuloBotao = computed(() => `${paraTela(props.de)} – ${paraTela(props.ate)}`)

function abrir() {
  const achada = ORDEM.find(
    (o) =>
      o !== 'personalizado' && OPCOES.value[o].de === props.de && OPCOES.value[o].ate === props.ate,
  )
  escolhida.value = achada ?? 'personalizado'
  deTexto.value = paraTela(props.de)
  ateTexto.value = paraTela(props.ate)
  erro.value = ''
}

function alternar() {
  if (!aberto.value) abrir()
  aberto.value = !aberto.value
}

function escolher(opcao: Opcao) {
  escolhida.value = opcao
  erro.value = ''
  if (opcao === 'personalizado') return
  deTexto.value = paraTela(OPCOES.value[opcao].de)
  ateTexto.value = paraTela(OPCOES.value[opcao].ate)
}

function aplicar(fechar: () => void) {
  const de = paraIso(deTexto.value)
  const ate = paraIso(ateTexto.value)
  if (!de || !ate) {
    erro.value = 'Informe as datas no formato dd/mm/aaaa.'
    return
  }
  if (de > ate) {
    erro.value = 'A data inicial deve ser anterior à final.'
    return
  }
  emit('aplicar', { de, ate })
  fechar()
}
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    rotulo="Período"
    titulo="Período"
    :largura="320"
    :espaco="6"
  >
    <template #gatilho>
      <button
        type="button"
        class="botao-periodo"
        aria-haspopup="dialog"
        :aria-expanded="aberto"
        :aria-label="`Período: ${rotuloBotao}`"
        @click="alternar"
      >
        <img :src="calendario24" alt="" />
        {{ rotuloBotao }}
        <img :src="setaAbaixo24" alt="" />
      </button>
    </template>
    <template #default="{ fechar }">
      <div class="opcoes" role="radiogroup" aria-label="Período">
        <button
          v-for="o in ORDEM"
          :key="o"
          type="button"
          role="radio"
          class="opcao"
          :class="{ escolhida: escolhida === o }"
          :aria-checked="escolhida === o"
          @click="escolher(o)"
        >
          <img :src="escolhida === o ? check18 : calendario18" alt="" />
          {{ OPCOES[o].rotulo }}
        </button>
      </div>
      <div class="datas">
        <label :for="idDe">
          De
          <input
            :id="idDe"
            v-model="deTexto"
            inputmode="numeric"
            placeholder="dd/mm/aaaa"
            maxlength="10"
            @input="escolhida = 'personalizado'"
          />
        </label>
        <label :for="idAte">
          Até
          <input
            :id="idAte"
            v-model="ateTexto"
            inputmode="numeric"
            placeholder="dd/mm/aaaa"
            maxlength="10"
            @input="escolhida = 'personalizado'"
          />
        </label>
      </div>
      <p v-if="erro" class="erro" role="alert">{{ erro }}</p>
      <p v-if="nota" class="nota">{{ nota }}</p>
      <footer class="rodape">
        <BotaoAcao variante="primario" @click="aplicar(fechar)">Aplicar período</BotaoAcao>
      </footer>
    </template>
  </PainelFlutuante>
</template>

<style scoped>
.botao-periodo {
  display: inline-flex;
  align-items: center;
  gap: 14px;
  padding: 10px 16px 10px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
  cursor: pointer;
}

.botao-periodo img,
.opcao img {
  display: block;
  flex-shrink: 0;
}

.opcoes {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.opcao {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 16px 9px 12px;
  border: none;
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  line-height: normal;
  text-align: left;
  cursor: pointer;
}

.opcao.escolhida,
.opcao:hover {
  background: var(--cor-superficie-2);
}

.datas {
  display: flex;
  gap: 8px;
}

.datas label {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  color: var(--cor-texto-2);
  font-size: 11px;
  font-weight: 500;
  line-height: normal;
}

.datas input {
  box-sizing: border-box;
  width: 100%;
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  font-weight: 400;
  line-height: normal;
}

.datas input:focus-visible {
  border-color: var(--cor-destaque);
  outline: none;
  box-shadow: 0 0 0 3px var(--cor-destaque-suave);
}

.nota,
.erro {
  margin: 0;
  font-size: 11px;
  line-height: normal;
}

.nota {
  color: var(--cor-texto-2);
}

.erro {
  color: var(--cor-erro-icone);
}

.rodape {
  display: flex;
  justify-content: flex-end;
  padding-top: 8px;
}
</style>
