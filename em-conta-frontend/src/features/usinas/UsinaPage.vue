<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import { ApiError } from '@/shared/api/http-client'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import link19 from '@/shared/assets/figma/link-19-branco.svg'
import seta24 from '@/shared/assets/figma/seta-esquerda-24-texto.svg'
import solar24 from '@/shared/assets/figma/solar-24-branco.svg'

import HistoricoUsina from './HistoricoUsina.vue'
import UsinaUcsAba from './UsinaUcsAba.vue'
import { complementoDa } from './usinas-complemento.mock'
import { chavesUsinas, localizacao, obterUsina } from './usinas-api'
import VisaoGeralUsina from './VisaoGeralUsina.vue'

/**
 * Detalhe da usina (prancha "⚡ Usinas — Detalhe da usina", lida pelo MCP figma): trilha com "›",
 * identificação com o ícone de 52 px, nome de 30 px e a linha de identificador, local e
 * responsável, os botões "Editar informações" e "Vincular unidade consumidora" e as abas Visão
 * geral (UV), Unidades consumidoras (UU) e Informações (UI). A aba fica em `?aba=`.
 */
const props = defineProps<{ id: string }>()
const id = computed(() => Number(props.id))

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const { data: sessao } = useSessao()

const usina = useQuery({
  queryKey: computed(() => chavesUsinas.usina(id.value)),
  queryFn: () => obterUsina(http, id.value),
})

const podeVerVinculos = computed(() => temPermissao(sessao.value, 'vinculos-usina:consultar'))
const podeVincular = computed(() => temPermissao(sessao.value, 'vinculos-usina:criar'))
const podeEditar = computed(() => temPermissao(sessao.value, 'usinas:editar'))
const podeHistorico = computed(() => temPermissao(sessao.value, 'usinas:consultar-historico'))

type Aba = 'visao' | 'ucs' | 'informacoes'
const abas = computed(() => {
  const lista: { id: Aba; rotulo: string }[] = [{ id: 'visao', rotulo: 'Visão geral' }]
  if (podeVerVinculos.value) {
    lista.push({
      id: 'ucs',
      rotulo: `Unidades consumidoras (${usina.data.value?.ucsVinculadas ?? 0})`,
    })
  }
  lista.push({ id: 'informacoes', rotulo: 'Informações' })
  return lista
})
const aba = computed<Aba>(() => abas.value.find((a) => a.id === route.query.aba)?.id ?? 'visao')

function abrir(nova: Aba) {
  void router.replace({ query: { aba: nova === 'visao' ? undefined : nova } })
}

// "Vincular unidade consumidora": abre a aba de UCs já com a janela de vínculo.
function vincular() {
  void router.replace({ query: { aba: 'ucs', vincular: '1' } })
}

const naoEncontrada = computed(
  () => usina.error.value instanceof ApiError && usina.error.value.status === 404,
)
const subtitulo = computed(() => {
  const u = usina.data.value
  if (!u) return ''
  const responsavel = complementoDa(u.id).responsavel || '—'
  return `${u.codigo} · ${localizacao(u.cidade, u.uf)} · Responsável: ${responsavel}`
})
</script>

<template>
  <main class="pagina-conteudo pagina-usina">
    <div class="cabecalho">
      <TrilhaNavegacao
        separador="›"
        :itens="[
          { rotulo: 'Usinas', para: { name: 'usinas' } },
          ...(usina.data.value ? [{ rotulo: usina.data.value.nome }] : []),
        ]"
      />

      <p v-if="usina.isPending.value" role="status">Carregando usina…</p>
      <template v-else-if="usina.isError.value">
        <h1>{{ naoEncontrada ? 'Usina não encontrada' : 'Usina' }}</h1>
        <AlertaMensagem tipo="erro">{{ describeApiError(usina.error.value) }}</AlertaMensagem>
        <BotaoAcao v-if="!naoEncontrada" @click="usina.refetch()">Tentar novamente</BotaoAcao>
      </template>
      <div v-else-if="usina.data.value" class="identificacao">
        <RouterLink :to="{ name: 'usinas' }" class="voltar" aria-label="Voltar para Usinas">
          <img :src="seta24" alt="" />
        </RouterLink>
        <span class="icone" aria-hidden="true"><img :src="solar24" alt="" /></span>
        <div class="identidade">
          <h1>{{ usina.data.value.nome }}</h1>
          <p>{{ subtitulo }}</p>
        </div>
        <BotaoAcao
          v-if="podeEditar"
          :icone="editar19"
          :para="{ query: { aba: 'informacoes', editar: '1' } }"
        >
          Editar informações
        </BotaoAcao>
        <BotaoAcao
          v-if="podeVincular && podeVerVinculos"
          variante="primario"
          :icone="link19"
          @click="vincular"
        >
          Vincular unidade consumidora
        </BotaoAcao>
      </div>
    </div>

    <template v-if="usina.data.value">
      <div class="abas" role="tablist" aria-label="Seções da usina">
        <button
          v-for="item in abas"
          :id="`aba-${item.id}`"
          :key="item.id"
          type="button"
          role="tab"
          class="aba"
          :aria-selected="aba === item.id"
          :aria-controls="`painel-${item.id}`"
          :tabindex="aba === item.id ? 0 : -1"
          @click="abrir(item.id)"
        >
          {{ item.rotulo }}
        </button>
      </div>

      <section :id="`painel-${aba}`" role="tabpanel" :aria-labelledby="`aba-${aba}`">
        <VisaoGeralUsina
          v-if="aba === 'visao'"
          :usina="usina.data.value"
          :pode-ver-vinculos="podeVerVinculos"
          :pode-vincular="podeVincular"
          :pode-historico="podeHistorico"
          @vincular="vincular"
        />

        <div v-else-if="aba === 'ucs'" class="painel conteudo">
          <UsinaUcsAba :usina-id="id" :vincular-ao-abrir="route.query.vincular === '1'" />
        </div>

        <template v-else>
          <div class="painel conteudo">
            <h2 class="painel__titulo">Informações</h2>
            <dl class="ficha">
              <div class="ficha__linha">
                <dt>Nome da usina</dt>
                <dd>{{ usina.data.value.nome }}</dd>
              </div>
              <div class="ficha__linha">
                <dt>Identificador (gerado pelo sistema)</dt>
                <dd>{{ usina.data.value.codigo }}</dd>
              </div>
              <div class="ficha__linha">
                <dt>Fazenda</dt>
                <dd>
                  {{
                    usina.data.value.fazenda
                      ? `${usina.data.value.fazenda.codigo} · ${usina.data.value.fazenda.nome}`
                      : '—'
                  }}
                </dd>
              </div>
              <div class="ficha__linha">
                <dt>CEP</dt>
                <dd>{{ usina.data.value.cep || '—' }}</dd>
              </div>
              <div class="ficha__linha">
                <dt>Endereço</dt>
                <dd>{{ usina.data.value.endereco || '—' }}</dd>
              </div>
              <div class="ficha__linha">
                <dt>Cidade / UF</dt>
                <dd>{{ localizacao(usina.data.value.cidade, usina.data.value.uf) }}</dd>
              </div>
              <div class="ficha__linha">
                <dt>Observações</dt>
                <dd>{{ usina.data.value.observacoes || '—' }}</dd>
              </div>
            </dl>
          </div>
          <div v-if="podeHistorico" class="painel conteudo">
            <HistoricoUsina :usina-id="id" />
          </div>
        </template>
      </section>
    </template>
  </main>
</template>

<style scoped>
/* Content de UV-01: 22 / 32 / 18 px e 16 px entre os blocos. */
.pagina-usina {
  gap: 16px;
  padding-bottom: 18px;
}

.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.identificacao {
  display: flex;
  align-items: center;
  gap: 14px;
}

.voltar,
.voltar img,
.icone img {
  display: block;
}

.icone {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  border-radius: 12px;
  background: var(--cor-destaque);
}

.identidade {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  line-height: normal;
}

h1 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 30px;
  font-weight: 700;
  line-height: normal;
}

.identidade p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.abas {
  display: flex;
  gap: 2px;
  border-bottom: 1px solid var(--cor-borda);
}

.aba {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  padding: 6px 12px 0;
  border: none;
  border-radius: 0;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
  cursor: pointer;
}

.aba::after {
  content: '';
  align-self: stretch;
  height: 3px;
}

.aba[aria-selected='true'] {
  color: var(--cor-destaque);
  font-weight: 600;
}

.aba[aria-selected='true']::after {
  background: var(--cor-destaque);
}

.conteudo {
  padding: 20px;
}

.conteudo + .conteudo {
  margin-top: 18px;
}
</style>
