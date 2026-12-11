<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  alterarFeriado,
  chavesFeriados,
  excluirFeriado,
  formatarDiaFeriado,
  incluirFeriado,
  listarFeriados,
  ROTULO_ABRANGENCIA,
  type Abrangencia,
  type Feriado,
} from './feriados-api'

/**
 * Feriados do calendário de dias úteis (nacionais, de MS e de Campo Grande). Datas fora da tabela contam como
 * úteis. Incluir, alterar e excluir pedem justificativa e vão para a Auditoria.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const podeEditar = computed(() => temPermissao(sessao.value, 'configuracoes:editar'))

const ano = ref(new Date().getFullYear() + (new Date().getMonth() === 11 ? 1 : 0))
const anos = computed(() => {
  const atual = new Date().getFullYear()
  return [atual - 1, atual, atual + 1, atual + 2]
})
const feriados = useQuery({
  queryKey: computed(() => chavesFeriados.ano(ano.value)),
  queryFn: () => listarFeriados(http, ano.value),
})

type Modo = 'incluir' | 'alterar' | 'excluir'
const modo = ref<Modo | null>(null)
const alvo = ref<Feriado | null>(null)
const data = ref('')
const nome = ref('')
const abrangencia = ref<Abrangencia>('NACIONAL')
const justificativa = ref('')

function abrir(m: Modo, f: Feriado | null = null) {
  modo.value = m
  alvo.value = f
  data.value = f?.data ?? ''
  nome.value = f?.nome ?? ''
  abrangencia.value = f?.abrangencia ?? 'NACIONAL'
  justificativa.value = ''
  salvar.reset()
}
function fechar() {
  modo.value = null
}

const salvar = useMutation({
  mutationFn: async () => {
    const dados = {
      data: data.value,
      nome: nome.value.trim(),
      abrangencia: abrangencia.value,
      justificativa: justificativa.value.trim(),
    }
    if (modo.value === 'incluir') return incluirFeriado(http, dados)
    if (modo.value === 'alterar')
      return alterarFeriado(http, alvo.value!.id, alvo.value!.versao, dados)
    return excluirFeriado(http, alvo.value!.id, alvo.value!.versao, dados.justificativa)
  },
  onSuccess: () => {
    const feito =
      modo.value === 'incluir' ? 'incluído' : modo.value === 'alterar' ? 'alterado' : 'excluído'
    fechar()
    void queryClient.invalidateQueries({ queryKey: chavesFeriados.todas })
    avisar(
      `Feriado ${feito}`,
      'O calendário de dias úteis já considera a mudança. Registrado na auditoria.',
    )
  },
})
const erros = computed(() => camposDoErro(salvar.error.value))
const erroGeral = computed(() => {
  if (!salvar.isError.value) return ''
  const codigo = codigoDoErro(salvar.error.value)
  if (codigo === 'CONFLITO_CONCORRENTE')
    return 'O feriado foi alterado por outra pessoa. Feche e abra de novo para ver o valor atual.'
  if (codigo === 'FERIADO_JA_CADASTRADO') return 'Já existe um feriado nesta data.'
  return Object.keys(erros.value).length ? '' : describeApiError(salvar.error.value)
})
const podeSalvar = computed(
  () =>
    justificativa.value.trim().length >= 10 &&
    (modo.value === 'excluir' || (!!data.value && !!nome.value.trim())) &&
    !salvar.isPending.value,
)
const titulo = computed(() =>
  modo.value === 'incluir'
    ? 'Incluir feriado'
    : modo.value === 'alterar'
      ? 'Alterar feriado'
      : 'Excluir feriado',
)
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Dias úteis são de segunda a sexta, fora os feriados desta tabela. Uma data que não está aqui
      conta como dia útil. Carnaval e Corpus Christi dependem de decreto: inclua quando ele sair.
    </AvisoConfiguracao>
    <CartaoConfiguracao titulo="Feriados" subtitulo="Nacionais, de MS e de Campo Grande">
      <template v-if="podeEditar" #acoes>
        <BotaoAcao variante="primario" @click="abrir('incluir')">Incluir feriado</BotaoAcao>
      </template>
      <div class="filtros">
        <label for="fer-ano">Ano</label>
        <select id="fer-ano" v-model.number="ano">
          <option v-for="a in anos" :key="a" :value="a">{{ a }}</option>
        </select>
      </div>
      <p v-if="feriados.isPending.value" role="status">Carregando…</p>
      <AvisoCaixa v-else-if="feriados.isError.value" tom="erro" suave>
        {{ describeApiError(feriados.error.value) }}
      </AvisoCaixa>
      <table v-else class="tabela-config">
        <thead>
          <tr>
            <th scope="col">Data</th>
            <th scope="col">Feriado</th>
            <th scope="col">Abrangência</th>
            <th v-if="podeEditar" scope="col"><span class="sr-only">Ações</span></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="f in feriados.data.value" :key="f.id">
            <td>{{ formatarDiaFeriado(f.data) }}</td>
            <td>{{ f.nome }}</td>
            <td>{{ f.abrangenciaRotulo }}</td>
            <td v-if="podeEditar" class="acoes">
              <button
                type="button"
                class="link"
                :aria-label="`Alterar ${f.nome}`"
                @click="abrir('alterar', f)"
              >
                Alterar
              </button>
              <button
                type="button"
                class="link"
                :aria-label="`Excluir ${f.nome}`"
                @click="abrir('excluir', f)"
              >
                Excluir
              </button>
            </td>
          </tr>
          <tr v-if="!feriados.data.value?.length">
            <td :colspan="podeEditar ? 4 : 3" class="vazio">
              Nenhum feriado cadastrado em {{ ano }}.
            </td>
          </tr>
        </tbody>
      </table>
    </CartaoConfiguracao>

    <JanelaFigma :aberta="!!modo" :titulo="titulo" :largura="560" :espaco="14" @fechar="fechar">
      <template v-if="modo">
        <AvisoCaixa v-if="erroGeral" tom="erro" suave>{{ erroGeral }}</AvisoCaixa>
        <template v-if="modo === 'excluir'">
          <p>
            {{ alvo!.nome }} ({{ formatarDiaFeriado(alvo!.data) }}) deixa de ser feriado: a data
            volta a contar como dia útil.
          </p>
        </template>
        <template v-else>
          <div class="lado-a-lado">
            <CampoEntrada v-model="data" rotulo="Data" tipo="date" obrigatorio :erro="erros.data" />
            <div class="campo">
              <label for="fer-abrangencia">Abrangência</label>
              <select id="fer-abrangencia" v-model="abrangencia">
                <option v-for="(rotulo, valor) in ROTULO_ABRANGENCIA" :key="valor" :value="valor">
                  {{ rotulo }}
                </option>
              </select>
            </div>
          </div>
          <CampoEntrada v-model="nome" rotulo="Nome" obrigatorio :maximo="80" :erro="erros.nome" />
        </template>
        <CampoEntrada
          v-model="justificativa"
          rotulo="Justificativa"
          obrigatorio
          :maximo="500"
          ajuda="Mínimo de 10 caracteres; fica registrada na auditoria"
          :erro="erros.justificativa"
        />
      </template>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="fechar">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :desabilitado="!podeSalvar" @click="salvar.mutate()">
          {{ salvar.isPending.value ? 'Salvando…' : modo === 'excluir' ? 'Excluir' : 'Salvar' }}
        </BotaoAcao>
      </template>
    </JanelaFigma>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.filtros {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.filtros select,
.campo select {
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  font: inherit;
  font-size: 13px;
}

.campo {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
}

.lado-a-lado {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
}

.tabela-config {
  width: 100%;
  border-collapse: collapse;
}

.tabela-config th,
.tabela-config td {
  padding: 10px 14px;
  border-bottom: 1px solid var(--cor-borda);
  text-align: left;
  font-size: 13px;
}

.tabela-config thead th {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-weight: 600;
}

.acoes {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.link {
  border: 0;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

.vazio {
  color: var(--cor-texto-2);
  text-align: center;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
}

.espaco {
  flex: 1 0 0;
}
</style>
