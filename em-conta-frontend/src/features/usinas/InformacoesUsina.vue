<script setup lang="ts">
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { formatarData } from '@/features/associados/associados-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro } from '@/shared/api/errors'
import { ApiError } from '@/shared/api/http-client'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaDescarte from '@/shared/components/JanelaDescarte.vue'
import { useAlteracoesPendentes } from '@/shared/components/use-alteracoes-pendentes'
import { avisar } from '@/shared/components/use-avisos'
import cadeado13 from '@/shared/assets/figma/cadeado-13-texto3.svg'
import chave66 from '@/shared/assets/figma/chave-ligada-66.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import informacao16 from '@/shared/assets/figma/informacao-16-texto.svg'

import CampoCidadeUf from './CampoCidadeUf.vue'
import CampoFazenda, { type FazendaSelecionada } from './CampoFazenda.vue'
import HistoricoUsina from './HistoricoUsina.vue'
import {
  complementoDa,
  potenciaFormatada,
  salvarComplemento,
  type ComplementoUsina,
} from './usinas-complemento.mock'
import { chavesUsinas, editarUsina, localizacao, type Usina } from './usinas-api'

/**
 * Aba "Informações" da usina (UI-01 a UI-05 com OV-U13, lidos pelo MCP figma): grupos de 646 px
 * lado a lado (identificação, localização, responsáveis, dados técnicos), a faixa de disponibilidade
 * com as estimativas mensais e "Demais informações". "Editar" (ou `?editar=1`) troca as linhas pelos
 * campos e põe Cancelar e "Salvar alterações" no fim; sair com alterações pergunta antes. Nome,
 * fazenda, CEP, endereço, cidade, UF e observações vão para a API; o resto fica no complemento
 * demonstrativo (usinas-complemento.mock.ts). Abaixo, o histórico completo da usina.
 */
const props = defineProps<{ usina: Usina; podeEditar: boolean; podeHistorico: boolean }>()

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()

const editando = computed(() => props.podeEditar && route.query.editar === '1')
const complemento = computed(() => complementoDa(props.usina.id))

const MESES = ['Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez']
const numero = (texto: string) => Number(texto.replace(/\./g, '').replace(',', '.'))
function totalAnual(estimativas: string[]) {
  const valores = estimativas.filter((e) => e.trim()).map(numero)
  if (!valores.length || valores.some((v) => !Number.isFinite(v))) return '—'
  return `${valores.reduce((a, b) => a + b, 0).toLocaleString('pt-BR')} kWh`
}
const kwh = (texto: string) =>
  texto.trim() && Number.isFinite(numero(texto))
    ? `${numero(texto).toLocaleString('pt-BR')} kWh`
    : '—'

// Formulário (UI-02): começa com o que está salvo e só recarrega ao entrar na edição.
interface Formulario extends ComplementoUsina {
  nome: string
  fazenda: FazendaSelecionada | null
  cep: string
  endereco: string
  cidade: string
  uf: string
  observacoes: string
}
const formulario = reactive({} as Formulario)
const original = ref('')
const tentou = ref(false)
const versao = ref(0)

function preencher() {
  const u = props.usina
  Object.assign(formulario, {
    ...complementoDa(u.id),
    estimativas: [...complementoDa(u.id).estimativas],
    nome: u.nome,
    fazenda: u.fazenda
      ? { id: u.fazenda.id, codigo: u.fazenda.codigo, nome: u.fazenda.nome }
      : null,
    cep: u.cep ?? '',
    endereco: u.endereco ?? '',
    cidade: u.cidade ?? '',
    uf: u.uf ?? '',
    observacoes: u.observacoes ?? '',
  })
  versao.value = u.versao
  original.value = JSON.stringify(formulario)
  tentou.value = false
  salvar.reset()
}

const alterado = computed(() => editando.value && JSON.stringify(formulario) !== original.value)
const respostaDescarte = ref<((sair: boolean) => void) | null>(null)
const perguntarDescarte = () =>
  new Promise<boolean>((responder) => (respostaDescarte.value = responder))
useAlteracoesPendentes(alterado, perguntarDescarte)
function responderDescarte(sair: boolean) {
  respostaDescarte.value?.(sair)
  respostaDescarte.value = null
}

function sairDaEdicao() {
  const query = { ...route.query }
  delete query.editar
  void router.replace({ query })
}
async function cancelar() {
  if (!alterado.value || (await perguntarDescarte())) {
    original.value = JSON.stringify(formulario)
    sairDaEdicao()
  }
}

const salvar = useMutation({
  mutationFn: (confirmarNomeRepetido: boolean) => {
    const texto = (v: string) => (v.trim() ? v.trim() : undefined)
    return editarUsina(
      http,
      props.usina.id,
      {
        nome: formulario.nome.trim(),
        fazendaId: formulario.fazenda?.id,
        cep: texto(formulario.cep),
        endereco: texto(formulario.endereco),
        cidade: texto(formulario.cidade),
        uf: texto(formulario.uf),
        observacoes: texto(formulario.observacoes),
        versao: versao.value,
      },
      confirmarNomeRepetido,
    )
  },
  onSuccess: async (usina) => {
    salvarComplemento(usina.id, {
      responsavel: formulario.responsavel.trim(),
      tags: formulario.tags.trim(),
      coordenadas: formulario.coordenadas.trim(),
      instituicao: formulario.instituicao.trim(),
      potenciaKwp: formulario.potenciaKwp.trim(),
      marcaInversores: formulario.marcaInversores.trim(),
      quantidadeInversores: formulario.quantidadeInversores.trim(),
      recebeNovosClientes: formulario.recebeNovosClientes,
      estimativas: formulario.estimativas.map((e) => e.trim()),
    })
    original.value = JSON.stringify(formulario)
    queryClient.setQueryData(chavesUsinas.usina(usina.id), usina)
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: chavesUsinas.listas }),
      queryClient.invalidateQueries({ queryKey: chavesUsinas.historico(usina.id) }),
    ])
    sairDaEdicao()
    avisar('Informações salvas', 'Alteração registrada no histórico com autor e data.')
  },
})

// Preenche o formulário ao entrar na edição (depois de `salvar`, que o preenchimento reinicia).
watch(editando, (valor) => valor && preencher(), { immediate: true })

const codigo = computed(() => codigoDoErro(salvar.error.value))
const erros = computed(() => camposDoErro(salvar.error.value))
const semelhantes = computed(() => {
  const erro = salvar.error.value
  if (!(erro instanceof ApiError) || codigo.value !== 'NOME_POSSIVEL_DUPLICIDADE') return []
  const lista = erro.problem?.existentes
  return Array.isArray(lista) ? (lista as { id: number; codigo: string; nome: string }[]) : []
})
const erroNome = computed(() =>
  tentou.value && !formulario.nome.trim()
    ? 'Informe o nome da usina.'
    : semelhantes.value.length
      ? undefined
      : erros.value.nome,
)
const aviso = computed<{ tom: 'erro' | 'alerta'; texto: string } | null>(() => {
  if (tentou.value && !formulario.nome.trim())
    return { tom: 'erro', texto: 'Corrija 1 campo obrigatório para salvar.' }
  if (!salvar.isError.value) return null
  if (semelhantes.value.length)
    return {
      tom: 'alerta',
      texto: `Já existe uma usina com nome semelhante: ${semelhantes.value.map((u) => `${u.nome} (${u.codigo})`).join(', ')}. Confira para evitar duplicidade (RN-CLI-04).`,
    }
  if (codigo.value === 'CONFLITO_CONCORRENTE')
    return {
      tom: 'alerta',
      texto: 'Esta usina foi alterada por outra pessoa. O que você digitou foi mantido.',
    }
  const quantos = Object.keys(erros.value).length
  if (quantos)
    return {
      tom: 'erro',
      texto: `Corrija ${quantos} ${quantos === 1 ? 'campo' : 'campos'} para salvar. O preenchimento foi preservado.`,
    }
  return {
    tom: 'erro',
    texto: 'Não foi possível salvar agora. O preenchimento foi preservado — tente novamente.',
  }
})

function enviar(confirmar = false) {
  tentou.value = true
  if (!formulario.nome.trim() || salvar.isPending.value) return
  salvar.mutate(confirmar)
}

async function recarregar() {
  await queryClient.refetchQueries({ queryKey: chavesUsinas.usina(props.usina.id) })
  preencher()
}

const comEdicao = computed(() => ({ query: { ...route.query, editar: '1' } }))
</script>

<template>
  <div class="informacoes">
    <AvisoCaixa
      v-if="editando && aviso"
      :tom="aviso.tom"
      suave
      :acao="codigo === 'CONFLITO_CONCORRENTE' ? 'Recarregar a versão atual' : undefined"
      @acao="recarregar"
    >
      {{ aviso.texto }}
    </AvisoCaixa>
    <div class="acoes-aba">
      <p>
        {{
          editando
            ? 'Edite os campos cadastrais. Obrigatoriedade dos campos ainda em definição (DP-01).'
            : 'Campos cadastrais da usina. Itens com cadeado são do sistema.'
        }}
      </p>
      <span class="espaco" />
      <BotaoAcao v-if="podeEditar && !editando" :icone="editar19" :para="comEdicao">
        Editar
      </BotaoAcao>
    </div>

    <form v-if="editando" id="formulario-usina" class="grade" novalidate @submit.prevent="enviar()">
      <section class="grupo">
        <h2>Identificação</h2>
        <CampoEntrada
          v-model="formulario.nome"
          rotulo="Nome da usina"
          obrigatorio
          :maximo="150"
          :erro="erroNome"
        />
        <div class="linha">
          <span class="rotulo">Identificador</span>
          <img :src="cadeado13" alt="" />
          <span class="valor">{{ usina.codigo }} (gerado pelo sistema)</span>
        </div>
        <CampoFazenda v-model="formulario.fazenda" :erro="erros.fazendaId" />
        <CampoEntrada v-model="formulario.tags" rotulo="Tags" :maximo="200" />
      </section>
      <section class="grupo">
        <h2>Localização</h2>
        <CampoEntrada v-model="formulario.cep" rotulo="CEP" :maximo="9" :erro="erros.cep" />
        <CampoEntrada
          v-model="formulario.endereco"
          rotulo="Endereço"
          :maximo="255"
          :erro="erros.endereco"
        />
        <CampoCidadeUf
          v-model:cidade="formulario.cidade"
          v-model:uf="formulario.uf"
          :erro-cidade="erros.cidade"
          :erro-uf="erros.uf"
          entrada
        />
        <CampoEntrada
          v-model="formulario.coordenadas"
          rotulo="Coordenadas (opcional)"
          :maximo="60"
        />
      </section>
      <section class="grupo">
        <h2>Responsáveis e relacionamentos</h2>
        <CampoEntrada v-model="formulario.responsavel" rotulo="Responsável interno" :maximo="120" />
        <CampoEntrada
          v-model="formulario.instituicao"
          rotulo="Instituição / investidor (quando aplicável)"
          :maximo="120"
        />
      </section>
      <section class="grupo">
        <h2>Dados técnicos</h2>
        <CampoEntrada v-model="formulario.potenciaKwp" rotulo="Potência instalada" :maximo="20" />
        <CampoEntrada
          v-model="formulario.marcaInversores"
          rotulo="Marca dos inversores"
          :maximo="60"
        />
        <CampoEntrada
          v-model="formulario.quantidadeInversores"
          rotulo="Quantidade de inversores"
          :maximo="6"
        />
      </section>
      <section class="grupo grupo--largo">
        <h2>Disponibilidade e estimativas</h2>
        <div class="disponibilidade">
          <span class="textos">
            <strong>Pode receber novos clientes</strong>
            <span>
              Indica se a usina está disponível para novos vínculos cadastrais. Não representa
              disponibilidade energética apurada nem rateio.
            </span>
          </span>
          <span class="estado" :class="{ nao: !formulario.recebeNovosClientes }">
            {{ formulario.recebeNovosClientes ? 'Sim' : 'Não' }}
          </span>
          <button
            type="button"
            role="switch"
            class="chave"
            :class="{ desligada: !formulario.recebeNovosClientes }"
            :aria-checked="formulario.recebeNovosClientes"
            aria-label="Pode receber novos clientes"
            @click="formulario.recebeNovosClientes = !formulario.recebeNovosClientes"
          >
            <img :src="chave66" alt="" />
          </button>
        </div>
        <div class="cabecalho-estimativas">
          <strong>Estimativa de geração mensal (kWh)</strong>
          <span class="espaco" />
          <span>Total anual estimado: {{ totalAnual(formulario.estimativas) }}</span>
        </div>
        <div class="meses">
          <CampoEntrada
            v-for="(mes, i) in MESES"
            :key="mes"
            :model-value="formulario.estimativas[i] ?? ''"
            :rotulo="`${mes} (kWh)`"
            :maximo="12"
            @update:model-value="formulario.estimativas[i] = $event"
          />
        </div>
        <AvisoCaixa tom="info" suave :icone="informacao16" class="aviso-estimativa">
          Estimativa cadastral informada pela Em Conta — não é geração medida. A fonte e o uso no
          rateio dependem do módulo de geração (R3).
        </AvisoCaixa>
      </section>
      <section class="grupo">
        <h2>Demais informações</h2>
        <CampoEntrada
          v-model="formulario.observacoes"
          rotulo="Observações"
          :maximo="1000"
          :erro="erros.observacoes"
        />
        <div class="linha">
          <span class="rotulo">Cadastrada em</span>
          <img :src="cadeado13" alt="" />
          <span class="valor"
            >{{ formatarData(usina.criadoEm) }} por {{ usina.criadoPor.nome }}</span
          >
        </div>
      </section>
    </form>

    <div v-else class="grade">
      <section class="grupo grupo--leitura">
        <h2>Identificação</h2>
        <div class="linha">
          <span class="rotulo">Nome da usina</span>
          <span class="valor">{{ usina.nome }}</span>
        </div>
        <div class="linha">
          <span class="rotulo">Identificador</span>
          <img :src="cadeado13" alt="" />
          <span class="valor">{{ usina.codigo }} (gerado pelo sistema)</span>
        </div>
        <div class="linha">
          <span class="rotulo">Fazenda (opcional)</span>
          <span class="valor" :class="{ 'sem-valor': !usina.fazenda }">
            {{ usina.fazenda ? `${usina.fazenda.codigo} · ${usina.fazenda.nome}` : '—' }}
          </span>
        </div>
        <div class="linha">
          <span class="rotulo">Tags</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.tags }">
            {{ complemento.tags || '—' }}
          </span>
        </div>
      </section>
      <section class="grupo grupo--leitura">
        <h2>Localização</h2>
        <div class="linha">
          <span class="rotulo">CEP</span>
          <span class="valor" :class="{ 'sem-valor': !usina.cep }">{{ usina.cep || '—' }}</span>
        </div>
        <div class="linha">
          <span class="rotulo">Endereço</span>
          <span class="valor" :class="{ 'sem-valor': !usina.endereco }">
            {{ usina.endereco || '—' }}
          </span>
        </div>
        <div class="linha">
          <span class="rotulo">Cidade / UF</span>
          <span class="valor">{{ localizacao(usina.cidade, usina.uf).replace('/', ' / ') }}</span>
        </div>
        <div class="linha">
          <span class="rotulo">Coordenadas (opcional)</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.coordenadas }">
            {{ complemento.coordenadas || '—' }}
          </span>
        </div>
      </section>
      <section class="grupo grupo--leitura">
        <h2>Responsáveis e relacionamentos</h2>
        <div class="linha">
          <span class="rotulo">Responsável interno</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.responsavel }">
            {{ complemento.responsavel || '—' }}
          </span>
        </div>
        <div class="linha">
          <span class="rotulo">Instituição / investidor (quando aplicável)</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.instituicao }">
            {{ complemento.instituicao || '—' }}
          </span>
        </div>
      </section>
      <section class="grupo grupo--leitura">
        <h2>Dados técnicos</h2>
        <div class="linha linha--topo">
          <span class="rotulo">Potência instalada</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.potenciaKwp }">
            {{ potenciaFormatada(complemento) }}
          </span>
        </div>
        <div class="linha linha--topo">
          <span class="rotulo">Marca dos inversores</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.marcaInversores }">
            {{ complemento.marcaInversores || '—' }}
          </span>
        </div>
        <div class="linha linha--topo">
          <span class="rotulo">Quantidade de inversores</span>
          <span class="valor" :class="{ 'sem-valor': !complemento.quantidadeInversores }">
            {{ complemento.quantidadeInversores || '—' }}
          </span>
        </div>
      </section>
      <section class="grupo grupo--largo">
        <h2>Disponibilidade e estimativas</h2>
        <div class="disponibilidade">
          <span class="textos">
            <strong>Pode receber novos clientes</strong>
            <span>
              Indica se a usina está disponível para novos vínculos cadastrais. Não representa
              disponibilidade energética apurada nem rateio.
            </span>
          </span>
          <span class="estado" :class="{ nao: !complemento.recebeNovosClientes }">
            {{ complemento.recebeNovosClientes ? 'Sim' : 'Não' }}
          </span>
          <span class="chave" :class="{ desligada: !complemento.recebeNovosClientes }">
            <img :src="chave66" alt="" />
          </span>
        </div>
        <div class="cabecalho-estimativas">
          <strong>Estimativa de geração mensal (kWh)</strong>
          <span class="espaco" />
          <span>Total anual estimado: {{ totalAnual(complemento.estimativas) }}</span>
        </div>
        <div class="meses">
          <div v-for="(mes, i) in MESES" :key="mes" class="mes">
            <span>{{ mes }}</span>
            <strong>{{ kwh(complemento.estimativas[i] ?? '') }}</strong>
          </div>
        </div>
        <AvisoCaixa tom="info" suave :icone="informacao16" class="aviso-estimativa">
          Estimativa cadastral informada pela Em Conta — não é geração medida. A fonte e o uso no
          rateio dependem do módulo de geração (R3).
        </AvisoCaixa>
      </section>
      <section class="grupo grupo--leitura">
        <h2>Demais informações</h2>
        <div class="linha">
          <span class="rotulo">Observações</span>
          <span class="valor" :class="{ 'sem-valor': !usina.observacoes }">
            {{ usina.observacoes || '—' }}
          </span>
        </div>
        <div class="linha">
          <span class="rotulo">Cadastrada em</span>
          <img :src="cadeado13" alt="" />
          <span class="valor"
            >{{ formatarData(usina.criadoEm) }} por {{ usina.criadoPor.nome }}</span
          >
        </div>
      </section>
    </div>

    <div v-if="editando" class="rodape-formulario">
      <span class="espaco" />
      <template v-if="semelhantes.length">
        <RouterLink
          class="ver-existente"
          :to="{ name: 'usina', params: { id: semelhantes[0]!.id } }"
          target="_blank"
        >
          Ver usina existente
        </RouterLink>
        <BotaoAcao @click="salvar.reset()">Voltar e revisar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="check19" @click="enviar(true)">
          Salvar mesmo assim
        </BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="cancelar">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          tipo="submit"
          form="formulario-usina"
          :icone="check19"
          :desabilitado="salvar.isPending.value"
        >
          {{ salvar.isPending.value ? 'Salvando…' : 'Salvar alterações' }}
        </BotaoAcao>
      </template>
    </div>

    <section v-if="podeHistorico && !editando" class="historico painel">
      <HistoricoUsina :usina-id="usina.id" />
    </section>

    <JanelaDescarte
      :aberta="!!respostaDescarte"
      texto="As alterações não salvas serão perdidas."
      :topo="110"
      @continuar="responderDescarte(false)"
      @descartar="responderDescarte(true)"
    />
  </div>
</template>

<style scoped>
.informacoes {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.acoes-aba {
  display: flex;
  align-items: center;
  min-height: 16px;
}

.acoes-aba p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}

.grade {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  align-items: flex-start;
}

.grupo {
  display: flex;
  flex-direction: column;
  gap: 12px;
  box-sizing: border-box;
  width: calc(50% - 8px);
  padding: 18px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
  line-height: normal;
}

.grupo--leitura {
  gap: 0;
}

.grupo--largo {
  gap: 14px;
  width: 100%;
  padding-bottom: 20px;
  box-shadow: none;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
}

.linha {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.linha--topo {
  align-items: flex-start;
}

.linha img {
  display: block;
  flex-shrink: 0;
}

.rotulo {
  flex-shrink: 0;
  width: 230px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.valor {
  flex: 1 0 0;
  min-width: 0;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.valor.sem-valor {
  color: var(--cor-texto-3);
}

.disponibilidade {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px 18px;
  border-radius: 14px;
  background: var(--cor-superficie-2);
  box-shadow:
    -4px -4px 10px rgb(255 255 255 / 90%),
    4px 4px 10px rgb(195 204 197 / 60%);
}

.disponibilidade .textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.disponibilidade strong {
  font-size: 14px;
  font-weight: 600;
}

.disponibilidade .textos span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.estado {
  margin-right: -6px;
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
}

.estado.nao {
  color: var(--cor-texto-2);
}

.chave {
  display: inline-flex;
  flex-shrink: 0;
  width: 64px;
  height: 34px;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

span.chave {
  cursor: default;
}

.chave img {
  display: block;
}

/* Só o estado ligado vem do Figma; desligado é a mesma chave espelhada e sem cor. */
.chave.desligada img {
  filter: grayscale(1);
  transform: scaleX(-1);
}

.cabecalho-estimativas {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cabecalho-estimativas strong {
  font-size: 14px;
  font-weight: 600;
}

.cabecalho-estimativas span:last-child {
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 500;
}

.meses {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.meses > * {
  box-sizing: border-box;
  width: 196px;
}

.mes {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
}

.mes span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.mes strong {
  font-size: 14px;
  font-weight: 600;
}

.aviso-estimativa {
  gap: 8px;
  padding: 9px 12px;
}

.rodape-formulario {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ver-existente {
  color: var(--cor-alerta);
  font-size: 13px;
  font-weight: 600;
}

.historico {
  padding: 20px;
}
</style>
