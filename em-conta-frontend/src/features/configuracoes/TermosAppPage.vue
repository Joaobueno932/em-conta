<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useHttpClient } from '@/app/injection'
import { ApiError } from '@/shared/api/http-client'
import type { components } from '@/shared/api/contract/schema'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import { avisar } from '@/shared/components/use-avisos'

type Termos = components['schemas']['ClienteTermos']

/**
 * Termos de uso e política de privacidade do app/portal do cliente (M14; sem prancha no protótipo). O texto ainda
 * não existe: o administrador publica, e cada publicação é uma versão nova. Enquanto não houver versão, nenhuma
 * conta de cliente pode ser criada; quando a versão muda, todas as pessoas aceitam de novo no app. Permissão
 * `portal:publicar-termos`.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const chave = ['portal-termos']

const vigente = useQuery({
  queryKey: chave,
  queryFn: async (): Promise<Termos | null> => {
    try {
      return await http.get<Termos>('/v1/portal/termos')
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) return null
      throw e
    }
  },
})

const texto = ref('')
const publicacao = useMutation({
  mutationFn: () =>
    http.request<Termos>('POST', '/v1/portal/termos', { body: { texto: texto.value } }),
  onSuccess: async (t) => {
    avisar('Termos publicados', `Versão ${t.versao}: as pessoas aceitam de novo ao entrar no app.`)
    texto.value = ''
    await queryClient.invalidateQueries({ queryKey: chave })
  },
  onError: (e) => {
    const detalhe = e instanceof ApiError && e.problem?.detail ? e.problem.detail : 'Tente de novo.'
    avisar('Não foi possível publicar', detalhe, undefined, 'erro')
  },
})

function publicar() {
  if (
    window.confirm('Publicar uma nova versão? Todas as pessoas precisarão aceitar de novo no app.')
  ) {
    publicacao.mutate()
  }
}

const podePublicar = computed(() => !!texto.value.trim() && !publicacao.isPending.value)
</script>

<template>
  <section class="termos" aria-labelledby="titulo-termos">
    <h2 id="titulo-termos">Termos do app do cliente</h2>
    <p class="explicacao">
      Termos de uso e política de privacidade aceitos pelas pessoas no primeiro acesso ao app/portal
      do cliente, com versão, data e IP. Cada publicação é uma versão nova e pede o aceite de novo.
    </p>

    <p v-if="vigente.isLoading.value">Carregando…</p>
    <AvisoCaixa v-else-if="vigente.data.value === null" tom="alerta">
      Nenhuma versão publicada: enquanto isso, ninguém consegue criar o acesso ao app.
    </AvisoCaixa>
    <article v-else-if="vigente.data.value" class="vigente">
      <h3>Versão {{ vigente.data.value.versao }} (vigente)</h3>
      <pre>{{ vigente.data.value.texto }}</pre>
    </article>

    <form class="nova" @submit.prevent="publicar">
      <CampoEntrada
        v-model="texto"
        rotulo="Texto da nova versão"
        obrigatorio
        :linhas="12"
        :maximo="200000"
      />
      <BotaoAcao variante="primario" tipo="submit" :desabilitado="!podePublicar">
        Publicar nova versão
      </BotaoAcao>
    </form>
  </section>
</template>

<style scoped>
.termos {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

h2 {
  margin: 0;
  font-size: 20px;
}

.explicacao {
  margin: 0;
  color: var(--cor-texto-secundario);
}

.vigente pre {
  max-height: 280px;
  overflow: auto;
  padding: 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  white-space: pre-wrap;
  font-family: inherit;
}

.nova {
  display: flex;
  flex-direction: column;
  gap: 12px;
  align-items: flex-start;
}
</style>
