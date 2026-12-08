<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import { avisar } from '@/shared/components/use-avisos'
import alerta17 from '@/shared/assets/figma/alerta-17-destaque.svg'
import alerta31 from '@/shared/assets/figma/alerta-31_2-erro.svg'
import arquivoCheck17 from '@/shared/assets/figma/arquivo-check-17-destaque.svg'
import arquivoX14 from '@/shared/assets/figma/arquivo-x-14-erro.svg'
import carregando18 from '@/shared/assets/figma/carregando-18-branco.svg'
import check17 from '@/shared/assets/figma/check-17-destaque.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import identidade22 from '@/shared/assets/figma/identidade-22-texto2.svg'
import lapis19 from '@/shared/assets/figma/lapis-19-branco.svg'
import pessoa17 from '@/shared/assets/figma/pessoa-17-destaque.svg'
import relogio14 from '@/shared/assets/figma/relogio-14-texto2.svg'
import upload19 from '@/shared/assets/figma/upload-19-branco.svg'
import upload31 from '@/shared/assets/figma/upload-31-destaque.svg'

import { listarEquipe } from '../cadastro/cadastro-api'
import { dataHora } from '../simulacao.mock'
import {
  adicionarMeioDeContato,
  atribuirPendencia,
  chavesPendencias,
  corrigirDocumento,
  enviarDocumentoFaltante,
  LIMITE_BYTES,
  obterRevisao,
  resolverPendencia,
  TIPOS_ACEITOS,
  type Revisao,
} from './pendencias-api'
import SeloCategoria from './SeloCategoria.vue'

/**
 * Painel lateral de revisão de pendência (prancha "🪟 Associados — Pendências: painéis de
 * revisão", RV-C1 a RV-X3, lida pelo MCP figma), sobre a API (M7). Abre com `?revisar=<id>` sobre a
 * lista. Pendência automática fecha sozinha quando o cadastro é corrigido aqui: sem meio de contato
 * (RV-C, cadastra o telefone ou o e-mail) e documento obrigatório faltando (RV-D, envia o arquivo).
 * Duplicidade (RV-X) mostra os dois cadastros e permite corrigir o CPF/CNPJ — só aqui, com
 * `pendencias:tratar` e registro no histórico — ou resolver com motivo. A manual é resolvida com
 * motivo; a de cadastro também aceita a correção do documento.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()
const { data: sessao } = useSessao()
const podeTratar = computed(() => temPermissao(sessao.value, 'pendencias:tratar'))

const id = computed(() => {
  const n = Number(route.query.revisar)
  return Number.isInteger(n) && n > 0 ? n : null
})
const consulta = useQuery({
  queryKey: computed(() => chavesPendencias.detalhe(id.value ?? 0)),
  queryFn: () => obterRevisao(http, id.value!),
  enabled: computed(() => id.value !== null),
})
const revisao = ref<Revisao | null>(null)
watch(
  () => consulta.data.value,
  (d) => (revisao.value = d ?? null),
  { immediate: true },
)
const p = computed(() => revisao.value?.pendencia)
const resolvida = computed(() => !!p.value?.resolvidaEm)
const semContato = computed(() => p.value?.regra === 'SEM_MEIO_DE_CONTATO')
const documentoFaltante = computed(() => p.value?.regra === 'DOCUMENTO_OBRIGATORIO')
const duplicidade = computed(() => p.value?.categoria === 'DUPLICIDADE')
/**
 * Resolver com motivo: manual, documento duplicado, revisão de cobrança ou pedido do cliente pelo app (as demais
 * automáticas fecham sozinhas).
 */
const RESOLVIDAS_COM_MOTIVO = ['DOCUMENTO_DUPLICADO', 'REVISAO_COBRANCA', 'ALTERACAO_CLIENTE']
const resolveComMotivo = computed(
  () => !!p.value && (!p.value.automatica || RESOLVIDAS_COM_MOTIVO.includes(p.value.regra ?? '')),
)
const corrigeDocumento = computed(
  () =>
    p.value?.regra !== 'ALTERACAO_CLIENTE' &&
    (p.value?.categoria === 'DUPLICIDADE' || p.value?.categoria === 'CADASTRO'),
)

const valor = ref('')
const erroCampo = ref<string | null>(null)
const arquivo = ref<File | null>(null)
const erroArquivo = ref<string | null>(null)
const motivo = ref('')
const corrigindo = ref(false)
const documentoNovo = ref('')
const responsavel = ref('')
watch(id, () => {
  valor.value = ''
  erroCampo.value = null
  arquivo.value = null
  erroArquivo.value = null
  motivo.value = ''
  corrigindo.value = false
  documentoNovo.value = ''
  acao.reset()
})
watch(p, (pend) => (responsavel.value = pend?.responsavelId ? String(pend.responsavelId) : ''), {
  immediate: true,
})
const equipe = useQuery({
  queryKey: ['pendencias', 'opcoes', 'equipe'],
  queryFn: () => listarEquipe(http),
  enabled: computed(() => id.value !== null && podeTratar.value),
})
const opcoesResponsavel = computed(() => [
  { valor: '', rotulo: 'Sem responsável' },
  ...(equipe.data.value ?? []).map((u) => ({ valor: String(u.id), rotulo: u.nome })),
])

function fechar() {
  const query = { ...route.query }
  delete query.revisar
  void router.push({ query })
}

const acao = useMutation({
  mutationFn: (fazer: () => Promise<Revisao>) => fazer(),
  onSuccess: (d) => {
    revisao.value = d
    void queryClient.invalidateQueries({ queryKey: chavesPendencias.todas })
    if (d.pendencia.resolvidaEm)
      avisar('Pendência resolvida', `${d.pendencia.associado} · ${d.pendencia.descricao}`, {
        name: 'pendencias',
        query: { aba: 'resolvidas', destaque: String(d.pendencia.id) },
      })
  },
})
const errosApi = computed(() => camposDoErro(acao.error.value))
const erroAcao = computed(() => {
  const erro = acao.error.value
  if (!erro || Object.keys(errosApi.value).length) return ''
  return codigoDoErro(erro) === 'CONFLITO_CONCORRENTE'
    ? 'A pendência mudou desde que o painel foi aberto. Feche e abra de novo.'
    : describeApiError(erro)
})

// ——— Sem meio de contato (RV-C) ———
function salvarContato() {
  const texto = valor.value.trim()
  const email = texto.includes('@')
  const digitos = texto.replace(/\D/g, '').length
  erroCampo.value = email
    ? /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(texto)
      ? null
      : 'Informe um e-mail válido.'
    : digitos === 10 || digitos === 11
      ? null
      : 'Informe o telefone com DDD (10 ou 11 dígitos) ou um e-mail.'
  if (erroCampo.value || !p.value) return
  const pendencia = p.value
  acao.mutate(() => adicionarMeioDeContato(http, pendencia, texto))
}

// ——— Documento obrigatório (RV-D) ———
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
  if (!arquivo.value || !p.value) return
  const escolhido = arquivo.value
  const pendencia = p.value
  acao.mutate(() => enviarDocumentoFaltante(http, pendencia, escolhido), {
    onSuccess: () => (arquivo.value = null),
  })
}

// ——— Resolução com motivo, correção de CPF/CNPJ e atribuição ———
function resolver() {
  if (!p.value || !motivo.value.trim()) return
  const pendencia = p.value
  acao.mutate(() => resolverPendencia(http, pendencia, motivo.value.trim()))
}
function corrigir() {
  if (!p.value || !documentoNovo.value.trim() || !motivo.value.trim()) return
  const pendencia = p.value
  acao.mutate(() =>
    corrigirDocumento(http, pendencia, documentoNovo.value.trim(), motivo.value.trim()),
  )
}
function atribuir() {
  if (!p.value) return
  const pendencia = p.value
  acao.mutate(() =>
    atribuirPendencia(http, pendencia, responsavel.value ? Number(responsavel.value) : null),
  )
}

const ICONE_EVENTO: Record<string, string> = {
  IDENTIFICADA: alerta17,
  ATRIBUIDA: pessoa17,
  DOCUMENTO_CORRIGIDO: check17,
  RESOLVIDA: arquivoCheck17,
  RESOLVIDA_PELO_SISTEMA: arquivoCheck17,
}
const TITULO_EVENTO: Record<string, string> = {
  IDENTIFICADA: 'Pendência identificada',
  ATRIBUIDA: 'Responsável alterado',
  DOCUMENTO_CORRIGIDO: 'CPF/CNPJ corrigido',
  RESOLVIDA: 'Pendência resolvida',
  RESOLVIDA_PELO_SISTEMA: 'Resolvida pelo sistema',
}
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
    <AvisoCaixa v-else-if="consulta.isError.value" tom="erro" compacto>
      {{ describeApiError(consulta.error.value) }}
    </AvisoCaixa>
    <template v-else-if="revisao && p">
      <dl class="resumo">
        <div>
          <dt>Associado</dt>
          <dd>
            <RouterLink :to="{ name: 'associado', params: { id: p.associadoId } }" class="link">
              {{ p.associado }}
            </RouterLink>
            · {{ p.tipo }}
          </dd>
        </div>
        <div>
          <dt>Categoria</dt>
          <dd><SeloCategoria :categoria="p.categoria" /></dd>
        </div>
        <div>
          <dt>Identificada em</dt>
          <dd>
            {{ dataHora(p.identificadaEm) }} ·
            {{ p.automatica ? 'regra automática' : 'abertura manual' }}
          </dd>
        </div>
        <div>
          <dt>Responsável</dt>
          <dd>{{ p.responsavel }}</dd>
        </div>
      </dl>

      <AvisoCaixa v-if="erroAcao" tom="erro" compacto>{{ erroAcao }}</AvisoCaixa>
      <AvisoCaixa v-if="resolvida" tom="sucesso" compacto>
        Resolvida em {{ dataHora(p.resolvidaEm!) }} por {{ p.resolvidaPor
        }}{{ p.resolucao ? ` · ${p.resolucao}` : '' }}
      </AvisoCaixa>

      <template v-if="!resolvida && podeTratar">
        <!-- RV-C: sem meio de contato -->
        <section v-if="semContato" class="secao" aria-labelledby="secao-correcao">
          <h3 id="secao-correcao">Informar meio de contato</h3>
          <p class="valor-atual">Valor atual: <strong>nenhum contato</strong></p>
          <CampoEntrada
            v-model="valor"
            rotulo="Telefone ou e-mail"
            obrigatorio
            ajuda="Cadastra um contato com o nome do associado; a pendência fecha sozinha."
            :erro="erroCampo"
            autofoco
          />
        </section>

        <!-- RV-D: documento obrigatório -->
        <section v-if="documentoFaltante" class="secao" aria-labelledby="secao-documento">
          <h3 id="secao-documento">Documento solicitado</h3>
          <div class="documento">
            <img :src="identidade22" alt="" />
            <span class="textos">
              <strong>{{ p.descricao.replace(/ ausente$/, '') }}</strong>
              <span
                >Obrigatório para {{ p.tipo === 'PF' ? 'pessoa física' : 'pessoa jurídica' }}</span
              >
            </span>
            <SeloEstado
              v-if="erroArquivo"
              rotulo="Arquivo inválido"
              tom="erro"
              :icone="arquivoX14"
            />
            <SeloEstado v-else rotulo="Solicitado" tom="neutro" :icone="relogio14" />
          </div>
          <label
            class="zona-arquivo"
            :class="{ erro: erroArquivo, arrastando }"
            @dragover.prevent="arrastando = true"
            @dragleave="arrastando = false"
            @drop.prevent="soltar"
          >
            <input
              type="file"
              accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
              class="visualmente-oculto"
              aria-label="Arquivo do documento"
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
            O arquivo entra nos documentos do associado; a pendência fecha sozinha.
          </p>
        </section>

        <!-- RV-X: duplicidade -->
        <section v-if="duplicidade" class="secao" aria-labelledby="secao-conflito">
          <h3 id="secao-conflito">Registros em conflito</h3>
          <div class="comparacao">
            <div v-for="c in revisao.detalhe.cadastros" :key="c.id" class="cadastro">
              <span class="titulo-cadastro">
                {{ c.id === p.associadoId ? 'Este cadastro' : 'Outro cadastro' }}
              </span>
              <strong>{{ c.nome }}</strong>
              <span class="cpf" :class="{ conflito: true }">{{ c.documentoMascarado }}</span>
              <span class="miudo">Cadastrado em {{ dataHora(c.cadastradoEm) }}</span>
              <span class="miudo">{{ c.ucs }} {{ c.ucs === 1 ? 'UC' : 'UCs' }}</span>
              <RouterLink :to="{ name: 'associado', params: { id: c.id } }" class="link">
                Abrir cadastro
              </RouterLink>
            </div>
          </div>
          <AvisoCaixa tom="alerta" compacto>
            Nenhum registro é mesclado, excluído ou sobrescrito automaticamente.
          </AvisoCaixa>
        </section>

        <section v-if="corrigindo" class="secao" aria-labelledby="secao-cpf">
          <h3 id="secao-cpf">Corrigir CPF/CNPJ deste cadastro</h3>
          <CampoEntrada
            v-model="documentoNovo"
            :rotulo="p.tipo === 'PF' ? 'CPF correto' : 'CNPJ correto'"
            obrigatorio
            ajuda="Conferido com o documento de identificação. Fica no histórico do associado (mascarado)."
            :erro="errosApi.documento"
            autofoco
          />
        </section>
        <section v-if="resolveComMotivo || corrigindo" class="secao" aria-labelledby="secao-motivo">
          <h3 id="secao-motivo">{{ corrigindo ? 'Motivo da correção' : 'Resolver pendência' }}</h3>
          <CampoEntrada
            v-model="motivo"
            rotulo="Motivo"
            obrigatorio
            :maximo="500"
            ajuda="Fica registrado no tratamento da pendência."
            :erro="errosApi.motivo"
          />
        </section>

        <section class="secao" aria-labelledby="secao-responsavel">
          <h3 id="secao-responsavel">Responsável</h3>
          <div class="linha-responsavel">
            <CampoEscolhaFiltro
              v-model="responsavel"
              rotulo="Responsável"
              :opcoes="opcoesResponsavel"
              formulario
            />
            <BotaoAcao
              :desabilitado="acao.isPending.value || responsavel === String(p.responsavelId ?? '')"
              @click="atribuir"
            >
              Atribuir
            </BotaoAcao>
          </div>
        </section>
      </template>

      <section class="secao" aria-labelledby="secao-historico">
        <h3 id="secao-historico">Histórico do tratamento</h3>
        <ol class="eventos">
          <li v-for="(e, n) in revisao.detalhe.eventos" :key="`${e.ocorridoEm}-${n}`">
            <span class="ponto"><img :src="ICONE_EVENTO[e.tipo]" alt="" /></span>
            <span class="textos">
              <strong>{{ TITULO_EVENTO[e.tipo] ?? e.tipo }}</strong>
              <span>{{ [e.detalhe, e.autor?.nome ?? 'Sistema'].filter(Boolean).join(' · ') }}</span>
            </span>
            <time :datetime="e.ocorridoEm">{{ dataHora(e.ocorridoEm) }}</time>
          </li>
        </ol>
      </section>
    </template>

    <template #rodape>
      <template v-if="revisao && p">
        <template v-if="resolvida || !podeTratar">
          <span class="espaco" />
          <BotaoAcao variante="primario" :icone="check19" @click="fechar()">Fechar</BotaoAcao>
        </template>
        <template v-else>
          <BotaoAcao :desabilitado="acao.isPending.value" class="cancelar" @click="fechar()">
            Cancelar
          </BotaoAcao>
          <span class="espaco" />
          <BotaoAcao
            v-if="corrigeDocumento && !corrigindo"
            :icone="lapis19"
            @click="corrigindo = true"
          >
            Corrigir CPF/CNPJ
          </BotaoAcao>
          <BotaoAcao
            v-if="semContato"
            variante="primario"
            :icone="acao.isPending.value ? carregando18 : check19"
            :desabilitado="acao.isPending.value || !valor.trim()"
            @click="salvarContato"
          >
            Salvar contato
          </BotaoAcao>
          <BotaoAcao
            v-else-if="documentoFaltante"
            variante="primario"
            :icone="acao.isPending.value ? carregando18 : upload19"
            :desabilitado="acao.isPending.value || !arquivo"
            @click="enviar"
          >
            Enviar documento
          </BotaoAcao>
          <BotaoAcao
            v-else-if="corrigindo"
            variante="primario"
            :icone="acao.isPending.value ? carregando18 : check19"
            :desabilitado="acao.isPending.value || !documentoNovo.trim() || !motivo.trim()"
            @click="corrigir"
          >
            Salvar correção
          </BotaoAcao>
          <BotaoAcao
            v-else-if="resolveComMotivo"
            variante="primario"
            :icone="acao.isPending.value ? carregando18 : check19"
            :desabilitado="acao.isPending.value || !motivo.trim()"
            @click="resolver"
          >
            Resolver
          </BotaoAcao>
        </template>
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.linha-responsavel {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.linha-responsavel > :first-child {
  flex: 1 0 0;
}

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
