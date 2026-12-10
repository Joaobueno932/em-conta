<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useHttpClient } from '@/app/injection'
import { opcoesInstituicoes } from '@/features/usinas/usinas-api'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoSelecao from '@/shared/components/CampoSelecao.vue'
import CartaoSecao from '@/shared/components/CartaoSecao.vue'
import ListaDados from '@/shared/components/ListaDados.vue'
import ModalPainel from '@/shared/components/ModalPainel.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  alterarDadosComerciais,
  alterarSituacaoAssociado,
  chaves,
  descontoTexto,
  formatarData,
  ROTULO_NEGATIVACAO,
  ROTULO_SITUACAO_ASSOCIADO,
  type Associado,
  type MarcaNegativacao,
  type SituacaoAssociado,
} from '../associados-api'

/**
 * Dados comerciais do associado (decisões de 10/12/2026): situação no ciclo (aguardando ativação, ativo,
 * inativo, benemérito), desconto próprio (vazio usa o parâmetro geral da cobrança), investidor, marcas de
 * negativação, a marca "Descadastrar" (abre a pendência do rateio) e o que veio do GDASH.
 */
const props = defineProps<{ associado: Associado; podeEditar: boolean }>()

const http = useHttpClient()
const cliente = useQueryClient()
const c = computed(() => props.associado.comercial)

/** Data sem hora (aaaa-mm-dd) → dd/mm/aaaa, sem passar por Date (evita mudar de dia pelo fuso). */
const dia = (d: string) => d.slice(0, 10).split('-').reverse().join('/')

const MARCAS = Object.keys(ROTULO_NEGATIVACAO) as MarcaNegativacao[]
const SITUACOES = (Object.keys(ROTULO_SITUACAO_ASSOCIADO) as SituacaoAssociado[]).map((v) => ({
  valor: v,
  rotulo: ROTULO_SITUACAO_ASSOCIADO[v],
}))

const itens = computed(() => {
  const d = c.value
  const lista = [
    {
      rotulo: 'Situação',
      valor: `${ROTULO_SITUACAO_ASSOCIADO[d.situacao]}${
        d.situacaoDesde ? ` desde ${formatarData(d.situacaoDesde)}` : ''
      }`,
    },
    { rotulo: 'Desconto', valor: descontoTexto(d.descontoPercentual) },
    { rotulo: 'Investidor', valor: d.instituicaoNome ?? '—' },
    {
      rotulo: 'Negativação',
      valor: d.negativacao.length
        ? `${d.negativacao.map((m) => ROTULO_NEGATIVACAO[m]).join(', ')}${
            d.negativadoEm ? ` · desde ${dia(d.negativadoEm)}` : ''
          }`
        : 'Nenhuma',
    },
  ]
  if (d.captadoEm) lista.push({ rotulo: 'Captação', valor: dia(d.captadoEm) })
  if (d.assinadoEm) lista.push({ rotulo: 'Assinatura', valor: dia(d.assinadoEm) })
  if (d.ativadoEm) lista.push({ rotulo: 'Ativação (GDASH)', valor: dia(d.ativadoEm) })
  if (d.representanteNome)
    lista.push({
      rotulo: 'Representante legal',
      valor: [d.representanteNome, d.representanteCpf].filter(Boolean).join(' · '),
    })
  if (d.motivoSaida)
    lista.push({
      rotulo: 'Motivo do cancelamento',
      valor: `${d.motivoSaida}${d.saidaAssinadaEm ? ` · assinado em ${dia(d.saidaAssinadaEm)}` : ''}`,
    })
  if (d.origemDetalhe) lista.push({ rotulo: 'Origem (GDASH)', valor: d.origemDetalhe })
  if (d.gdash) {
    lista.push({
      rotulo: 'Importado do GDASH',
      valor: `Id ${d.gdash.gdashId}${d.gdash.importadoEm ? ` · ${formatarData(d.gdash.importadoEm)}` : ''}`,
    })
    if (d.gdash.situacaoGdash)
      lista.push({ rotulo: 'Status no GDASH', valor: d.gdash.situacaoGdash })
    if (d.gdash.emailConcessionaria)
      lista.push({
        rotulo: 'E-mail na concessionária',
        valor: `${d.gdash.emailConcessionaria} (só referência)`,
      })
    if (d.gdash.valorFaturaLocacao != null)
      lista.push({
        rotulo: 'Valor fatura locação',
        valor: `${Number(d.gdash.valorFaturaLocacao).toLocaleString('pt-BR', {
          style: 'currency',
          currency: 'BRL',
        })} (informativo)`,
      })
  }
  return lista
})

const atualizar = (a: Associado) => cliente.setQueryData(chaves.ficha(a.id), a)

// ------------------------------------------------------------ situação
const situacaoAberta = ref(false)
const novaSituacao = ref<string>('')
function abrirSituacao() {
  novaSituacao.value = c.value.situacao
  situacao.reset()
  situacaoAberta.value = true
}
const situacao = useMutation({
  mutationFn: () =>
    alterarSituacaoAssociado(
      http,
      props.associado.id,
      props.associado.versao,
      novaSituacao.value as SituacaoAssociado,
    ),
  onSuccess: (a) => {
    atualizar(a)
    void cliente.invalidateQueries({ queryKey: chaves.historico(a.id) })
    situacaoAberta.value = false
    avisar('Situação alterada', ROTULO_SITUACAO_ASSOCIADO[a.comercial.situacao], undefined, 'info')
  },
})

// ------------------------------------------------------------ dados comerciais
const edicaoAberta = ref(false)
const rascunho = ref({
  desconto: '',
  instituicao: '',
  marcas: [] as MarcaNegativacao[],
  negativadoEm: '',
  descadastrar: false,
})
const erroDesconto = ref<string | null>(null)
const instituicoes = useQuery({
  queryKey: ['instituicoes', 'opcoes', false],
  queryFn: () => opcoesInstituicoes(http),
  enabled: edicaoAberta,
  retry: false,
})
const opcoesInvestidor = computed(() => {
  const lista = (instituicoes.data.value ?? []).map((i) => ({
    valor: String(i.id),
    rotulo: i.nome,
  }))
  const atual = c.value.instituicaoId
  if (atual && !lista.some((o) => o.valor === String(atual))) {
    lista.unshift({ valor: String(atual), rotulo: c.value.instituicaoNome ?? `#${atual}` })
  }
  return [{ valor: '', rotulo: 'Sem investidor' }, ...lista]
})
function abrirEdicao() {
  const d = c.value
  rascunho.value = {
    desconto:
      d.descontoPercentual == null
        ? ''
        : Number(d.descontoPercentual).toLocaleString('pt-BR', { maximumFractionDigits: 2 }),
    instituicao: d.instituicaoId ? String(d.instituicaoId) : '',
    marcas: [...d.negativacao],
    negativadoEm: d.negativadoEm ?? '',
    descadastrar: d.descadastrar,
  }
  erroDesconto.value = null
  edicao.reset()
  edicaoAberta.value = true
}
function descontoNumero(): number | undefined | null {
  const t = rascunho.value.desconto.trim().replace(',', '.')
  if (!t) return undefined
  const n = Number(t)
  if (!Number.isFinite(n) || n < 0 || n >= 100 || !/^\d{1,2}(\.\d{1,2})?$/.test(t)) return null
  return n
}
const edicao = useMutation({
  mutationFn: (desconto: number | undefined) =>
    alterarDadosComerciais(http, props.associado.id, {
      versao: props.associado.versao,
      descontoPercentual: desconto,
      instituicaoId: rascunho.value.instituicao ? Number(rascunho.value.instituicao) : undefined,
      negativacao: rascunho.value.marcas,
      negativadoEm: rascunho.value.marcas.length
        ? rascunho.value.negativadoEm || undefined
        : undefined,
      descadastrar: rascunho.value.descadastrar,
    }),
  onSuccess: (a) => {
    atualizar(a)
    void cliente.invalidateQueries({ queryKey: chaves.historico(a.id) })
    void cliente.invalidateQueries({ queryKey: chaves.listas })
    edicaoAberta.value = false
    avisar('Dados comerciais salvos', 'As mudanças entraram no histórico.', undefined, 'info')
  },
})
function salvar() {
  const d = descontoNumero()
  if (d === null) {
    erroDesconto.value = 'Informe de 0 a 99,99, com até duas casas.'
    return
  }
  erroDesconto.value = null
  edicao.mutate(d)
}
</script>

<template>
  <CartaoSecao titulo="Dados comerciais" :espaco="12">
    <div class="marcas">
      <SeloEstado
        :rotulo="ROTULO_SITUACAO_ASSOCIADO[c.situacao]"
        :tom="c.situacao === 'ATIVO' ? 'destaque' : c.situacao === 'INATIVO' ? 'neutro' : 'info'"
      />
      <SeloEstado v-if="c.descadastrar" rotulo="Descadastrar" tom="alerta" />
      <SeloEstado v-if="c.negativacao.length" rotulo="Negativado" tom="erro" />
      <SeloEstado v-if="c.gdash" rotulo="Importado do GDASH" tom="neutro" />
    </div>
    <p v-if="c.situacao === 'BENEMERITO'" class="nota">
      Benemérito: não recebe cobrança, não entra no rateio e não gera comissão.
    </p>
    <ListaDados :itens :largura="200" />
    <div v-if="podeEditar" class="acoes">
      <BotaoAcao @click="abrirSituacao">Alterar situação</BotaoAcao>
      <BotaoAcao @click="abrirEdicao">Editar dados comerciais</BotaoAcao>
    </div>
  </CartaoSecao>

  <ModalPainel
    :aberto="situacaoAberta"
    titulo="Alterar situação"
    subtitulo="A ativação acontece sozinha na primeira cobrança; use esta troca para correções."
    :largura="460"
    @fechar="situacaoAberta = false"
  >
    <form id="form-situacao" class="formulario" @submit.prevent="situacao.mutate()">
      <CampoSelecao v-model="novaSituacao" rotulo="Situação" :opcoes="SITUACOES" obrigatorio />
      <p v-if="novaSituacao === 'BENEMERITO'" class="nota">
        Exige associado sem usina vinculada e sem cobranças em aberto.
      </p>
      <p v-if="novaSituacao === 'INATIVO' && c.descadastrar" class="nota">
        A marca "Descadastrar" sai e a pendência do rateio é fechada.
      </p>
      <AlertaMensagem v-if="situacao.isError.value" tipo="erro">{{
        describeApiError(situacao.error.value)
      }}</AlertaMensagem>
    </form>
    <template #rodape>
      <BotaoAcao @click="situacaoAberta = false">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :desabilitado="situacao.isPending.value || novaSituacao === c.situacao"
        @click="situacao.mutate()"
      >
        Salvar
      </BotaoAcao>
    </template>
  </ModalPainel>

  <ModalPainel
    :aberto="edicaoAberta"
    titulo="Dados comerciais"
    subtitulo="Cada mudança entra no histórico do associado."
    :largura="520"
    @fechar="edicaoAberta = false"
  >
    <form class="formulario" @submit.prevent="salvar">
      <CampoEntrada
        v-model="rascunho.desconto"
        rotulo="Desconto (%)"
        placeholder="Ex.: 17,5"
        ajuda="Vazio usa o desconto padrão da cobrança."
        :erro="erroDesconto"
      />
      <CampoSelecao
        v-model="rascunho.instituicao"
        rotulo="Investidor"
        :opcoes="opcoesInvestidor"
        :ajuda="instituicoes.isError.value ? 'Lista de investidores indisponível.' : undefined"
      />
      <fieldset class="grupo-marcas">
        <legend>Negativação</legend>
        <label v-for="m in MARCAS" :key="m">
          <input v-model="rascunho.marcas" type="checkbox" :value="m" />
          {{ ROTULO_NEGATIVACAO[m] }}
        </label>
      </fieldset>
      <CampoEntrada
        v-if="rascunho.marcas.length"
        v-model="rascunho.negativadoEm"
        tipo="date"
        rotulo="Data da negativação"
      />
      <label class="descadastrar">
        <input v-model="rascunho.descadastrar" type="checkbox" />
        Descadastrar (pediu cancelamento e assinou o termo): abre pendência para o rateio
      </label>
      <AlertaMensagem v-if="edicao.isError.value" tipo="erro">{{
        describeApiError(edicao.error.value)
      }}</AlertaMensagem>
    </form>
    <template #rodape>
      <BotaoAcao @click="edicaoAberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :desabilitado="edicao.isPending.value" @click="salvar">
        Salvar
      </BotaoAcao>
    </template>
  </ModalPainel>
</template>

<style scoped>
.marcas {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}
.acoes {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}
.formulario {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.grupo-marcas {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin: 0;
  padding: 0;
  border: 0;
  font-size: 14px;
}
.grupo-marcas legend {
  margin-bottom: 6px;
  font-weight: 500;
}
.grupo-marcas label,
.descadastrar {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 14px;
}
</style>
