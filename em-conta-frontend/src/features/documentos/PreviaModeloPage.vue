<script setup lang="ts">
import { useMutation, useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import alerta20 from '@/shared/assets/figma/alerta-20-erro.svg'
import check20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'
import lapis19 from '@/shared/assets/figma/lapis-19-branco.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'
import seta24 from '@/shared/assets/figma/seta-esquerda-24-texto.svg'
import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'

import {
  camposNaoReconhecidos,
  carregarCampos,
  chavesDocumentos,
  disponivel,
  exemploPrevia,
  obterModelo,
  previaPdf,
  rascunho,
  UCS_EXEMPLO,
} from './documentos-api'
import FolhaModelo from './FolhaModelo.vue'

/**
 * Documentos — Prévia (PV-01 a PV-04, pelo PDF): a versão em edição (ou a disponível) só para
 * leitura, com os campos destacados ou o documento preenchido por um cenário de exemplo (1 ou várias
 * UCs, dado ausente) e a verificação à direita. Os valores de exemplo vêm do catálogo de campos da
 * API; "Baixar PDF" gera no backend o mesmo documento em PDF. A prévia não gera contrato nem envia
 * para assinatura.
 */
const route = useRoute()
const http = useHttpClient()
const id = computed(() => Number(route.params.id))
const consulta = useQuery({
  queryKey: computed(() => chavesDocumentos.modelo(id.value)),
  queryFn: () => obterModelo(http, id.value),
})
const campos = useQuery({ queryKey: chavesDocumentos.campos, queryFn: () => carregarCampos(http) })
const modelo = computed(() => consulta.data.value)
const versao = computed(() =>
  modelo.value ? (rascunho(modelo.value) ?? disponivel(modelo.value)) : undefined,
)
const modo = ref<'campos' | 'dados'>('campos')
const CENARIOS = [
  { valor: '1', rotulo: 'PF · 1 UC' },
  { valor: '2', rotulo: 'PF · 2 UCs' },
  { valor: 'ausente', rotulo: 'PF · sem endereço' },
]
const cenario = ref('1')
const dados = computed(() => {
  void campos.data.value
  const exemplo = exemploPrevia()
  return cenario.value === 'ausente'
    ? Object.fromEntries(Object.entries(exemplo).filter(([chave]) => chave !== 'endereco'))
    : exemplo
})
const pdf = useMutation({
  mutationFn: () =>
    previaPdf(http, `${modelo.value!.nome} · v${versao.value!.numero}`, versao.value!.blocos),
  onSuccess: (arquivo) => {
    const url = URL.createObjectURL(arquivo)
    window.open(url, '_blank', 'noopener')
    setTimeout(() => URL.revokeObjectURL(url), 60_000)
  },
})
const ucs = computed(() =>
  UCS_EXEMPLO.slice(0, cenario.value === '2' ? 2 : 1).map((uc) => ({
    ...uc,
    desconto: dados.value.desconto ?? '',
  })),
)
const naoReconhecidos = computed(() => camposNaoReconhecidos(versao.value?.blocos ?? []))
const ausentes = computed(() => {
  const textos = (versao.value?.blocos ?? [])
    .map((b) => (b.tipo === 'ucs' ? '' : b.texto))
    .join(' ')
  return [...textos.matchAll(/\{\{(\w+)\}\}/g)]
    .map((m) => m[1]!)
    .filter(
      (c, i, l) => l.indexOf(c) === i && !(c in dados.value) && !naoReconhecidos.value.includes(c),
    )
})
const verificacoes = computed(() => [
  naoReconhecidos.value.length
    ? {
        tom: 'erro',
        titulo: 'Campo não reconhecido',
        texto: `${naoReconhecidos.value.map((c) => `{{${c}}}`).join(', ')} impede disponibilizar o modelo.`,
      }
    : ausentes.value.length
      ? {
          tom: 'alerta',
          titulo: `${ausentes.value.length} campo sem dado`,
          texto: 'Dado ausente em uma pessoa específica não impede disponibilizar o modelo.',
        }
      : {
          tom: 'ok',
          titulo: 'Todos os campos preenchidos',
          texto: `Cenário ilustrativo com ${ucs.value.length === 1 ? '1 UC' : `${ucs.value.length} UCs`} (${ucs.value.map((u) => u.uc_numero).join(' e ')}).`,
        },
  {
    tom: 'ok',
    titulo: `Bloco de UCs gerou ${ucs.value.length === 1 ? '1 linha' : `${ucs.value.length} linhas`}`,
    texto: 'A tabela cresce conforme as UCs do contrato.',
  },
])
const ICONE = { ok: check20, alerta: relogio20, erro: alerta20 }
</script>

<template>
  <p v-if="consulta.isPending.value" class="nao-encontrado" role="status">Carregando prévia…</p>
  <div v-else-if="!modelo || !versao" class="nao-encontrado">
    Modelo não encontrado.
    <RouterLink :to="{ name: 'documentos' }">Voltar para Documentos</RouterLink>
  </div>
  <div v-else class="previa">
    <header class="cabecalho">
      <RouterLink
        :to="{ name: 'editor-modelo', params: { id: modelo.id } }"
        aria-label="Voltar ao editor"
      >
        <img :src="seta24" alt="" width="24" height="24" />
      </RouterLink>
      <div class="identificacao">
        <h1>Prévia · {{ modelo.nome }}</h1>
        <p>
          v{{ versao.numero }} · {{ versao.situacao === 'RASCUNHO' ? 'rascunho' : 'disponível' }} ·
          somente leitura
        </p>
      </div>
      <span class="espaco" />
      <div class="alternar" role="radiogroup" aria-label="Modo da prévia">
        <button
          type="button"
          role="radio"
          :aria-checked="modo === 'campos'"
          :class="{ ativo: modo === 'campos' }"
          @click="modo = 'campos'"
        >
          Campos destacados
        </button>
        <button
          type="button"
          role="radio"
          :aria-checked="modo === 'dados'"
          :class="{ ativo: modo === 'dados' }"
          @click="modo = 'dados'"
        >
          Documento preenchido
        </button>
      </div>
      <label class="cenario">
        <span class="visualmente-oculto">Cenário</span>
        <select v-model="cenario" aria-label="Cenário">
          <option v-for="c in CENARIOS" :key="c.valor" :value="c.valor">
            Cenário: {{ c.rotulo }}
          </option>
        </select>
      </label>
      <BotaoAcao :desabilitado="pdf.isPending.value" @click="pdf.mutate()">
        {{ pdf.isPending.value ? 'Gerando PDF…' : 'Baixar PDF' }}
      </BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="lapis19"
        :para="{ name: 'editor-modelo', params: { id: modelo.id } }"
      >
        Voltar ao editor
      </BotaoAcao>
    </header>
    <div class="corpo">
      <div class="area">
        <p class="aviso">
          <img :src="informacao17" alt="" width="16.8" height="16.8" />
          Dados de exemplo, fictícios. A prévia não gera contrato, não envia para assinatura e não
          cria cadastro de associado.
        </p>
        <AvisoCaixa v-if="pdf.isError.value" tom="erro" compacto>
          {{ describeApiError(pdf.error.value) }}
        </AvisoCaixa>
        <FolhaModelo
          :titulo="modelo.nome"
          :blocos="versao.blocos"
          :modo="modo"
          :dados="dados"
          :ucs="ucs"
        />
      </div>
      <aside class="verificacao" aria-labelledby="titulo-verificacao">
        <h2 id="titulo-verificacao">Verificação da prévia</h2>
        <div v-for="v in verificacoes" :key="v.titulo" class="item" :class="`item--${v.tom}`">
          <img :src="ICONE[v.tom as 'ok']" alt="" width="20.4" height="20.4" />
          <span>
            <strong>{{ v.titulo }}</strong>
            <span>{{ v.texto }}</span>
          </span>
        </div>
        <p class="nota">
          Dado ausente em uma pessoa específica não impede disponibilizar o modelo; campo não
          reconhecido impede.
        </p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.previa {
  display: flex;
  flex-direction: column;
  height: 100dvh;
  background: var(--cor-fundo);
  color: var(--cor-texto);
  line-height: normal;
}

.nao-encontrado {
  padding: 32px;
}

img {
  display: block;
}

.cabecalho {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
}

.identificacao h1 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.identificacao p {
  margin: 2px 0 0;
  color: var(--cor-texto-2);
  font-size: 11px;
}

.espaco {
  flex: 1 0 0;
}

.alternar {
  display: flex;
  gap: 4px;
}

.alternar button {
  padding: 7px 12px;
  border: none;
  border-radius: 18px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  cursor: pointer;
}

.alternar button.ativo {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.cenario select {
  padding: 8px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
}

.corpo {
  display: flex;
  flex: 1 0 0;
  min-height: 0;
}

.area {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 16px 24px 24px;
  overflow-y: auto;
}

.aviso {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  padding: 9px 14px;
  border-radius: 8px;
  background: var(--cor-info-suave);
  font-size: 12px;
}

.verificacao {
  display: flex;
  flex: 0 0 340px;
  flex-direction: column;
  gap: 8px;
  padding: 16px 20px;
  border-left: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
}

.verificacao h2 {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 600;
}

.item {
  display: flex;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--cor-destaque-suave);
}

.item--alerta {
  background: var(--cor-alerta-suave);
}

.item--erro {
  background: var(--cor-erro-suave);
}

.item > span {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.item strong {
  font-size: 13px;
  font-weight: 600;
}

.item span span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.nota {
  margin: 4px 0 0;
  color: var(--cor-texto-2);
  font-size: 11px;
  font-style: italic;
}
</style>
