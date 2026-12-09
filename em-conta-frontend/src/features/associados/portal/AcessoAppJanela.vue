<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { ApiError } from '@/shared/api/http-client'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoSelecao from '@/shared/components/CampoSelecao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  cancelarConvite,
  convidar,
  listarAcessos,
  papeisDoTipo,
  revogarAcesso,
  ROTULO_PAPEL,
  type Papel,
} from './acesso-app-api'

/**
 * Janela "Acesso ao app" do associado (sem prancha no protótipo: segue os componentes das janelas de Associados).
 * Lista quem acessa o app/portal do cliente, os convites pendentes, e permite convidar, cancelar e revogar.
 */
const props = defineProps<{ aberta: boolean; associadoId: number; tipo: 'PF' | 'PJ' }>()
const emit = defineEmits<{ fechar: [] }>()

const http = useHttpClient()
const cliente = useQueryClient()
const chave = computed(() => ['portal-acessos', props.associadoId])

const acessos = useQuery({
  queryKey: chave,
  queryFn: () => listarAcessos(http, props.associadoId),
  enabled: computed(() => props.aberta),
})

const papeis = computed(() => papeisDoTipo(props.tipo))
const opcoesPapel = computed(() => papeis.value.map((p) => ({ valor: p, rotulo: ROTULO_PAPEL[p] })))
const form = reactive({ nome: '', email: '', cpf: '', papel: 'TITULAR' as Papel })
const erro = ref<string | null>(null)

watch(
  () => [props.aberta, props.tipo] as const,
  () => {
    Object.assign(form, { nome: '', email: '', cpf: '', papel: papeis.value[0] })
    erro.value = null
  },
  { immediate: true },
)

function mensagem(e: unknown) {
  return e instanceof ApiError && e.problem?.detail ? e.problem.detail : 'Tente de novo.'
}

const envio = useMutation({
  mutationFn: () => convidar(http, props.associadoId, { ...form }),
  onSuccess: async (r) => {
    avisar(
      'Convite criado',
      r.emailEnviado
        ? `O link foi enviado para ${r.convite.email}.`
        : 'O e-mail não saiu (SMTP indisponível). Convide de novo mais tarde.',
    )
    Object.assign(form, { nome: '', email: '', cpf: '' })
    erro.value = null
    await cliente.invalidateQueries({ queryKey: chave.value })
  },
  onError: (e) => {
    erro.value = mensagem(e)
  },
})

async function cancelar(conviteId: number) {
  try {
    await cancelarConvite(http, props.associadoId, conviteId)
    await cliente.invalidateQueries({ queryKey: chave.value })
  } catch (e) {
    avisar('Não foi possível cancelar o convite', mensagem(e), undefined, 'erro')
  }
}

async function revogar(contaId: number, nome: string) {
  if (!window.confirm(`Revogar o acesso de ${nome} ao app? As sessões abertas terminam na hora.`))
    return
  try {
    await revogarAcesso(http, props.associadoId, contaId)
    avisar('Acesso revogado', `${nome} não acessa mais este associado pelo app.`)
    await cliente.invalidateQueries({ queryKey: chave.value })
  } catch (e) {
    avisar('Não foi possível revogar', mensagem(e), undefined, 'erro')
  }
}

const podeEnviar = computed(
  () => !!form.nome.trim() && !!form.email.trim() && !!form.cpf.trim() && !envio.isPending.value,
)
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Acesso ao app"
    subtitulo="Pessoas que acompanham este associado pelo app/portal do cliente"
    :largura="640"
    @fechar="emit('fechar')"
  >
    <section aria-labelledby="pessoas-app">
      <h3 id="pessoas-app" class="secao">Pessoas com acesso</h3>
      <p v-if="acessos.isLoading.value" class="vazio">Carregando…</p>
      <p v-else-if="acessos.isError.value" class="vazio">Não foi possível carregar os acessos.</p>
      <p v-else-if="!acessos.data.value?.pessoas.length" class="vazio">
        Ninguém acessa pelo app ainda.
      </p>
      <ul v-else class="lista">
        <li v-for="p in acessos.data.value.pessoas" :key="p.contaId">
          <div>
            <strong>{{ p.nome }}</strong>
            <span class="detalhe"
              >{{ p.email }} · CPF {{ p.cpfMascarado }} · {{ ROTULO_PAPEL[p.papel] }}</span
            >
          </div>
          <BotaoAcao variante="perigo" @click="revogar(p.contaId, p.nome)">Revogar</BotaoAcao>
        </li>
      </ul>
    </section>

    <section v-if="acessos.data.value?.convitesPendentes.length" aria-labelledby="convites-app">
      <h3 id="convites-app" class="secao">Convites pendentes</h3>
      <ul class="lista">
        <li v-for="c in acessos.data.value.convitesPendentes" :key="c.id">
          <div>
            <strong>{{ c.nome }}</strong>
            <span class="detalhe">{{ c.email }} · {{ ROTULO_PAPEL[c.papel] }}</span>
          </div>
          <BotaoAcao variante="texto" @click="cancelar(c.id)">Cancelar convite</BotaoAcao>
        </li>
      </ul>
    </section>

    <form class="convite" aria-labelledby="novo-convite" @submit.prevent="envio.mutate()">
      <h3 id="novo-convite" class="secao">Convidar pessoa</h3>
      <CampoEntrada v-model="form.nome" rotulo="Nome" obrigatorio :maximo="150" />
      <CampoEntrada v-model="form.email" rotulo="E-mail" tipo="email" obrigatorio :maximo="254" />
      <CampoEntrada
        v-model="form.cpf"
        rotulo="CPF"
        obrigatorio
        :maximo="14"
        :ajuda="tipo === 'PF' ? 'O titular usa o CPF do próprio associado.' : undefined"
      />
      <CampoSelecao
        v-model="form.papel"
        rotulo="Papel"
        :opcoes="opcoesPapel"
        :ajuda="tipo === 'PJ' ? 'O representante convida e revoga membros da empresa.' : undefined"
      />
      <p v-if="erro" class="erro" role="alert">{{ erro }}</p>
      <BotaoAcao variante="primario" tipo="submit" :desabilitado="!podeEnviar">
        Enviar convite
      </BotaoAcao>
    </form>
  </JanelaFigma>
</template>

<style scoped>
.secao {
  margin: 0 0 8px;
  font-size: 16px;
  font-weight: 600;
}

.lista {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.lista li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
}

.detalhe {
  display: block;
  color: var(--cor-texto-secundario);
  font-size: 14px;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-secundario);
}

.convite {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.erro {
  margin: 0;
  color: var(--cor-perigo);
}
</style>
