<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import AvatarIniciais from '@/shared/components/AvatarIniciais.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CaixaConfirmacao from '@/shared/components/CaixaConfirmacao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import fechar14 from '@/shared/assets/figma/fechar-14-branco.svg'
import setaDireita30 from '@/shared/assets/figma/seta-direita-30-texto.svg'
import setaEsquerda30 from '@/shared/assets/figma/seta-esquerda-30-texto.svg'

import { normalizar } from '../simulacao.mock'
import { EQUIPE_CADASTRO } from './cadastro-demo.mock'

/**
 * "Selecionar Responsáveis" e "Compartilhar com" do formulário de associado (859:79792 e
 * 859:79965, lidos pelo MCP figma): janela de 600 px com a busca por usuário, a fila dos
 * selecionados (avatares de 50 px com o "x" de 20 px, nomes de 12 px, setas de 30 px que rolam a
 * fila) e a lista da equipe com avatar de 40 px, nome de 15 px, papel de 12 px e a caixa de 26 px.
 * A equipe é a da demonstração (cadastro-demo.mock.ts); a escolha só vale ao salvar.
 */
const props = defineProps<{
  aberta: boolean
  titulo: string
  botao: string
  selecionados: string[]
}>()
const emit = defineEmits<{ fechar: []; salvar: [nomes: string[]] }>()

const busca = ref('')
const escolha = ref<string[]>([])
const fila = ref<HTMLElement | null>(null)

watch(
  () => props.aberta,
  (aberta) => {
    if (!aberta) return
    busca.value = ''
    escolha.value = [...props.selecionados]
  },
  { immediate: true },
)

const lista = computed(() => {
  const termo = normalizar(busca.value.trim())
  return EQUIPE_CADASTRO.filter((u) => !termo || normalizar(u.nome).includes(termo))
})

function marcar(nome: string, marcado: boolean) {
  escolha.value = marcado
    ? [...escolha.value.filter((n) => n !== nome), nome]
    : escolha.value.filter((n) => n !== nome)
}

function rolar(passo: number) {
  fila.value?.scrollBy({ left: passo * 144, behavior: 'smooth' })
}
</script>

<template>
  <JanelaFigma :aberta :titulo :largura="600" :espaco="12" @fechar="emit('fechar')">
    <CampoEntrada v-model="busca" rotulo="Pesquisar usuário" placeholder="Nome ou telefone" />
    <hr />
    <p class="titulo-selecionados">Usuários Selecionados ({{ escolha.length }})</p>
    <div class="selecionados">
      <button type="button" class="seta" aria-label="Rolar para a esquerda" @click="rolar(-1)">
        <img :src="setaEsquerda30" alt="" />
      </button>
      <ul ref="fila" class="fila">
        <li v-for="nome in escolha" :key="nome">
          <span class="avatar">
            <AvatarIniciais :nome :tamanho="50" />
            <button
              type="button"
              class="remover"
              :aria-label="`Remover ${nome}`"
              @click="marcar(nome, false)"
            >
              <img :src="fechar14" alt="" />
            </button>
          </span>
          <span class="nome">{{ nome }}</span>
        </li>
      </ul>
      <button type="button" class="seta" aria-label="Rolar para a direita" @click="rolar(1)">
        <img :src="setaDireita30" alt="" />
      </button>
    </div>
    <hr />
    <ul class="lista">
      <li v-for="u in lista" :key="u.nome">
        <AvatarIniciais :nome="u.nome" :tamanho="40" />
        <span class="textos">
          <span class="nome-usuario">{{ u.nome }}</span>
          <span class="papel">{{ u.papel }}</span>
        </span>
        <CaixaConfirmacao
          :model-value="escolha.includes(u.nome)"
          :rotulo="`Selecionar ${u.nome}`"
          rotulo-oculto
          @update:model-value="marcar(u.nome, $event)"
        />
      </li>
      <li v-if="!lista.length" class="vazio">Nenhum usuário encontrado.</li>
    </ul>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="check19" @click="emit('salvar', escolha)">
        {{ botao }}
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
hr {
  align-self: stretch;
  height: 1px;
  margin: 0;
  border: none;
  background: var(--cor-borda);
}

.titulo-selecionados {
  margin: 0;
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
  line-height: normal;
}

.selecionados {
  display: flex;
  gap: 4px;
  align-items: center;
}

.seta {
  display: flex;
  flex-shrink: 0;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.seta img {
  display: block;
}

.fila {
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

.fila li {
  display: flex;
  flex-direction: column;
  align-items: center;
}

.avatar {
  position: relative;
  width: 54px;
  height: 54px;
}

.remover {
  position: absolute;
  top: 34px;
  left: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: var(--cor-destaque-forte);
  cursor: pointer;
}

.remover img {
  display: block;
}

.nome {
  width: 60px;
  overflow: hidden;
  color: var(--cor-texto);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  text-align: center;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lista {
  height: 254px;
  margin: 0;
  padding: 0;
  overflow-y: auto;
  list-style: none;
}

.lista li {
  display: flex;
  gap: 14px;
  align-items: center;
  padding: 8px 12px 8px 10px;
  border-bottom: 1px solid var(--cor-borda);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  min-width: 0;
  line-height: normal;
}

.nome-usuario {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
}

.papel {
  color: var(--cor-texto-3);
  font-size: 12px;
}

.lista .vazio {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.espaco {
  flex: 1 0 0;
}
</style>
