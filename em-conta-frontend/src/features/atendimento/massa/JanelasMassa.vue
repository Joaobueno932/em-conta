<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import check19 from '@/shared/assets/figma/check-19-branco.svg'
import fechar14 from '@/shared/assets/figma/fechar-14-branco.svg'
import mensagem20 from '@/shared/assets/figma/mensagem-20-texto2.svg'
import pessoa20 from '@/shared/assets/figma/pessoa-20-texto2b.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2b.svg'
import setaDireita30 from '@/shared/assets/figma/seta-direita-30-texto.svg'
import setaEsquerda30 from '@/shared/assets/figma/seta-esquerda-30-texto.svg'
import documento20 from '@/shared/assets/figma/documento-20-texto2b.svg'
import usuarios20 from '@/shared/assets/figma/usuarios-20-texto2.svg'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { iniciais } from '../atendimento-api'
import type { Contato, Envio } from './massa.mock'

/**
 * Modais da Mensagem em massa (lidos pelo MCP figma): "Selecionar Destinatários" (832:66393, 600 px:
 * busca, carrossel dos selecionados com o × de 20 px, lista com caixas de 26 px), "Visualizar
 * Destinatários" (839:75168, 600 px, só leitura) e "Histórico de Envios" (838:66800, 675 px: cada
 * envio com mensagem e a grade Destinatários/Envio/Atendentes/Fila).
 */
const props = defineProps<{
  janela: 'selecionar' | 'visualizar' | 'historico' | null
  candidatos: Contato[]
  selecionados: number[]
  envios: Envio[]
  /** Destinatários mostrados em "Visualizar" (do envio atual ou de um envio do histórico). */
  visualizados: Contato[]
}>()
const emit = defineEmits<{
  fechar: []
  salvar: [ids: number[]]
  verEnvio: [envio: Envio]
}>()

const busca = ref('')
const marcados = ref<number[]>([])
const carrossel = ref<HTMLElement | null>(null)
watch(
  () => props.janela,
  (j) => {
    busca.value = ''
    if (j === 'selecionar') marcados.value = [...props.selecionados]
  },
)

const normal = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const filtrar = (lista: Contato[]) =>
  lista.filter(
    (c) =>
      normal(c.nome).includes(normal(busca.value.trim())) ||
      c.telefone.replace(/\D/g, '').includes(busca.value.replace(/\D/g, '') || '#'),
  )
const lista = computed(() => filtrar(props.candidatos))
const listaVisualizados = computed(() => filtrar(props.visualizados))
const escolhidos = computed(() => props.candidatos.filter((c) => marcados.value.includes(c.id)))
const rolar = (passo: number) => carrossel.value?.scrollBy({ left: passo, behavior: 'smooth' })
const quantos = (envio: Envio) => `${envio.destinatarios.length} contatos`
</script>

<template>
  <JanelaFigma
    :aberta="janela === 'selecionar'"
    titulo="Selecionar Destinatários"
    :largura="600"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <label class="campo-busca">
      <span>Pesquisar contato</span>
      <input v-model="busca" type="search" placeholder="Nome ou telefone" />
    </label>
    <hr />
    <p class="titulo-lista">Contatos Selecionados ({{ escolhidos.length }})</p>
    <div class="carrossel">
      <button type="button" class="seta" aria-label="Anteriores" @click="rolar(-240)">
        <img :src="setaEsquerda30" alt="" width="30" height="30" />
      </button>
      <ul ref="carrossel" class="faixa">
        <li v-for="c in escolhidos" :key="c.id">
          <span class="avatar-grande">
            {{ iniciais(c.nome) }}
            <button
              type="button"
              class="remover"
              :aria-label="`Remover ${c.nome}`"
              @click="marcados = marcados.filter((id) => id !== c.id)"
            >
              <img :src="fechar14" alt="" width="14" height="14" />
            </button>
          </span>
          <span class="nome-curto" :title="c.nome">{{ c.nome }}</span>
        </li>
      </ul>
      <button type="button" class="seta" aria-label="Próximos" @click="rolar(240)">
        <img :src="setaDireita30" alt="" width="30" height="30" />
      </button>
    </div>
    <hr />
    <ul class="contatos rolavel">
      <li v-for="c in lista" :key="c.id">
        <label class="contato">
          <span class="avatar" aria-hidden="true">{{ iniciais(c.nome) }}</span>
          <span class="textos">
            <span class="nome">{{ c.nome }}</span>
            <span class="telefone">{{ c.telefone }}</span>
          </span>
          <input v-model="marcados" type="checkbox" :value="c.id" class="caixa" />
        </label>
      </li>
      <li v-if="!lista.length" class="vazio">Nenhum contato encontrado.</li>
    </ul>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="check19"
        :desabilitado="!marcados.length"
        @click="emit('salvar', marcados)"
      >
        Salvar destinatários
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="janela === 'visualizar'"
    titulo="Visualizar Destinatários"
    :largura="600"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <label class="campo-busca">
      <span>Pesquisar destinatários</span>
      <input v-model="busca" type="search" placeholder="Nome ou telefone" />
    </label>
    <hr />
    <p class="titulo-lista">Destinatários ({{ visualizados.length }})</p>
    <hr />
    <ul class="contatos rolavel">
      <li v-for="c in listaVisualizados" :key="c.id" class="contato">
        <span class="avatar" aria-hidden="true">{{ iniciais(c.nome) }}</span>
        <span class="textos">
          <span class="nome">{{ c.nome }}</span>
          <span class="telefone">{{ c.telefone }}</span>
        </span>
      </li>
      <li v-if="!listaVisualizados.length" class="vazio">Nenhum destinatário encontrado.</li>
    </ul>
  </JanelaFigma>

  <JanelaFigma
    :aberta="janela === 'historico'"
    titulo="Histórico de Envios"
    :largura="675"
    :espaco="0"
    @fechar="emit('fechar')"
  >
    <ul class="envios rolavel">
      <li v-for="e in envios" :key="e.id" class="envio">
        <span class="rotulo-icone">
          <img :src="mensagem20" alt="" width="20" height="20" />
          Mensagem
        </span>
        <p class="mensagem">{{ e.mensagem }}</p>
        <dl class="grade">
          <div>
            <dt><img :src="usuarios20" alt="" width="20" height="20" />Destinatários</dt>
            <dd>
              <button type="button" class="link-contatos" @click="emit('verEnvio', e)">
                {{ quantos(e) }}
              </button>
            </dd>
          </div>
          <div>
            <dt><img :src="relogio20" alt="" width="20" height="20" />Envio</dt>
            <dd>{{ e.envio }}</dd>
          </div>
          <div>
            <dt><img :src="pessoa20" alt="" width="20" height="20" />Atendentes</dt>
            <dd>{{ e.atendentes }}</dd>
          </div>
          <div>
            <dt><img :src="documento20" alt="" width="20" height="20" />Fila</dt>
            <dd>{{ e.fila }}</dd>
          </div>
        </dl>
      </li>
    </ul>
  </JanelaFigma>
</template>

<style scoped>
.campo-busca {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 14px;
  font-weight: 500;
}

.campo-busca input {
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  font-size: 15px;
  font-weight: 400;
}

hr {
  width: 100%;
  margin: 0;
  border: none;
  border-top: 1px solid var(--cor-borda);
}

.titulo-lista {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.carrossel {
  display: flex;
  align-items: center;
  gap: 4px;
}

.seta {
  display: inline-flex;
  flex-shrink: 0;
  padding: 0;
  border: none;
  background: none;
}

.faixa {
  display: flex;
  flex: 1 0 0;
  gap: 18px;
  min-width: 0;
  height: 69px;
  margin: 0;
  padding: 0;
  overflow-x: auto;
  list-style: none;
  scrollbar-width: none;
}

.faixa li {
  display: flex;
  flex-direction: column;
  align-items: center;
}

.avatar-grande {
  position: relative;
  display: grid;
  place-items: center;
  width: 50px;
  height: 50px;
  margin-right: 4px;
  border-radius: 25px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 17px;
  font-weight: 500;
}

.remover {
  position: absolute;
  top: 34px;
  left: 34px;
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  padding: 0;
  border: none;
  border-radius: 53px;
  background: var(--cor-destaque-forte);
}

.nome-curto {
  width: 60px;
  overflow: hidden;
  font-size: 12px;
  font-weight: 500;
  text-align: center;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.contatos {
  margin: 0;
  padding: 0;
  list-style: none;
}

.rolavel {
  max-height: 254px;
  overflow-y: auto;
}

.contato {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 8px 12px 8px 10px;
  border-bottom: 1px solid var(--cor-borda);
  cursor: pointer;
}

.avatar {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  border-radius: 20px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 13.6px;
  font-weight: 500;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  min-width: 0;
}

.nome {
  font-size: 15px;
  font-weight: 500;
}

.telefone {
  color: var(--cor-texto-3);
  font-size: 12px;
}

.caixa {
  width: 26px;
  height: 26px;
  margin: 0;
  accent-color: var(--cor-destaque);
}

.vazio {
  padding: 16px 10px;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.envios {
  max-height: 520px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.envio {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 12px;
  border-bottom: 1px solid var(--cor-borda);
}

.rotulo-icone,
.grade dt {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.mensagem {
  margin: 0;
  font-size: 15px;
}

.grade {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 18px;
  margin: 0;
}

.grade div {
  display: flex;
  align-items: center;
  gap: 8px;
}

.grade dt {
  flex: 1 0 0;
}

.grade dd {
  margin: 0;
  font-size: 15px;
  white-space: nowrap;
}

.link-contatos {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font-size: 15px;
  font-weight: 500;
  text-decoration: underline;
}

.espaco {
  flex: 1 0 0;
}
</style>
