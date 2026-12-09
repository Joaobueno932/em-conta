<script setup lang="ts">
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import ItemMenu from '@/shared/components/ItemMenu.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import { avisar } from '@/shared/components/use-avisos'
import alternar18 from '@/shared/assets/figma/contrato-novo-18-texto.svg'
import arrastar20 from '@/shared/assets/figma/arrastar-20-texto3.svg'
import editar20 from '@/shared/assets/figma/editar-20-texto.svg'
import lixeira18 from '@/shared/assets/figma/lixeira-18-texto.svg'
import mais19 from '@/shared/assets/figma/mais-19-branco.svg'
import pontoAtivo from '@/shared/assets/figma/ponto-9-destaque.svg'
import pontoInativo from '@/shared/assets/figma/ponto-9-erro.svg'
import reticencias20 from '@/shared/assets/figma/reticencias-20-texto.svg'

import { normalizar } from '../simulacao.mock'
import {
  alterarSituacaoCampo,
  chavesCadastro,
  excluirCampo,
  ROTULO_TIPO_CAMPO,
  type CampoPersonalizado,
} from './cadastro-api'

/**
 * "Gerenciar campos personalizados" (875:73520, com o menu 875:81727, lidos pelo MCP figma):
 * janela de 645 px com a busca, "Campos Cadastrados (n)" e cada campo com a alça de arrastar, nome
 * de 15 px, tipo de 12 px, situação (ponto verde Ativo, vermelho Inativo), editar e o menu com
 * Ativar/Desativar e Excluir campo; "Novo Campo" no rodapé. O catálogo é o da API: desativar tira
 * o campo do formulário e guarda os valores; excluir é lógico (os valores ficam no banco).
 */
const props = defineProps<{ aberta: boolean; campos: CampoPersonalizado[] }>()
const emit = defineEmits<{ fechar: []; novo: []; editar: [campo: CampoPersonalizado] }>()

const http = useHttpClient()
const queryClient = useQueryClient()

const busca = ref('')
const buscaAplicada = ref('')
const menuAberto = ref<number | null>(null)
const lista = computed(() => {
  const termo = normalizar(buscaAplicada.value.trim() || busca.value.trim())
  return props.campos.filter((c) => !termo || normalizar(c.nome).includes(termo))
})

const recarregar = () => queryClient.invalidateQueries({ queryKey: chavesCadastro.campos })
const falha = (erro: unknown) =>
  avisar('Não foi possível concluir', describeApiError(erro), undefined, 'erro')

const alternar = useMutation({
  mutationFn: (campo: CampoPersonalizado) => alterarSituacaoCampo(http, campo, !campo.ativo),
  onSuccess: async (campo) => {
    await recarregar()
    avisar(
      'Registrado com sucesso',
      `Campo “${campo.nome}” ${campo.ativo ? 'ativado' : 'desativado'}.`,
    )
  },
  onError: falha,
})
const excluir = useMutation({
  mutationFn: (campo: CampoPersonalizado) => excluirCampo(http, campo),
  onSuccess: async (_, campo) => {
    await recarregar()
    avisar('Registrado com sucesso', `Campo “${campo.nome}” excluído.`)
  },
  onError: falha,
})

function acao(executar: () => void) {
  menuAberto.value = null
  executar()
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Gerenciar Campo Personalizado"
    subtitulo="Visualize e organize os campos personalizados disponíveis no cadastro de associados."
    :largura="645"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <div class="linha-busca">
      <CampoBuscaTabela
        v-model="busca"
        rotulo="Buscar campo personalizado"
        placeholder="Buscar campo..."
        :largura="597"
        @buscar="buscaAplicada = $event"
      />
    </div>
    <p class="titulo-lista">Campos Cadastrados ({{ campos.length }})</p>
    <ul class="campos">
      <li v-for="c in lista" :key="c.id">
        <span class="identificacao">
          <img :src="arrastar20" alt="" />
          <span class="textos">
            <span class="nome">{{ c.nome }}</span>
            <span class="tipo">{{ ROTULO_TIPO_CAMPO[c.tipo] }}</span>
          </span>
        </span>
        <span class="situacao">
          <img :src="c.ativo ? pontoAtivo : pontoInativo" alt="" />
          {{ c.ativo ? 'Ativo' : 'Inativo' }}
        </span>
        <span class="acoes">
          <button type="button" :aria-label="`Editar ${c.nome}`" @click="emit('editar', c)">
            <img :src="editar20" alt="" />
          </button>
          <PainelFlutuante
            :aberto="menuAberto === c.id"
            :rotulo="`Ações de ${c.nome}`"
            tipo="menu"
            :largura="178"
            :espaco="0"
            fixo
            @update:aberto="menuAberto = $event ? c.id : null"
          >
            <template #gatilho>
              <button
                type="button"
                aria-haspopup="menu"
                :aria-expanded="menuAberto === c.id"
                :aria-label="`Ações de ${c.nome}`"
                @click.stop="menuAberto = menuAberto === c.id ? null : c.id"
              >
                <img :src="reticencias20" alt="" />
              </button>
            </template>
            <ItemMenu :icone="alternar18" @click="acao(() => alternar.mutate(c))">
              Ativar/Desativar
            </ItemMenu>
            <ItemMenu :icone="lixeira18" @click="acao(() => excluir.mutate(c))">
              Excluir campo
            </ItemMenu>
          </PainelFlutuante>
        </span>
      </li>
      <li v-if="!lista.length" class="vazio">Nenhum campo encontrado.</li>
    </ul>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao variante="primario" :icone="mais19" @click="emit('novo')">Novo Campo</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
/* A busca tem a base de largura das barras de tabela: numa linha, não cresce na vertical. */
.linha-busca {
  display: flex;
}

.titulo-lista {
  margin: 0;
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
  line-height: normal;
}

.campos {
  margin: 0;
  padding: 0;
  list-style: none;
}

.campos li {
  display: flex;
  gap: 32px;
  align-items: center;
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  line-height: normal;
}

.identificacao {
  display: flex;
  flex: 1 0 0;
  gap: 12px;
  align-items: center;
  min-width: 0;
}

img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex-direction: column;
}

.nome {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
}

.tipo {
  color: var(--cor-texto-3);
  font-size: 12px;
}

.situacao {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--cor-texto);
  font-size: 14px;
}

.acoes {
  display: flex;
  gap: 10px;
  align-items: center;
}

.acoes button {
  display: flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.campos .vazio {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.espaco {
  flex: 1 0 0;
}
</style>
