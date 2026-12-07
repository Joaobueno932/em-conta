<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import alerta14 from '@/shared/assets/figma/alerta-14-erro.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import busca19 from '@/shared/assets/figma/busca-19-texto2.svg'
import cadeado16 from '@/shared/assets/figma/cadeado-16-texto3.svg'
import carregando22 from '@/shared/assets/figma/carregando-22-info.svg'
import check14 from '@/shared/assets/figma/check-14-destaque-forte.svg'
import checkCirculo22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import checkCirculo31 from '@/shared/assets/figma/check-circulo-31-destaque.svg'
import compartilhar19 from '@/shared/assets/figma/compartilhar-19-texto.svg'
import copiar19 from '@/shared/assets/figma/copiar-19-branco.svg'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import fechar19 from '@/shared/assets/figma/fechar-19-texto.svg'
import link13 from '@/shared/assets/figma/link-13-alerta.svg'
import link16 from '@/shared/assets/figma/link-16-texto2.svg'
import link19 from '@/shared/assets/figma/link-19-branco.svg'
import link19Texto from '@/shared/assets/figma/link-19-texto.svg'
import moedas14 from '@/shared/assets/figma/moedas-14-alerta.svg'
import olho19 from '@/shared/assets/figma/olho-19-texto.svg'
import relogio22 from '@/shared/assets/figma/relogio-22-texto3.svg'
import setaDireita19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import setaEsquerda19 from '@/shared/assets/figma/seta-esquerda-19-texto.svg'
import { useHttpClient } from '@/app/injection'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import IndicadorEtapas from '@/shared/components/IndicadorEtapas.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'
import type { components } from '@/shared/api/contract/schema'

import {
  chavesCobrancas,
  competenciaTela,
  dataTela,
  debitosVencidos,
  devedores,
} from './cobrancas-api'
import JanelaAjusteJuros from './JanelaAjusteJuros.vue'
import JanelaCompartilharLink from './JanelaCompartilharLink.vue'
import JanelaPreviaLink from './JanelaPreviaLink.vue'
import { chavesLinks, criarLink, vencimentoEmDiasUteis, type Link } from './links-api'

/**
 * Renegociar débitos (RN-01 a RN-11), lido da API (M12): associado com cobranças vencidas e os débitos →
 * condições → revisão e criação do link Pix na Solução 360. Todos os débitos vencidos entram (a seleção parcial
 * depende de definição de negócio). A renegociação ativa bloqueia outra (RN-10). Juros e multa: a fórmula da
 * configuração do cliente está pendente (DP-11); começam em zero e são ajustáveis com justificativa (OV-F10),
 * registrada na descrição do link. Cartão: fora do escopo atual.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()

const ETAPAS = ['Associado e débitos', 'Condições', 'Revisão e criação']
const etapa = ref(1)

interface Debito {
  id: number
  codigo: string
  competencia: string
  vencimento: string
  valor: number
  recebido: number
  situacao: 'VENCIDA' | 'PARCIAL'
}
const saldo = (d: Debito) => d.valor - d.recebido

// Etapa 1 (RN-01, RN-02, RN-03, RN-10 e RN-11).
const busca = ref('')
const escolhido = ref('')
const escolhidoId = ref<number | null>(null)
const listaAberta = ref(false)
const consultaDevedores = useQuery({
  queryKey: computed(() => chavesCobrancas.devedores('')),
  queryFn: () => devedores(http, ''),
})
const normalizar = (t: string) =>
  t
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
const candidatos = computed(() =>
  (consultaDevedores.data.value ?? []).map((d) => ({
    id: d.associadoId,
    nome: d.nome,
    total: Number(d.total),
    quantidade: d.cobrancas,
  })),
)
const resultados = computed(() =>
  candidatos.value.filter((c) => normalizar(c.nome).includes(normalizar(busca.value.trim()))),
)
const iniciais = (nome: string) =>
  nome
    .split(' ')
    .slice(0, 2)
    .map((p) => p[0])
    .join('')
const cadastro = computed(() => (escolhido.value ? { nome: escolhido.value } : undefined))
const consultaDebitos = useQuery({
  queryKey: computed(() => chavesCobrancas.debitos(escolhidoId.value ?? 0)),
  queryFn: () => debitosVencidos(http, escolhidoId.value!),
  enabled: computed(() => escolhidoId.value !== null),
})
const debitos = computed<Debito[]>(() =>
  (consultaDebitos.data.value ?? []).map((d: components['schemas']['DebitoVencido']) => ({
    id: d.id,
    codigo: d.codigo,
    competencia: competenciaTela(d.competencia),
    vencimento: dataTela(d.vencimento),
    valor: Number(d.valor),
    recebido: 0,
    situacao: 'VENCIDA',
  })),
)
// RN-10: renegociação ativa (link de renegociação ativo e sem pagamento) do associado.
const renegociacoes = useQuery({
  queryKey: ['links', 'renegociacoes-ativas'],
  queryFn: () =>
    http.get<components['schemas']['LinkPagamento'][]>('/v1/links?finalidade=RENEGOCIACAO'),
})
const linkAtivoDe = (associadoId: number) =>
  (renegociacoes.data.value ?? []).find(
    (l) => l.associadoId === associadoId && l.situacao === 'ATIVO' && !l.pago,
  )
const ativo = computed(() => (escolhidoId.value ? linkAtivoDe(escolhidoId.value) : undefined))
const valorDebitos = computed(() => debitos.value.reduce((s, c) => s + saldo(c), 0))

function escolher(id: number) {
  const c = candidatos.value.find((x) => x.id === id)
  escolhidoId.value = id
  escolhido.value = c?.nome ?? `Associado #${id}`
  busca.value = escolhido.value
  listaAberta.value = false
}
watch(debitos, () => prepararCondicoes())
function limparBusca() {
  busca.value = ''
  escolhido.value = ''
  escolhidoId.value = null
  listaAberta.value = true
}
watch(busca, (v) => {
  if (escolhido.value && !v.startsWith(escolhido.value)) {
    escolhido.value = ''
    escolhidoId.value = null
  }
})
const podeContinuar1 = computed(() => !!debitos.value.length && !ativo.value)

// Etapa 2 (RN-04, RN-05 e OV-F10).
const nome = ref('')
const descricao = ref('')
const meio = ref('Pix')
const prazo = ref('5')
const tipo = ref('Única')
const produto = ref('')
const juros = ref(0)
const ajuste = ref<{ de: number; justificativa: string } | null>(null)
const tentou = ref(false)
const ajusteAberto = ref(false)

function prepararCondicoes() {
  const primeiro = escolhido.value.split(' ')[0]
  nome.value = escolhido.value ? `Renegociação — ${primeiro}` : ''
  const meses = [...debitos.value].reverse().map((c) => c.competencia.slice(0, 2))
  const ano = debitos.value[0]?.competencia.slice(3) ?? ''
  descricao.value = meses.length
    ? `${meses.length > 1 ? 'Débitos' : 'Débito'} de ${meses.join(' e ')}/${ano}`
    : ''
  juros.value = 0
  ajuste.value = null
  tentou.value = false
}
const totalAPagar = computed(() => Math.round((valorDebitos.value + juros.value) * 100) / 100)
const vencimentoIso = computed(() =>
  Number(prazo.value) > 0 ? vencimentoEmDiasUteis(Number(prazo.value)) : '',
)
const vencimento = computed(() => (vencimentoIso.value ? dataTela(vencimentoIso.value) : '—'))
const erros = computed(() => ({
  nome: nome.value.trim() ? null : 'Informe um nome para identificar o link.',
  prazo: Number(prazo.value) > 0 ? null : 'Informe o prazo em dias úteis.',
}))
const faltando = computed(() => Object.values(erros.value).filter(Boolean).length)
function revisar() {
  tentou.value = true
  if (!faltando.value) etapa.value = 3
}
function aoAjustar(valor: number, justificativa: string) {
  const de = ajuste.value?.de ?? juros.value
  juros.value = valor
  ajuste.value = { de, justificativa }
  avisar('Juros e multa ajustados', `${moeda(de)} → ${moeda(valor)} · justificativa registrada.`)
}

// Vindo de uma cobrança (OV-F04, FD-01), já escolhe o associado (id).
const veioDeUmaCobranca = Number(route.query.associado)
if (Number.isInteger(veioDeUmaCobranca) && veioDeUmaCobranca > 0) {
  escolhidoId.value = veioDeUmaCobranca
  watch(
    candidatos,
    (lista) => {
      const c = lista.find((x) => x.id === veioDeUmaCobranca)
      if (c && !escolhido.value) escolher(c.id)
    },
    { immediate: true },
  )
}

// Etapa 3 (RN-06 a RN-09).
const estado = ref<'revisao' | 'criando' | 'falha' | 'criado'>('revisao')
const criado = ref<Link | null>(null)
const horaSolicitacao = ref('')
const falha = ref('')
async function criar() {
  if (!escolhidoId.value) return
  estado.value = 'criando'
  horaSolicitacao.value = new Date().toLocaleTimeString('pt-BR', {
    hour: '2-digit',
    minute: '2-digit',
  })
  const justificativa = ajuste.value ? ` · encargos ajustados: ${ajuste.value.justificativa}` : ''
  try {
    const link = await criarLink(http, {
      associadoId: escolhidoId.value,
      finalidade: 'RENEGOCIACAO',
      valor: totalAPagar.value,
      descricao: `${descricao.value.trim() || 'Débitos vencidos'}${justificativa}`.slice(0, 300),
      validoAte: vencimentoIso.value,
      cobrancaIds: debitos.value.map((d) => d.id),
    })
    criado.value = link
    estado.value = link.situacao === 'FALHA' ? 'falha' : 'criado'
    falha.value = link.falha ?? ''
    await queryClient.invalidateQueries({ queryKey: chavesLinks.todas })
  } catch (e) {
    falha.value = (e as { problem?: { detail?: string } }).problem?.detail ?? ''
    estado.value = 'falha'
  }
}

const previaAberta = ref(false)
const compartilharAberta = ref(false)
async function copiar() {
  if (criado.value?.pixCopiaCola)
    await navigator.clipboard?.writeText(criado.value.pixCopiaCola).catch(() => undefined)
  avisar('Pix copiado', 'Cole o código no canal combinado com o associado.', undefined, 'info')
}
function aoCompartilhar(canal: string) {
  avisar('Mensagem copiada', `Envie pelo ${canal} combinado com o associado.`, undefined, 'info')
}
function editarCondicoes() {
  estado.value = 'revisao'
  etapa.value = 2
}
function verLinks() {
  const l = criado.value
  void router.push({ name: 'links', query: l ? { destaque: String(l.id) } : {} })
  if (l)
    avisar(
      'Link de renegociação criado',
      `${l.codigo} · ${l.associado}. Compartilhe quando quiser.`,
    )
}
function cancelar() {
  void router.push({ name: 'links' })
}

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numero = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2 })
const codigos = computed(() => debitos.value.map((c) => c.codigo).join(' · '))
const PASSOS_ICONE = { CONCLUIDO: checkCirculo22, ANDAMENTO: carregando22, PENDENTE: relogio22 }
const passosCriacao = computed(() => [
  {
    titulo: 'Solicitação registrada no Em Conta',
    detalhe: `${new Date().toLocaleDateString('pt-BR')} ${horaSolicitacao.value}`,
    estado: 'CONCLUIDO' as const,
  },
  {
    titulo: 'Aguardando o Pix da Solução 360',
    detalhe: 'enviado há poucos segundos',
    estado: 'ANDAMENTO' as const,
  },
  {
    titulo: 'Pix disponível para copiar e compartilhar',
    detalhe: '',
    estado: 'PENDENTE' as const,
  },
])
</script>

<template>
  <main class="pagina-renegociar">
    <header class="cabecalho">
      <TrilhaNavegacao
        :itens="[
          { rotulo: 'Financeiro', para: { name: 'faturas' } },
          { rotulo: 'Links de renegociação', para: { name: 'links' } },
          { rotulo: 'Renegociar débitos' },
        ]"
      />
      <h1>Renegociar débitos</h1>
      <p>Gere um link de renegociação para os débitos vencidos do associado, pela Solução 360.</p>
    </header>

    <IndicadorEtapas :etapas="ETAPAS" :atual="estado === 'criado' ? 4 : etapa" grande />

    <div class="conteudo">
      <!-- RN-01, RN-02, RN-03, RN-10 e RN-11 -->
      <section v-if="etapa === 1" class="cartao" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">
            {{
              escolhido || resultados.length === 0
                ? 'Associado e débitos de origem'
                : 'Selecione o associado'
            }}
          </h2>
          <p v-if="escolhido">
            Todas as cobranças vencidas elegíveis do associado foram incluídas.
          </p>
          <p v-else-if="resultados.length">
            Os débitos vencidos elegíveis são carregados automaticamente.
          </p>
        </div>
        <AvisoCaixa v-if="ativo" tom="alerta" compacto>
          {{ escolhido.split(' ')[0] }} já possui a renegociação ativa {{ ativo.codigo }} ({{
            moeda(Number(ativo.valor))
          }}) com estes débitos. Reenviar a mesma operação não cria outro link. Uma nova negociação
          do mesmo associado depende de política ainda não definida.
          <template #acao>
            <RouterLink :to="{ name: 'link', params: { id: ativo.id } }" class="link-aviso">
              Ver {{ ativo.codigo }}
            </RouterLink>
          </template>
        </AvisoCaixa>
        <div class="busca-associado">
          <label for="busca-associado" class="rotulo-campo">Associado *</label>
          <span class="caixa-busca">
            <img :src="busca19" alt="" width="19.2" height="19.2" />
            <input
              id="busca-associado"
              v-model="busca"
              type="search"
              autocomplete="off"
              placeholder="Buscar associado com cobranças vencidas"
              role="combobox"
              aria-controls="resultados-associado"
              :aria-expanded="listaAberta && !escolhido && !!resultados.length"
              @focus="listaAberta = true"
              @input="listaAberta = true"
            />
          </span>
        </div>
        <div
          v-if="listaAberta && !escolhido && resultados.length"
          id="resultados-associado"
          class="resultados"
          role="listbox"
          aria-label="Associados com cobranças vencidas"
        >
          <p>Associados com cobranças vencidas</p>
          <button
            v-for="r in resultados"
            :key="r.id"
            type="button"
            role="option"
            aria-selected="false"
            class="resultado"
            @click="escolher(r.id)"
          >
            <span class="linha-resultado">
              <span class="avatar" aria-hidden="true">{{ iniciais(r.nome) }}</span>
              <strong>{{ r.nome }}</strong>
              <b>{{ moeda(r.total) }}</b>
            </span>
            <span class="chips">
              <span
                >{{ r.quantidade }}
                {{ r.quantidade === 1 ? 'cobrança vencida' : 'cobranças vencidas' }}</span
              >
            </span>
            <span v-if="linkAtivoDe(r.id)" class="ativa">
              <img :src="link13" alt="" width="13.2" height="13.2" />
              Renegociação ativa: {{ linkAtivoDe(r.id)?.codigo }}
            </span>
          </button>
        </div>
        <div v-else-if="!escolhido && busca.trim() && !resultados.length" class="estado">
          <EstadoSemResultados
            titulo="Nenhum associado com débitos vencidos"
            :texto="`A busca considera apenas associados com cobranças vencidas. “${busca.trim()}” não possui cobranças vencidas em aberto.`"
            :icone="checkCirculo31"
            acao="Limpar busca"
            @acao="limparBusca"
          />
        </div>
        <template v-else-if="escolhido && debitos.length">
          <table class="debitos">
            <colgroup>
              <col style="width: 34px" />
              <col style="width: 120px" />
              <col style="width: 110px" />
              <col style="width: 120px" />
              <col style="width: 120px" />
              <col style="width: 120px" />
              <col style="width: 140px" />
              <col />
            </colgroup>
            <thead>
              <tr>
                <th scope="col"><span class="visualmente-oculto">Incluída</span></th>
                <th scope="col">Cobrança</th>
                <th scope="col">Competência</th>
                <th scope="col">Vencimento</th>
                <th scope="col">Valor original</th>
                <th scope="col">Recebido</th>
                <th scope="col">Saldo pendente</th>
                <th scope="col">Situação</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="d in debitos" :key="d.codigo">
                <td>
                  <span class="incluido"
                    ><img :src="check14" alt="Incluída" width="14.4" height="14.4"
                  /></span>
                </td>
                <td class="forte">{{ d.codigo }}</td>
                <td>{{ d.competencia }}</td>
                <td>{{ d.vencimento }}</td>
                <td>{{ moeda(d.valor) }}</td>
                <td>{{ moeda(d.recebido) }}</td>
                <td class="forte">{{ moeda(saldo(d)) }}</td>
                <td>
                  <span class="selo" :class="d.situacao === 'PARCIAL' ? 'parcial' : 'vencida'">
                    <img
                      :src="d.situacao === 'PARCIAL' ? moedas14 : alerta14"
                      alt=""
                      width="14.4"
                      height="14.4"
                    />
                    {{ d.situacao === 'PARCIAL' ? 'Parcialmente paga' : 'Vencida' }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
          <p class="total-debitos">
            <span>Valor dos débitos (preenchido automaticamente)</span>
            <strong>{{ moeda(valorDebitos) }}</strong>
          </p>
          <AvisoCaixa tom="info" compacto>
            A seleção parcial de débitos não está disponível — depende de definição de negócio.
          </AvisoCaixa>
        </template>
        <div v-else-if="escolhido" class="estado">
          <EstadoSemResultados
            titulo="Sem débitos elegíveis"
            :texto="`${escolhido} foi localizado, mas não tem mais cobranças vencidas (baixa confirmada após a busca).`"
            :icone="checkCirculo31"
            acao="Escolher outro associado"
            @acao="limparBusca"
          />
        </div>
        <AvisoCaixa v-if="!escolhido && resultados.length" tom="info" compacto>
          Somente associados com cobranças vencidas aparecem na busca. Renegociações ativas são
          sinalizadas, com acesso ao link existente.
        </AvisoCaixa>
      </section>

      <!-- RN-04 e RN-05 -->
      <section v-else-if="etapa === 2" class="cartao" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Defina as condições</h2>
          <p>Campos com * são obrigatórios.</p>
        </div>
        <AvisoCaixa v-if="tentou && faltando" tom="erro" compacto>
          Preencha
          {{ faltando === 1 ? 'o campo obrigatório' : `os ${faltando} campos obrigatórios` }}
          para continuar. Nada foi enviado à Solução 360.
        </AvisoCaixa>
        <div class="dupla">
          <CampoEntrada
            v-model="nome"
            rotulo="Nome da renegociação"
            obrigatorio
            :erro="tentou ? erros.nome : null"
          />
          <CampoEntrada v-model="descricao" rotulo="Descrição" />
        </div>
        <div class="tripla">
          <div class="leitura">
            <span class="rotulo">Valor dos débitos</span>
            <span class="caixa">
              <img :src="cadeado16" alt="" width="15.6" height="15.6" />
              {{ moeda(valorDebitos) }}
            </span>
            <span class="ajuda">Soma dos saldos pendentes de origem</span>
          </div>
          <div class="leitura">
            <span class="rotulo">
              Juros e multa
              <button type="button" class="ajustar" @click="ajusteAberto = true">Ajustar</button>
            </span>
            <span class="caixa caixa--editavel">{{ moeda(juros) }}</span>
            <span class="ajuda">
              <template v-if="ajuste"
                >Ajustado com justificativa: {{ ajuste.justificativa }}</template
              >
              <template v-else>
                Fórmula da configuração do cliente pendente (DP-11): informe com justificativa, se
                houver
              </template>
            </span>
          </div>
          <div class="leitura">
            <span class="rotulo">Total a pagar</span>
            <span class="caixa">
              <img :src="cadeado16" alt="" width="15.6" height="15.6" />
              {{ moeda(totalAPagar) }}
            </span>
            <span class="ajuda">Débitos + juros e multa</span>
          </div>
        </div>
        <div class="secao" role="radiogroup" aria-labelledby="rotulo-meio">
          <span id="rotulo-meio" class="rotulo-campo">Meio de pagamento *</span>
          <div class="dupla">
            <CartaoOpcao
              v-model="meio"
              valor="Pix"
              nome="meio-renegociacao"
              titulo="Pix"
              descricao="Pagamento instantâneo"
            />
            <CartaoOpcao
              v-model="meio"
              valor="Cartão de crédito"
              nome="meio-renegociacao"
              titulo="Cartão de crédito"
              descricao="Fora do escopo atual"
              desabilitado
            />
          </div>
        </div>
        <div class="dupla">
          <CampoEntrada
            v-model="prazo"
            rotulo="Prazo para vencimento (dias úteis)"
            obrigatorio
            :ajuda="`Vencimento estimado: ${vencimento}`"
            :erro="tentou ? erros.prazo : null"
          />
          <CampoEscolhaFiltro
            v-model="tipo"
            rotulo="Tipo de cobrança"
            formulario
            :opcoes="[{ valor: 'Única', rotulo: 'Única' }]"
          />
        </div>
        <div class="dupla">
          <CampoEscolhaFiltro
            v-model="produto"
            rotulo="Produto (opcional)"
            formulario
            :opcoes="[{ valor: '', rotulo: 'Nenhum' }]"
          />
          <div class="leitura">
            <span class="rotulo">Conexão de pagamento</span>
            <span class="caixa">
              <img :src="cadeado16" alt="" width="15.6" height="15.6" />
              Solução 360 (Devex)
            </span>
            <span class="ajuda">Integração Devex · ambiente configurado pelo administrador</span>
          </div>
        </div>
      </section>

      <!-- RN-07 -->
      <section v-else-if="estado === 'criando'" class="cartao" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Criando o link na Solução 360</h2>
          <p>Aguarde o retorno da integração.</p>
        </div>
        <ol class="passos" aria-live="polite">
          <li v-for="p in passosCriacao" :key="p.titulo" :class="`passo--${p.estado}`">
            <img :src="PASSOS_ICONE[p.estado]" alt="" width="21.6" height="21.6" />
            <span>
              <strong>{{ p.titulo }}</strong>
              <span v-if="p.detalhe">{{ p.detalhe }}</span>
            </span>
          </li>
        </ol>
      </section>

      <!-- RN-09 -->
      <section
        v-else-if="estado === 'criado' && criado"
        class="cartao"
        aria-labelledby="titulo-etapa"
      >
        <AvisoCaixa tom="sucesso" compacto>
          Link de renegociação criado ({{ criado.codigo }}). O link ainda não foi enviado ao
          associado.
        </AvisoCaixa>
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">{{ criado.nome }}</h2>
          <p>
            {{ criado.codigo }} · Pix · vence em {{ criado.vencimento }} ·
            {{ moeda(criado.valor) }}
          </p>
        </div>
        <span class="url">
          <img :src="link16" alt="" width="15.6" height="15.6" />
          {{ criado.pixCopiaCola }}
        </span>
        <div class="acoes-link">
          <BotaoAcao variante="primario" :icone="copiar19" @click="copiar">Copiar Pix</BotaoAcao>
          <BotaoAcao variante="texto" :icone="olho19" @click="previaAberta = true">
            Abrir prévia
          </BotaoAcao>
          <BotaoAcao variante="texto" :icone="compartilhar19" @click="compartilharAberta = true">
            Compartilhar
          </BotaoAcao>
        </div>
        <ol class="passos">
          <li v-for="p in criado.historico" :key="p.titulo" :class="`passo--${p.estado}`">
            <img
              :src="p.estado === 'CONCLUIDO' ? checkCirculo22 : relogio22"
              alt=""
              width="21.6"
              height="21.6"
            />
            <span>
              <strong>{{ p.titulo }}</strong>
              <span>{{ p.detalhe }}</span>
            </span>
          </li>
        </ol>
      </section>

      <!-- RN-06 e RN-08 -->
      <section v-else class="cartao" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Revise antes de criar o link</h2>
          <p v-if="estado !== 'falha'">Nenhum link é criado até você confirmar.</p>
        </div>
        <AvisoCaixa v-if="estado === 'falha'" tom="erro" compacto>
          A Solução 360 não concluiu o link{{ falha ? ` (${falha})` : '' }}. Seus dados foram
          preservados; confira na lista de links antes de tentar de novo.
        </AvisoCaixa>
        <dl class="pares pares--revisao">
          <div>
            <dt>Associado</dt>
            <dd>{{ escolhido }}</dd>
          </div>
          <div>
            <dt>Débitos abrangidos</dt>
            <dd>{{ debitos.map((c) => `${c.codigo} (${c.competencia})`).join(' · ') }}</dd>
          </div>
          <div>
            <dt>Valor dos débitos</dt>
            <dd>{{ moeda(valorDebitos) }}</dd>
          </div>
          <div>
            <dt>Juros e multa</dt>
            <dd>
              {{ moeda(juros) }} · {{ ajuste ? 'ajustado' : 'sem encargos' }} ({{
                numero(valorDebitos)
              }}
              + {{ numero(juros) }} = {{ numero(totalAPagar) }})
            </dd>
          </div>
          <div>
            <dt>Total a pagar</dt>
            <dd>{{ moeda(totalAPagar) }}</dd>
          </div>
          <div>
            <dt>Meio de pagamento</dt>
            <dd>{{ meio }}</dd>
          </div>
          <div>
            <dt>Prazo e tipo</dt>
            <dd>{{ prazo }} dias úteis (vence em {{ vencimento }}) · {{ tipo }}</dd>
          </div>
          <div>
            <dt>Nome</dt>
            <dd>{{ nome }}</dd>
          </div>
        </dl>
        <AvisoCaixa tom="alerta" compacto>
          Criar o link não dá baixa nos débitos de origem nem altera a situação do associado. O
          saldo só muda com pagamento confirmado pela integração.
        </AvisoCaixa>
      </section>

      <aside class="cartao resumo" aria-labelledby="titulo-resumo">
        <h2 id="titulo-resumo">Resumo</h2>
        <dl class="pares">
          <div>
            <dt>Associado</dt>
            <dd>{{ cadastro ? cadastro.nome : '—' }}</dd>
          </div>
          <div>
            <dt>Débitos de origem</dt>
            <dd>{{ escolhido || busca.trim() ? codigos || 'Nenhum' : '—' }}</dd>
          </div>
          <template v-if="escolhido && (etapa > 1 || debitos.length)">
            <div>
              <dt>Valor dos débitos</dt>
              <dd>{{ moeda(valorDebitos) }}</dd>
            </div>
          </template>
          <template v-if="etapa > 1">
            <div>
              <dt>Juros e multa</dt>
              <dd>{{ moeda(juros) }}</dd>
            </div>
            <template v-if="estado === 'criado'">
              <div>
                <dt>Situação do link</dt>
                <dd>Ativo</dd>
              </div>
              <div>
                <dt>Pagamento</dt>
                <dd>Não confirmado</dd>
              </div>
            </template>
            <template v-else>
              <div>
                <dt>Meio de pagamento</dt>
                <dd>{{ meio }}</dd>
              </div>
              <div>
                <dt>Prazo</dt>
                <dd>{{ prazo || '—' }} dias úteis · {{ tipo }}</dd>
              </div>
            </template>
          </template>
        </dl>
        <p v-if="etapa > 1" class="total-resumo">
          <span>Total a pagar</span>
          <strong>{{ moeda(totalAPagar) }}</strong>
        </p>
      </aside>
    </div>

    <footer class="acoes">
      <BotaoAcao variante="texto" :icone="fechar19" @click="cancelar">Cancelar</BotaoAcao>
      <span class="espaco" />
      <template v-if="etapa === 1">
        <BotaoAcao
          variante="primario"
          :icone="setaDireita19"
          :desabilitado="!podeContinuar1"
          @click="etapa = 2"
        >
          Continuar
        </BotaoAcao>
      </template>
      <template v-else-if="etapa === 2">
        <BotaoAcao :icone="setaEsquerda19" @click="etapa = 1">Voltar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="setaDireita19" @click="revisar">Revisar</BotaoAcao>
      </template>
      <template v-else-if="estado === 'revisao'">
        <BotaoAcao :icone="setaEsquerda19" @click="etapa = 2">Voltar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="link19" @click="criar">
          Criar link de renegociação
        </BotaoAcao>
      </template>
      <template v-else-if="estado === 'falha'">
        <BotaoAcao :icone="editar19" @click="editarCondicoes"> Editar condições </BotaoAcao>
        <BotaoAcao variante="primario" :icone="atualizar19" @click="criar">
          Tentar novamente
        </BotaoAcao>
      </template>
      <template v-else-if="estado === 'criado'">
        <BotaoAcao :icone="link19Texto" @click="verLinks">Ver links de renegociação</BotaoAcao>
      </template>
    </footer>

    <JanelaAjusteJuros v-model:aberta="ajusteAberto" :calculado="0" @aplicar="aoAjustar" />
    <template v-if="criado">
      <JanelaPreviaLink v-model:aberta="previaAberta" :link="criado" />
      <JanelaCompartilharLink
        v-model:aberta="compartilharAberta"
        :link="criado"
        @confirmar="aoCompartilhar"
      />
    </template>
  </main>
</template>

<style scoped>
.pagina-renegociar {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.cabecalho :deep(.trilha-navegacao a) {
  color: var(--cor-destaque);
}

.cabecalho h1 {
  margin: 0;
  font-size: 32px;
  font-weight: 700;
}

.cabecalho p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.conteudo {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.cartao {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 14px;
  box-sizing: border-box;
  min-width: 0;
  margin: 0;
  padding: 20px 22px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.resumo {
  flex: 0 0 400px;
  gap: 0;
  padding: 18px 20px;
}

.resumo h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.titulo-etapa {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.titulo-etapa h2 {
  margin: 0;
  font-size: 19px;
  font-weight: 600;
}

.titulo-etapa p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.link-aviso {
  color: var(--cor-alerta);
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
  white-space: nowrap;
}

/* Busca de associado: rótulo de 14 px Medium; caixa com a borda verde de 1,5 px do foco. */
.busca-associado {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rotulo-campo {
  font-size: 14px;
  font-weight: 500;
}

.caixa-busca {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

.caixa-busca:focus-within {
  padding: 10.5px 13.5px;
  border: 1.5px solid var(--cor-destaque);
}

.caixa-busca img {
  display: block;
  flex-shrink: 0;
}

.caixa-busca input {
  flex: 1 0 0;
  min-width: 0;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  outline: none;
}

/* Resultados: borda, raio de 10 px, 6 px de respiro e a sombra 0 10 24 .14. */
.resultados {
  display: flex;
  flex-direction: column;
  padding: 6px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  box-shadow: 0 10px 24px rgb(13 38 20 / 14%);
}

.resultados > p {
  margin: 0;
  padding: 4px;
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 600;
}

.resultado {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px;
  border: none;
  border-bottom: 1px solid var(--cor-borda);
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.resultado:hover,
.resultado:focus-visible {
  background: var(--cor-fundo);
}

.linha-resultado {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 31px;
  height: 31px;
  border-radius: 15.5px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 10.54px;
  font-weight: 500;
}

.linha-resultado strong {
  flex: 1 0 0;
  font-size: 14px;
  font-weight: 500;
}

.linha-resultado b {
  color: var(--cor-erro);
  font-size: 14px;
  font-weight: 600;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding-left: 42px;
}

.chips span {
  padding: 3px 8px;
  border-radius: 10px;
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
  font-size: 11px;
  font-weight: 500;
}

.ativa {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-left: 42px;
  color: var(--cor-alerta);
  font-size: 11px;
  font-weight: 500;
}

.ativa img,
.incluido img,
.selo img,
.url img,
.caixa img {
  display: block;
}

.estado {
  display: flex;
  justify-content: center;
  padding: 20px 0;
}

.debitos {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
}

.debitos th {
  padding: 8px 10px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

.debitos th:first-child {
  border-radius: 6px 0 0 6px;
}

.debitos th:last-child {
  border-radius: 0 6px 6px 0;
}

.debitos td {
  padding: 14px 10px;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.forte {
  font-weight: 600;
}

.incluido {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border-radius: 4px;
  background: var(--cor-destaque-suave);
}

.selo {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px 4px 9px;
  border-radius: 14px;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}

.selo.vencida {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.selo.parcial {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.total-debitos {
  display: flex;
  justify-content: space-between;
  margin: 0;
  padding: 0 12px;
}

.total-debitos span {
  font-size: 14px;
  font-weight: 500;
}

.total-debitos strong {
  font-size: 16px;
  font-weight: 700;
}

.dupla,
.tripla {
  display: flex;
  gap: 14px;
}

.dupla > *,
.tripla > * {
  flex: 1 0 0;
  min-width: 0;
}

.secao {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

/* Read-only Field (OV-F10, RN-04): 13 px Medium, caixa superfície-2 com o cadeado e ajuda de 11 px. */
.leitura {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.leitura .rotulo {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 500;
}

.leitura .caixa {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 14px;
}

.leitura .caixa--editavel {
  background: var(--cor-superficie);
  color: var(--cor-texto);
}

.leitura .ajuda {
  color: var(--cor-texto-3);
  font-size: 11px;
}

.ajustar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}

.pares {
  margin: 0;
}

.pares div {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.pares dt {
  flex: 0 0 170px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.pares dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

.pares--revisao dt {
  flex-basis: 170px;
}

.total-resumo {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0;
  padding-top: 12px;
}

.total-resumo span {
  font-size: 15px;
  font-weight: 600;
}

.total-resumo strong {
  color: var(--cor-destaque);
  font-size: 18px;
  font-weight: 700;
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

.passo--ANDAMENTO img {
  animation: girar 1.2s linear infinite;
}

@keyframes girar {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .passo--ANDAMENTO img {
    animation: none;
  }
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

.url {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 13px;
  font-weight: 500;
}

.acoes-link {
  display: flex;
  gap: 8px;
}

.acoes {
  display: flex;
  align-items: center;
  gap: 12px;
}

.espaco {
  flex: 1 0 0;
}

.nota-dados {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
