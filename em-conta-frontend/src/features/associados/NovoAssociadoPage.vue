<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import { ApiError } from '@/shared/api/http-client'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import JanelaDescarte from '@/shared/components/JanelaDescarte.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { useAlteracoesPendentes } from '@/shared/components/use-alteracoes-pendentes'
import { avisar } from '@/shared/components/use-avisos'

import { cadastrarAssociado, chaves, obterAssociado } from './associados-api'
import { chavesCadastro, listarCampos } from './cadastro/cadastro-api'
import {
  complementoDoFormulario,
  contatosDoCadastroNovo,
  dadosVazios,
  errosNosCampos,
  salvarUsinaDoCadastro,
  validar,
  type DadosCadastro,
} from './cadastro/dados-cadastro'
import FormularioAssociado from './cadastro/FormularioAssociado.vue'
import { formatarDocumento } from './documento'

/**
 * Novo associado (NA-01 a NA-05, lidos pelo MCP figma). Tipo, documento, nome, contatos (principal
 * e financeiro), complemento cadastral, equipe, tags e campos personalizados vão para
 * POST /associados; só a usina do vínculo inicial fica no complemento demonstrativo
 * (dados-cadastro.ts). A conferência no navegador marca os campos antes do envio (NA-03); o
 * documento já cadastrado mostra o nome do cadastro existente, buscado na API; a falha sem erro de
 * campo mantém o preenchimento e oferece "Tentar novamente" (NA-05).
 */
const http = useHttpClient()
const router = useRouter()
const queryClient = useQueryClient()
const campos = useQuery({ queryKey: chavesCadastro.campos, queryFn: () => listarCampos(http) })

const dados = ref<DadosCadastro>(dadosVazios('PF'))
const inicial = JSON.stringify(dados.value)
const errosLocais = ref<Record<string, string>>({})
let enviados: ReturnType<typeof contatosDoCadastroNovo> = []

const salvo = ref(false)
const alterado = computed(() => JSON.stringify(dados.value) !== inicial)
// Sair com o formulário preenchido pergunta antes na janela de OV-A11.
const respostaDescarte = ref<((sair: boolean) => void) | null>(null)
useAlteracoesPendentes(
  computed(() => alterado.value && !salvo.value),
  () => new Promise<boolean>((responder) => (respostaDescarte.value = responder)),
)
function responderDescarte(sair: boolean) {
  respostaDescarte.value?.(sair)
  respostaDescarte.value = null
}

const cadastro = useMutation({
  mutationFn: () => {
    const d = dados.value
    enviados = contatosDoCadastroNovo(d)
    return cadastrarAssociado(http, {
      tipo: d.tipo,
      documento: formatarDocumento(d.tipo, d.documento.trim()),
      nome: d.nome.trim(),
      contatos: enviados.map((c) => c.contato),
      ...complementoDoFormulario(d, campos.data.value ?? []),
    })
  },
  onSuccess: async (criado) => {
    salvo.value = true
    salvarUsinaDoCadastro(criado.id, criado.nome, dados.value)
    await queryClient.invalidateQueries({ queryKey: chaves.listas })
    // OV-C13 e AS-12: volta para a listagem, com o novo cadastro destacado no topo, e mostra o aviso.
    await router.push({
      name: 'associados',
      query: { ordenacao: 'CADASTRO_RECENTE', destaque: String(criado.id) },
    })
    avisar('Associado Cadastrado', 'Acesse os detalhes na listagem de associados')
  },
})

const duplicado = computed(() => codigoDoErro(cadastro.error.value) === 'DOCUMENTO_JA_CADASTRADO')
const existenteId = computed(() => {
  const erro = cadastro.error.value
  const id = erro instanceof ApiError ? erro.problem?.associadoExistenteId : undefined
  return typeof id === 'number' ? id : null
})
const existente = useQuery({
  queryKey: computed(() => chaves.ficha(existenteId.value ?? 0)),
  queryFn: () => obterAssociado(http, existenteId.value as number),
  enabled: computed(() => existenteId.value !== null),
})

const erros = computed(() => {
  const doServidor = errosNosCampos(camposDoErro(cadastro.error.value), enviados)
  if (duplicado.value) {
    const documento = dados.value.tipo === 'PF' ? 'CPF' : 'CNPJ'
    const nome = existente.data.value?.nome
    doServidor.documento = `${documento} já cadastrado${nome ? ` (${nome})` : ''}. O cadastro existente não será sobrescrito.`
  }
  return { ...doServidor, ...errosLocais.value }
})
const falhaEnvio = computed(
  () => cadastro.isError.value && !duplicado.value && !Object.keys(erros.value).length,
)
// NA-05: falha do servidor ou da rede; recusas com motivo (permissão, regra) mostram o motivo.
const falhaTemporaria = computed(() => {
  const erro = cadastro.error.value
  return falhaEnvio.value && !(erro instanceof ApiError && (erro.status ?? 500) < 500)
})
const erroGeral = computed(() => {
  if (!falhaEnvio.value) return ''
  return falhaTemporaria.value
    ? 'Não foi possível salvar o cadastro. Os dados preenchidos foram mantidos — tente novamente.'
    : describeApiError(cadastro.error.value)
})

function salvar() {
  if (cadastro.isPending.value) return
  errosLocais.value = validar(dados.value, false, campos.data.value ?? [])
  if (Object.keys(errosLocais.value).length) {
    cadastro.reset()
    return
  }
  cadastro.mutate()
}
</script>

<template>
  <main class="pagina-conteudo pagina-cadastro">
    <CabecalhoPagina
      titulo="Novo associado"
      subtitulo="Cadastre um cliente PF ou PJ. Campos com * são obrigatórios."
      variante="cadastro"
    >
      <template #trilha>
        <TrilhaNavegacao
          :itens="[
            { rotulo: 'Associados', para: { name: 'associados-visao-geral' } },
            { rotulo: 'Todos os associados', para: { name: 'associados' } },
            { rotulo: 'Novo associado' },
          ]"
        />
      </template>
    </CabecalhoPagina>

    <FormularioAssociado
      v-model="dados"
      :erros
      :erro-geral="erroGeral"
      :falha-envio="falhaTemporaria"
      :salvando="cadastro.isPending.value"
      :cancelar-para="{ name: 'associados' }"
      :situacao="{
        cliente: 'Em contratação',
        ativacao: '—',
        captacao: 'Definida ao salvar',
        assinatura: '—',
      }"
      @salvar="salvar"
    >
      <template v-if="existenteId" #aviso>
        <RouterLink :to="{ name: 'associado', params: { id: existenteId } }" class="existente">
          Abrir o cadastro existente
        </RouterLink>
      </template>
    </FormularioAssociado>

    <JanelaDescarte
      :aberta="!!respostaDescarte"
      @continuar="responderDescarte(false)"
      @descartar="responderDescarte(true)"
    />
  </main>
</template>

<style scoped>
/* Content de NA-01: 22 / 32 / 20 px e 16 px entre o cabeçalho e o cartão. */
.pagina-cadastro {
  gap: 16px;
  padding-bottom: 20px;
}

.existente {
  color: var(--cor-erro);
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
}
</style>
