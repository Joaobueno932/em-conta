<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'
import busca19 from '@/shared/assets/figma/busca-19-texto2.svg'
import casaRaio19 from '@/shared/assets/figma/casa-raio-19-texto2.svg'
import link19 from '@/shared/assets/figma/link-19-branco.svg'
import seta19 from '@/shared/assets/figma/seta-direita-19-branco.svg'

import SeloVinculo, { type EstadoVinculo } from './SeloVinculo.vue'
import {
  buscarUcsCandidatas,
  chavesUsinas,
  formatarDataNegocio,
  hojeIso,
  vincularUc,
  type UcCandidata,
  type Usina,
} from './usinas-api'
import { invalidarAposVinculo } from './vinculos-cache'

/**
 * "Vincular unidade consumidora" (OV-U09 a OV-U11, lidos pelo MCP figma): janela de 640 px a 110 px
 * do topo. Busca as UCs já cadastradas enquanto se digita, com o selo de vínculo de cada uma; a UC
 * desta usina fica apagada. Escolher uma sem vínculo e continuar leva à conferência (vínculo atual,
 * novo, registro e associado) e a "Confirmar vínculo", que começa hoje. Escolher uma vinculada a
 * outra usina mostra o conflito: nada é sobrescrito.
 */
const props = defineProps<{ usina: Usina }>()
const aberta = defineModel<boolean>('aberta', { required: true })

const http = useHttpClient()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()

const termo = ref('')
const busca = ref('')
const escolhida = ref<UcCandidata | null>(null)
const etapa = ref<'busca' | 'conferir' | 'conflito'>('busca')
let espera: ReturnType<typeof setTimeout> | undefined

watch(aberta, (valor) => {
  if (!valor) return
  termo.value = ''
  busca.value = ''
  escolhida.value = null
  etapa.value = 'busca'
  vincular.reset()
})

watch(termo, (valor) => {
  clearTimeout(espera)
  espera = setTimeout(() => (busca.value = valor.trim()), 300)
})
onBeforeUnmount(() => clearTimeout(espera))

const candidatas = useQuery({
  queryKey: computed(() => chavesUsinas.candidatas(busca.value)),
  queryFn: () => buscarUcsCandidatas(http, busca.value),
  enabled: computed(() => aberta.value && busca.value.length >= 2),
})

function estadoDe(c: UcCandidata): EstadoVinculo {
  if (!c.vinculoVigente) return 'sem'
  return c.vinculoVigente.usina.id === props.usina.id ? 'esta' : 'outra'
}

const detalhe = (c: UcCandidata) =>
  [
    c.uc.concessionariaNome,
    c.uc.denominacao,
    estadoDe(c) === 'outra' ? c.vinculoVigente?.usina.nome : undefined,
  ]
    .filter(Boolean)
    .join(' · ')

function escolher(c: UcCandidata) {
  const estado = estadoDe(c)
  if (estado === 'esta') return
  escolhida.value = c
  if (estado === 'outra') etapa.value = 'conflito'
}

const usinaRotulo = computed(() => `${props.usina.nome} (${props.usina.codigo})`)
const titulo = computed(() =>
  etapa.value === 'conflito'
    ? 'Esta UC já tem vínculo com outra usina'
    : 'Vincular unidade consumidora',
)

const vincular = useMutation({
  mutationFn: (c: UcCandidata) => vincularUc(http, props.usina.id, c.uc.id, hojeIso()),
  onSuccess: async (vinculo) => {
    aberta.value = false
    avisar('UC vinculada', `UC ${vinculo.uc.numero} vinculada a ${props.usina.nome}.`)
    await invalidarAposVinculo(queryClient, props.usina.id, vinculo.uc.associadoId)
  },
})

function voltarABusca() {
  escolhida.value = null
  etapa.value = 'busca'
  vincular.reset()
}
</script>

<template>
  <JanelaFigma :aberta :titulo :largura="640" :espaco="12" :topo="110" @fechar="aberta = false">
    <template v-if="etapa === 'busca'">
      <p class="usina">Usina: {{ usinaRotulo }}</p>
      <label class="busca">
        <span class="visualmente-oculto">Buscar UC</span>
        <img :src="busca19" alt="" />
        <input
          v-model="termo"
          type="search"
          maxlength="100"
          autocomplete="off"
          placeholder="Número da UC, associado ou CPF/CNPJ"
        />
      </label>
      <template v-if="busca.length >= 2">
        <p v-if="candidatas.isPending.value" class="rotulo" role="status">Buscando…</p>
        <AvisoCaixa v-else-if="candidatas.isError.value" tom="erro" suave>
          {{ describeApiError(candidatas.error.value) }}
        </AvisoCaixa>
        <template v-else-if="candidatas.data.value">
          <p class="rotulo">UCs já cadastradas</p>
          <p v-if="!candidatas.data.value.length" class="nenhuma">
            Nenhuma UC encontrada para “{{ busca }}”.
          </p>
          <button
            v-for="c in candidatas.data.value"
            :key="c.uc.id"
            type="button"
            class="resultado"
            :class="{
              escolhida: escolhida?.uc.id === c.uc.id,
              apagada: estadoDe(c) === 'esta',
            }"
            :aria-pressed="escolhida?.uc.id === c.uc.id"
            :disabled="estadoDe(c) === 'esta'"
            @click="escolher(c)"
          >
            <img :src="casaRaio19" alt="" />
            <span class="textos">
              <strong>UC {{ c.uc.numero }} · {{ c.uc.associadoNome }}</strong>
              <span>{{ detalhe(c) }}</span>
            </span>
            <SeloVinculo :estado="estadoDe(c)" />
          </button>
        </template>
      </template>
      <p class="cadastrar">
        UC não encontrada?
        <RouterLink :to="{ name: 'associados' }">Cadastrar no associado</RouterLink>
      </p>
    </template>

    <template v-else-if="escolhida">
      <div class="resultado" :class="etapa === 'conferir' ? 'escolhida' : 'fixa'">
        <img :src="casaRaio19" alt="" />
        <span class="textos">
          <strong>UC {{ escolhida.uc.numero }} · {{ escolhida.uc.associadoNome }}</strong>
          <span>{{ detalhe(escolhida) }}</span>
        </span>
        <SeloVinculo :estado="estadoDe(escolhida)" />
      </div>
      <dl v-if="etapa === 'conferir'" class="conferencia">
        <div>
          <dt>Vínculo atual</dt>
          <dd>Nenhuma usina</dd>
        </div>
        <div>
          <dt>Novo vínculo</dt>
          <dd>{{ usinaRotulo }}</dd>
        </div>
        <div>
          <dt>Registro</dt>
          <dd>{{ sessao?.nome }} · {{ formatarDataNegocio(hojeIso()) }}</dd>
        </div>
        <div>
          <dt>Associado</dt>
          <dd>{{ escolhida.uc.associadoNome }}</dd>
        </div>
      </dl>
      <dl v-else class="conferencia">
        <div>
          <dt>Vínculo atual</dt>
          <dd>
            {{ escolhida.vinculoVigente?.usina.nome }} ({{
              escolhida.vinculoVigente?.usina.codigo
            }})
          </dd>
        </div>
        <div>
          <dt>Desde</dt>
          <dd>{{ formatarDataNegocio(escolhida.vinculoVigente?.inicio) }}</dd>
        </div>
        <div v-if="escolhida.vinculoVigente?.criadoPor">
          <dt>Registrado por</dt>
          <dd>{{ escolhida.vinculoVigente.criadoPor.nome }}</dd>
        </div>
        <div>
          <dt>Usina pretendida</dt>
          <dd>{{ usinaRotulo }}</dd>
        </div>
      </dl>
      <AvisoCaixa v-if="vincular.isError.value" tom="erro" suave>
        {{ describeApiError(vincular.error.value) }}
      </AvisoCaixa>
      <AvisoCaixa v-if="etapa === 'conferir'" tom="info" suave>
        Vínculo cadastral: não comprova rateio, disponibilidade, compensação ou ativação, e não
        altera a situação do associado.
      </AvisoCaixa>
      <AvisoCaixa v-else tom="alerta" suave>
        O vínculo existente não será sobrescrito. A regra para transferência ou múltiplos vínculos
        simultâneos ainda não está definida — nenhuma alteração foi feita.
      </AvisoCaixa>
    </template>

    <template #rodape>
      <span class="espaco" />
      <template v-if="etapa === 'busca'">
        <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="seta19"
          :desabilitado="!escolhida"
          @click="etapa = 'conferir'"
        >
          Continuar
        </BotaoAcao>
      </template>
      <template v-else-if="etapa === 'conferir' && escolhida">
        <BotaoAcao @click="voltarABusca">Voltar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="link19"
          :desabilitado="vincular.isPending.value"
          @click="vincular.mutate(escolhida)"
        >
          {{ vincular.isPending.value ? 'Vinculando…' : 'Confirmar vínculo' }}
        </BotaoAcao>
      </template>
      <template v-else-if="escolhida?.vinculoVigente">
        <BotaoAcao
          :para="{
            name: 'usina',
            params: { id: escolhida.vinculoVigente.usina.id },
            query: { aba: 'ucs', uc: String(escolhida.vinculoVigente.vinculoId) },
          }"
        >
          Ver UC
        </BotaoAcao>
        <BotaoAcao variante="primario" @click="voltarABusca">Voltar à busca</BotaoAcao>
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.usina {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
}

.busca {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

.busca:focus-within {
  padding: 10.5px 13.5px;
  border: 1.5px solid var(--cor-destaque);
}

.busca img {
  display: block;
  flex-shrink: 0;
}

.busca input {
  flex: 1 0 0;
  min-width: 0;
  padding: 0;
  border: none;
  outline: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  line-height: normal;
}

.rotulo,
.nenhuma {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.nenhuma {
  font-size: 13px;
  font-weight: 400;
}

.resultado {
  display: flex;
  align-items: center;
  gap: 12px;
  box-sizing: border-box;
  width: 100%;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  line-height: normal;
  text-align: left;
}

button.resultado {
  cursor: pointer;
}

.resultado.escolhida {
  padding: 11.5px 13.5px;
  border: 1.5px solid var(--cor-destaque);
  background: var(--cor-destaque-suave);
}

.resultado.apagada {
  cursor: default;
  opacity: 0.55;
}

.resultado img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.textos strong {
  font-size: 14px;
  font-weight: 600;
}

.textos span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.cadastrar {
  display: flex;
  gap: 6px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.cadastrar a {
  color: var(--cor-destaque);
  font-weight: 600;
}

.conferencia {
  margin: 0;
  padding: 0 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
  font-size: 13px;
  line-height: normal;
}

.conferencia div {
  display: flex;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.conferencia div:last-child {
  border-bottom: none;
}

.conferencia dt {
  flex-shrink: 0;
  width: 160px;
  color: var(--cor-texto-2);
}

.conferencia dd {
  margin: 0;
  color: var(--cor-texto);
  font-weight: 500;
}

.espaco {
  flex: 1 0 0;
}
</style>
