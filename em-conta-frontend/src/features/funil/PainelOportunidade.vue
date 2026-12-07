<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import alerta20 from '@/shared/assets/figma/alerta-20-erro.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import casa17 from '@/shared/assets/figma/casa-raio-17-texto2.svg'
import check20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import circulo19 from '@/shared/assets/figma/circulo-19-texto2.svg'
import checkCirculo19 from '@/shared/assets/figma/check-circulo-19-destaque.svg'
import contrato19 from '@/shared/assets/figma/contrato-19-branco.svg'
import editar15 from '@/shared/assets/figma/editar-15-texto2.svg'
import editar16 from '@/shared/assets/figma/editar-16-texto2.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-texto.svg'
import mover19 from '@/shared/assets/figma/mover-19-texto.svg'
import nota15 from '@/shared/assets/figma/nota-15-info.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'
import renegociar14 from '@/shared/assets/figma/renegociar-14-alerta.svg'
import tarefa15 from '@/shared/assets/figma/tarefa-15-info.svg'
import whatsapp15 from '@/shared/assets/figma/whatsapp-15-destaque.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { rotuloEtapa, type Oportunidade } from './funil-api'

/**
 * Painel "Detalhes da oportunidade" (DO-02 lido pelo MCP figma; DO-01 e DO-03 a DO-09 pelo PDF):
 * 840 px à direita, com o nome, a etapa e as ações no cabeçalho e, rolando, resumo, dados e contatos,
 * UCs, qualificação (RN-CRM-03), proposta, checklist PF, contrato e assinaturas, tarefas e o
 * histórico. As ações dependem da etapa. Dados da API (funil-api.ts); UCs, qualificação e proposta
 * ainda não vêm do backend (fatura e DP-02).
 */
const props = defineProps<{ oportunidade: Oportunidade | null }>()
const emit = defineEmits<{
  fechar: []
  atribuir: []
  contrato: []
  tarefa: []
  mover: []
  atualizar: []
  reenviar: []
  assinar: []
  concluirTarefa: [id: number]
}>()

const o = computed(() => props.oportunidade)
const iniciais = (n: string) =>
  n
    .split(' ')
    .slice(0, 2)
    .map((p) => p[0])
    .join('')
const atendidos = computed(
  () => o.value?.criterios.filter((c) => c.resultado === 'ATENDE').length ?? 0,
)
const insuficientes = computed(
  () => o.value?.criterios.filter((c) => c.resultado === 'INSUFICIENTE').length ?? 0,
)
const naoAtende = computed(() => o.value?.criterios.find((c) => c.resultado === 'NAO_ATENDE'))
const qualificacao = computed(() =>
  !o.value?.criterios.length
    ? 'Não avaliada'
    : naoAtende.value
      ? 'Critério não atendido'
      : insuficientes.value
        ? 'Dados insuficientes'
        : `Atende aos ${atendidos.value} critérios`,
)
const contrato = computed(() => o.value?.contrato)
const proximoPasso = computed(() => {
  const x = o.value
  if (!x) return ''
  if (x.etapa === 'OPORTUNIDADE') return 'Atribuir responsável'
  if (x.etapa === 'NEGOCIACAO')
    return naoAtende.value ? 'Registrar “Não se encaixa”' : 'Ligar contrato'
  if (x.etapa === 'PENDENTE')
    return contrato.value?.envio === 'FALHA'
      ? 'Reenviar'
      : contrato.value?.envio === 'PROCESSANDO'
        ? 'Aguardar envio'
        : contrato.value && contrato.value.assinaturas > 0
          ? 'Aguardar gestão'
          : 'Aguardar assinaturas'
  return '—'
})
const ICONE_EVENTO = {
  Alteração: editar15,
  Nota: nota15,
  WhatsApp: whatsapp15,
  Atividade: tarefa15,
}
const ICONE_CRITERIO = { ATENDE: check20, INSUFICIENTE: relogio20, NAO_ATENDE: alerta20 }
const SELO_CRITERIO = {
  ATENDE: 'Atende',
  INSUFICIENTE: 'Dados insuficientes',
  NAO_ATENDE: 'Não atende',
}
</script>

<template>
  <JanelaFigma
    :aberta="!!o"
    :titulo="o?.nome ?? ''"
    lateral
    :largura-lateral="840"
    :espaco="0"
    @fechar="emit('fechar')"
  >
    <template #cabecalho>
      <template v-if="o">
        <span class="etapa" :class="`etapa--${o.etapa}`">
          <img :src="renegociar14" alt="" width="14.4" height="14.4" />
          {{ rotuloEtapa(o.etapa) }}
        </span>
        <p class="linha-inteira sub">
          {{ o.codigo }} · Pessoa física · Origem: {{ o.origem }} · Entrada {{ o.entrada }}
        </p>
        <div class="linha-inteira acoes">
          <span class="responsavel" :class="{ vazio: !o.responsavel }">
            <span class="avatar" aria-hidden="true">{{
              o.responsavel ? iniciais(o.responsavel) : '?'
            }}</span>
            {{ o.responsavel ? `Responsável: ${o.responsavel}` : 'Sem responsável' }}
          </span>
          <template v-if="!['ASSOCIADO', 'PERDIDO', 'NAO_ENCAIXA'].includes(o.etapa)">
            <BotaoAcao :icone="mover19" @click="emit('mover')">Mover para</BotaoAcao>
            <BotaoAcao :icone="mais19" @click="emit('tarefa')">Nova tarefa</BotaoAcao>
          </template>
          <BotaoAcao
            v-if="o.etapa === 'OPORTUNIDADE'"
            variante="primario"
            @click="emit('atribuir')"
          >
            Atribuir e iniciar negociação
          </BotaoAcao>
          <BotaoAcao
            v-else-if="o.etapa === 'NEGOCIACAO' && !naoAtende"
            variante="primario"
            :icone="contrato19"
            @click="emit('contrato')"
          >
            Ligar contrato
          </BotaoAcao>
          <template v-else-if="o.etapa === 'PENDENTE'">
            <BotaoAcao
              v-if="contrato?.envio === 'FALHA'"
              variante="primario"
              :icone="atualizar19"
              @click="emit('reenviar')"
            >
              Tentar novamente
            </BotaoAcao>
            <BotaoAcao
              v-else-if="contrato?.envio === 'PROCESSANDO'"
              variante="primario"
              :icone="atualizar19"
              @click="emit('atualizar')"
            >
              Atualizar situação
            </BotaoAcao>
            <BotaoAcao
              v-else-if="contrato?.simulacao && contrato.daVez"
              variante="primario"
              @click="emit('assinar')"
            >
              Simular assinatura (homologação)
            </BotaoAcao>
          </template>
          <BotaoAcao
            v-else-if="o.etapa === 'ASSOCIADO' && o.associadoId"
            :para="{ name: 'associado', params: { id: o.associadoId } }"
          >
            Ver associado
          </BotaoAcao>
        </div>
      </template>
    </template>

    <div v-if="o" class="secoes">
      <AvisoCaixa v-if="o.etapa === 'OPORTUNIDADE'" tom="info" compacto>
        Potencial cliente: a oportunidade não cria cadastro em Associados. A conversão acontece
        quando o contrato ligado é assinado por todos.
      </AvisoCaixa>
      <AvisoCaixa v-else-if="contrato?.envio === 'FALHA'" tom="erro" compacto>
        A plataforma de assinatura não respondeu. O documento foi preservado; “Tentar novamente”
        reenvia o mesmo documento sem gerar outro contrato.
      </AvisoCaixa>
      <AvisoCaixa
        v-else-if="o.etapa === 'PENDENTE' && contrato && contrato.assinaturas > 0"
        tom="alerta"
        compacto
      >
        Assinatura parcial: {{ contrato.assinaturas }} de {{ contrato.exigidas }}. A oportunidade só
        é convertida em Associados quando todas as assinaturas exigidas forem concluídas.
      </AvisoCaixa>
      <AvisoCaixa v-else-if="o.etapa === 'ASSOCIADO'" tom="sucesso" compacto>
        Assinaturas concluídas em {{ o.resultado?.data }}. A oportunidade foi concluída como
        Associados, ligada ao cadastro do contrato assinado.
      </AvisoCaixa>
      <AvisoCaixa v-else-if="naoAtende && o.etapa === 'NEGOCIACAO'" tom="alerta" compacto>
        Critério não atendido: {{ naoAtende.titulo }} ({{ naoAtende.detalhe }}). Registre “Não se
        encaixa” com a evidência.
      </AvisoCaixa>

      <section class="bloco" aria-labelledby="do-resumo">
        <h3 id="do-resumo">Resumo</h3>
        <dl class="campos">
          <template v-if="['ASSOCIADO', 'PERDIDO', 'NAO_ENCAIXA'].includes(o.etapa)">
            <div>
              <dt>Resultado</dt>
              <dd>{{ rotuloEtapa(o.etapa) }}</dd>
            </div>
            <div>
              <dt>{{ o.etapa === 'ASSOCIADO' ? 'Convertida em' : 'Encerrada em' }}</dt>
              <dd>{{ o.desde }}</dd>
            </div>
            <div v-if="o.etapa === 'ASSOCIADO'">
              <dt>Situação do associado</dt>
              <dd>Aguardando 1ª fatura (ainda não Ativo)</dd>
            </div>
            <div v-else>
              <dt>Motivo</dt>
              <dd>{{ o.resultado?.texto }}</dd>
            </div>
            <div v-if="o.etapa === 'ASSOCIADO' && o.associadoId">
              <dt>Cadastro</dt>
              <dd>
                <RouterLink :to="{ name: 'associado', params: { id: o.associadoId } }"
                  >Associados › {{ o.nome }}</RouterLink
                >
              </dd>
            </div>
          </template>
          <template v-else>
            <div>
              <dt>Etapa atual</dt>
              <dd>{{ rotuloEtapa(o.etapa) }}</dd>
            </div>
            <div v-if="o.etapa === 'OPORTUNIDADE'">
              <dt>Tempo na etapa</dt>
              <dd>{{ o.desde }}</dd>
            </div>
            <div v-else-if="contrato">
              <dt>Contrato</dt>
              <dd>{{ contrato.codigo }}{{ contrato.modelo ? ` · ${contrato.modelo}` : '' }}</dd>
            </div>
            <div v-else>
              <dt>Desde</dt>
              <dd>{{ o.desde }}</dd>
            </div>
            <div v-if="o.etapa === 'OPORTUNIDADE'">
              <dt>Origem</dt>
              <dd>{{ o.origem }}{{ o.conversa ? ` · ${o.conversa}` : '' }}</dd>
            </div>
            <div v-else-if="contrato">
              <dt>Assinaturas</dt>
              <dd>{{ contrato.assinaturas }} de {{ contrato.exigidas }}</dd>
            </div>
            <div v-else>
              <dt>Qualificação</dt>
              <dd>{{ qualificacao }}</dd>
            </div>
            <div>
              <dt>Próximo passo</dt>
              <dd>{{ proximoPasso }}</dd>
            </div>
          </template>
        </dl>
      </section>

      <section class="bloco" aria-labelledby="do-dados">
        <h3 id="do-dados">Dados e contatos</h3>
        <dl class="campos">
          <div>
            <dt>Nome completo</dt>
            <dd>{{ o.nome }}</dd>
          </div>
          <div>
            <dt>CPF</dt>
            <dd>{{ o.cpf }}</dd>
          </div>
          <div>
            <dt>Telefone (WhatsApp)</dt>
            <dd>{{ o.telefone }}</dd>
          </div>
          <div>
            <dt>E-mail</dt>
            <dd>{{ o.email }}</dd>
          </div>
        </dl>
      </section>

      <section class="bloco" aria-labelledby="do-ucs">
        <h3 id="do-ucs">Unidades consumidoras informadas</h3>
        <p v-if="!o.ucs.length" class="vazio">Nenhuma UC informada ainda.</p>
        <div v-for="u in o.ucs" :key="u.uc" class="uc">
          <img :src="casa17" alt="" width="16.8" height="16.8" />
          <span>
            <strong>UC {{ u.uc }} · {{ u.nome }}</strong>
            <span>{{ u.endereco }}</span>
          </span>
        </div>
      </section>

      <section class="bloco" aria-labelledby="do-qualificacao">
        <div class="titulo-bloco">
          <h3 id="do-qualificacao">Qualificação</h3>
          <span>Critérios da especificação (RN-CRM-03)</span>
        </div>
        <p v-if="!o.criterios.length" class="vazio">
          A avaliação dos critérios depende da fatura da concessionária e ainda não é registrada
          aqui.
        </p>
        <div v-for="c in o.criterios" :key="c.titulo" class="criterio">
          <img :src="ICONE_CRITERIO[c.resultado]" alt="" width="20.4" height="20.4" />
          <span>
            <strong>{{ c.titulo }}</strong>
            <span>{{ c.detalhe }}</span>
          </span>
          <em :class="`selo--${c.resultado}`">{{ SELO_CRITERIO[c.resultado] }}</em>
        </div>
        <p v-if="insuficientes" class="vazio">
          Dados insuficientes não equivalem a reprovação: falta a fatura da concessionária para
          avaliar {{ insuficientes }} critérios.
        </p>
      </section>

      <section class="bloco" aria-labelledby="do-proposta">
        <h3 id="do-proposta">Propostas e condições comerciais</h3>
        <p v-if="!o.proposta" class="vazio">
          Nenhuma proposta. A proposta comercial aguarda a DP-02.
        </p>
        <dl v-else class="campos">
          <div>
            <dt>Proposta</dt>
            <dd>{{ o.proposta.codigo }} · versão 2</dd>
          </div>
          <div>
            <dt>Situação</dt>
            <dd>{{ o.proposta.situacao }}</dd>
          </div>
          <div>
            <dt>Consumo considerado</dt>
            <dd>{{ o.proposta.consumo }}</dd>
          </div>
          <div>
            <dt>Condições</dt>
            <dd>Conforme regra comercial aprovada (RN-SIM-04)</dd>
          </div>
        </dl>
      </section>

      <section class="bloco" aria-labelledby="do-checklist">
        <h3 id="do-checklist">Documentos e checklist PF</h3>
        <div
          v-for="d in [
            'Documento de identificação',
            'Comprovante de endereço',
            'Fatura da concessionária',
          ]"
          :key="d"
          class="checklist"
        >
          <img :src="o.proposta ? check20 : relogio20" alt="" width="20.4" height="20.4" />
          <span>{{ d }}</span>
          <strong :class="{ pendente: !o.proposta }">{{
            o.proposta ? 'Concluído' : 'Pendente'
          }}</strong>
        </div>
      </section>

      <section class="bloco" aria-labelledby="do-contrato">
        <h3 id="do-contrato">Contrato e assinaturas</h3>
        <p v-if="!contrato" class="vazio">Nenhum contrato ligado.</p>
        <dl v-else class="campos">
          <div>
            <dt>Documento</dt>
            <dd>
              <RouterLink :to="{ name: 'contrato', params: { id: contrato.id } }">{{
                contrato.codigo
              }}</RouterLink
              >{{ contrato.modelo ? ` · ${contrato.modelo}` : '' }}
            </dd>
          </div>
          <div>
            <dt>Envio</dt>
            <dd>
              {{
                {
                  PROCESSANDO: 'Em processamento',
                  ENVIADO: 'Enviado para assinatura',
                  FALHA: 'Falha no envio',
                }[contrato.envio]
              }}
            </dd>
          </div>
          <div>
            <dt>Assinaturas</dt>
            <dd>{{ contrato.assinaturas }} de {{ contrato.exigidas }}</dd>
          </div>
        </dl>
      </section>

      <section class="bloco" aria-labelledby="do-tarefas">
        <div class="titulo-bloco">
          <h3 id="do-tarefas">Tarefas</h3>
          <span class="espaco" />
          <button type="button" class="link" @click="emit('tarefa')">Nova tarefa</button>
        </div>
        <p v-if="!o.tarefas.length" class="vazio">Nenhuma tarefa.</p>
        <div v-for="t in o.tarefas" :key="t.id" class="tarefa" :class="{ feita: t.concluida }">
          <button
            type="button"
            class="concluir"
            :aria-label="t.concluida ? `${t.titulo} concluída` : `Concluir ${t.titulo}`"
            :disabled="!!t.concluida"
            @click="emit('concluirTarefa', t.id)"
          >
            <img
              :src="t.concluida ? checkCirculo19 : circulo19"
              alt=""
              width="19.2"
              height="19.2"
            />
          </button>
          <span>
            <strong>{{ t.titulo }}</strong>
            <span
              >{{ t.concluida ? `Concluída em ${t.concluida}` : `Prazo ${t.prazo}` }} ·
              {{ t.responsavel }}</span
            >
          </span>
          <img :src="editar16" alt="" width="15.6" height="15.6" />
        </div>
      </section>

      <section class="bloco ultimo" aria-labelledby="do-historico">
        <div class="titulo-bloco">
          <h3 id="do-historico">Histórico e conversas</h3>
          <span class="espaco" />
          <RouterLink v-if="o.conversa" :to="{ name: 'atendimento' }" class="link">
            Abrir conversa no Atendimento
          </RouterLink>
        </div>
        <div v-for="(e, i) in o.historico" :key="i" class="evento">
          <span class="marcador"
            ><img :src="ICONE_EVENTO[e.tipo]" alt="" width="14.88" height="14.88"
          /></span>
          <span class="conteudo-evento">
            <span class="linha-evento">
              <span>{{ e.texto }}</span>
              <time>{{ e.hora }}</time>
            </span>
            <span v-if="e.corpo" class="nota-evento">{{ e.corpo }}</span>
          </span>
        </div>
      </section>
    </div>
  </JanelaFigma>
</template>

<style scoped>
.linha-inteira {
  flex-basis: 100%;
}

.sub {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.etapa {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px 4px 9px;
  border-radius: 14px;
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
  font-size: 12px;
  font-weight: 500;
}

.etapa--OPORTUNIDADE {
  background: var(--cor-info-suave);
  color: var(--cor-info);
}

.etapa--ASSOCIADO {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.etapa--PERDIDO {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.etapa--NAO_ENCAIXA {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.etapa--OPORTUNIDADE img,
.etapa--ASSOCIADO img,
.etapa--PERDIDO img,
.etapa--NAO_ENCAIXA img {
  display: none;
}

img {
  display: block;
  flex-shrink: 0;
}

.acoes {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  margin-top: 7px;
}

.responsavel {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 500;
}

.responsavel.vazio {
  color: var(--cor-texto-2);
}

.avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 15px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 10.2px;
  font-weight: 500;
}

.secoes {
  display: flex;
  flex-direction: column;
  margin: -12px 0 0;
  padding: 0 4px 10px;
  line-height: normal;
}

.secoes > :deep(.aviso-caixa) {
  margin-top: 16px;
}

.bloco {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.bloco.ultimo {
  border-bottom: none;
}

.bloco h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.titulo-bloco {
  display: flex;
  align-items: center;
  gap: 8px;
}

.titulo-bloco > span:not(.espaco) {
  margin-left: auto;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.espaco {
  flex: 1 0 0;
}

.campos {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 12px;
  margin: 0;
}

.campos div {
  display: flex;
  flex: 0 0 250px;
  flex-direction: column;
  gap: 2px;
}

.campos dt {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.campos dd {
  margin: 0;
  font-size: 13px;
  font-weight: 500;
}

.campos a,
.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.uc {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  border-radius: 8px;
  background: var(--cor-fundo);
}

.uc > span,
.criterio > span,
.tarefa > span {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
}

.uc strong,
.tarefa strong {
  font-size: 13px;
  font-weight: 500;
}

.uc span span,
.criterio span span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.criterio {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
}

.criterio strong {
  font-size: 13px;
  font-weight: 600;
}

.criterio em {
  padding: 3px 10px 3px 8px;
  border-radius: 12px;
  font-size: 11px;
  font-style: normal;
  font-weight: 600;
}

.selo--ATENDE {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque);
}

.selo--INSUFICIENTE {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.selo--NAO_ATENDE {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.checklist {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  font-size: 14px;
}

.checklist span {
  flex: 1 0 0;
}

.checklist strong {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
}

.checklist strong.pendente {
  color: var(--cor-texto-2);
}

.tarefa {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
}

.tarefa span span {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.tarefa.feita strong {
  color: var(--cor-texto-2);
  text-decoration: line-through;
}

.concluir {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.concluir:disabled {
  cursor: default;
}

.evento {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 10px 0;
}

.marcador {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 15px;
  background: var(--cor-superficie-2);
}

.conteudo-evento {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 6px;
}

.linha-evento {
  display: flex;
  gap: 12px;
  font-size: 14px;
}

.linha-evento span {
  flex: 1 0 0;
}

.linha-evento time {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: nowrap;
}

.nota-evento {
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-info-suave);
  font-size: 13px;
}

.nota-dados {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
