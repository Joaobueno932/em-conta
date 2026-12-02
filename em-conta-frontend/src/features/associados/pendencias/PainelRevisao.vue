<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useSessao } from '@/features/auth/auth-api'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import SeloContorno from '@/shared/components/SeloContorno.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import { avisar } from '@/shared/components/use-avisos'
import alerta17 from '@/shared/assets/figma/alerta-17-destaque.svg'
import alerta31 from '@/shared/assets/figma/alerta-31_2-erro.svg'
import alerta14 from '@/shared/assets/figma/alerta-14-alerta.svg'
import anel9 from '@/shared/assets/figma/anel-9-texto2.svg'
import aprovar19 from '@/shared/assets/figma/aprovar-19-branco.svg'
import arquivoCheck14 from '@/shared/assets/figma/arquivo-check-14-destaque-forte.svg'
import arquivoCheck17 from '@/shared/assets/figma/arquivo-check-17-destaque.svg'
import arquivoX14 from '@/shared/assets/figma/arquivo-x-14-erro.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import carregando18 from '@/shared/assets/figma/carregando-18-branco.svg'
import check17 from '@/shared/assets/figma/check-17-destaque.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import fechar19 from '@/shared/assets/figma/fechar-19-branco.svg'
import identidade22 from '@/shared/assets/figma/identidade-22-texto2.svg'
import lapis19 from '@/shared/assets/figma/lapis-19-branco.svg'
import pessoa17 from '@/shared/assets/figma/pessoa-17-destaque.svg'
import ponto9 from '@/shared/assets/figma/ponto-9-destaque.svg'
import relogio14 from '@/shared/assets/figma/relogio-14-texto2.svg'
import setaEsquerda19 from '@/shared/assets/figma/seta-esquerda-19-texto.svg'
import solicitar19 from '@/shared/assets/figma/solicitar-19-texto.svg'
import substituir18 from '@/shared/assets/figma/substituir-18-texto2.svg'
import upload14 from '@/shared/assets/figma/upload-14-info.svg'
import upload17 from '@/shared/assets/figma/upload-17-destaque.svg'
import upload19 from '@/shared/assets/figma/upload-19-branco.svg'
import upload31 from '@/shared/assets/figma/upload-31-destaque.svg'

import { dataHora } from '../simulacao.mock'
import { chavesPendencias } from './pendencias.mock'
import {
  aprovarDocumento,
  chavesRevisao,
  corrigirCpf,
  enviarArquivo,
  LIMITE_BYTES,
  obterRevisao,
  salvarCorrecao,
  salvarDadosUc,
  solicitarComplemento,
  TIPOS_ACEITOS,
  type DetalheRevisao,
  type SituacaoDocumento,
  type TipoTratamento,
} from './revisao.mock'
import SeloCategoria from './SeloCategoria.vue'

/**
 * Painel lateral de revisão de pendência (prancha "🪟 Associados — Pendências: painéis de
 * revisão", RV-C1 a RV-X3, lida pelo MCP figma). Abre com `?revisar=<id>` sobre a lista; o conteúdo
 * depende da categoria: correção de contato ou cadastro, documento (envio, conferência e
 * complemento), dados da UC e duplicidade de CPF. Dados de revisao.mock.ts.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const quem = computed(() => sessao.value?.nome ?? 'Usuário')

const id = computed(() => {
  const n = Number(route.query.revisar)
  return Number.isInteger(n) && n > 0 ? n : null
})
const consulta = useQuery({
  queryKey: computed(() => chavesRevisao.detalhe(id.value ?? 0)),
  queryFn: () => obterRevisao(id.value!),
  enabled: computed(() => id.value !== null),
})
const revisao = ref<DetalheRevisao | null>(null)
watch(
  () => consulta.data.value,
  (d) => (revisao.value = d ?? null),
  { immediate: true },
)
const p = computed(() => revisao.value?.pendencia)

// Estado de cada tipo de revisão; volta ao início quando outra pendência é aberta.
const valor = ref('')
const erroCampo = ref<string | null>(null)
const descartar = ref(false)
const arquivo = ref<File | null>(null)
const erroArquivo = ref<string | null>(null)
const pedindoComplemento = ref(false)
const justificativa = ref('')
const erroJustificativa = ref<string | null>(null)
const dadosUc = ref({ distribuidora: '', endereco: '', cep: '' })
const tentouSalvarUc = ref(false)
const corrigindoCpf = ref(false)
const cpfNovo = ref('')
const motivo = ref('')
const errosCpf = ref<{ cpf?: string; motivo?: string }>({})
watch(id, () => {
  valor.value = ''
  erroCampo.value = null
  descartar.value = false
  arquivo.value = null
  erroArquivo.value = null
  pedindoComplemento.value = false
  justificativa.value = ''
  tentouSalvarUc.value = false
  corrigindoCpf.value = false
  cpfNovo.value = ''
  motivo.value = ''
  errosCpf.value = {}
  acao.reset()
})
watch(
  () => revisao.value?.dadosUc,
  (d) => {
    if (d && !tentouSalvarUc.value) dadosUc.value = { ...d }
  },
  { immediate: true },
)

function fechar(forcar = false) {
  if (!forcar && revisao.value?.campo && valor.value.trim() && !resolvida.value) {
    descartar.value = true
    return
  }
  descartar.value = false
  const query = { ...route.query }
  delete query.revisar
  void router.push({ query })
}

const resolvida = computed(() => !!p.value?.resolvidaEm)

const acao = useMutation({
  mutationFn: (fazer: () => Promise<DetalheRevisao>) => fazer(),
  onSuccess: (d) => {
    revisao.value = d
    void queryClient.invalidateQueries({ queryKey: chavesPendencias.todas })
  },
})

// ——— Contato e cadastro (RV-C) ———
function validarCampo(): boolean {
  const campo = revisao.value?.campo
  const texto = valor.value.trim()
  if (!campo) return false
  if (campo.chave === 'telefone') {
    const digitos = texto.replace(/\D/g, '').length
    erroCampo.value =
      digitos === 10 || digitos === 11 ? null : 'Telefone incompleto. Informe DDD + 8 ou 9 dígitos.'
  } else if (campo.chave === 'email') {
    erroCampo.value = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(texto) ? null : 'Informe um e-mail válido.'
  } else {
    erroCampo.value = texto.length >= 8 ? null : 'Informe o endereço completo.'
  }
  return !erroCampo.value
}

function salvarCampo() {
  if (!validarCampo() || !id.value || !p.value) return
  const pendencia = p.value
  const campo = revisao.value!.campo!
  acao.mutate(() => salvarCorrecao(id.value!, valor.value.trim(), quem.value), {
    onSuccess: () => {
      avisar(
        'Pendência resolvida',
        `${pendencia.associado} · ${campo.rotulo.toLowerCase()} atualizado. Registro adicionado ao histórico.`,
        { name: 'pendencias', query: { aba: 'resolvidas', destaque: String(pendencia.id) } },
      )
      fechar(true)
    },
  })
}

// ——— Documento (RV-D) ———
const SELO_DOCUMENTO: Record<
  SituacaoDocumento,
  { rotulo: string; tom: 'neutro' | 'info' | 'destaque' | 'alerta'; icone: string }
> = {
  SOLICITADO: { rotulo: 'Solicitado', tom: 'neutro', icone: relogio14 },
  RECEBIDO: { rotulo: 'Arquivo recebido', tom: 'info', icone: upload14 },
  CONFERIDO: { rotulo: 'Conferido', tom: 'destaque', icone: arquivoCheck14 },
  COMPLEMENTO: { rotulo: 'Complemento solicitado', tom: 'alerta', icone: alerta14 },
}
const seletor = ref<HTMLInputElement | null>(null)
const arrastando = ref(false)

function escolher(lista: FileList | null | undefined) {
  const escolhido = lista?.[0]
  if (!escolhido) return
  if (!TIPOS_ACEITOS.includes(escolhido.type) || escolhido.size > LIMITE_BYTES) {
    arquivo.value = null
    erroArquivo.value = `“${escolhido.name}” não é suportado. Envie PDF, JPG ou PNG com até 10 MB.`
  } else {
    arquivo.value = escolhido
    erroArquivo.value = null
  }
}

function soltar(evento: DragEvent) {
  arrastando.value = false
  escolher(evento.dataTransfer?.files)
}

function enviar() {
  if (!arquivo.value || !id.value) return
  const escolhido = arquivo.value
  acao.mutate(() => enviarArquivo(id.value!, escolhido, quem.value), {
    onSuccess: () => (arquivo.value = null),
  })
}

function substituir() {
  if (!revisao.value?.documento) return
  revisao.value = {
    ...revisao.value,
    documento: { ...revisao.value.documento, situacao: 'SOLICITADO', arquivo: null, aviso: null },
  }
}

function enviarComplemento() {
  if (!justificativa.value.trim()) {
    erroJustificativa.value = 'Informe a justificativa.'
    return
  }
  erroJustificativa.value = null
  acao.mutate(() => solicitarComplemento(id.value!, justificativa.value.trim(), quem.value), {
    onSuccess: () => (pedindoComplemento.value = false),
  })
}

// ——— UC (RV-U) ———
const errosUc = computed(() =>
  tentouSalvarUc.value
    ? {
        distribuidora: dadosUc.value.distribuidora.trim()
          ? null
          : 'Campo obrigatório para esta UC.',
        endereco: dadosUc.value.endereco.trim() ? null : 'Campo obrigatório para esta UC.',
        cep: dadosUc.value.cep.trim() ? null : 'Campo obrigatório para esta UC.',
      }
    : { distribuidora: null, endereco: null, cep: null },
)
function salvarUc() {
  tentouSalvarUc.value = true
  if (Object.values(errosUc.value).some(Boolean)) return
  acao.mutate(() => salvarDadosUc(id.value!, { ...dadosUc.value }, quem.value))
}

// ——— Duplicidade (RV-X) ———
function salvarCpf() {
  const digitos = cpfNovo.value.replace(/\D/g, '').length
  errosCpf.value = {
    cpf: digitos === 11 || /\*/.test(cpfNovo.value) ? undefined : 'Informe os 11 dígitos do CPF.',
    motivo: motivo.value.trim()
      ? undefined
      : 'Obrigatório para alterar documento de identificação.',
  }
  if (errosCpf.value.cpf || errosCpf.value.motivo) return
  acao.mutate(() => corrigirCpf(id.value!, cpfNovo.value.trim(), quem.value), {
    onSuccess: () => (corrigindoCpf.value = false),
  })
}

const ICONE_EVENTO: Record<TipoTratamento, string> = {
  IDENTIFICADA: alerta17,
  ATRIBUIDA: pessoa17,
  ARQUIVO: upload17,
  CONFERIDO: arquivoCheck17,
  COMPLEMENTO: alerta17,
  ATUALIZADO: check17,
}

const SELO_UC = {
  FATURANDO: { rotulo: 'Faturando', tom: 'destaque' },
  EM_CONTRATACAO: { rotulo: 'Em contratação', tom: 'neutro' },
} as const
</script>

<template>
  <JanelaFigma
    :aberta="id !== null"
    lateral
    titulo="Revisar pendência"
    :subtitulo="p?.descricao"
    @fechar="fechar()"
  >
    <p v-if="consulta.isPending.value" class="texto-secundario" role="status">Carregando…</p>
    <template v-else-if="revisao && p">
      <dl class="resumo">
        <div>
          <dt>Associado</dt>
          <dd>{{ revisao.associadoResumo }}</dd>
        </div>
        <div>
          <dt>Registro afetado</dt>
          <dd>{{ revisao.registroAfetado }}</dd>
        </div>
        <div>
          <dt>Categoria</dt>
          <dd><SeloCategoria :categoria="p.categoria" /></dd>
        </div>
        <div>
          <dt>Identificada em</dt>
          <dd>{{ revisao.identificacao }}</dd>
        </div>
        <div>
          <dt>Responsável</dt>
          <dd>{{ p.responsavel }}</dd>
        </div>
      </dl>

      <!-- RV-C: correção de contato ou cadastro -->
      <section v-if="revisao.campo" class="secao" aria-labelledby="secao-correcao">
        <h3 id="secao-correcao">Corrigir informação</h3>
        <AvisoCaixa
          v-if="acao.isError.value"
          tom="erro"
          compacto
          acao="Tentar novamente"
          @acao="salvarCampo"
        >
          Não foi possível salvar a correção. Nenhum dado foi alterado.
        </AvisoCaixa>
        <p class="valor-atual">
          Valor atual:
          <strong>{{ revisao.campo.valorAtual ?? 'não informado' }}</strong>
        </p>
        <CampoEntrada
          v-model="valor"
          :rotulo="revisao.campo.rotulo"
          obrigatorio
          :tipo="
            revisao.campo.chave === 'telefone'
              ? 'tel'
              : revisao.campo.chave === 'email'
                ? 'email'
                : 'text'
          "
          :ajuda="revisao.campo.ajuda"
          :erro="erroCampo"
          autofoco
          @blur="valor.trim() && validarCampo()"
        />
      </section>

      <!-- RV-D: documento -->
      <section v-if="revisao.documento" class="secao" aria-labelledby="secao-documento">
        <h3 id="secao-documento">Documento solicitado</h3>
        <div class="documento">
          <img :src="identidade22" alt="" />
          <span class="textos">
            <strong>{{ revisao.documento.titulo }}</strong>
            <span>{{ revisao.documento.descricao }}</span>
          </span>
          <SeloEstado
            v-if="erroArquivo && revisao.documento.situacao === 'SOLICITADO'"
            rotulo="Arquivo inválido"
            tom="erro"
            :icone="arquivoX14"
          />
          <SeloEstado
            v-else
            :rotulo="SELO_DOCUMENTO[revisao.documento.situacao].rotulo"
            :tom="SELO_DOCUMENTO[revisao.documento.situacao].tom"
            :icone="SELO_DOCUMENTO[revisao.documento.situacao].icone"
          />
        </div>
        <template v-if="revisao.documento.situacao === 'SOLICITADO'">
          <label
            class="zona-arquivo"
            :class="{ erro: erroArquivo, arrastando }"
            @dragover.prevent="arrastando = true"
            @dragleave="arrastando = false"
            @drop.prevent="soltar"
          >
            <input
              ref="seletor"
              type="file"
              accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
              class="visualmente-oculto"
              @change="escolher(($event.target as HTMLInputElement).files)"
            />
            <img :src="erroArquivo ? alerta31 : upload31" alt="" />
            <strong>
              {{
                erroArquivo
                  ? 'Formato não suportado. Envie um arquivo PDF, JPG ou PNG.'
                  : 'Arraste o arquivo aqui ou clique para selecionar'
              }}
            </strong>
            <span>{{ arquivo ? arquivo.name : 'PDF, JPG ou PNG — até 10 MB' }}</span>
          </label>
          <AvisoCaixa v-if="erroArquivo" tom="erro" compacto>{{ erroArquivo }}</AvisoCaixa>
          <p v-else class="nota">
            PDF, JPG ou PNG · até 10 MB · conteúdo visível apenas a perfis com acesso a documentos.
          </p>
        </template>
        <template v-else-if="revisao.documento.arquivo">
          <div class="previa-arquivo">
            <span class="miniatura" aria-hidden="true">
              <span v-for="(l, i) in [40, 60, 60, 60, 60]" :key="i" :style="{ width: `${l}px` }" />
            </span>
            <span class="textos">
              <strong>{{ revisao.documento.arquivo.nome }}</strong>
              <span>
                {{ revisao.documento.arquivo.tamanho }} · enviado por
                {{ revisao.documento.arquivo.enviadoPor }} em
                {{ dataHora(revisao.documento.arquivo.em) }}
              </span>
              <a
                v-if="revisao.documento.arquivo.url"
                :href="revisao.documento.arquivo.url"
                target="_blank"
                rel="noopener"
                class="link"
              >
                Abrir prévia
              </a>
            </span>
            <button
              v-if="revisao.documento.situacao === 'RECEBIDO' && !pedindoComplemento"
              type="button"
              class="botao-icone"
              aria-label="Substituir arquivo"
              title="Substituir arquivo"
              @click="substituir"
            >
              <img :src="substituir18" alt="" />
            </button>
            <img v-else :src="substituir18" alt="" class="inativo" />
          </div>
          <template v-if="revisao.documento.situacao === 'RECEBIDO'">
            <template v-if="pedindoComplemento">
              <div class="secao">
                <h3>Solicitar complemento</h3>
                <CampoEntrada
                  v-model="justificativa"
                  rotulo="Justificativa"
                  obrigatorio
                  ajuda="Obrigatória. Fica registrada no histórico do associado."
                  :erro="erroJustificativa"
                  autofoco
                />
              </div>
            </template>
            <template v-else>
              <AvisoCaixa tom="info" compacto>
                Arquivo recebido ainda não é documento conferido. A pendência só é resolvida após a
                conferência.
              </AvisoCaixa>
              <div class="secao">
                <h3>Conferência</h3>
                <p class="pergunta">O documento está legível, válido e pertence ao associado?</p>
              </div>
            </template>
          </template>
          <AvisoCaixa
            v-else-if="revisao.documento.aviso"
            :tom="revisao.documento.situacao === 'CONFERIDO' ? 'sucesso' : 'alerta'"
            compacto
          >
            {{ revisao.documento.aviso }}
          </AvisoCaixa>
        </template>
      </section>

      <!-- RV-U: dados da UC -->
      <template v-if="revisao.ucs">
        <section class="secao" aria-labelledby="secao-ucs">
          <h3 id="secao-ucs">Unidades consumidoras do associado</h3>
          <div
            v-for="uc in revisao.ucs"
            :key="uc.numero"
            class="uc"
            :class="{ afetada: uc.afetada }"
          >
            <span class="textos">
              <strong>{{ uc.nome }} · UC {{ uc.numero }}</strong>
              <span>{{ uc.afetada ? 'UC afetada pela pendência' : 'Não será alterada' }}</span>
            </span>
            <SeloContorno :rotulo="SELO_UC[uc.situacao].rotulo" :tom="SELO_UC[uc.situacao].tom" />
          </div>
        </section>
        <section class="secao" aria-labelledby="secao-dados-uc">
          <h3 id="secao-dados-uc">
            Editar dados da UC {{ revisao.ucs.find((u) => u.afetada)?.numero }}
          </h3>
          <AvisoCaixa v-if="revisao.aviso" tom="sucesso" compacto>{{ revisao.aviso }}</AvisoCaixa>
          <AvisoCaixa
            v-if="acao.isError.value"
            tom="erro"
            compacto
            acao="Tentar novamente"
            @acao="salvarUc"
          >
            Não foi possível salvar a correção. Nenhum dado foi alterado.
          </AvisoCaixa>
          <CampoEntrada
            v-model="dadosUc.distribuidora"
            rotulo="Distribuidora"
            obrigatorio
            :erro="errosUc.distribuidora"
          />
          <CampoEntrada
            v-model="dadosUc.endereco"
            rotulo="Endereço da instalação"
            obrigatorio
            :erro="errosUc.endereco"
          />
          <CampoEntrada v-model="dadosUc.cep" rotulo="CEP" obrigatorio :erro="errosUc.cep" />
        </section>
      </template>

      <!-- RV-X: duplicidade -->
      <template v-if="revisao.conflito">
        <AvisoCaixa v-if="revisao.aviso" tom="sucesso" compacto>{{ revisao.aviso }}</AvisoCaixa>
        <section v-if="!corrigindoCpf" class="secao" aria-labelledby="secao-conflito">
          <h3 id="secao-conflito">Registros em conflito</h3>
          <div class="comparacao">
            <div v-for="c in revisao.conflito" :key="c.titulo" class="cadastro">
              <span class="titulo-cadastro">{{ c.titulo }}</span>
              <strong>{{ c.nome }}</strong>
              <span class="cpf" :class="{ conflito: c.conflito }">CPF {{ c.cpf }}</span>
              <span class="miudo">Cadastrado em {{ c.cadastradoEm }}</span>
              <span class="situacao-cliente">
                <img :src="c.situacao === 'Ativo' ? ponto9 : anel9" alt="" />
                {{ c.situacao }}
              </span>
              <span class="miudo">{{ c.ucs }} {{ c.ucs === 1 ? 'UC' : 'UCs' }}</span>
              <RouterLink :to="{ name: 'associados', query: { busca: c.nome } }" class="link">
                Abrir cadastro
              </RouterLink>
            </div>
          </div>
        </section>
        <AvisoCaixa v-if="!revisao.aviso && !corrigindoCpf" tom="alerta" compacto>
          Nenhum registro será mesclado, excluído ou sobrescrito automaticamente. A unificação de
          cadastros depende de política ainda não aprovada.
        </AvisoCaixa>
        <section v-if="corrigindoCpf" class="secao" aria-labelledby="secao-cpf">
          <h3 id="secao-cpf">Corrigir CPF deste cadastro</h3>
          <AvisoCaixa
            v-if="acao.isError.value"
            tom="erro"
            compacto
            acao="Tentar novamente"
            @acao="salvarCpf"
          >
            Não foi possível salvar a correção. Nenhum dado foi alterado.
          </AvisoCaixa>
          <p class="valor-atual">
            Valor atual: <strong>{{ revisao.conflito[0]?.cpf }}</strong>
          </p>
          <CampoEntrada
            v-model="cpfNovo"
            rotulo="CPF correto"
            obrigatorio
            ajuda="Conferido com o documento de identificação. Valor completo visível apenas durante a edição."
            :erro="errosCpf.cpf"
            autofoco
          />
          <CampoEntrada
            v-model="motivo"
            rotulo="Motivo da correção"
            obrigatorio
            ajuda="Obrigatório para alterar documento de identificação."
            :erro="errosCpf.motivo"
          />
        </section>
      </template>

      <section class="secao" aria-labelledby="secao-historico">
        <h3 id="secao-historico">Histórico do tratamento</h3>
        <ol class="eventos">
          <li v-for="e in revisao.eventos" :key="e.em + e.titulo">
            <span class="ponto"><img :src="ICONE_EVENTO[e.tipo]" alt="" /></span>
            <span class="textos">
              <strong>{{ e.titulo }}</strong>
              <span>{{ e.detalhe }}</span>
            </span>
            <time :datetime="e.em">{{ dataHora(e.em) }}</time>
          </li>
        </ol>
      </section>
    </template>

    <template #rodape>
      <template v-if="revisao">
        <!-- Já resolvida (RV-D5, RV-U2, RV-X3) ou complemento pedido (RV-D6): só fechar. -->
        <template v-if="resolvida || revisao.documento?.situacao === 'COMPLEMENTO'">
          <span class="espaco" />
          <BotaoAcao variante="primario" :icone="check19" @click="fechar(true)">Fechar</BotaoAcao>
        </template>
        <template v-else-if="revisao.campo">
          <BotaoAcao :desabilitado="acao.isPending.value" class="cancelar" @click="fechar()">
            Cancelar
          </BotaoAcao>
          <span class="espaco" />
          <BotaoAcao
            variante="primario"
            :icone="
              acao.isPending.value ? carregando18 : acao.isError.value ? atualizar19 : check19
            "
            :desabilitado="acao.isPending.value"
            @click="salvarCampo"
          >
            {{
              acao.isPending.value
                ? 'Salvando…'
                : acao.isError.value
                  ? 'Tentar novamente'
                  : 'Salvar correção'
            }}
          </BotaoAcao>
        </template>
        <template v-else-if="revisao.documento?.situacao === 'SOLICITADO'">
          <BotaoAcao @click="fechar(true)">Cancelar</BotaoAcao>
          <span class="espaco" />
          <BotaoAcao
            v-if="erroArquivo"
            variante="primario"
            :icone="upload19"
            @click="seletor?.click()"
          >
            Selecionar outro arquivo
          </BotaoAcao>
          <BotaoAcao
            v-else
            variante="primario"
            :icone="upload19"
            :desabilitado="!arquivo || acao.isPending.value"
            class="enviar-arquivo"
            @click="enviar"
          >
            Enviar arquivo
          </BotaoAcao>
        </template>
        <template v-else-if="revisao.documento && pedindoComplemento">
          <BotaoAcao :icone="setaEsquerda19" @click="pedindoComplemento = false">Voltar</BotaoAcao>
          <span class="espaco" />
          <BotaoAcao
            variante="primario"
            :icone="enviar19"
            :desabilitado="acao.isPending.value"
            @click="enviarComplemento"
          >
            Enviar solicitação
          </BotaoAcao>
        </template>
        <template v-else-if="revisao.documento">
          <span class="espaco" />
          <BotaoAcao :icone="solicitar19" @click="pedindoComplemento = true">
            Solicitar complemento
          </BotaoAcao>
          <BotaoAcao
            variante="primario"
            :icone="aprovar19"
            :desabilitado="acao.isPending.value"
            @click="acao.mutate(() => aprovarDocumento(id!, quem))"
          >
            Aprovar documento
          </BotaoAcao>
        </template>
        <template v-else-if="revisao.ucs">
          <BotaoAcao @click="fechar(true)">Cancelar</BotaoAcao>
          <span class="espaco" />
          <BotaoAcao
            variante="primario"
            :icone="check19"
            :desabilitado="acao.isPending.value"
            @click="salvarUc"
          >
            Salvar dados da UC
          </BotaoAcao>
        </template>
        <template v-else-if="revisao.conflito && corrigindoCpf">
          <BotaoAcao :icone="setaEsquerda19" @click="corrigindoCpf = false">Voltar</BotaoAcao>
          <span class="espaco" />
          <BotaoAcao
            variante="primario"
            :icone="check19"
            :desabilitado="acao.isPending.value"
            @click="salvarCpf"
          >
            Salvar correção
          </BotaoAcao>
        </template>
        <template v-else-if="revisao.conflito">
          <BotaoAcao @click="fechar(true)">Cancelar</BotaoAcao>
          <span class="espaco" />
          <BotaoAcao variante="primario" :icone="lapis19" @click="corrigindoCpf = true">
            Corrigir CPF deste cadastro
          </BotaoAcao>
        </template>
      </template>
    </template>
  </JanelaFigma>

  <!-- RV-C6 -->
  <JanelaFigma :aberta="descartar" titulo="Descartar correção?" @fechar="descartar = false">
    <p class="aviso-descartar">
      O {{ revisao?.campo?.rotulo.toLowerCase() }} informado não será salvo e a pendência continuará
      em aberto.
    </p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="descartar = false">Continuar editando</BotaoAcao>
      <BotaoAcao variante="perigo" :icone="fechar19" @click="((valor = ''), fechar(true))">
        Descartar
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.resumo {
  margin: 0;
  padding: 4px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
  font-size: 13px;
}

.resumo > div {
  display: flex;
  align-items: center;
  padding: 8px 0;
}

.resumo > div:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

.resumo dt {
  flex: 0 0 150px;
  color: var(--cor-texto-2);
}

.resumo dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  font-weight: 500;
}

.secao {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.secao h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  line-height: normal;
}

.valor-atual {
  display: flex;
  gap: 8px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.valor-atual strong {
  color: var(--cor-erro-icone);
  font-weight: 500;
}

.documento,
.previa-arquivo,
.uc {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
}

.documento img,
.previa-arquivo img,
.zona-arquivo img,
.ponto img,
.situacao-cliente img,
.botao-icone img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.textos strong {
  font-size: 14px;
  font-weight: 500;
}

.textos > span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.zona-arquivo {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 28px 0;
  border: 1.5px dashed var(--cor-destaque-borda);
  border-radius: 10px;
  background: #f6fbf7;
  font-weight: 400;
  cursor: pointer;
}

.zona-arquivo.arrastando {
  border-color: var(--cor-destaque);
}

.zona-arquivo:has(input:focus-visible) {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.zona-arquivo strong {
  font-size: 15px;
  font-weight: 500;
}

.zona-arquivo span,
.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.zona-arquivo.erro {
  border-color: var(--cor-erro-icone);
  background: var(--cor-erro-fundo);
}

.zona-arquivo.erro strong {
  color: var(--cor-erro-icone);
}

.previa-arquivo {
  gap: 14px;
  padding: 12px;
  background: var(--cor-fundo);
}

.miniatura {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 4px;
  background: var(--cor-superficie);
}

.miniatura span {
  height: 5px;
  border-radius: 2px;
  background: #dde1dd;
}

.link {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
  text-decoration: underline;
}

.botao-icone {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.inativo {
  opacity: 0;
}

.pergunta {
  margin: 0;
  font-size: 13px;
}

.uc {
  gap: 10px;
  padding: 10px 14px;
  border-radius: 8px;
}

/* Borda âmbar literal do quadro RV-U1 (sem variável no protótipo). */
.uc.afetada {
  border-color: #e7c77a;
  background: var(--cor-alerta-suave);
}

.uc.afetada .textos > span {
  color: var(--cor-alerta);
}

.comparacao {
  display: flex;
  gap: 12px;
}

.cadastro {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  min-width: 0;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
}

.titulo-cadastro {
  color: var(--cor-texto-2);
  font-size: 11px;
  font-weight: 600;
}

.cadastro strong {
  font-size: 14px;
  font-weight: 600;
}

.cpf {
  font-size: 13px;
}

.cpf.conflito {
  color: var(--cor-erro-icone);
}

.miudo {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.situacao-cliente {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}

.cadastro .link {
  font-size: 13px;
}

.eventos {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}

.eventos li {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding: 10px 0;
}

.eventos li:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

.ponto {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 16px;
  background: var(--cor-destaque-suave);
}

.eventos .textos > span {
  font-size: 13px;
}

.eventos time {
  flex-shrink: 0;
  color: var(--cor-texto-3);
  font-size: 12px;
}

.espaco {
  flex: 1 0 0;
}

/* RV-C4: Cancelar desabilitado enquanto salva. */
.cancelar:disabled {
  border-color: var(--cor-borda);
  background: var(--cor-superficie-2);
  color: var(--cor-texto-3);
  opacity: 0.85;
}

/* RV-D1: "Enviar arquivo" fica cinza até haver arquivo. */
.enviar-arquivo:disabled {
  background: #c9d3cc;
  opacity: 0.85;
}

.aviso-descartar {
  margin: 0;
  font-size: 14px;
}

.texto-secundario {
  margin: 0;
  color: var(--cor-texto-2);
}
</style>
