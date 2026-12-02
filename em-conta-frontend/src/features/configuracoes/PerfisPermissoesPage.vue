<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { normalizar } from '@/features/associados/simulacao.mock'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { listarPerfis, type PerfilDisponivel } from '@/features/usuarios/usuarios-api'
import { describeApiError } from '@/shared/api/errors'
import busca19 from '@/shared/assets/figma/busca-19-texto2.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import { MATRIZ_COMERCIAL, PERFIS_PROPOSTOS } from './configuracoes.mock'
import { acaoDaPermissao, agruparPorArea, telasPorPermissao } from './permissoes'

/**
 * Perfis e permissões (CF-XX, proposta 603:62081, lida pelo MCP figma). Os perfis do sistema vêm do
 * backend (GET /v1/perfis): hoje só Administrador, com as permissões reais e as telas que cada uma
 * libera (meta.permissao das rotas, conferida pelos guardas). Os seis perfis do quadro (Comercial …
 * Administração) aparecem como proposta: descrições ilustrativas e matriz em validação (RN-POR-03),
 * sem criação, edição ou exclusão enquanto o backend não tiver perfis configuráveis.
 */
const http = useHttpClient()
const router = useRouter()
const { data: sessao } = useSessao()

const perfis = useQuery({ queryKey: ['perfis'], queryFn: () => listarPerfis(http) })
const telas = computed(() => telasPorPermissao(router.getRoutes()))

const busca = ref('')
const contem = (texto: string) => normalizar(texto).includes(normalizar(busca.value.trim()))
const doSistema = computed(() => (perfis.data.value ?? []).filter((p) => contem(p.nome)))
const propostos = computed(() => PERFIS_PROPOSTOS.filter((p) => contem(p.nome)))
const existentes = computed(() =>
  [...(perfis.data.value ?? []).map((p) => p.nome), ...PERFIS_PROPOSTOS.map((p) => p.nome)].join(
    ', ',
  ),
)

type Aberto = { tipo: 'sistema'; perfil: PerfilDisponivel } | { tipo: 'proposta'; nome: string }
const aberto = ref<Aberto | null>(null)
const grupos = computed(() =>
  aberto.value?.tipo === 'sistema' ? agruparPorArea(aberto.value.perfil.permissoes) : [],
)
const tituloJanela = computed(() =>
  !aberto.value
    ? ''
    : aberto.value.tipo === 'sistema'
      ? `Perfil ${aberto.value.perfil.nome} · permissões`
      : `Perfil ${aberto.value.nome} · permissões`,
)
const tenho = (codigo: string) => temPermissao(sessao.value, codigo)
</script>

<template>
  <div class="secao-config">
    <CartaoConfiguracao
      titulo="Perfis e permissões"
      :subtitulo="`Perfis existentes: ${existentes}`"
    >
      <template #acoes>
        <BotaoAcao
          variante="primario"
          :icone="mais19"
          desabilitado
          title="Criar perfis depende da matriz de permissões (RN-POR-03) e de perfis configuráveis no servidor."
        >
          Novo Perfil
        </BotaoAcao>
      </template>
      <label class="busca">
        <img :src="busca19" alt="" width="19" height="19" />
        <span class="visualmente-oculto">Buscar por perfil</span>
        <input v-model="busca" type="search" placeholder="Buscar por perfil…" />
      </label>
      <AlertaMensagem v-if="perfis.isError.value" tipo="erro">
        {{ describeApiError(perfis.error.value) }}
      </AlertaMensagem>
      <table class="tabela-config">
        <thead>
          <tr>
            <th scope="col">Perfil</th>
            <th scope="col">Descrição</th>
            <th scope="col"><span class="visualmente-oculto">Ações</span></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in doSistema" :key="p.codigo">
            <td>
              {{ p.nome }}
              <span class="selo-perfil">No sistema</span>
            </td>
            <td>Acesso completo às áreas já disponíveis ({{ p.permissoes.length }} permissões).</td>
            <td>
              <button type="button" class="ver" @click="aberto = { tipo: 'sistema', perfil: p }">
                Ver permissões
              </button>
            </td>
          </tr>
          <tr v-if="perfis.isPending.value">
            <td colspan="3" class="nota">Carregando perfis do sistema…</td>
          </tr>
          <tr v-for="p in propostos" :key="p.nome">
            <td>
              {{ p.nome }}
              <span class="selo-perfil proposta">Proposta</span>
            </td>
            <td>{{ p.descricao }}</td>
            <td>
              <button
                type="button"
                class="ver"
                @click="aberto = { tipo: 'proposta', nome: p.nome }"
              >
                Ver permissões
              </button>
            </td>
          </tr>
          <tr v-if="!doSistema.length && !propostos.length && !perfis.isPending.value">
            <td colspan="3" class="nota">Nenhum perfil encontrado.</td>
          </tr>
        </tbody>
      </table>
    </CartaoConfiguracao>
    <AvisoConfiguracao tom="info">
      Descrições dos perfis propostos são ilustrativas, ainda não validadas. A autorização é sempre
      conferida no servidor; esconder opções na tela não é barreira de segurança (RN-POR-01).
    </AvisoConfiguracao>

    <!-- ST-06 "Perfil Comercial · permissões" para a proposta; para o perfil do sistema, as
         permissões reais com as telas que liberam e se a sua sessão as tem. -->
    <JanelaFigma
      :aberta="!!aberto"
      :titulo="tituloJanela"
      :largura="aberto?.tipo === 'sistema' ? 720 : 600"
      :espaco="14"
      @fechar="aberto = null"
    >
      <template v-if="aberto?.tipo === 'sistema'">
        <p class="nota">
          Permissões do backend (GET /v1/perfis). As telas listadas exigem a permissão para abrir.
        </p>
        <section v-for="g in grupos" :key="g.area" class="grupo-permissoes">
          <h3>{{ g.area }}</h3>
          <ul>
            <li v-for="c in g.permissoes" :key="c">
              <span class="acao">{{ acaoDaPermissao(c) }}</span>
              <code>{{ c }}</code>
              <span class="telas">{{ telas.get(c)?.join(', ') ?? '—' }}</span>
              <span class="sua" :class="{ sim: tenho(c) }">{{ tenho(c) ? 'Você tem' : '—' }}</span>
            </li>
          </ul>
        </section>
      </template>
      <template v-else-if="aberto">
        <AvisoConfiguracao tom="alerta">
          Matriz em validação (RN-POR-03). Itens abaixo são referência demonstrativa, não regra
          aprovada.
        </AvisoConfiguracao>
        <dl v-if="aberto.nome === 'Comercial'" class="matriz">
          <div v-for="m in MATRIZ_COMERCIAL" :key="m.area">
            <dt>{{ m.area }}</dt>
            <dd>{{ m.acesso }}</dd>
          </div>
        </dl>
        <p v-else class="nota">
          Sem matriz de referência para este perfil nos quadros. Depende da definição da matriz de
          permissões por perfil.
        </p>
      </template>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao variante="primario" @click="aberto = null">Fechar</BotaoAcao>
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

.busca {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 420px;
  max-width: 100%;
  margin-bottom: 10px;
  padding: 0 14px 0 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
}

.busca input {
  flex: 1 0 0;
  padding: 10px 0;
  border: none;
  background: none;
  font-size: 14px;
  outline: none;
}

.tabela-config {
  width: 100%;
  border-collapse: collapse;
}

.tabela-config thead th {
  padding: 10px 14px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

.tabela-config thead th:first-child {
  width: 200px;
  border-radius: 6px 0 0 6px;
}

.tabela-config thead th:last-child {
  border-radius: 0 6px 6px 0;
}

.tabela-config td {
  padding: 12px 14px;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.selo-perfil {
  margin-left: 6px;
  padding: 2px 8px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 11px;
  font-weight: 500;
}

.selo-perfil.proposta {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.ver {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.grupo-permissoes h3 {
  margin: 0 0 6px;
  font-size: 14px;
  font-weight: 600;
}

.grupo-permissoes ul {
  margin: 0;
  padding: 0;
  list-style: none;
}

.grupo-permissoes li {
  display: grid;
  grid-template-columns: 150px 210px minmax(0, 1fr) 70px;
  gap: 10px;
  align-items: center;
  padding: 7px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.grupo-permissoes code {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.telas {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.sua {
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}

.sua.sim {
  color: var(--cor-destaque-forte);
  font-weight: 600;
}

.matriz {
  margin: 0;
}

.matriz div {
  display: grid;
  grid-template-columns: 172px minmax(0, 1fr);
  padding: 11px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.matriz dt {
  font-weight: 500;
}

.matriz dd {
  margin: 0;
}

.espaco {
  flex: 1 0 0;
}
</style>
