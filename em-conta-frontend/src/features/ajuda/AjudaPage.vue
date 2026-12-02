<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import ajuda26 from '@/shared/assets/figma/ajuda-26-destaque-forte.svg'
import alerta31 from '@/shared/assets/figma/alerta-31-erro.svg'
import busca31 from '@/shared/assets/figma/busca-31-destaque.svg'
import busca22 from '@/shared/assets/figma/busca-22-texto2.svg'
import fone19 from '@/shared/assets/figma/fone-19-texto.svg'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'

import {
  ARTIGOS,
  buscarArtigos,
  carregarAjuda,
  CATEGORIAS,
  PERGUNTAS_FREQUENTES,
} from './ajuda.mock'
import JanelaSuporte from './JanelaSuporte.vue'
import LinhaArtigo from './LinhaArtigo.vue'

/**
 * Central de ajuda (HP-01 início, HP-02 resultados, HP-03 sem resultados, HP-04 categoria e HP-06
 * falha, lidos pelo MCP figma). Busca e categoria ficam na URL (?busca=, ?categoria=). Conteúdo
 * demonstrativo (ajuda.mock.ts); "Falar com o suporte" abre o ST-18.
 */
const route = useRoute()
const router = useRouter()
const carga = useQuery({ queryKey: ['ajuda'], queryFn: carregarAjuda })

const termo = ref(typeof route.query.busca === 'string' ? route.query.busca : '')
const busca = computed(() => (typeof route.query.busca === 'string' ? route.query.busca : ''))
const categoriaId = computed(() =>
  typeof route.query.categoria === 'string' ? route.query.categoria : '',
)
const categoria = computed(() => CATEGORIAS.find((c) => c.id === categoriaId.value))
watch(busca, (b) => (termo.value = b))

const resultados = useQuery({
  queryKey: computed(() => ['ajuda', 'busca', busca.value]),
  queryFn: () => buscarArtigos(busca.value),
  enabled: computed(() => !!busca.value),
})
const faq = computed(() => ARTIGOS.filter((a) => PERGUNTAS_FREQUENTES.includes(a.id)))
const daCategoria = computed(() => ARTIGOS.filter((a) => a.categoria === categoriaId.value))

function buscar() {
  const t = termo.value.trim()
  void router.push({ name: 'ajuda', query: t ? { busca: t } : {} })
}
const suporte = ref(false)
</script>

<template>
  <main class="pagina pagina--area-util ajuda">
    <!-- HP-04: categoria -->
    <template v-if="categoria">
      <nav class="trilha" aria-label="Trilha">
        <RouterLink :to="{ name: 'ajuda' }">Ajuda</RouterLink>
        <span aria-hidden="true">›</span>
        <span aria-current="page">{{ categoria.nome }}</span>
      </nav>
      <h1 class="titulo-categoria">{{ categoria.nome }}</h1>
      <p class="resumo">{{ categoria.resumo }}</p>
      <div class="lista">
        <LinhaArtigo v-for="a in daCategoria" :key="a.id" :artigo="a" />
        <p v-if="!daCategoria.length" class="nota">
          Artigos desta categoria ainda em elaboração (conteúdo demonstrativo).
        </p>
      </div>
    </template>

    <template v-else>
      <section class="heroi" aria-labelledby="titulo-ajuda">
        <h1 id="titulo-ajuda">Como podemos ajudar?</h1>
        <p>Guias rápidos dos módulos disponíveis no Em Conta.</p>
        <form class="busca" role="search" @submit.prevent="buscar">
          <img :src="busca22" alt="" width="22" height="22" />
          <label for="busca-ajuda" class="visualmente-oculto">Buscar na ajuda</label>
          <input
            id="busca-ajuda"
            v-model="termo"
            type="search"
            maxlength="100"
            placeholder="Buscar por assunto, por exemplo “link de renegociação”…"
          />
        </form>
      </section>

      <EstadoSemResultados
        v-if="carga.isError.value"
        :icone="alerta31"
        titulo="Não foi possível carregar a ajuda"
        texto="Verifique a conexão e tente novamente."
        acao="Tentar novamente"
        tom="erro"
        @acao="carga.refetch()"
      />
      <p v-else-if="carga.isPending.value" role="status">Carregando…</p>

      <!-- HP-02/HP-03: busca -->
      <template v-else-if="busca">
        <template v-if="resultados.data.value?.length">
          <p class="contagem">
            {{ resultados.data.value.length }}
            {{ resultados.data.value.length === 1 ? 'resultado' : 'resultados' }} para “{{ busca }}”
          </p>
          <div class="lista">
            <LinhaArtigo v-for="a in resultados.data.value" :key="a.id" :artigo="a" />
          </div>
        </template>
        <EstadoSemResultados
          v-else-if="resultados.isSuccess.value"
          :icone="busca31"
          titulo="Nenhum artigo encontrado"
          :texto="`Não há artigos para “${busca}”. Tente outro termo ou navegue pelas categorias.`"
          acao="Ver categorias"
          @acao="router.push({ name: 'ajuda' })"
        />
      </template>

      <!-- HP-01: início -->
      <template v-else>
        <h2>Categorias</h2>
        <div class="categorias">
          <RouterLink
            v-for="c in CATEGORIAS"
            :key="c.id"
            :to="{ name: 'ajuda', query: { categoria: c.id } }"
            class="categoria"
          >
            <span class="caixa-icone"><img :src="c.icone" alt="" width="20" height="20" /></span>
            <strong>{{ c.nome }}</strong>
            <span class="descricao">{{ c.descricao }}</span>
            <span class="artigos">{{ c.artigos }} artigos</span>
          </RouterLink>
        </div>
        <h2>Perguntas frequentes</h2>
        <div class="lista">
          <LinhaArtigo v-for="a in faq" :key="a.id" :artigo="a" />
        </div>
      </template>

      <div v-if="!carga.isError.value" class="suporte">
        <img :src="ajuda26" alt="" width="26" height="26" />
        <span class="textos">
          <strong>Não encontrou o que precisa?</strong>
          <span>
            Canal oficial de suporte em definição. Nesta demonstração, nenhuma solicitação é
            enviada.
          </span>
        </span>
        <BotaoAcao :icone="fone19" @click="suporte = true">Falar com o suporte</BotaoAcao>
      </div>
    </template>
    <JanelaSuporte v-model:aberta="suporte" />
  </main>
</template>

<style scoped>
/* Content (242:53406): 22/32 px de respiro e 18 px entre blocos. */
.ajuda {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 22px 32px 18px;
}

.heroi {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 16px 0;
}

.heroi h1 {
  margin: 0;
  font-size: 34px;
  font-weight: 700;
}

.heroi p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.busca {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 720px;
  max-width: 100%;
  padding: 0 16px 0 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
}

.busca input {
  flex: 1 0 0;
  padding: 14px 0;
  border: none;
  background: none;
  font-size: 16px;
  outline: none;
}

h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.categorias {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
}

.categoria {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 315px;
  box-sizing: border-box;
  padding: 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  text-decoration: none;
}

.categoria:hover {
  border-color: var(--cor-destaque-borda);
}

.caixa-icone {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
}

.categoria strong {
  font-size: 16px;
  font-weight: 600;
}

.categoria .descricao {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.categoria .artigos {
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 500;
}

.lista {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.contagem {
  margin: 0;
  font-size: 14px;
}

.suporte {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 20px;
  border: 1px solid var(--cor-destaque-borda);
  border-radius: 14px;
  background: var(--cor-destaque-suave);
}

.suporte .textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
}

.suporte strong {
  font-size: 16px;
  font-weight: 600;
}

.suporte .textos span {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.trilha {
  display: flex;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.trilha a {
  color: var(--cor-texto-2);
}

.titulo-categoria {
  margin: 0;
  font-size: 30px;
  font-weight: 700;
}

.resumo {
  margin: -8px 0 0;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}
</style>
