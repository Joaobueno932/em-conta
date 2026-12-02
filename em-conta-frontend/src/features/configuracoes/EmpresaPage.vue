<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { useSessao } from '@/features/auth/auth-api'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import { obterEmpresa, salvarEmpresa, type Empresa } from './configuracoes.mock'
import LinhaConfiguracao from './LinhaConfiguracao.vue'

/**
 * Empresa (CF-06 e CF-07, lidos pelo MCP figma): dados cadastrais (usados nos modelos de
 * documentos), contatos institucionais e endereço; Editar troca para o formulário. Sem endpoint:
 * dados ilustrativos (configuracoes.mock.ts); a alteração entra na Auditoria.
 */
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const empresa = useQuery({ queryKey: ['configuracoes', 'empresa'], queryFn: obterEmpresa })

const editando = ref(false)
const rascunho = ref<Empresa | null>(null)
function editar() {
  rascunho.value = { ...empresa.data.value! }
  editando.value = true
}
const valido = computed(() => !!rascunho.value?.razaoSocial.trim() && !!rascunho.value?.cnpj.trim())
const salvar = useMutation({
  mutationFn: () => salvarEmpresa(rascunho.value!, sessao.value?.nome ?? 'Você'),
  onSuccess: () => {
    editando.value = false
    void queryClient.invalidateQueries({ queryKey: ['configuracoes'] })
    avisar('Dados da empresa salvos', 'Valem para documentos futuros. Registrado na auditoria.')
  },
})
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Alterações nos dados da empresa valem para documentos futuros. Contratos e documentos já
      emitidos não são alterados.
    </AvisoConfiguracao>
    <p v-if="empresa.isPending.value" role="status">Carregando…</p>
    <template v-else-if="empresa.data.value">
      <CartaoConfiguracao
        titulo="Dados cadastrais"
        subtitulo="Usados também no preenchimento dos modelos de documentos"
      >
        <template v-if="!editando" #acoes>
          <BotaoAcao :icone="editar19" @click="editar">Editar</BotaoAcao>
        </template>
        <form v-if="editando && rascunho" class="formulario" @submit.prevent="salvar.mutate()">
          <CampoEntrada v-model="rascunho.razaoSocial" rotulo="Razão social" obrigatorio />
          <CampoEntrada v-model="rascunho.cnpj" rotulo="CNPJ" obrigatorio />
          <CampoEntrada v-model="rascunho.email" rotulo="E-mail institucional" tipo="email" />
          <CampoEntrada v-model="rascunho.telefone" rotulo="Telefone" tipo="tel" />
          <CampoEntrada v-model="rascunho.endereco" rotulo="Endereço" />
          <CampoEntrada v-model="rascunho.cidadeUf" rotulo="Cidade / UF" />
          <div class="acoes-form">
            <BotaoAcao @click="editando = false">Cancelar</BotaoAcao>
            <BotaoAcao
              variante="primario"
              tipo="submit"
              :desabilitado="!valido || salvar.isPending.value"
            >
              Salvar alterações
            </BotaoAcao>
          </div>
        </form>
        <template v-else>
          <LinhaConfiguracao
            rotulo="Razão social"
            :valor="`${empresa.data.value.razaoSocial} (a confirmar)`"
            nota="Campo de documento: “Razão social da contratada”"
          />
          <LinhaConfiguracao
            rotulo="CNPJ"
            :valor="`${empresa.data.value.cnpj} (a confirmar)`"
            nota="Campo de documento: “CNPJ da contratada”"
          />
          <LinhaConfiguracao rotulo="Nome fantasia" :valor="empresa.data.value.nomeFantasia" />
        </template>
      </CartaoConfiguracao>
      <template v-if="!editando">
        <CartaoConfiguracao titulo="Contatos institucionais">
          <LinhaConfiguracao
            rotulo="E-mail institucional"
            :valor="`${empresa.data.value.email} (ilustrativo)`"
          />
          <LinhaConfiguracao
            rotulo="Telefone"
            :valor="`${empresa.data.value.telefone} (ilustrativo)`"
          />
        </CartaoConfiguracao>
        <CartaoConfiguracao titulo="Endereço">
          <LinhaConfiguracao rotulo="Endereço" :valor="empresa.data.value.endereco" />
          <LinhaConfiguracao rotulo="Cidade / UF" :valor="empresa.data.value.cidadeUf" />
          <LinhaConfiguracao rotulo="CEP" :valor="empresa.data.value.cep" />
        </CartaoConfiguracao>
        <RouterLink :to="{ name: 'documentos' }" class="link-forte">
          Ver modelos de documentos que usam estes dados
        </RouterLink>
      </template>
    </template>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.formulario {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 20px;
}

.acoes-form {
  display: flex;
  grid-column: 1 / -1;
  justify-content: flex-end;
  gap: 10px;
}

.link-forte {
  align-self: flex-start;
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
}
</style>
