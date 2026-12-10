<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import { ApiError } from '@/shared/api/http-client'
import AbasPagina from '@/shared/components/AbasPagina.vue'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import AvatarIniciais from '@/shared/components/AvatarIniciais.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import pessoa29 from '@/shared/assets/figma/pessoa-29-branco.svg'
import predio29 from '@/shared/assets/figma/predio-29-branco.svg'

import { chaves, formatarData, listarUcs, obterAssociado } from './associados-api'
import { chavesContratos, contratosDoAssociado } from './contratos/contratos-api'
import DadosCadastraisAba from './DadosCadastraisAba.vue'
import { complementoDo, complementoVazio } from './detalhe/associado-demo.mock'
import CobrancasAba from './detalhe/CobrancasAba.vue'
import DadosComerciaisCartao from './detalhe/DadosComerciaisCartao.vue'
import ContratosAba from './detalhe/ContratosAba.vue'
import FaturasAba from './detalhe/FaturasAba.vue'
import JanelasAssociado, { type JanelaAssociado } from './detalhe/JanelasAssociado.vue'
import MenuMaisAcoes from './detalhe/MenuMaisAcoes.vue'
import AcessoAppJanela from './portal/AcessoAppJanela.vue'
import PendenciasAba from './detalhe/PendenciasAba.vue'
import SituacoesAssociado from './detalhe/SituacoesAssociado.vue'
import VisaoGeralAssociado from './detalhe/VisaoGeralAssociado.vue'
import HistoricoAba from './HistoricoAba.vue'
import UcsAba from './UcsAba.vue'

/**
 * Página do associado ("🧾 Associados — Detalhes e cadastro", AD-01 a AD-24, lida pelo MCP figma):
 * trilha, identificação com o avatar de 56 px, nome de 30 px, a linha de tipo, documento, número do
 * cliente e cadastro, o selo do vendedor responsável e as ações (Mais ações, Editar cadastro, Novo
 * contrato); as quatro situações independentes e as oito abas, guardadas em `?aba=`. Nome, tipo,
 * documento, contatos, UCs e o histórico de alterações vêm da API; o restante vem do complemento
 * demonstrativo (detalhe/associado-demo.mock.ts, docs/lacunas-backend.md).
 */
const props = defineProps<{ id: string }>()
const id = computed(() => Number(props.id))

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const { data: sessao } = useSessao()

const ficha = useQuery({
  queryKey: computed(() => chaves.ficha(id.value)),
  queryFn: () => obterAssociado(http, id.value),
})

const podeVerUcs = computed(() => temPermissao(sessao.value, 'ucs:consultar'))
const podeCadastrarUc = computed(() => temPermissao(sessao.value, 'ucs:cadastrar'))
const podeEditar = computed(() => temPermissao(sessao.value, 'associados:editar'))
const podeGerenciarApp = computed(() => temPermissao(sessao.value, 'portal:gerenciar-acessos'))
const acessoAppAberto = ref(false)
const podeHistorico = computed(() => temPermissao(sessao.value, 'associados:consultar-historico'))
const podeVerDocumentos = computed(() =>
  temPermissao(sessao.value, 'associados:consultar-documentos'),
)
const podeEnviarDocumentos = computed(() =>
  temPermissao(sessao.value, 'associados:enviar-documentos'),
)

const ucs = useQuery({
  queryKey: computed(() => chaves.ucs(id.value)),
  queryFn: () => listarUcs(http, id.value),
  enabled: podeVerUcs,
})

const associado = computed(() => ficha.data.value)
const complemento = computed(() =>
  associado.value ? complementoDo(associado.value.id, associado.value.nome) : complementoVazio(),
)
const consultaContratos = useQuery({
  queryKey: computed(() => chavesContratos.doAssociado(associado.value?.id ?? 0)),
  queryFn: () => contratosDoAssociado(http, associado.value!.id),
  enabled: computed(() => !!associado.value && temPermissao(sessao.value, 'contratos:consultar')),
})
const contratos = computed(() => consultaContratos.data.value ?? [])
const pendentes = computed(() => complemento.value.pendencias.filter((p) => !p.concluida).length)

type Aba =
  'visao' | 'dados' | 'ucs' | 'faturas' | 'cobrancas' | 'contratos' | 'pendencias' | 'historico'

const abas = computed(() => {
  const lista: { id: Aba; rotulo: string }[] = [
    { id: 'visao', rotulo: 'Visão geral' },
    { id: 'dados', rotulo: 'Dados cadastrais' },
  ]
  if (podeVerUcs.value) {
    lista.push({
      id: 'ucs',
      rotulo: `Unidades consumidoras (${ucs.data.value?.length ?? associado.value?.quantidadeUcs ?? 0})`,
    })
  }
  lista.push(
    { id: 'faturas', rotulo: 'Faturas' },
    { id: 'cobrancas', rotulo: 'Cobranças' },
    { id: 'contratos', rotulo: `Contratos (${contratos.value.length})` },
    { id: 'pendencias', rotulo: `Pendências (${pendentes.value})` },
    { id: 'historico', rotulo: 'Histórico' },
  )
  return lista
})
const aba = computed<Aba>({
  get: () => abas.value.find((a) => a.id === route.query.aba)?.id ?? 'visao',
  set: (nova) => {
    void router.replace({ query: { aba: nova === 'visao' ? undefined : nova } })
  },
})

function abrirAba(nova: string) {
  const alvo = abas.value.find((a) => a.id === nova)
  if (alvo) aba.value = alvo.id
}

const janela = ref<JanelaAssociado | null>(null)

const naoEncontrado = computed(
  () => ficha.error.value instanceof ApiError && ficha.error.value.status === 404,
)
const subtitulo = computed(() => {
  const a = associado.value
  if (!a) return ''
  const c = complemento.value
  return [
    a.tipo,
    `${a.tipo === 'PF' ? 'CPF' : 'CNPJ'} ${a.documento}`,
    ...(a.numeroCliente ? [`Nº cliente ${a.numeroCliente}`] : []),
    `Criado em ${formatarData(a.criadoEm)}${c.oportunidade ? ` a partir de ${c.oportunidade}` : ''}`,
  ].join(' · ')
})
</script>

<template>
  <main class="pagina-conteudo pagina-associado">
    <div class="cabecalho">
      <TrilhaNavegacao
        :itens="[
          { rotulo: 'Associados', para: { name: 'associados-visao-geral' } },
          { rotulo: 'Todos os associados', para: { name: 'associados' } },
          ...(associado ? [{ rotulo: associado.nome }] : []),
        ]"
      />

      <p v-if="ficha.isPending.value" role="status">Carregando associado…</p>
      <template v-else-if="ficha.isError.value">
        <h1>{{ naoEncontrado ? 'Associado não encontrado' : 'Associado' }}</h1>
        <AlertaMensagem tipo="erro">{{ describeApiError(ficha.error.value) }}</AlertaMensagem>
        <BotaoAcao v-if="!naoEncontrado" @click="ficha.refetch()">Tentar novamente</BotaoAcao>
      </template>
      <div v-else-if="associado" class="identificacao">
        <span class="avatar" aria-hidden="true">
          <img :src="associado.tipo === 'PJ' ? predio29 : pessoa29" alt="" />
        </span>
        <div class="identidade">
          <h1>{{ associado.nome }}</h1>
          <p>{{ subtitulo }}</p>
          <div v-if="associado.vendedor" class="equipe">
            <span class="vendedor">
              <AvatarIniciais :nome="associado.vendedor.nome" :tamanho="25" />
              Vendedor responsável:
              <strong>{{ associado.vendedor.nome }}</strong>
            </span>
          </div>
        </div>
        <MenuMaisAcoes
          :nome="associado.nome"
          :acesso-app="podeGerenciarApp"
          @enviar-proposta="janela = 'enviar-proposta'"
          @acesso-app="acessoAppAberto = true"
        />
        <BotaoAcao
          v-if="podeEditar"
          :icone="editar19"
          :para="{ name: 'associado-editar', params: { id: associado.id } }"
        >
          Editar cadastro
        </BotaoAcao>
        <BotaoAcao variante="primario" :icone="mais19" :para="{ name: 'contrato-novo' }">
          Novo contrato
        </BotaoAcao>
      </div>
    </div>

    <template v-if="associado">
      <SituacoesAssociado
        :complemento
        :comercial="associado.comercial"
        :quantidade-ucs="ucs.data.value?.length ?? associado.quantidadeUcs"
      />

      <AbasPagina v-model="aba" :abas rotulo="Seções do associado" />

      <section :id="`painel-${aba}`" role="tabpanel" :aria-labelledby="`aba-${aba}`">
        <VisaoGeralAssociado
          v-if="aba === 'visao'"
          :associado
          :complemento
          :ucs="ucs.data.value"
          :pode-ver-ucs="podeVerUcs"
          :pode-editar="podeEditar"
          :pode-ver-documentos="podeVerDocumentos"
          :pode-enviar-documentos="podeEnviarDocumentos"
          @aba="abrirAba"
          @acao="janela = $event"
        />
        <div v-else-if="aba === 'dados'" class="aba-dados">
          <DadosComerciaisCartao :associado :pode-editar="podeEditar" />
          <DadosCadastraisAba
            :associado
            :complemento
            :ucs="ucs.data.value"
            :pode-editar="podeEditar"
          />
        </div>
        <UcsAba
          v-else-if="aba === 'ucs'"
          :associado
          :pode-cadastrar="podeCadastrarUc"
          @vincular="janela = 'vincular-uc'"
        />
        <FaturasAba v-else-if="aba === 'faturas'" :associado @captura="janela = 'captura'" />
        <CobrancasAba
          v-else-if="aba === 'cobrancas'"
          :associado
          @gerar="janela = 'gerar-cobranca'"
        />
        <ContratosAba v-else-if="aba === 'contratos'" :associado :contratos />
        <PendenciasAba v-else-if="aba === 'pendencias'" :complemento />
        <HistoricoAba v-else :associado :pode-historico="podeHistorico" />
      </section>

      <AcessoAppJanela
        v-if="podeGerenciarApp"
        :aberta="acessoAppAberto"
        :associado-id="associado.id"
        :tipo="associado.tipo"
        @fechar="acessoAppAberto = false"
      />
      <JanelasAssociado
        :aberta="janela"
        :associado
        :complemento
        :ucs="ucs.data.value"
        :pode-cadastrar-uc="podeCadastrarUc"
        @fechar="janela = null"
      />
    </template>
  </main>
</template>

<style scoped>
/* Content de AD-01: 22 / 32 / 20 px e 16 px entre os blocos; Page Header com 10 px. */
.pagina-associado {
  gap: 16px;
  padding-bottom: 20px;
}

.aba-dados {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.identificacao {
  display: flex;
  gap: 16px;
  align-items: center;
}

.avatar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  border-radius: 14px;
  background: var(--cor-destaque);
}

.avatar img {
  display: block;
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
  letter-spacing: -0.6px;
}

.identidade p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.equipe {
  display: flex;
  padding-top: 4px;
}

.vendedor {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 3px 12px 3px 4px;
  border: 1px solid var(--cor-destaque-borda);
  border-radius: 16px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
}

.vendedor strong {
  margin-left: -4px;
  font-weight: 600;
}
</style>
