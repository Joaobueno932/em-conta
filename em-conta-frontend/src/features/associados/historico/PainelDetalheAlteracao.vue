<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import cadeado17 from '@/shared/assets/figma/cadeado-17-texto2.svg'
import historico19 from '@/shared/assets/figma/historico-19-texto2.svg'
import link19 from '@/shared/assets/figma/link-19-texto2.svg'
import setaDireita14 from '@/shared/assets/figma/seta-direita-14-texto2.svg'
import upload19 from '@/shared/assets/figma/upload-19-texto2.svg'
import usuario19 from '@/shared/assets/figma/usuario-19-texto2.svg'

import { useHttpClient } from '@/app/injection'

import { dataCurta } from '../simulacao.mock'
import { chavesHistoricoGeral, obterRegistroHistorico } from './historico-api'
import type { ReferenciaHistorico } from './historico-tipos'
import { ACOES_HISTORICO, CATEGORIAS_HISTORICO } from './rotulos'
import SeloOrigem from './SeloOrigem.vue'

/**
 * Painel "Detalhes da alteração" (DT-01 a DT-11, lidos pelo MCP figma): painel lateral de 580 px
 * com os metadados do evento, os campos com antes e depois (ou os dados iniciais de uma criação), o
 * motivo, a referência relacionada e o aviso. Abre com `?detalhe=<id>`, lê GET /historico/{id} e é
 * somente leitura.
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()

const id = computed(() => {
  const valor = Number(route.query.detalhe)
  return Number.isInteger(valor) && valor > 0 ? valor : null
})

const consulta = useQuery({
  queryKey: computed(() => chavesHistoricoGeral.detalhe(id.value ?? 0)),
  queryFn: () => obterRegistroHistorico(http, id.value!),
  enabled: computed(() => id.value !== null),
})

/** "EVT-000123" → 123. */
function idDoEvento(evento: string): number | null {
  const valor = Number(evento.replace(/^EVT-/, ''))
  return Number.isInteger(valor) && valor > 0 ? valor : null
}
const registro = computed(() => (id.value === null ? null : (consulta.data.value ?? null)))

const ICONES_REFERENCIA: Record<ReferenciaHistorico['icone'], string> = {
  ARQUIVO: arquivo19,
  LINK: link19,
  USUARIO: usuario19,
  HISTORICO: historico19,
  UPLOAD: upload19,
}

const metadados = computed(() => {
  const r = registro.value
  if (!r) return []
  return [
    { rotulo: 'Evento', valor: r.evento },
    {
      rotulo: 'Data e hora',
      valor: `${dataCurta(r.em)} ${r.em.slice(11, 16)}`,
    },
    { rotulo: 'Associado', valor: `${r.associado} · ${r.tipo}` },
    {
      rotulo: 'Registro afetado',
      valor: r.detalhe?.registroAfetado ?? CATEGORIAS_HISTORICO[r.categoria].rotulo,
    },
    { rotulo: 'Autor', valor: r.detalhe?.autor ?? r.autor },
  ]
})

function fechar() {
  const query = { ...route.query }
  delete query.detalhe
  void router.push({ query })
}

function verEvento(evento: string) {
  const outro = idDoEvento(evento)
  if (outro) void router.replace({ query: { ...route.query, detalhe: String(outro) } })
}
</script>

<template>
  <JanelaFigma
    :aberta="registro !== null"
    titulo="Detalhes da alteração"
    :subtitulo="registro?.titulo"
    lateral
    @fechar="fechar"
  >
    <template v-if="registro">
      <dl class="metadados">
        <div v-for="m in metadados" :key="m.rotulo" class="linha-meta">
          <dt>{{ m.rotulo }}</dt>
          <dd>{{ m.valor }}</dd>
        </div>
        <div class="linha-meta">
          <dt>Origem</dt>
          <dd><SeloOrigem :origem="registro.origem" /></dd>
        </div>
        <div class="linha-meta">
          <dt>Ação</dt>
          <dd>{{ registro.detalhe?.acao ?? ACOES_HISTORICO[registro.acao].rotulo }}</dd>
        </div>
      </dl>

      <section v-if="registro.detalhe?.campos?.length" class="bloco">
        <h3>Campos alterados</h3>
        <div class="legenda" aria-hidden="true">
          <span class="legenda-campo">Campo</span>
          <span>Antes</span>
          <span>Depois</span>
        </div>
        <div
          v-for="c in registro.detalhe.campos"
          :key="c.campo"
          class="diferenca"
          :class="{ alterado: c.alterado }"
        >
          <div class="campo-alterado">
            <span class="nome-campo">{{ c.campo }}</span>
            <span v-if="c.alterado" class="tag-alterado">Alterado</span>
          </div>
          <span class="antes">
            <span class="visualmente-oculto">Antes: </span>
            {{ c.antes }}
          </span>
          <img :src="setaDireita14" alt="" />
          <span class="depois">
            <span class="visualmente-oculto">Depois: </span>
            {{ c.depois }}
          </span>
        </div>
      </section>

      <section v-if="registro.detalhe?.dadosIniciais?.length" class="bloco">
        <h3>Dados iniciais</h3>
        <dl class="dados-iniciais">
          <div v-for="d in registro.detalhe.dadosIniciais" :key="d.rotulo" class="linha-inicial">
            <dt>{{ d.rotulo }}</dt>
            <dd>{{ d.valor }}</dd>
          </div>
        </dl>
        <p class="nota-criacao">Criação de registro: não há valor anterior.</p>
      </section>

      <section v-if="registro.detalhe?.motivo" class="motivo">
        <h3>Motivo ou justificativa</h3>
        <p>{{ registro.detalhe.motivo }}</p>
      </section>

      <section v-if="registro.detalhe?.referencia" class="bloco">
        <h3>Referência relacionada</h3>
        <div class="referencia">
          <img :src="ICONES_REFERENCIA[registro.detalhe.referencia.icone]" alt="" />
          <p>{{ registro.detalhe.referencia.texto }}</p>
          <template v-if="registro.detalhe.referencia.link">
            <RouterLink
              v-if="registro.detalhe.referencia.link.para"
              class="link-referencia"
              :to="registro.detalhe.referencia.link.para"
            >
              {{ registro.detalhe.referencia.link.rotulo }}
            </RouterLink>
            <button
              v-else-if="registro.detalhe.referencia.link.evento"
              type="button"
              class="link-referencia"
              @click="verEvento(registro.detalhe.referencia.link.evento)"
            >
              {{ registro.detalhe.referencia.link.rotulo }}
            </button>
          </template>
        </div>
      </section>

      <AvisoCaixa v-if="registro.detalhe?.aviso" :tom="registro.detalhe.aviso.tom" suave>
        {{ registro.detalhe.aviso.texto }}
      </AvisoCaixa>
    </template>

    <template #rodape>
      <img :src="cadeado17" alt="" class="cadeado" />
      <span class="somente-leitura">Registro somente leitura</span>
      <span class="espaco" />
      <BotaoAcao variante="primario" @click="fechar">Fechar</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.metadados {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 4px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
}

.linha-meta {
  display: flex;
  align-items: center;
  padding: 8px 0;
  font-size: 13px;
  line-height: normal;
}

.linha-meta:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

.linha-meta dt {
  flex-shrink: 0;
  width: 140px;
  color: var(--cor-texto-2);
  font-weight: 400;
}

.linha-meta dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-weight: 500;
}

h3 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 600;
  line-height: normal;
}

.bloco {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.legenda {
  display: flex;
  gap: 12px;
  padding: 0 12px;
  color: var(--cor-texto-2);
  font-size: 11px;
  font-weight: 500;
  line-height: normal;
}

.legenda span {
  flex: 1 0 0;
  min-width: 0;
}

.legenda .legenda-campo {
  flex: 0 0 152px;
}

.diferenca {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  border-radius: 6px;
  font-size: 13px;
  line-height: normal;
}

.diferenca.alterado {
  background: var(--cor-alteracao-fundo);
}

.diferenca img {
  display: block;
  flex-shrink: 0;
}

.campo-alterado {
  display: flex;
  flex: 0 0 140px;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
}

.nome-campo {
  color: var(--cor-texto);
  font-weight: 500;
}

.tag-alterado {
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 10px;
  font-weight: 600;
}

.antes,
.depois {
  flex: 1 0 0;
  min-width: 0;
  color: var(--cor-texto-2);
}

.alterado .antes {
  color: var(--cor-erro-icone);
  text-decoration: line-through;
}

.alterado .depois {
  color: var(--cor-destaque-forte);
  font-weight: 600;
}

.dados-iniciais {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
}

.linha-inicial {
  display: flex;
  align-items: center;
  padding: 9px 12px;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  font-size: 13px;
  line-height: normal;
}

.linha-inicial dt {
  flex-shrink: 0;
  width: 170px;
  font-weight: 500;
}

.linha-inicial dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
}

.nota-criacao {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-style: italic;
  line-height: normal;
}

.motivo {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.motivo p {
  margin: 0;
  color: var(--cor-texto);
  font-size: 13px;
  line-height: normal;
}

.referencia {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-fundo);
}

.referencia img,
.cadeado {
  display: block;
  flex-shrink: 0;
}

.referencia p {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 13px;
  line-height: normal;
}

.link-referencia {
  flex-shrink: 0;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
  text-decoration: underline;
  white-space: nowrap;
  cursor: pointer;
}

.somente-leitura {
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}
</style>
