<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  chavesConfiguracoes,
  editarEmpresa,
  formatarCep,
  formatarCnpj,
  formatarTelefone,
  obterEmpresa,
  type DadosEmpresa,
} from './configuracoes-api'
import LinhaConfiguracao from './LinhaConfiguracao.vue'

/**
 * Empresa (CF-06 e CF-07, lidos pelo MCP figma): dados cadastrais (usados nos modelos de
 * documentos), contatos institucionais e endereço; Editar troca para o formulário. Os dados vêm de
 * GET /empresa e cada campo alterado entra na Auditoria com antes e depois. A empresa nasce vazia:
 * o administrador preenche.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const empresa = useQuery({
  queryKey: chavesConfiguracoes.empresa,
  queryFn: () => obterEmpresa(http),
})
const podeEditar = computed(() => temPermissao(sessao.value, 'configuracoes:editar'))

type Rascunho = Required<{ [K in keyof DadosEmpresa]: string }>
const editando = ref(false)
const rascunho = ref<Rascunho | null>(null)
const justificativa = ref('')
function editar() {
  const e = empresa.data.value!
  rascunho.value = {
    razaoSocial: e.razaoSocial ?? '',
    nomeFantasia: e.nomeFantasia ?? '',
    cnpj: e.cnpj ? formatarCnpj(e.cnpj) : '',
    email: e.email ?? '',
    telefone: e.telefone ? formatarTelefone(e.telefone) : '',
    endereco: e.endereco ?? '',
    cidade: e.cidade ?? '',
    uf: e.uf ?? '',
    cep: e.cep ? formatarCep(e.cep) : '',
  }
  justificativa.value = ''
  salvar.reset()
  editando.value = true
}
const salvar = useMutation({
  mutationFn: () =>
    editarEmpresa(
      http,
      Object.fromEntries(
        Object.entries(rascunho.value!).map(([k, v]) => [k, v.trim() || undefined]),
      ) as DadosEmpresa,
      empresa.data.value!.versao,
      justificativa.value,
    ),
  onSuccess: (atualizada) => {
    queryClient.setQueryData(chavesConfiguracoes.empresa, atualizada)
    editando.value = false
    void queryClient.invalidateQueries({ queryKey: ['configuracoes', 'auditoria'] })
    avisar('Dados da empresa salvos', 'Valem para documentos futuros. Registrado na auditoria.')
  },
})
const erros = computed(() => camposDoErro(salvar.error.value))
const erroGeral = computed(() => {
  if (!salvar.isError.value || Object.keys(erros.value).length) return ''
  return codigoDoErro(salvar.error.value) === 'CONFLITO_CONCORRENTE'
    ? 'Os dados foram alterados por outra pessoa. Cancele e abra de novo para ver a versão atual.'
    : describeApiError(salvar.error.value)
})
const vazia = computed(() => {
  const e = empresa.data.value
  return !!e && !e.razaoSocial && !e.cnpj
})
const naoInformado = (v: string | null | undefined) => v || 'Não informado'
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Alterações nos dados da empresa valem para documentos futuros. Contratos e documentos já
      emitidos não são alterados.
    </AvisoConfiguracao>
    <p v-if="empresa.isPending.value" role="status">Carregando…</p>
    <AvisoCaixa v-else-if="empresa.isError.value" tom="erro" suave>
      {{ describeApiError(empresa.error.value) }}
    </AvisoCaixa>
    <template v-else-if="empresa.data.value">
      <AvisoConfiguracao v-if="vazia && !editando" tom="alerta">
        Os dados da empresa ainda não foram preenchidos.
        {{ podeEditar ? 'Use “Editar” para cadastrá-los.' : 'Peça a um administrador.' }}
      </AvisoConfiguracao>
      <CartaoConfiguracao
        titulo="Dados cadastrais"
        subtitulo="Usados também no preenchimento dos modelos de documentos"
      >
        <template v-if="!editando && podeEditar" #acoes>
          <BotaoAcao :icone="editar19" @click="editar">Editar</BotaoAcao>
        </template>
        <form
          v-if="editando && rascunho"
          class="formulario"
          novalidate
          @submit.prevent="salvar.mutate()"
        >
          <AvisoCaixa v-if="erroGeral" tom="erro" suave class="largo">{{ erroGeral }}</AvisoCaixa>
          <CampoEntrada
            v-model="rascunho.razaoSocial"
            rotulo="Razão social"
            obrigatorio
            :maximo="200"
            :erro="erros.razaoSocial"
          />
          <CampoEntrada
            v-model="rascunho.nomeFantasia"
            rotulo="Nome fantasia"
            :maximo="150"
            :erro="erros.nomeFantasia"
          />
          <CampoEntrada
            v-model="rascunho.cnpj"
            rotulo="CNPJ"
            obrigatorio
            :maximo="18"
            :erro="erros.cnpj"
          />
          <CampoEntrada
            v-model="rascunho.email"
            rotulo="E-mail institucional"
            tipo="email"
            :maximo="320"
            :erro="erros.email"
          />
          <CampoEntrada
            v-model="rascunho.telefone"
            rotulo="Telefone"
            tipo="tel"
            :maximo="20"
            :erro="erros.telefone"
          />
          <CampoEntrada
            v-model="rascunho.endereco"
            rotulo="Endereço"
            :maximo="300"
            :erro="erros.endereco"
          />
          <CampoEntrada
            v-model="rascunho.cidade"
            rotulo="Cidade"
            :maximo="100"
            :erro="erros.cidade"
          />
          <CampoEntrada v-model="rascunho.uf" rotulo="UF" :maximo="2" :erro="erros.uf" />
          <CampoEntrada v-model="rascunho.cep" rotulo="CEP" :maximo="9" :erro="erros.cep" />
          <CampoEntrada
            v-model="justificativa"
            rotulo="Justificativa (opcional)"
            :maximo="500"
            :erro="erros.justificativa"
          />
          <div class="acoes-form">
            <BotaoAcao @click="editando = false">Cancelar</BotaoAcao>
            <BotaoAcao variante="primario" tipo="submit" :desabilitado="salvar.isPending.value">
              {{ salvar.isPending.value ? 'Salvando…' : 'Salvar alterações' }}
            </BotaoAcao>
          </div>
        </form>
        <template v-else>
          <LinhaConfiguracao
            rotulo="Razão social"
            :valor="naoInformado(empresa.data.value.razaoSocial)"
            nota="Campo de documento: “Razão social da contratada”"
          />
          <LinhaConfiguracao
            rotulo="CNPJ"
            :valor="
              empresa.data.value.cnpj ? formatarCnpj(empresa.data.value.cnpj) : 'Não informado'
            "
            nota="Campo de documento: “CNPJ da contratada”"
          />
          <LinhaConfiguracao
            rotulo="Nome fantasia"
            :valor="naoInformado(empresa.data.value.nomeFantasia)"
          />
        </template>
      </CartaoConfiguracao>
      <template v-if="!editando">
        <CartaoConfiguracao titulo="Contatos institucionais">
          <LinhaConfiguracao
            rotulo="E-mail institucional"
            :valor="naoInformado(empresa.data.value.email)"
          />
          <LinhaConfiguracao
            rotulo="Telefone"
            :valor="
              empresa.data.value.telefone
                ? formatarTelefone(empresa.data.value.telefone)
                : 'Não informado'
            "
          />
        </CartaoConfiguracao>
        <CartaoConfiguracao titulo="Endereço">
          <LinhaConfiguracao rotulo="Endereço" :valor="naoInformado(empresa.data.value.endereco)" />
          <LinhaConfiguracao
            rotulo="Cidade / UF"
            :valor="
              [empresa.data.value.cidade, empresa.data.value.uf].filter(Boolean).join(' / ') ||
              'Não informado'
            "
          />
          <LinhaConfiguracao
            rotulo="CEP"
            :valor="empresa.data.value.cep ? formatarCep(empresa.data.value.cep) : 'Não informado'"
          />
        </CartaoConfiguracao>
        <p v-if="empresa.data.value.atualizadoPor" class="atualizado">
          Última alteração por {{ empresa.data.value.atualizadoPor.nome }}.
        </p>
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

.largo,
.acoes-form {
  grid-column: 1 / -1;
}

.acoes-form {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.atualizado {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.link-forte {
  align-self: flex-start;
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
}
</style>
