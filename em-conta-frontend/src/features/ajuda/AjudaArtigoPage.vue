<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import setaEsquerda19 from '@/shared/assets/figma/seta-esquerda-19-texto.svg'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'

import { ARTIGOS, nomeCategoria, obterArtigo, PERGUNTAS_FREQUENTES } from './ajuda.mock'
import LinhaArtigo from './LinhaArtigo.vue'

/**
 * Artigo da ajuda (HP-05, 242:54991, lido pelo MCP figma): trilha, conteúdo com passo a passo,
 * "Importante", atalhos para os módulos e "Voltar à categoria"; à direita, artigos relacionados.
 * Só o artigo do quadro tem texto; os demais mostram que o conteúdo está em elaboração.
 */
const props = defineProps<{ id: string }>()
const artigo = useQuery({
  queryKey: computed(() => ['ajuda', 'artigo', props.id]),
  queryFn: () => obterArtigo(props.id),
})
const relacionados = computed(() =>
  ARTIGOS.filter((a) => PERGUNTAS_FREQUENTES.includes(a.id) && a.id !== props.id).slice(0, 3),
)
</script>

<template>
  <main class="pagina pagina--area-util artigo-ajuda">
    <p v-if="artigo.isPending.value" role="status">Carregando…</p>
    <p v-else-if="!artigo.data.value" class="nota">Artigo não encontrado.</p>
    <template v-else>
      <nav class="trilha" aria-label="Trilha">
        <RouterLink :to="{ name: 'ajuda' }">Ajuda</RouterLink>
        <span aria-hidden="true">›</span>
        <RouterLink :to="{ name: 'ajuda', query: { categoria: artigo.data.value.categoria } }">
          {{ nomeCategoria(artigo.data.value.categoria) }}
        </RouterLink>
        <span aria-hidden="true">›</span>
        <span aria-current="page">{{ artigo.data.value.titulo }}</span>
      </nav>
      <div class="colunas">
        <article class="conteudo">
          <h1>{{ artigo.data.value.titulo }}</h1>
          <p class="meta">
            {{ nomeCategoria(artigo.data.value.categoria) }} · leitura de
            {{ artigo.data.value.minutos }}
            {{ artigo.data.value.minutos === 1 ? 'minuto' : 'minutos' }}
          </p>
          <template v-if="artigo.data.value.introducao">
            <p class="introducao">{{ artigo.data.value.introducao }}</p>
            <h2>Passo a passo</h2>
            <ol class="passos">
              <li v-for="(p, i) in artigo.data.value.passos" :key="i">
                <span class="numero">{{ i + 1 }}</span>
                <span>{{ p }}</span>
              </li>
            </ol>
            <p v-if="artigo.data.value.importante" class="importante">
              <img :src="informacao18" alt="" width="18" height="18" />
              {{ artigo.data.value.importante }}
            </p>
            <div class="links">
              <RouterLink
                v-for="l in artigo.data.value.links"
                :key="l.para"
                :to="{ name: l.para }"
                >{{ l.rotulo }}</RouterLink
              >
            </div>
          </template>
          <p v-else class="introducao">Conteúdo demonstrativo em elaboração.</p>
          <BotaoAcao
            :icone="setaEsquerda19"
            :para="{ name: 'ajuda', query: { categoria: artigo.data.value.categoria } }"
          >
            Voltar à categoria
          </BotaoAcao>
        </article>
        <aside class="relacionados" aria-labelledby="titulo-relacionados">
          <h2 id="titulo-relacionados">Artigos relacionados</h2>
          <LinhaArtigo v-for="a in relacionados" :key="a.id" :artigo="a" />
        </aside>
      </div>
    </template>
  </main>
</template>

<style scoped>
.artigo-ajuda {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 22px 32px 18px;
}

.trilha {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.trilha a {
  color: var(--cor-texto-2);
}

.colunas {
  display: flex;
  align-items: flex-start;
  gap: 24px;
}

.conteudo {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  align-items: flex-start;
  gap: 14px;
  min-width: 0;
  padding: 24px 28px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}

h1 {
  margin: 0;
  font-size: 28px;
  font-weight: 700;
}

.meta {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.introducao {
  margin: 0;
  font-size: 15px;
}

h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 600;
}

.passos {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 14px;
}

.passos li {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.numero {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 24px;
  height: 24px;
  border-radius: 12px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 700;
}

.importante {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  box-sizing: border-box;
  margin: 0;
  padding: 12px 14px;
  border-radius: 8px;
  background: var(--cor-info-suave);
  font-size: 14px;
}

.links {
  display: flex;
  gap: 16px;
}

.links a {
  color: var(--cor-destaque-forte);
  font-size: 14px;
  font-weight: 600;
}

.relacionados {
  display: flex;
  flex: 0 0 380px;
  flex-direction: column;
  gap: 10px;
}

.relacionados h2 {
  font-size: 15px;
}

.nota {
  color: var(--cor-texto-2);
}
</style>
