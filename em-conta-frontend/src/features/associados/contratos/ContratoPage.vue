<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CartaoSecao from '@/shared/components/CartaoSecao.vue'
import SeloContorno from '@/shared/components/SeloContorno.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import arquivo17 from '@/shared/assets/figma/arquivo-17-destaque.svg'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import assinatura17 from '@/shared/assets/figma/assinatura-17-destaque.svg'
import baixar19Branco from '@/shared/assets/figma/baixar-19-branco.svg'
import baixar19Destaque from '@/shared/assets/figma/baixar-19-destaque.svg'
import check17 from '@/shared/assets/figma/check-circulo-17-destaque.svg'
import copiar18 from '@/shared/assets/figma/copiar-18-destaque.svg'
import copiar19 from '@/shared/assets/figma/copiar-19-texto.svg'
import enviar17 from '@/shared/assets/figma/enviar-17-destaque.svg'
import informacao18 from '@/shared/assets/figma/informacao-18-alerta.svg'
import olho17 from '@/shared/assets/figma/olho-17-destaque.svg'
import olho19 from '@/shared/assets/figma/olho-19-texto.svg'
import proibido19 from '@/shared/assets/figma/proibido-19-branco.svg'

import { dataCurta, dataHora } from '../simulacao.mock'
import { avisarDownload, copiarLinkDeAssinatura } from './acoes'
import { chavesContratos, obterContrato, type Signatario, type TipoEvento } from './contratos.mock'
import JanelaCancelamento from './JanelaCancelamento.vue'
import JanelaDocumento from './JanelaDocumento.vue'
import LinhaSignatario from './LinhaSignatario.vue'
import { aguardaAssinatura, SELO_ASSINATURA, SELO_UC } from './situacao'

/**
 * Detalhe do contrato (CT-07 a CT-09, lidos pelo MCP figma): signatários com o progresso, histórico
 * do documento e, na coluna lateral, dados do documento, UCs abrangidas e evidências. "Visualizar
 * documento" e "Cancelar solicitação" abrem as janelas de OV-C06 e OV-C07/OV-C08; os downloads só
 * avisam (OV-C12). Dados de contratos.mock.ts (sem endpoint no backend).
 */
const props = defineProps<{ id: string }>()
const id = computed(() => Number(props.id))

const consulta = useQuery({
  queryKey: computed(() => chavesContratos.detalhe(id.value)),
  queryFn: () => obterContrato(id.value),
})
const contrato = computed(() => consulta.data.value ?? null)

const ICONE_EVENTO: Record<TipoEvento, string> = {
  GERADO: arquivo17,
  ENVIADO: enviar17,
  VISUALIZADO: olho17,
  ASSINADO: assinatura17,
  CONCLUIDO: check17,
}

const assinaram = computed(() => contrato.value?.pessoas.filter((p) => p.assinadoEm).length ?? 0)
const progresso = computed(() =>
  contrato.value ? (assinaram.value / Math.max(contrato.value.pessoas.length, 1)) * 100 : 0,
)

function estadoDe(p: Signatario) {
  if (p.assinadoEm) return { assinou: true, texto: `Assinou em ${dataHora(p.assinadoEm)}` }
  return contrato.value && aguardaAssinatura(contrato.value.situacao)
    ? { assinou: false, texto: 'Aguardando assinatura' }
    : undefined
}

const linkCurto = (link: string) => `${link.replace(/^https?:\/\//, '').slice(0, 21)}…`

function copiarLink() {
  if (contrato.value?.link) void copiarLinkDeAssinatura(contrato.value.id, contrato.value.link)
}

const janela = ref<'documento' | 'cancelar' | null>(null)
</script>

<template>
  <main class="pagina-conteudo">
    <AlertaMensagem v-if="consulta.isError.value" tipo="erro">
      Não foi possível carregar o contrato.
    </AlertaMensagem>
    <p v-else-if="consulta.isPending.value" class="carregando" role="status">
      Carregando contrato…
    </p>
    <AlertaMensagem v-else-if="!contrato" tipo="erro">Contrato não encontrado.</AlertaMensagem>
    <template v-else>
      <CabecalhoPagina
        variante="detalhe"
        :titulo="contrato.documento"
        :subtitulo="`${contrato.associado} · Criado em ${dataCurta(contrato.criadoEm)} por ${contrato.criadoPor}`"
      >
        <template #trilha>
          <TrilhaNavegacao
            :itens="[
              { rotulo: 'Associados', para: { name: 'associados' } },
              { rotulo: 'Contratos', para: { name: 'contratos' } },
              { rotulo: contrato.documento },
            ]"
          />
        </template>
        <template #acoes>
          <BotaoAcao :icone="olho19" @click="janela = 'documento'">Visualizar documento</BotaoAcao>
          <template v-if="aguardaAssinatura(contrato.situacao)">
            <BotaoAcao v-if="contrato.link" :icone="copiar19" @click="copiarLink">
              Copiar link de assinatura
            </BotaoAcao>
            <BotaoAcao variante="perigo" :icone="proibido19" @click="janela = 'cancelar'">
              Cancelar solicitação
            </BotaoAcao>
          </template>
          <BotaoAcao
            v-else-if="contrato.situacao === 'ASSINADO'"
            variante="primario"
            :icone="baixar19Branco"
            @click="avisarDownload(contrato)"
          >
            Baixar documento assinado
          </BotaoAcao>
        </template>
      </CabecalhoPagina>

      <div class="colunas">
        <div class="coluna">
          <CartaoSecao
            titulo="Signatários"
            :complemento="`${assinaram} de ${contrato.pessoas.length} assinaram`"
            :espaco="6"
          >
            <div class="progresso">
              <SeloEstado
                :rotulo="SELO_ASSINATURA[contrato.situacao].rotulo"
                :tom="SELO_ASSINATURA[contrato.situacao].tom"
                :icone="SELO_ASSINATURA[contrato.situacao].icone"
              />
              <span
                class="barra"
                role="progressbar"
                aria-label="Assinaturas"
                :aria-valuenow="assinaram"
                aria-valuemin="0"
                :aria-valuemax="contrato.pessoas.length"
              >
                <span class="preenchida" :style="{ width: `${progresso}%` }" />
              </span>
            </div>
            <ul class="lista-limpa">
              <LinhaSignatario
                v-for="p in contrato.pessoas"
                :key="p.nome"
                :nome="p.nome"
                :papel="p.papel"
                :estado="estadoDe(p)"
              />
            </ul>
            <p v-if="contrato.situacao === 'PARCIAL'" class="aviso">
              <img :src="informacao18" alt="" />
              Assinatura parcial: o documento só é concluído quando todos os signatários assinarem.
            </p>
          </CartaoSecao>

          <CartaoSecao titulo="Histórico do documento">
            <ol class="lista-limpa">
              <li v-for="e in contrato.eventos" :key="e.em + e.tipo" class="evento">
                <span class="ponto"><img :src="ICONE_EVENTO[e.tipo]" alt="" /></span>
                <span class="textos">
                  <span class="titulo-evento">{{ e.titulo }}</span>
                  <span class="detalhe-evento">{{ e.detalhe }}</span>
                </span>
                <time :datetime="e.em" class="quando">{{ dataHora(e.em) }}</time>
              </li>
            </ol>
          </CartaoSecao>
        </div>

        <div class="coluna coluna--lateral">
          <CartaoSecao titulo="Documento">
            <dl class="dados">
              <div>
                <dt>Associado</dt>
                <dd>
                  <RouterLink :to="{ name: 'associados', query: { busca: contrato.associado } }">
                    {{ contrato.associado }}
                  </RouterLink>
                </dd>
              </div>
              <div>
                <dt>Modelo utilizado</dt>
                <dd>{{ contrato.modelo }} · versão {{ contrato.versao }}</dd>
              </div>
              <div>
                <dt>Situação</dt>
                <dd>
                  <SeloEstado
                    :rotulo="SELO_ASSINATURA[contrato.situacao].rotulo"
                    :tom="SELO_ASSINATURA[contrato.situacao].tom"
                    :icone="SELO_ASSINATURA[contrato.situacao].icone"
                  />
                </dd>
              </div>
              <div>
                <dt>Criado em</dt>
                <dd>{{ dataCurta(contrato.criadoEm) }}</dd>
              </div>
              <div>
                <dt>Concluído em</dt>
                <dd>{{ contrato.concluidoEm ? dataCurta(contrato.concluidoEm) : '—' }}</dd>
              </div>
              <div>
                <dt>Link de assinatura</dt>
                <dd v-if="contrato.link" class="link">
                  {{ linkCurto(contrato.link) }}
                  <button
                    type="button"
                    class="copiar"
                    aria-label="Copiar link de assinatura"
                    @click="copiarLink"
                  >
                    <img :src="copiar18" alt="" />
                  </button>
                </dd>
                <dd v-else class="indisponivel">Indisponível</dd>
              </div>
            </dl>
          </CartaoSecao>

          <CartaoSecao
            titulo="UCs abrangidas"
            :complemento="`${contrato.ucs.length} ${contrato.ucs.length === 1 ? 'UC' : 'UCs'}`"
          >
            <ul class="lista-limpa">
              <li v-for="uc in contrato.ucs" :key="uc.numero + uc.nome" class="uc">
                <span class="textos">
                  <span class="nome-uc">{{ uc.nome }}</span>
                  <span class="papel">{{ uc.numero }}</span>
                </span>
                <SeloContorno
                  :rotulo="SELO_UC[uc.situacao].rotulo"
                  :tom="SELO_UC[uc.situacao].tom"
                />
              </li>
            </ul>
          </CartaoSecao>

          <CartaoSecao titulo="Documento assinado e evidências" :espaco="8">
            <template v-if="contrato.situacao === 'ASSINADO'">
              <button type="button" class="evidencia" @click="avisarDownload(contrato)">
                <img :src="arquivo19" alt="" />
                <span>Documento assinado (PDF)</span>
                <img :src="baixar19Destaque" alt="" />
              </button>
              <button
                type="button"
                class="evidencia"
                @click="avisarDownload(contrato, 'Trilha de auditoria da assinatura')"
              >
                <img :src="arquivo19" alt="" />
                <span>Trilha de auditoria da assinatura (PDF)</span>
                <img :src="baixar19Destaque" alt="" />
              </button>
              <p class="nota-evidencias">
                Evidências retornadas pelo sistema externo de assinatura (demonstração).
              </p>
            </template>
            <p v-else class="sem-evidencias">
              Disponível somente depois que todos os signatários assinarem.
            </p>
          </CartaoSecao>
        </div>
      </div>
      <JanelaDocumento :id="janela === 'documento' ? contrato.id : null" @fechar="janela = null" />
      <JanelaCancelamento
        :id="janela === 'cancelar' ? contrato.id : null"
        @fechar="janela = null"
      />
    </template>
  </main>
</template>

<style scoped>
.colunas {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.coluna {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.coluna--lateral {
  flex: 0 0 470px;
}

/* Na prancha os itens são filhos diretos do cartão: a lista herda o intervalo dele. */
.lista-limpa {
  display: flex;
  flex-direction: column;
  gap: inherit;
  margin: 0;
  padding: 0;
  list-style: none;
}

.progresso {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 4px 0 6px;
}

.barra {
  display: flex;
  flex: 1 0 0;
  height: 8px;
  overflow: hidden;
  border-radius: 4px;
  background: var(--cor-superficie-2);
}

.preenchida {
  height: 8px;
  border-radius: 4px;
  background: var(--cor-destaque);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  white-space: nowrap;
}

.papel {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.aviso img,
.ponto img,
.copiar img,
.evidencia img {
  display: block;
  flex-shrink: 0;
}

.aviso {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--cor-alerta-suave);
  font-size: 13px;
}

.evento {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding: 10px 0;
}

.evento:not(:last-child) {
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

.titulo-evento {
  font-size: 14px;
  font-weight: 500;
}

.detalhe-evento {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.quando {
  flex-shrink: 0;
  color: var(--cor-texto-3);
  font-size: 12px;
}

.dados {
  margin: 0;
}

.dados > div {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
}

.dados > div:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

dt {
  flex: 0 0 150px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

dd {
  flex: 1 0 0;
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

dd a {
  color: var(--cor-destaque);
  text-decoration: underline;
}

.link {
  display: flex;
  flex: 0 1 auto;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 400;
}

.indisponivel {
  color: var(--cor-texto-3);
  font-size: 13px;
  font-weight: 400;
}

.copiar {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.uc {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 0;
}

.uc:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

.nome-uc {
  font-size: 14px;
  font-weight: 500;
}

.evidencia {
  display: flex;
  align-items: center;
  gap: 10px;
  box-sizing: border-box;
  width: 100%;
  padding: 10px 12px;
  border: none;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
  text-align: left;
  cursor: pointer;
}

.evidencia span {
  flex: 1 0 0;
}

.nota-evidencias {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.sem-evidencias {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.carregando {
  margin: 0;
  color: var(--cor-texto-2);
}
</style>
