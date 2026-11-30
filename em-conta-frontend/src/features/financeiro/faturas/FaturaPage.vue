<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import alerta13 from '@/shared/assets/figma/alerta-13-alerta.svg'
import alerta17 from '@/shared/assets/figma/alerta-17-alerta.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-texto.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import check19 from '@/shared/assets/figma/check-circulo-19-branco.svg'
import check22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import copiar19 from '@/shared/assets/figma/copiar-19-texto.svg'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import fatura19 from '@/shared/assets/figma/fatura-19-texto.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'
import relogio22 from '@/shared/assets/figma/relogio-22-texto3.svg'
import x22 from '@/shared/assets/figma/x-circulo-22-erro.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import { buscarPorCodigo } from '@/features/financeiro/cobrancas/cobrancas.mock'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  chavesFaturas,
  confirmarConferencia,
  detalheDaV1,
  obterFatura,
  reprocessar,
  type DetalheFatura,
  type Fatura,
} from './faturas.mock'
import SelosFatura from './SelosFatura.vue'

/**
 * Detalhe da fatura (FE-01 a FE-04, lidos pelo MCP figma): o documento original à esquerda (a
 * visualização esquemática do protótipo) e os dados à direita — conta da concessionária, dados
 * energéticos, cobrança Em Conta, origem e conferência e o histórico. As fichas de Fernanda, Larissa
 * e Lucas são as do protótipo; as demais faturas montam os mesmos blocos com os dados da linha.
 */
const route = useRoute()
const queryClient = useQueryClient()
const id = computed(() => Number(route.params.id))
const verV1 = computed(() => route.query.versao === '1')

const consulta = useQuery({
  queryKey: computed(() => chavesFaturas.detalhe(id.value)),
  queryFn: () => obterFatura(id.value),
})
const fatura = computed(() => consulta.data.value ?? null)

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
function generico(f: Fatura): DetalheFatura {
  return {
    vencimento: '—',
    leitura: '—',
    energeticos: [
      { rotulo: 'Consumo', valor: '—' },
      {
        rotulo: 'Energia compensada',
        valor: f.energiaCompensada === null ? 'Não identificado' : `${f.energiaCompensada} kWh`,
        alerta: f.energiaCompensada === null,
      },
      { rotulo: 'Usina vinculada', valor: f.usina ? `${f.usina} (vínculo cadastral)` : '—' },
    ],
    cobranca: [{ rotulo: 'Cobrança vinculada', valor: f.cobranca ?? 'Nenhuma' }],
    origem: [
      {
        rotulo: 'Origem',
        valor: f.processamento === 'MANUAL' ? 'Inserção manual' : 'Importação de arquivo PDF',
      },
    ],
    historico: [
      {
        titulo:
          f.processamento === 'MANUAL'
            ? 'Dados inseridos manualmente'
            : 'Arquivo importado e processado',
        detalhe: f.competencia,
        estado: 'CONCLUIDO',
      },
      ...(f.conferencia === 'CONFERIDA'
        ? [{ titulo: 'Dados conferidos', detalhe: f.competencia, estado: 'CONCLUIDO' as const }]
        : [{ titulo: 'Conferência', detalhe: 'aguardando revisão', estado: 'PENDENTE' as const }]),
    ],
  }
}
const detalhe = computed<DetalheFatura | null>(() => {
  const f = fatura.value
  if (!f) return null
  if (verV1.value && f.detalhe?.versao === 'v2') return detalheDaV1()
  return f.detalhe ?? generico(f)
})
const v2 = computed(() => fatura.value?.detalhe?.versao === 'v2' && !verV1.value)
const conferida = computed(() => fatura.value?.conferencia === 'CONFERIDA' || verV1.value)
const conferenciaExibida = computed(() =>
  verV1.value ? 'CONFERIDA' : (fatura.value?.conferencia ?? 'PENDENTE'),
)
const ICONE_PASSO = { CONCLUIDO: check22, FALHA: x22, PENDENTE: relogio22 }

// "Documento original (visualização)": os retângulos do quadro (posição, tamanho e cor).
type Retangulo = [number, number, number, number, string]
const CINZA = '#e5e8e5'
const PREVIA: Retangulo[] = [
  [23, 23, 140, 22, '#338c4d'],
  [299, 23, 146, 10, CINZA],
  [299, 39, 110, 10, CINZA],
  [23, 69, 422, 1, CINZA],
  ...[89, 107, 125, 143, 161].flatMap((t): Retangulo[] => [
    [23, t, 200, 8, CINZA],
    [299, t, 146, 8, CINZA],
  ]),
  [23, 199, 422, 120, '#f2f5f2'],
  ...[213, 229, 245, 261, 277, 293].map((t, i): Retangulo => [35, t, i % 2 ? 320 : 380, 7, CINZA]),
  [23, 339, 422, 1, CINZA],
  ...[355, 373, 391, 409, 427, 445, 463, 481].flatMap((t): Retangulo[] => [
    [23, t, 240, 8, CINZA],
    [359, t, 86, 8, CINZA],
  ]),
  [23, 519, 422, 80, '#f2f5f2'],
]

async function atualizar() {
  await queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
}
async function aoReprocessar() {
  const f = fatura.value
  if (!f) return
  if (reprocessar(f.id)) {
    await atualizar()
    avisar('Fatura reprocessada', 'Segunda via (v2) registrada; a COB-10514 mantém a v1.')
  } else
    avisar(
      'Reprocessamento demonstrativo',
      'Nenhum arquivo é lido; a fatura não muda.',
      undefined,
      'info',
    )
}
async function aoConfirmar() {
  const f = fatura.value
  if (!f) return
  confirmarConferencia(f.id)
  await atualizar()
  avisar('Conferência confirmada', `${f.codigo} pronta para gerar a cobrança Em Conta.`)
}
function baixar() {
  avisar(
    'Download iniciado',
    `${fatura.value?.arquivo ?? 'Arquivo'} · demonstrativo, nenhum arquivo real é baixado.`,
    undefined,
    'info',
  )
}
function corrigir() {
  avisar(
    'Correção de dados',
    'A edição dos dados extraídos depende do backend de faturas.',
    undefined,
    'info',
  )
}
</script>

<template>
  <main class="pagina-fatura">
    <p v-if="consulta.isPending.value" class="carregando" role="status">Carregando fatura…</p>
    <p v-else-if="!fatura || !detalhe" class="carregando" role="alert">
      Fatura não encontrada.
      <RouterLink :to="{ name: 'faturas' }">Voltar para Faturas</RouterLink>
    </p>
    <template v-else>
      <header class="cabecalho">
        <TrilhaNavegacao
          separador="›"
          :itens="[
            { rotulo: 'Financeiro', para: { name: 'faturas' } },
            { rotulo: 'Faturas', para: { name: 'faturas' } },
            { rotulo: fatura.codigo },
          ]"
        />
        <div class="identificacao">
          <div class="textos">
            <div class="titulo">
              <h1>{{ fatura.codigo }} · {{ fatura.associado ?? 'Não identificado' }}</h1>
              <SelosFatura
                :processamento="fatura.processamento"
                :conferencia="conferenciaExibida"
              />
              <span v-if="v2" class="versao">v2 · segunda via</span>
              <span v-else-if="verV1 && fatura.detalhe?.versao === 'v2'" class="versao">
                v1 · preservada
              </span>
            </div>
            <p class="contexto">
              <RouterLink
                v-if="fatura.associado"
                :to="{ name: 'associados', query: { busca: fatura.associado } }"
                >{{ fatura.associado }}</RouterLink
              >
              <span v-else class="alerta">Não identificado</span>
              <span>· UC</span>
              <RouterLink
                :to="{
                  name: 'faturas',
                  query: fatura.associado
                    ? { associado: fatura.associado, competencia: 'todas' }
                    : { busca: fatura.uc },
                }"
                >{{ fatura.uc }}</RouterLink
              >
              <span>· Energisa MS · Competência {{ fatura.competencia }}</span>
            </p>
          </div>
          <template v-if="verV1">
            <BotaoAcao :icone="copiar19" :para="{ name: 'fatura', params: { id: fatura.id } }">
              Voltar para a v2
            </BotaoAcao>
          </template>
          <template v-else-if="v2">
            <BotaoAcao
              :icone="copiar19"
              :para="{ name: 'fatura', params: { id: fatura.id }, query: { versao: '1' } }"
            >
              Comparar com v1
            </BotaoAcao>
            <BotaoAcao variante="primario" :icone="check19" @click="aoConfirmar">
              Confirmar conferência da v2
            </BotaoAcao>
          </template>
          <template v-else-if="!conferida">
            <BotaoAcao :icone="editar19" @click="corrigir">Corrigir dados</BotaoAcao>
            <BotaoAcao variante="primario" :icone="check19" @click="aoConfirmar">
              Confirmar conferência
            </BotaoAcao>
          </template>
          <template v-else>
            <BotaoAcao :icone="atualizar19" @click="aoReprocessar">Reprocessar</BotaoAcao>
            <BotaoAcao
              v-if="fatura.cobranca"
              :icone="fatura19"
              :para="
                buscarPorCodigo(fatura.cobranca)
                  ? { name: 'cobranca', params: { id: buscarPorCodigo(fatura.cobranca)!.id } }
                  : { name: 'cobrancas', query: { busca: fatura.cobranca } }
              "
            >
              Ver cobrança {{ fatura.cobranca }}
            </BotaoAcao>
          </template>
        </div>
      </header>

      <div v-if="detalhe.aviso" class="aviso-topo" role="status">
        <img :src="alerta17" alt="" width="16.8" height="16.8" />
        <p>{{ detalhe.aviso.texto }}</p>
        <RouterLink
          v-if="detalhe.aviso.acao"
          :to="{ name: 'associados', query: { busca: fatura.associado ?? '' } }"
        >
          {{ detalhe.aviso.acao }}
        </RouterLink>
      </div>

      <div class="conteudo">
        <div class="documento">
          <div class="previa" aria-label="Documento original (visualização)" role="img">
            <span
              v-for="(r, i) in PREVIA"
              :key="i"
              :style="{
                left: `${r[0]}px`,
                top: `${r[1]}px`,
                width: `${r[2]}px`,
                height: `${r[3]}px`,
                background: r[4],
              }"
            />
            <p>Arquivo original · {{ fatura.arquivo || 'inserção manual (sem arquivo)' }}</p>
          </div>
          <BotaoAcao :icone="baixar19" :desabilitado="!fatura.arquivo" @click="baixar">
            Baixar original
          </BotaoAcao>
        </div>

        <div class="dados">
          <section class="cartao" aria-labelledby="titulo-conta">
            <h2 id="titulo-conta">Conta da concessionária</h2>
            <dl>
              <div>
                <dt>Valor da conta Energisa</dt>
                <dd>{{ moeda(fatura.valor) }}</dd>
              </div>
              <div>
                <dt>Vencimento da conta</dt>
                <dd>{{ detalhe.vencimento }}</dd>
              </div>
              <div>
                <dt>Leitura</dt>
                <dd>{{ detalhe.leitura }}</dd>
              </div>
            </dl>
          </section>
          <section class="cartao" aria-labelledby="titulo-energia">
            <h2 id="titulo-energia">Dados energéticos</h2>
            <dl>
              <div v-for="l in detalhe.energeticos" :key="l.rotulo">
                <dt>{{ l.rotulo }}</dt>
                <dd :class="{ alerta: l.alerta }">
                  <img v-if="l.alerta" :src="alerta13" alt="Atenção:" width="13.2" height="13.2" />
                  {{ l.valor }}
                </dd>
              </div>
            </dl>
          </section>
          <section class="cartao" aria-labelledby="titulo-cobranca">
            <h2 id="titulo-cobranca">Cobrança Em Conta</h2>
            <dl>
              <div v-for="l in detalhe.cobranca" :key="l.rotulo">
                <dt>{{ l.rotulo }}</dt>
                <dd>{{ l.valor }}</dd>
              </div>
            </dl>
            <AvisoCaixa v-if="detalhe.avisoCobranca" tom="info" suave :icone="informacao17">
              {{ detalhe.avisoCobranca }}
            </AvisoCaixa>
          </section>
          <section class="cartao" aria-labelledby="titulo-origem">
            <h2 id="titulo-origem">Origem e conferência</h2>
            <dl>
              <div v-for="l in detalhe.origem" :key="l.rotulo">
                <dt>{{ l.rotulo }}</dt>
                <dd>{{ l.valor }}</dd>
              </div>
            </dl>
          </section>
          <section class="cartao" aria-labelledby="titulo-historico">
            <h2 id="titulo-historico">Histórico de conferência e reprocessamento</h2>
            <ol class="passos">
              <li v-for="p in detalhe.historico" :key="p.titulo" :class="`passo--${p.estado}`">
                <img :src="ICONE_PASSO[p.estado]" alt="" width="21.6" height="21.6" />
                <span>
                  <strong>{{ p.titulo }}</strong>
                  <span>{{ p.detalhe }}</span>
                </span>
              </li>
            </ol>
          </section>
        </div>
      </div>
    </template>
  </main>
</template>

<style scoped>
.pagina-fatura {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.carregando {
  margin: 0;
  color: var(--cor-texto-2);
}

/* Page Header (FE-01): trilha de 13 px, título de 26 px Bold com os selos e a linha de contexto. */
.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.cabecalho :deep(.trilha-navegacao a) {
  color: var(--cor-destaque-forte);
}

.identificacao {
  display: flex;
  align-items: center;
  gap: 12px;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.titulo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
}

.titulo h1 {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  line-height: normal;
}

.versao {
  padding: 3px 8px;
  border-radius: 10px;
  background: var(--cor-info-suave);
  color: var(--cor-info);
  font-size: 11px;
  font-weight: 600;
}

.contexto {
  display: flex;
  gap: 6px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
  white-space: nowrap;
}

.contexto a {
  color: var(--cor-destaque-forte);
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
}

.alerta {
  color: var(--cor-alerta);
}

/* Aviso — warn (FE-02, FE-04): alerta-suave, 10 × 14 px, ícone de 16,8 px e texto de 12 px. */
.aviso-topo {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--cor-alerta-suave);
}

.aviso-topo img {
  display: block;
  flex-shrink: 0;
}

.aviso-topo p {
  flex: 1 0 0;
  margin: 0;
  font-size: 12px;
}

.aviso-topo a {
  color: var(--cor-alerta);
  font-size: 12px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.conteudo {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

/* Documento: superfície-2, 14 px de respiro, raio de 14 px; prévia de 470 × 640. */
.documento {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  padding: 14px;
  border-radius: 14px;
  background: var(--cor-superficie-2);
}

.previa {
  position: relative;
  box-sizing: border-box;
  width: 470px;
  height: 640px;
  overflow: hidden;
  border: 1px solid #d9ded9;
  border-radius: 8px;
  background: #fff;
}

.previa span {
  position: absolute;
  border-radius: 2px;
}

.previa p {
  position: absolute;
  top: 611px;
  left: 23px;
  margin: 0;
  color: #7a807d;
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
}

.dados {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

/* Cartões de dados: 14 × 18 px, raio de 12 px; linhas de 7 px com o rótulo em 210 px. */
.cartao {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 14px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
}

.cartao h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

dl {
  margin: 0;
}

dl > div {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

dt {
  flex: 0 0 210px;
  color: var(--cor-texto-2);
}

dd {
  display: flex;
  flex: 1 0 0;
  align-items: center;
  gap: 8px;
  margin: 0;
  font-weight: 500;
}

dd img {
  display: block;
}

.cartao :deep(.aviso-caixa) {
  margin-top: 8px;
}

.passos {
  margin: 0;
  padding: 0;
  list-style: none;
}

.passos li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
}

.passos img {
  display: block;
  flex-shrink: 0;
}

.passos li > span {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.passos strong {
  font-size: 14px;
  font-weight: 500;
}

.passos li > span > span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.passo--PENDENTE strong {
  color: var(--cor-texto-2);
  font-weight: 400;
}

.passo--FALHA li > span > span,
.passo--FALHA span span {
  color: var(--cor-erro-icone);
}
</style>
