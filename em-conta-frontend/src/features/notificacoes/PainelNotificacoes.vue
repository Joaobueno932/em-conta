<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, nextTick, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import engrenagem19 from '@/shared/assets/figma/engrenagem-19-texto2.svg'
import fechar22 from '@/shared/assets/figma/fechar-22-texto2.svg'
import ponto8 from '@/shared/assets/figma/ponto-8-destaque.svg'
import sino29 from '@/shared/assets/figma/sino-29-destaque.svg'

import {
  chavesNotificacoes,
  destino,
  iconeNotificacao,
  lerNotificacao,
  lerTodas,
  listarNotificacoes,
  quando,
  type Notificacao,
} from './notificacoes-api'

/**
 * Painel "Notificações" (243:54350, lido pelo MCP figma): 440 px à direita, cabeçalho com o selo
 * "N não lidas", preferências e fechar; abas Todas/Não lidas e "Marcar todas como lidas"; itens com
 * ícone de 36 px, novas em fundo verde suave com "Nova". Segue a proposta REV-NT (Justificativa
 * 646:62394): marcar todas zera as não lidas, a aba Não lidas mostra o filtro vazio e Todas mantém o
 * histórico já lido. Os itens vêm de GET /notificacoes; abrir marca como lida e leva ao registro.
 */
const aberto = defineModel<boolean>('aberto', { required: true })
const router = useRouter()
const http = useHttpClient()
const queryClient = useQueryClient()

const aba = ref<'todas' | 'nao-lidas'>('todas')
const indisponivel = ref(false)
const painel = ref<HTMLElement | null>(null)

const consulta = useQuery({
  queryKey: computed(() => chavesNotificacoes.lista(aba.value === 'nao-lidas')),
  queryFn: () => listarNotificacoes(http, aba.value === 'nao-lidas'),
  enabled: aberto,
})
const carregando = computed(() => consulta.isPending.value)
const falhou = computed(() => consulta.isError.value)
const lista = computed<Notificacao[]>(() => consulta.data.value?.itens ?? [])
const contagem = computed(() => consulta.data.value?.naoLidas ?? 0)

const atualizar = () => queryClient.invalidateQueries({ queryKey: chavesNotificacoes.todas })
const ler = useMutation({
  mutationFn: (id: number) => lerNotificacao(http, id),
  onSettled: atualizar,
})
const lerTudo = useMutation({ mutationFn: () => lerTodas(http), onSuccess: atualizar })

watch(aberto, async (valor) => {
  if (!valor) return
  indisponivel.value = false
  await nextTick()
  painel.value?.focus()
})

function abrir(n: Notificacao) {
  if (!n.lidaEm) ler.mutate(n.id)
  const para = destino(n)
  if (!para) {
    indisponivel.value = true
    return
  }
  aberto.value = false
  void router.push(para)
}
</script>

<template>
  <div v-if="aberto" class="camada" @click.self="aberto = false" @keydown.esc="aberto = false">
    <aside
      ref="painel"
      class="painel-notificacoes"
      role="dialog"
      aria-modal="true"
      aria-labelledby="titulo-notificacoes"
      tabindex="-1"
    >
      <header class="cabecalho">
        <div class="linha-titulo">
          <h2 id="titulo-notificacoes">Notificações</h2>
          <span v-if="contagem" class="selo">{{ contagem }} não lidas</span>
          <span class="espaco" />
          <RouterLink
            :to="{ name: 'preferencias-notificacoes' }"
            class="icone-acao"
            aria-label="Preferências de notificações"
            title="Preferências de notificações"
            @click="aberto = false"
          >
            <img :src="engrenagem19" alt="" width="19" height="19" />
          </RouterLink>
          <button
            type="button"
            class="icone-acao"
            aria-label="Fechar notificações"
            @click="aberto = false"
          >
            <img :src="fechar22" alt="" width="22" height="22" />
          </button>
        </div>
        <div class="abas" role="tablist" aria-label="Filtrar notificações">
          <button type="button" role="tab" :aria-selected="aba === 'todas'" @click="aba = 'todas'">
            Todas
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="aba === 'nao-lidas'"
            @click="aba = 'nao-lidas'"
          >
            Não lidas <span class="contagem">{{ contagem }}</span>
          </button>
          <span class="espaco" />
          <button
            type="button"
            class="marcar"
            :disabled="!contagem || carregando || falhou || lerTudo.isPending.value"
            @click="lerTudo.mutate()"
          >
            Marcar todas como lidas
          </button>
        </div>
      </header>

      <div class="lista" role="tabpanel" :aria-busy="carregando">
        <p v-if="indisponivel" class="indisponivel" role="status">
          O registro desta notificação não está mais disponível ou seu acesso foi revogado.
        </p>
        <template v-if="carregando">
          <div v-for="n in 4" :key="n" class="esqueleto" aria-hidden="true">
            <span class="bola" />
            <span class="barras"><span /><span /></span>
          </div>
          <span class="visualmente-oculto">Carregando notificações…</span>
        </template>
        <div v-else-if="falhou" class="estado">
          <span class="selo-estado"><img :src="sino29" alt="" width="29" height="29" /></span>
          <strong>Não foi possível carregar</strong>
          <span>Verifique a conexão e tente novamente.</span>
          <button type="button" class="botao-contorno" @click="consulta.refetch()">
            Tentar novamente
          </button>
        </div>
        <div v-else-if="!lista.length" class="estado">
          <span class="selo-estado"><img :src="sino29" alt="" width="29" height="29" /></span>
          <template v-if="aba === 'nao-lidas'">
            <strong>Nenhuma notificação não lida</strong>
            <span>Todas as notificações foram lidas. Consulte o histórico na aba Todas.</span>
          </template>
          <template v-else>
            <strong>Nenhuma notificação</strong>
            <span>Quando houver novidades sobre seus registros, elas aparecem aqui.</span>
            <RouterLink
              :to="{ name: 'preferencias-notificacoes' }"
              class="botao-contorno"
              @click="aberto = false"
            >
              Abrir preferências
            </RouterLink>
          </template>
        </div>
        <ul v-else>
          <li v-for="n in lista" :key="n.id">
            <button type="button" class="item" :class="{ nova: !n.lidaEm }" @click="abrir(n)">
              <span class="caixa-icone">
                <img :src="iconeNotificacao(n)" alt="" width="18" height="18" />
              </span>
              <span class="textos">
                <span class="titulo">{{ n.titulo }}</span>
                <span class="detalhe">{{ n.detalhe }}</span>
                <span class="quando">{{ quando(n.criadaEm) }}</span>
              </span>
              <span v-if="!n.lidaEm" class="indicador">
                <img :src="ponto8" alt="" width="8" height="8" />
                Nova
              </span>
            </button>
          </li>
        </ul>
      </div>
      <footer class="rodape">
        Ler uma notificação não resolve a pendência nem altera o registro.
      </footer>
    </aside>
  </div>
</template>

<style scoped>
.camada {
  position: fixed;
  inset: 0;
  z-index: 40;
}

.painel-notificacoes {
  position: absolute;
  top: 0;
  right: 0;
  display: flex;
  flex-direction: column;
  width: 440px;
  max-width: 100vw;
  height: 100dvh;
  border-left: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
  box-shadow: 0 12px 32px rgb(0 0 0 / 18%);
  outline: none;
}

.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 16px 12px 20px;
  border-bottom: 1px solid var(--cor-borda);
}

.linha-titulo,
.abas {
  display: flex;
  align-items: center;
  gap: 8px;
}

h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
}

.selo {
  padding: 2px 8px;
  border-radius: 10px;
  background: var(--cor-destaque);
  color: var(--cor-texto-sobre-destaque);
  font-size: 11px;
  font-weight: 600;
}

.espaco {
  flex: 1 0 0;
}

.icone-acao {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
}

.abas button[role='tab'] {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px 7px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 18px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 400;
}

.abas button[aria-selected='true'] {
  border-color: transparent;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.contagem {
  padding: 2px 7px;
  border-radius: 10px;
  background: var(--cor-superficie-2);
  font-size: 12px;
  font-weight: 500;
}

.abas button[aria-selected='true'] .contagem {
  background: var(--cor-destaque-borda);
}

button.marcar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 600;
  text-decoration: underline;
}

button.marcar:disabled {
  color: var(--cor-texto-3);
  cursor: default;
}

.lista {
  flex: 0 1 auto;
  overflow-y: auto;
}

ul {
  margin: 0;
  padding: 0;
  list-style: none;
}

.item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  width: 100%;
  padding: 12px 14px 12px 16px;
  border: none;
  border-bottom: 1px solid var(--cor-borda);
  border-radius: 0;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  text-align: left;
}

.item.nova {
  background: var(--cor-destaque-suave);
}

.item:hover {
  filter: brightness(0.98);
}

.caixa-icone {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 18px;
  background: var(--cor-superficie-2);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.titulo {
  font-size: 14px;
  font-weight: 500;
}

.nova .titulo {
  font-weight: 600;
}

.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.quando {
  color: var(--cor-texto-3);
  font-size: 11px;
}

.indicador {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--cor-destaque-forte);
  font-size: 10px;
  font-weight: 600;
}

.indisponivel {
  margin: 0;
  padding: 12px 20px;
  border-bottom: 1px solid var(--cor-borda);
  background: var(--cor-alerta-suave);
  font-size: 13px;
}

.estado {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 9px;
  padding: 72px 20px 12px;
  text-align: center;
}

.selo-estado {
  display: grid;
  place-items: center;
  width: 88px;
  height: 88px;
  border-radius: 45px;
  background: var(--cor-destaque-suave);
}

.estado strong {
  font-size: 21px;
  font-weight: 700;
}

.estado > span:not(.selo-estado) {
  color: var(--cor-texto-2);
  font-size: 12.75px;
}

.botao-contorno {
  margin-top: 6px;
  padding: 10px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
  text-decoration: none;
}

.esqueleto {
  display: flex;
  gap: 12px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--cor-borda);
}

.esqueleto .bola {
  width: 36px;
  height: 36px;
  border-radius: 18px;
  background: var(--cor-superficie-2);
}

.esqueleto .barras {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 8px;
}

.esqueleto .barras span {
  height: 10px;
  border-radius: 5px;
  background: var(--cor-superficie-2);
}

.esqueleto .barras span:last-child {
  width: 60%;
}

.rodape {
  padding: 12px 20px;
  color: var(--cor-texto-3);
  font-size: 11px;
  font-style: italic;
}
</style>
