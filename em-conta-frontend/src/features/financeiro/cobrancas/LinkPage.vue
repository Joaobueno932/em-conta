<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import alerta14 from '@/shared/assets/figma/alerta-14-erro.svg'
import check14 from '@/shared/assets/figma/check-14-destaque-forte.svg'
import check22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import compartilhar19 from '@/shared/assets/figma/compartilhar-19-texto.svg'
import copiar19 from '@/shared/assets/figma/copiar-19-branco.svg'
import copiar19Destaque from '@/shared/assets/figma/copiar-19-destaque.svg'
import olho19 from '@/shared/assets/figma/olho-19-texto.svg'
import relogio22 from '@/shared/assets/figma/relogio-22-texto3.svg'
import x22 from '@/shared/assets/figma/x-circulo-22-erro.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import { buscarPorCodigo } from './cobrancas.mock'
import JanelaCompartilharLink from './JanelaCompartilharLink.vue'
import JanelaPreviaLink from './JanelaPreviaLink.vue'
import { chavesLinks, obterLink, registrarCompartilhamento, total } from './links.mock'
import SeloLink from './SeloLink.vue'

/**
 * Detalhe do link (LD-01 lido pelo MCP figma; LD-02 pelo PDF): débitos de origem, composição do
 * valor, pagamentos confirmados e o histórico; na lateral, associado, o endereço do link, as
 * condições e a integração. "Abrir prévia" (OV-F11), "Compartilhar" (OV-F12) e "Copiar link"
 * (OV-F15). As cobranças de origem não mudam com o link (política de baixa ainda não definida).
 */
const route = useRoute()
const queryClient = useQueryClient()
const id = computed(() => Number(route.params.id))

const consulta = useQuery({
  queryKey: computed(() => chavesLinks.detalhe(id.value)),
  queryFn: () => obterLink(id.value),
})
const link = computed(() => consulta.data.value ?? null)
const ativo = computed(() => link.value?.situacao === 'ATIVO' && !!link.value.url)

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`
const ICONE_PASSO = { CONCLUIDO: check22, FALHA: x22, PENDENTE: relogio22 }

function copiar() {
  avisar('Link copiado', 'Cole o link no canal combinado com o associado.', undefined, 'info')
}
const previaAberta = ref(false)
const compartilharAberta = ref(false)
async function aoCompartilhar(canal: string) {
  if (!link.value) return
  registrarCompartilhamento(link.value.id, canal)
  await queryClient.invalidateQueries({ queryKey: chavesLinks.todas })
  avisar('Envio confirmado', 'Registro adicionado ao histórico (demonstração).')
}
</script>

<template>
  <main class="pagina-link">
    <p v-if="consulta.isPending.value" class="carregando" role="status">Carregando link…</p>
    <p v-else-if="!link" class="carregando" role="alert">
      Link não encontrado.
      <RouterLink :to="{ name: 'links' }">Voltar para Links de renegociação</RouterLink>
    </p>
    <template v-else>
      <header class="cabecalho">
        <TrilhaNavegacao
          :itens="[
            { rotulo: 'Financeiro', para: { name: 'faturas' } },
            { rotulo: 'Links de renegociação', para: { name: 'links' } },
            { rotulo: link.codigo },
          ]"
        />
        <div class="identificacao">
          <div class="textos">
            <div class="titulo">
              <h1>{{ link.nome }}</h1>
              <SeloLink :situacao="link.situacao" />
              <SeloLink :pago="!!link.pagamento" />
            </div>
            <p class="contexto">
              {{ link.codigo }} ·
              {{
                link.finalidade === 'RENEGOCIACAO' ? 'Renegociação de débitos' : 'Cobrança avulsa'
              }}
              · {{ link.associado }}
            </p>
            <p class="nota-estados">
              Situação do link e pagamento são independentes · estados propostos até o mapeamento da
              integração (DP-12)
            </p>
          </div>
          <BotaoAcao :icone="olho19" :desabilitado="!link.url" @click="previaAberta = true">
            Abrir prévia
          </BotaoAcao>
          <BotaoAcao
            :icone="compartilhar19"
            :desabilitado="!ativo"
            @click="compartilharAberta = true"
          >
            Compartilhar
          </BotaoAcao>
          <BotaoAcao variante="primario" :icone="copiar19" :desabilitado="!ativo" @click="copiar">
            Copiar link
          </BotaoAcao>
        </div>
      </header>

      <AvisoCaixa v-if="link.pagamento" tom="sucesso" compacto>
        Pagamento confirmado no link. A atualização das cobranças de origem depende da política de
        baixa ainda não definida.
      </AvisoCaixa>
      <AvisoCaixa v-else-if="link.situacao === 'FALHA'" tom="erro" compacto>
        A Solução 360 não retornou o link. Nenhum link foi enviado ao associado.
      </AvisoCaixa>

      <div class="colunas">
        <div class="principal">
          <section v-if="link.debitos.length" class="cartao" aria-labelledby="titulo-debitos">
            <div class="titulo-cartao">
              <h2 id="titulo-debitos">Débitos de origem</h2>
              <span>{{
                plural(link.debitos.length, 'cobrança vencida', 'cobranças vencidas')
              }}</span>
            </div>
            <ul class="debitos">
              <li v-for="d in link.debitos" :key="d.codigo">
                <component
                  :is="buscarPorCodigo(d.codigo) ? RouterLink : 'span'"
                  :to="
                    buscarPorCodigo(d.codigo)
                      ? { name: 'cobranca', params: { id: buscarPorCodigo(d.codigo)!.id } }
                      : undefined
                  "
                  class="debito"
                >
                  <span class="incluido" aria-label="Incluído">
                    <img :src="check14" alt="" width="14.4" height="14.4" />
                  </span>
                  <strong class="c-id">{{ d.codigo }}</strong>
                  <span class="c-comp">{{ d.competencia }}</span>
                  <span class="c-venc">{{ d.vencimento }}</span>
                  <span class="c-valor">{{ moeda(d.valor) }}</span>
                  <span class="c-valor">{{ moeda(d.pago) }}</span>
                  <strong class="c-aberto">{{ moeda(d.valor - d.pago) }}</strong>
                  <span class="vencida">
                    <img :src="alerta14" alt="" width="14.4" height="14.4" />
                    Vencida
                  </span>
                </component>
              </li>
            </ul>
            <AvisoCaixa tom="alerta" compacto>
              As cobranças de origem permanecem com a situação atual. Substituição, suspensão ou
              baixa dependem de política ainda não definida.
            </AvisoCaixa>
          </section>

          <section class="cartao" aria-labelledby="titulo-composicao">
            <h2 id="titulo-composicao">Composição do valor</h2>
            <dl class="composicao">
              <div v-if="link.debitos.length">
                <dt>
                  Valor dos débitos
                  <span>{{
                    plural(link.debitos.length, 'cobrança de origem', 'cobranças de origem')
                  }}</span>
                </dt>
                <dd>{{ moeda(total({ ...link, juros: 0 })) }}</dd>
              </div>
              <div v-else>
                <dt>
                  Valor da cobrança avulsa
                  <span>{{ link.descricao }}</span>
                </dt>
                <dd>{{ moeda(link.avulso ?? 0) }}</dd>
              </div>
              <div v-if="link.debitos.length">
                <dt>
                  Juros e multa
                  <span>Calculados pela configuração do cliente</span>
                </dt>
                <dd class="ajuste">{{ moeda(link.juros) }}</dd>
              </div>
              <div class="total">
                <dt>Total a pagar</dt>
                <dd>{{ moeda(total(link)) }}</dd>
              </div>
            </dl>
          </section>

          <section class="cartao cartao--pagamentos" aria-labelledby="titulo-pagamentos">
            <div class="titulo-cartao">
              <h2 id="titulo-pagamentos">Pagamentos confirmados</h2>
              <span>Retornos da integração</span>
            </div>
            <template v-if="link.pagamento">
              <AvisoCaixa tom="sucesso" suave>
                Pago com {{ link.meio === 'Pix' ? 'Pix' : 'cartão de crédito' }} em
                {{ link.pagamento.data }} · confirmado pela integração
              </AvisoCaixa>
              <p class="par">
                <span>Valor pago</span>
                <strong>{{ moeda(link.pagamento.valor) }}</strong>
              </p>
            </template>
            <template v-else>
              <p class="vazio">Nenhum pagamento confirmado. Criar o link não significa receber.</p>
              <p class="par">
                <span>Saldo do link</span>
                <strong>{{ moeda(total(link)) }}</strong>
              </p>
            </template>
          </section>

          <section class="cartao" aria-labelledby="titulo-historico">
            <h2 id="titulo-historico">Histórico e retornos da integração</h2>
            <ol class="passos">
              <li
                v-for="p in link.historico"
                :key="p.titulo + p.detalhe"
                :class="`passo--${p.estado}`"
              >
                <img :src="ICONE_PASSO[p.estado]" alt="" width="21.6" height="21.6" />
                <span>
                  <strong>{{ p.titulo }}</strong>
                  <span>{{ p.detalhe }}</span>
                </span>
              </li>
            </ol>
          </section>
        </div>

        <aside class="lateral">
          <section class="cartao cartao--associado" aria-labelledby="titulo-associado">
            <h2 id="titulo-associado">Associado</h2>
            <RouterLink :to="{ name: 'associados', query: { busca: link.associado } }" class="nome">
              {{ link.associado }}
            </RouterLink>
            <span class="documento">PF · {{ link.documento }}</span>
          </section>

          <section class="cartao cartao--endereco" aria-labelledby="titulo-endereco">
            <h2 id="titulo-endereco">
              {{ link.finalidade === 'RENEGOCIACAO' ? 'Link de renegociação' : 'Link de cobrança' }}
            </h2>
            <span class="url">
              <span>{{ link.url ?? 'Não retornado pela integração' }}</span>
              <button
                v-if="ativo"
                type="button"
                aria-label="Copiar endereço do link"
                @click="copiar"
              >
                <img :src="copiar19Destaque" alt="" width="19.2" height="19.2" />
              </button>
            </span>
            <span class="documento">Compartilhamento somente por ação explícita.</span>
          </section>

          <section class="cartao cartao--pares" aria-labelledby="titulo-condicoes">
            <h2 id="titulo-condicoes">Condições</h2>
            <dl class="pares">
              <div>
                <dt>Finalidade</dt>
                <dd>
                  {{
                    link.finalidade === 'RENEGOCIACAO'
                      ? 'Renegociação de débitos'
                      : 'Cobrança avulsa'
                  }}
                </dd>
              </div>
              <div>
                <dt>Descrição</dt>
                <dd>{{ link.descricao }}</dd>
              </div>
              <div>
                <dt>Meio de pagamento</dt>
                <dd>{{ link.meio }}</dd>
              </div>
              <div>
                <dt>Tipo de cobrança</dt>
                <dd>Única</dd>
              </div>
              <div>
                <dt>Prazo</dt>
                <dd>5 dias úteis</dd>
              </div>
              <div>
                <dt>Criado em</dt>
                <dd>{{ link.criado }}</dd>
              </div>
              <div>
                <dt>Vencimento</dt>
                <dd>{{ link.vencimento ?? '—' }}</dd>
              </div>
              <div>
                <dt>Criado por</dt>
                <dd>{{ link.criadoPor }}</dd>
              </div>
            </dl>
          </section>

          <section class="cartao cartao--pares" aria-labelledby="titulo-integracao">
            <h2 id="titulo-integracao">Integração</h2>
            <dl class="pares">
              <div>
                <dt>Sistema</dt>
                <dd>Solução 360 (Devex)</dd>
              </div>
              <div>
                <dt>Conexão</dt>
                <dd>Em Conta — produção</dd>
              </div>
              <div>
                <dt>ID externo</dt>
                <dd>{{ link.idExterno ?? '—' }}</dd>
              </div>
            </dl>
          </section>
          <p class="nota-dados">Dados ilustrativos</p>
        </aside>
      </div>

      <JanelaPreviaLink v-model:aberta="previaAberta" :link="link" />
      <JanelaCompartilharLink
        v-model:aberta="compartilharAberta"
        :link="link"
        @confirmar="aoCompartilhar"
      />
    </template>
  </main>
</template>

<style scoped>
.pagina-link {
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

.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.cabecalho :deep(.trilha-navegacao a) {
  color: var(--cor-destaque);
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
  font-size: 28px;
  font-weight: 700;
}

.contexto {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.nota-estados {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-style: italic;
}

.colunas {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.principal,
.lateral {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.principal {
  flex: 1 0 0;
  min-width: 0;
}

.lateral {
  flex: 0 0 400px;
}

.cartao {
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  margin: 0;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.cartao h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.cartao--pagamentos,
.cartao--endereco {
  gap: 8px;
}

.cartao--associado {
  gap: 6px;
}

.cartao--pares {
  gap: 2px;
}

.titulo-cartao {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.titulo-cartao span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

/* Débitos de origem: 8 px abaixo do título; linhas de 10 × 12 px com borda inferior. */
.debitos {
  margin: 8px 0 10px;
  padding: 0;
  list-style: none;
}

.debito {
  display: flex;
  align-items: center;
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  font-size: 13px;
  text-decoration: none;
}

a.debito:hover {
  background: var(--cor-fundo);
}

.incluido {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  margin-right: 14px;
  border-radius: 4px;
  background: var(--cor-destaque-suave);
}

.incluido img,
.vencida img,
.url img {
  display: block;
}

.c-id,
.c-valor,
.c-venc {
  flex: 0 0 120px;
}

.c-comp {
  flex: 0 0 110px;
}

.c-aberto {
  flex: 0 0 140px;
}

.c-id,
.c-aberto {
  font-weight: 600;
}

.vencida {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px 4px 9px;
  border-radius: 14px;
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
  font-size: 12px;
  font-weight: 500;
}

/* Composição: o quadro tem um espaçador de 100 px por engano; aqui são 6 px (divergência anotada). */
.composicao {
  margin: 6px 0 0;
}

.composicao div {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.composicao dt {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
  font-size: 14px;
}

.composicao dt span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.composicao dd {
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

.composicao dd.ajuste {
  color: var(--cor-alerta);
}

.composicao .total {
  padding: 12px 0;
  border-top: 1.5px solid var(--cor-texto);
  border-bottom: none;
}

.composicao .total dt {
  font-size: 15px;
  font-weight: 600;
}

.composicao .total dd {
  font-size: 17px;
  font-weight: 700;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.par {
  display: flex;
  gap: 8px;
  margin: 0;
  padding: 6px 0;
  font-size: 13px;
}

.par span {
  flex: 0 0 150px;
  color: var(--cor-texto-2);
}

.par strong {
  font-weight: 500;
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

.passo--FALHA span span {
  color: var(--cor-erro);
}

.nome {
  color: var(--cor-destaque);
  font-size: 14px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.documento {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.url {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 10px 10px 12px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 13px;
  font-weight: 500;
}

.url > span {
  flex: 1 0 0;
  min-width: 0;
  overflow-wrap: anywhere;
}

.url button {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.pares {
  margin: 0;
}

.pares div {
  display: flex;
  gap: 8px;
  padding: 6px 0;
  font-size: 13px;
}

.pares dt {
  flex: 0 0 150px;
  color: var(--cor-texto-2);
}

.pares dd {
  flex: 1 0 0;
  margin: 0;
  font-weight: 500;
}

.nota-dados {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
