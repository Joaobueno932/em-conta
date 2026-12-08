<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'

import AvatarIniciais from '@/shared/components/AvatarIniciais.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import BotaoAdicionar from '@/shared/components/BotaoAdicionar.vue'
import CaixaLateral from '@/shared/components/CaixaLateral.vue'
import ItemAnexo from '@/shared/components/ItemAnexo.vue'
import ItemCaixaLateral from '@/shared/components/ItemCaixaLateral.vue'
import ItemFatura from '@/shared/components/ItemFatura.vue'
import SeloContorno from '@/shared/components/SeloContorno.vue'
import { avisar } from '@/shared/components/use-avisos'
import alerta17 from '@/shared/assets/figma/alerta-17-alerta.svg'
import cadeado13 from '@/shared/assets/figma/cadeado-13-texto3.svg'
import caixa20 from '@/shared/assets/figma/caixa-20-texto.svg'
import casaRaio18 from '@/shared/assets/figma/casa-raio-18-texto2.svg'
import casaRaio20 from '@/shared/assets/figma/casa-raio-20-texto.svg'
import checkCirculo17 from '@/shared/assets/figma/check-circulo-17-destaque.svg'
import conversa20 from '@/shared/assets/figma/conversa-20-texto.svg'
import desvincular17 from '@/shared/assets/figma/fechar-17-texto2.svg'
import fatura20 from '@/shared/assets/figma/arquivo-20-texto2.svg'
import historico19 from '@/shared/assets/figma/historico-19-texto.svg'
import historico20 from '@/shared/assets/figma/historico-20-destaque.svg'
import imagem24 from '@/shared/assets/figma/imagem-24-destaque.svg'
import moeda20 from '@/shared/assets/figma/moeda-20-texto.svg'
import om from '@/shared/assets/figma/om-26.png'
import recibo22 from '@/shared/assets/figma/recibo-22-texto.svg'
import relogio17 from '@/shared/assets/figma/relogio-17-info.svg'
import robo17 from '@/shared/assets/figma/robo-17-destaque.svg'
import robo20 from '@/shared/assets/figma/robo-20-texto.svg'
import seta17 from '@/shared/assets/figma/seta-direita-17-texto2.svg'
import solar20 from '@/shared/assets/figma/solar-20-texto.svg'
import tarefas22 from '@/shared/assets/figma/tarefas-22-texto.svg'
import telefone17 from '@/shared/assets/figma/telefone-17-destaque.svg'
import whatsapp18 from '@/shared/assets/figma/whatsapp-18-destaque.svg'
import whatsappConversa18 from '@/shared/assets/figma/whatsapp-18-texto2.svg'

import type { Associado, UnidadeConsumidora } from '../associados-api'
import { formatarTelefone } from '../associados-api'
import {
  ACEITOS_DOCUMENTO,
  chavesDocumentos,
  enviarDocumento,
  LIMITE_DOCUMENTO_BYTES,
  listarDocumentos,
  removerDocumento,
  definirVisibilidadeCliente,
  tamanhoLegivel,
  type DocumentoAssociado,
} from '../documentos-api'
import type { ComplementoAssociado } from './associado-demo.mock'
import { cadastroDe, enderecoResumido } from './cadastro-associado'
import { situacaoDaUc } from './ucs-demo.mock'

export type AcaoVisaoGeral =
  | 'criar-atividade'
  | 'gerar-cobranca'
  | 'vincular-geradora'
  | 'vincular-negocio'
  | 'vincular-produto'
  | 'vincular-uc'
  | 'criar-chamado'
  | 'captura'

/**
 * Aba Visão geral da página do associado (AD-01, lido pelo MCP figma): o cartão "Dados do
 * associado" de 330 px, a coluna de atividade (atividades em aberto, cobrança aguardando pagamento
 * e o acesso ao Histórico) e a coluna de 350 px com as caixas de vínculos. Os dados cadastrais,
 * contatos e UCs vêm da API; datas, atividades e as caixas laterais vêm do complemento
 * demonstrativo (associado-demo.mock.ts).
 */
const props = defineProps<{
  associado: Associado
  complemento: ComplementoAssociado
  ucs: UnidadeConsumidora[] | undefined
  podeVerUcs: boolean
  podeEditar: boolean
  podeVerDocumentos: boolean
  podeEnviarDocumentos: boolean
}>()

const http = useHttpClient()
const queryClient = useQueryClient()
const emit = defineEmits<{ aba: [aba: string]; acao: [acao: AcaoVisaoGeral] }>()

const c = computed(() => props.complemento)
const cad = computed(() => cadastroDe(props.associado))
const pj = computed(() => props.associado.tipo === 'PJ')
const contatoPrincipal = computed(() => props.associado.contatos[0])
const telefone = computed(() => formatarTelefone(contatoPrincipal.value?.telefone))
const email = computed(() => contatoPrincipal.value?.email || '—')
const comunicacao = computed(() => {
  const partes: string[] = []
  if (cad.value.comunicacao.relatorioEmail) partes.push('Relatório por e-mail')
  if (cad.value.comunicacao.relatorioWhatsapp) partes.push('Relatório por WhatsApp')
  if (cad.value.comunicacao.portal) partes.push('Portal do associado ativo')
  return partes.join(' · ') || '—'
})
const datas = computed(() => [
  { rotulo: 'Captação', valor: c.value.datas.captacao || '—' },
  { rotulo: 'Assinatura', valor: c.value.datas.assinatura || '—' },
  {
    rotulo: 'Ativação',
    valor: c.value.datas.ativacao ? `${c.value.datas.ativacao} (automática)` : '—',
  },
])

const ucsVisiveis = computed(() =>
  (props.ucs ?? []).slice(0, 3).map((uc) => ({ uc, selo: situacaoDaUc(uc.numero) })),
)
const totalUcs = computed(() => props.ucs?.length ?? props.associado.quantidadeUcs)

// Arquivos (AD-01): os documentos do associado na API. "Anexos" são os do tipo Outro, enviados por
// aqui; "Documentos", os demais tipos (identificação, comprovantes, contrato social…).
type AbaArquivos = 'anexos' | 'documentos'
const abaArquivos = ref<AbaArquivos>('anexos')
const entrada = ref<HTMLInputElement | null>(null)
const arrastando = ref(false)

const lista = useQuery({
  queryKey: computed(() => chavesDocumentos.lista(props.associado.id)),
  queryFn: () => listarDocumentos(http, props.associado.id),
  enabled: computed(() => props.podeVerDocumentos),
})
const anexos = computed(() => (lista.data.value ?? []).filter((d) => d.tipo === 'OUTRO'))
const documentos = computed(() => (lista.data.value ?? []).filter((d) => d.tipo !== 'OUTRO'))
const recarregarDocumentos = () =>
  queryClient.invalidateQueries({ queryKey: chavesDocumentos.lista(props.associado.id) })

const envio = useMutation({
  mutationFn: (arquivo: File) => enviarDocumento(http, props.associado.id, arquivo, 'OUTRO'),
  onSuccess: async (documento) => {
    await recarregarDocumentos()
    avisar('Registrado com sucesso', `${documento.nomeArquivo} anexado ao cadastro.`)
  },
  onError: (erro, arquivo) =>
    avisar(`${arquivo.name} não foi anexado`, describeApiError(erro), undefined, 'info'),
})

function anexar(arquivos: FileList | null | undefined) {
  for (const arquivo of Array.from(arquivos ?? [])) {
    if (arquivo.size > LIMITE_DOCUMENTO_BYTES) {
      avisar(
        `${arquivo.name} não foi anexado`,
        'Arquivo acima do limite de 10 MB.',
        undefined,
        'info',
      )
    } else {
      envio.mutate(arquivo)
    }
  }
  if (entrada.value) entrada.value.value = ''
}

function soltar(evento: DragEvent) {
  arrastando.value = false
  if (props.podeEnviarDocumentos) anexar(evento.dataTransfer?.files)
}

const remocao = useMutation({
  mutationFn: (documento: DocumentoAssociado) =>
    removerDocumento(http, props.associado.id, documento),
  onSuccess: async (_, documento) => {
    await recarregarDocumentos()
    avisar('Registrado com sucesso', `${documento.nomeArquivo} removido do cadastro.`)
  },
  onError: (erro) => avisar('Não foi possível remover', describeApiError(erro), undefined, 'info'),
})

const visibilidade = useMutation({
  mutationFn: (documento: DocumentoAssociado) =>
    definirVisibilidadeCliente(http, props.associado.id, documento, !documento.visivelCliente),
  onSuccess: async (_, documento) => {
    await recarregarDocumentos()
    avisar(
      'Registrado com sucesso',
      documento.visivelCliente
        ? `${documento.nomeArquivo} não aparece mais no app do cliente.`
        : `${documento.nomeArquivo} agora aparece no app do cliente.`,
    )
  },
  onError: (erro) =>
    avisar('Não foi possível alterar a visibilidade', describeApiError(erro), undefined, 'info'),
})

function desvincularGeradora(indice: number) {
  const [removida] = c.value.geradoras.splice(indice, 1)
  if (removida) avisar('Registrado com sucesso', 'A alteração foi registrada na linha do tempo')
}

function baixarFatura(referencia: string) {
  avisar('Download iniciado', `Fatura de ${referencia} (arquivo demonstrativo).`, undefined, 'info')
}
</script>

<template>
  <div class="visao-geral">
    <section class="cartao-aba resumo" aria-labelledby="titulo-resumo">
      <div class="cabecalho-cartao">
        <h2 id="titulo-resumo">Dados do associado</h2>
        <button type="button" class="link" @click="emit('aba', 'dados')">Ver tudo</button>
      </div>
      <dl>
        <div class="dado">
          <dt>{{ pj ? 'Razão social' : 'Nome completo' }}</dt>
          <dd>{{ associado.nome }}</dd>
        </div>
        <div class="dado">
          <dt>{{ pj ? 'CNPJ' : 'CPF' }}</dt>
          <dd>{{ associado.documento }}</dd>
        </div>
        <div class="dado">
          <dt>Telefone</dt>
          <dd class="com-acoes">
            {{ telefone }}
            <template v-if="telefone !== '—'">
              <RouterLink
                :to="{ name: 'atendimento' }"
                class="acao-contato"
                aria-label="Abrir WhatsApp no Atendimento"
              >
                <img :src="whatsapp18" alt="" />
              </RouterLink>
              <img :src="telefone17" alt="" class="acao-contato" title="Ligar" />
            </template>
          </dd>
        </div>
        <div class="dado">
          <dt>E-mail</dt>
          <dd>{{ email }}</dd>
        </div>
        <div v-if="pj" class="dado">
          <dt>Representante legal</dt>
          <dd>{{ contatoPrincipal?.nome || '—' }}</dd>
        </div>
        <div class="dado">
          <dt>Concessionária</dt>
          <dd>{{ cad.concessionaria || ucs?.[0]?.concessionariaNome || '—' }}</dd>
        </div>
        <div class="dado">
          <dt>Vendedor responsável</dt>
          <dd>{{ cad.vendedor || '—' }}</dd>
        </div>
        <div class="dado">
          <dt>Responsáveis</dt>
          <dd class="avatares">
            <AvatarIniciais v-for="nome in cad.responsaveis" :key="nome" :nome="nome" />
            <template v-if="!cad.responsaveis.length">—</template>
          </dd>
        </div>
        <div class="dado">
          <dt>Compartilhado com</dt>
          <dd class="avatares encavalados">
            <AvatarIniciais v-for="nome in cad.compartilhadoCom" :key="nome" :nome="nome" />
            <template v-if="!cad.compartilhadoCom.length">—</template>
          </dd>
        </div>
        <div class="dado">
          <dt>Tags</dt>
          <dd class="tags">
            <span v-for="tag in cad.tags" :key="tag" class="tag">{{ tag }}</span>
            <template v-if="!cad.tags.length">—</template>
          </dd>
        </div>
        <div class="dado">
          <dt>Origem do contato</dt>
          <dd>{{ cad.origem || '—' }}</dd>
        </div>
        <div class="dado">
          <dt>Endereço da sede</dt>
          <dd>{{ enderecoResumido(cad.endereco) }}</dd>
        </div>
        <div class="dado">
          <dt>Datas (sistema)</dt>
          <dd class="datas">
            <span v-for="d in datas" :key="d.rotulo" class="data">
              <img :src="cadeado13" alt="" />
              <span class="rotulo-data">{{ d.rotulo }}: </span>
              {{ d.valor }}
            </span>
          </dd>
        </div>
        <div class="dado">
          <dt>Comunicação e acesso</dt>
          <dd>{{ comunicacao }}</dd>
        </div>
        <div class="dado">
          <dt>Campos personalizados</dt>
          <dd class="personalizados">
            <span v-for="p in cad.camposPersonalizados" :key="p.nome"
              >{{ p.nome }}: {{ p.valor }}</span
            >
            <template v-if="!cad.camposPersonalizados.length">—</template>
          </dd>
        </div>
      </dl>
      <div v-if="podeEditar" class="acoes-resumo">
        <RouterLink :to="{ name: 'associado-editar', params: { id: associado.id } }" class="link">
          Editar cadastro
        </RouterLink>
      </div>
    </section>

    <div class="coluna-atividade">
      <div class="resumo-acao">
        <img :src="tarefas22" alt="" />
        <p>
          {{
            c.atividadesAbertas
              ? `Este associado possui ${c.atividadesAbertas} ${c.atividadesAbertas === 1 ? 'atividade' : 'atividades'} em aberto`
              : 'Este associado não possui atividades em aberto'
          }}
        </p>
        <BotaoAcao variante="primario" @click="emit('acao', 'criar-atividade')">
          Criar atividade
        </BotaoAcao>
      </div>
      <div class="resumo-acao">
        <img :src="recibo22" alt="" />
        <p>
          {{
            c.cobrancaAberta
              ? `1 cobrança aguardando pagamento — ${c.cobrancaAberta.valor} · vence em ${c.cobrancaAberta.vencimento}`
              : 'Nenhuma cobrança aguardando pagamento'
          }}
        </p>
        <BotaoAcao variante="primario" @click="emit('acao', 'gerar-cobranca')">
          Gerar cobrança
        </BotaoAcao>
      </div>
      <div class="acesso-historico">
        <span class="circulo"><img :src="historico20" alt="" /></span>
        <div class="textos-historico">
          <p class="titulo-historico">Linha do tempo e atendimentos</p>
          <p>
            Notas, e-mails, mensagens, cobranças, alterações e conversas de atendimento ficam na aba
            Histórico.
          </p>
        </div>
        <BotaoAcao :icone="historico19" @click="emit('aba', 'historico')"
          >Abrir histórico</BotaoAcao
        >
      </div>
    </div>

    <div class="coluna-vinculos">
      <CaixaLateral titulo="Conversas" :icone="conversa20" :contagem="c.conversas.length">
        <ItemCaixaLateral
          v-for="conversa in c.conversas"
          :key="conversa.titulo"
          :titulo="conversa.titulo"
          :detalhe="conversa.detalhe"
          :icone="whatsappConversa18"
          :para="{ name: 'atendimento' }"
        >
          <template #fim>
            <span class="selo-aberta">{{ conversa.situacao }}</span>
            <img :src="seta17" alt="" />
          </template>
        </ItemCaixaLateral>
      </CaixaLateral>

      <section class="caixa-arquivos" aria-label="Arquivos">
        <div class="abas-arquivos" role="tablist" aria-label="Arquivos do associado">
          <button
            type="button"
            role="tab"
            :aria-selected="abaArquivos === 'anexos'"
            @click="abaArquivos = 'anexos'"
          >
            Anexos
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="abaArquivos === 'documentos'"
            @click="abaArquivos = 'documentos'"
          >
            Documentos
          </button>
          <button type="button" role="tab" :aria-selected="false" @click="emit('aba', 'contratos')">
            Contratos
          </button>
        </div>
        <template v-if="abaArquivos === 'anexos'">
          <label
            v-if="podeEnviarDocumentos"
            class="enviar-anexo"
            :class="{ arrastando }"
            @dragover.prevent="arrastando = true"
            @dragleave="arrastando = false"
            @drop.prevent="soltar"
          >
            <input
              ref="entrada"
              type="file"
              class="visualmente-oculto"
              :accept="ACEITOS_DOCUMENTO"
              multiple
              @change="anexar(($event.target as HTMLInputElement).files)"
            />
            <img :src="imagem24" alt="" />
            <span class="chamada"><strong>Selecione um arquivo</strong> ou arraste</span>
            <span class="formatos">PNG, JPG, PDF · até 10 MB</span>
          </label>
          <ItemAnexo
            v-for="anexo in anexos"
            :key="anexo.id"
            :nome="anexo.nomeArquivo"
            :tamanho="tamanhoLegivel(anexo.tamanho)"
            :removivel="podeEnviarDocumentos"
            @remover="remocao.mutate(anexo)"
          />
          <p v-if="podeVerDocumentos && lista.isSuccess.value && !anexos.length" class="vazio">
            Nenhum anexo.
          </p>
        </template>
        <template v-else>
          <ItemCaixaLateral
            v-for="doc in documentos"
            :key="doc.id"
            :titulo="doc.tipoRotulo"
            :detalhe="
              [doc.descricao, doc.ucNumero ? `UC ${doc.ucNumero}` : '', doc.nomeArquivo]
                .filter(Boolean)
                .join(' · ')
            "
          >
            <template #fim>
              <button
                v-if="podeEnviarDocumentos"
                type="button"
                class="visivel-cliente"
                :aria-pressed="!!doc.visivelCliente"
                :disabled="visibilidade.isPending.value"
                :title="
                  doc.visivelCliente
                    ? 'Visível no app do cliente: clique para esconder'
                    : 'Oculto no app do cliente: clique para mostrar'
                "
                @click="visibilidade.mutate(doc)"
              >
                {{ doc.visivelCliente ? 'Visível ao cliente' : 'Oculto do cliente' }}
              </button>
              <span v-else-if="doc.visivelCliente" class="visivel-cliente">Visível ao cliente</span>
            </template>
          </ItemCaixaLateral>
          <p v-if="!documentos.length" class="vazio">Nenhum documento entregue.</p>
        </template>
      </section>

      <CaixaLateral titulo="Geradoras" :icone="solar20" :contagem="c.geradoras.length">
        <ItemCaixaLateral
          v-for="(g, i) in c.geradoras"
          :key="g.titulo"
          :titulo="g.titulo"
          :detalhe="g.detalhe"
        >
          <template #fim>
            <button
              type="button"
              class="icone-acao"
              :aria-label="`Desvincular ${g.titulo}`"
              @click="desvincularGeradora(i)"
            >
              <img :src="desvincular17" alt="" />
            </button>
          </template>
        </ItemCaixaLateral>
        <BotaoAdicionar rotulo="Vincular geradora" @click="emit('acao', 'vincular-geradora')" />
      </CaixaLateral>

      <CaixaLateral titulo="Negócios" :icone="moeda20" :contagem="c.negocios.length">
        <ItemCaixaLateral
          v-for="n in c.negocios"
          :key="n.titulo"
          :titulo="n.titulo"
          :detalhe="n.detalhe"
        />
        <BotaoAdicionar rotulo="Vincular negócio" @click="emit('acao', 'vincular-negocio')" />
      </CaixaLateral>

      <CaixaLateral titulo="Produtos e serviços" :icone="caixa20" :contagem="c.produtos.length">
        <ItemCaixaLateral
          v-for="p in c.produtos"
          :key="p.titulo"
          :titulo="p.titulo"
          :detalhe="p.detalhe"
        />
        <BotaoAdicionar rotulo="Vincular produto" @click="emit('acao', 'vincular-produto')" />
      </CaixaLateral>

      <CaixaLateral
        v-if="podeVerUcs"
        titulo="Unidades consumidoras"
        :icone="casaRaio20"
        :contagem="totalUcs"
      >
        <ItemCaixaLateral
          v-for="item in ucsVisiveis"
          :key="item.uc.id"
          :titulo="item.uc.denominacao || item.uc.numero"
          :detalhe="item.uc.concessionariaNome"
          :icone="casaRaio18"
          :para="{ query: { aba: 'ucs' } }"
        >
          <template v-if="item.selo" #fim>
            <SeloContorno :rotulo="item.selo.rotulo" :tom="item.selo.tom" />
          </template>
        </ItemCaixaLateral>
        <button v-if="totalUcs" type="button" class="link" @click="emit('aba', 'ucs')">
          Ver todas as {{ totalUcs }} UCs
        </button>
        <BotaoAdicionar rotulo="Vincular UC" @click="emit('acao', 'vincular-uc')" />
      </CaixaLateral>

      <CaixaLateral titulo="Últimas faturas" :icone="fatura20">
        <div v-if="c.faturasCapturadas" class="aviso-captura">
          <img :src="alerta17" alt="" />
          <span>
            Faturas da concessionária capturadas no mês: {{ c.faturasCapturadas.capturadas }} de
            {{ c.faturasCapturadas.total }}
          </span>
        </div>
        <ItemFatura
          v-for="ref in c.ultimasFaturas"
          :key="ref"
          :referencia="`Referência ${ref}`"
          situacao="Processada"
          @baixar="baixarFatura(ref)"
        />
        <p v-if="!c.ultimasFaturas.length" class="vazio">Nenhuma fatura processada.</p>
        <button type="button" class="configurar" @click="emit('acao', 'captura')">
          <img :src="robo17" alt="" />
          <span class="link">Configurar captura automática de faturas</span>
        </button>
      </CaixaLateral>

      <CaixaLateral titulo="Chamados" :icone="om" :contagem="c.chamados.length" class="chamados">
        <ItemCaixaLateral
          v-for="ch in c.chamados"
          :key="ch.titulo"
          :titulo="ch.titulo"
          :detalhe="ch.detalhe"
        />
        <p v-if="!c.chamados.length" class="vazio">Nenhum chamado aberto para este associado.</p>
        <BotaoAdicionar rotulo="Criar chamado" @click="emit('acao', 'criar-chamado')" />
      </CaixaLateral>

      <CaixaLateral titulo="Automações" :icone="robo20">
        <ItemCaixaLateral
          v-for="a in c.automacoes"
          :key="a.titulo"
          :titulo="a.titulo"
          :detalhe="a.detalhe"
        >
          <template #fim>
            <img
              :src="a.executada ? checkCirculo17 : relogio17"
              :alt="a.executada ? 'Executada' : 'Agendada'"
            />
          </template>
        </ItemCaixaLateral>
        <p v-if="!c.automacoes.length" class="vazio">Nenhuma automação para este associado.</p>
      </CaixaLateral>
    </div>
  </div>
</template>

<style scoped>
/* Conteúdo — Visão geral (AD-01): 330 px | flexível | 350 px, 16 px entre as colunas. */
.visao-geral {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.cartao-aba {
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

.resumo {
  flex: 0 0 330px;
  box-sizing: border-box;
  padding: 18px;
}

.cabecalho-cartao {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
  line-height: normal;
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

dl {
  margin: 0;
}

.dado {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 8px 0;
  border-bottom: 1px solid var(--cor-borda);
  line-height: normal;
}

dt {
  color: var(--cor-texto-2);
  font-size: 12px;
}

dd {
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.com-acoes {
  display: flex;
  gap: 8px;
  align-items: center;
}

.acao-contato,
.acao-contato img {
  display: block;
}

.avatares {
  display: flex;
}

.encavalados > * + * {
  margin-left: -6px;
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.tag {
  padding: 3px 8px;
  border-radius: 6px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 500;
}

.datas {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.data {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 13px;
}

.rotulo-data {
  margin-right: -6px;
  color: var(--cor-texto-2);
  font-weight: 400;
  white-space: pre;
}

.personalizados {
  display: flex;
  flex-direction: column;
  font-size: 13px;
}

.acoes-resumo {
  display: flex;
  padding-top: 12px;
}

.acoes-resumo .link {
  text-decoration: underline;
}

.coluna-atividade {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.resumo-acao {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 12px 12px 12px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.resumo-acao > img {
  display: block;
  flex-shrink: 0;
}

.resumo-acao p {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
}

.acesso-historico {
  display: flex;
  gap: 14px;
  align-items: center;
  padding: 16px 14px 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

.circulo {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: var(--cor-destaque-suave);
}

.circulo img {
  display: block;
}

.textos-historico {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  line-height: normal;
}

.textos-historico p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.textos-historico .titulo-historico {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 600;
}

.coluna-vinculos {
  display: flex;
  flex: 0 0 350px;
  min-width: 0;
  flex-direction: column;
  gap: 14px;
}

.selo-aberta {
  padding: 2px 8px;
  border-radius: 6px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 11px;
  font-weight: 600;
  line-height: normal;
}

.coluna-vinculos :deep(.item-caixa-lateral > img:last-child) {
  display: block;
  flex-shrink: 0;
}

.caixa-arquivos {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

.abas-arquivos {
  display: flex;
  gap: 2px;
  border-bottom: 1px solid var(--cor-borda);
}

.abas-arquivos button {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  padding: 6px 12px 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  line-height: normal;
  cursor: pointer;
}

.abas-arquivos button::after {
  content: '';
  align-self: stretch;
  height: 3px;
}

.abas-arquivos button[aria-selected='true'] {
  color: var(--cor-destaque);
  font-weight: 600;
}

.abas-arquivos button[aria-selected='true']::after {
  background: var(--cor-destaque);
}

.enviar-anexo {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: center;
  padding: 16px 0;
  border: 1px dashed var(--cor-destaque-borda);
  border-radius: 8px;
  background: var(--cor-area-envio);
  line-height: normal;
  cursor: pointer;
}

.enviar-anexo.arrastando,
.enviar-anexo:focus-within {
  border-color: var(--cor-destaque);
}

.enviar-anexo img {
  display: block;
}

.chamada {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}

.chamada strong {
  margin-right: 4px;
  color: var(--cor-destaque);
  font-weight: 600;
}

.formatos {
  color: var(--cor-texto-3);
  font-size: 11px;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
  line-height: normal;
}

.icone-acao {
  display: flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.aviso-captura {
  display: flex;
  gap: 8px;
  align-items: center;
  align-self: stretch;
  padding: 8px 10px;
  border: 1px solid var(--cor-alerta-borda);
  border-radius: 8px;
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.aviso-captura img,
.configurar img {
  display: block;
  flex-shrink: 0;
}

.configurar {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

/* O ícone de Chamados é a imagem da engrenagem (a do O&M), 22,1 px recortada na caixa de 20,4 px. */
.chamados :deep(header img) {
  width: 22.1px;
  height: 22.1px;
  margin: 0 -0.85px;
  clip-path: inset(0 0.85px 1.7px);
}
.visivel-cliente {
  flex-shrink: 0;
  padding: 3px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  color: var(--cor-texto-2);
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
}

.visivel-cliente[aria-pressed='true'],
span.visivel-cliente {
  border-color: var(--cor-destaque);
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}
</style>
