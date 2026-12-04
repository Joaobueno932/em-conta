<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import cadeado13 from '@/shared/assets/figma/cadeado-13-texto3.svg'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'

import {
  formatarTelefone,
  ROTULO_TIPO,
  type Associado,
  type UnidadeConsumidora,
} from './associados-api'
import { contatosDoCadastro } from './contatos-cadastro'
import { ROTULO_SITUACAO, type ComplementoAssociado } from './detalhe/associado-demo.mock'
import { cadastroDe, cidadeUf } from './detalhe/cadastro-associado'
import { useVinculosUsina } from './vinculos-usina'

/**
 * Aba Dados cadastrais (AD-07 e, para cadastros convertidos de oportunidade, AD-20/AD-21; lidas
 * pelo MCP figma): grupos em cartões de 18 × 20 px de respiro, título de 17 px e linhas de 9 px
 * com rótulo de 13 px (190 px; 180 px nos convertidos) e valor de 14 px Medium. Os dados
 * cadastrais, a equipe e os contatos vêm da API (o contato principal e o financeiro, ver
 * contatos-cadastro.ts); situação, datas, geradoras demonstrativas e condições contratadas, do
 * complemento demonstrativo. Campos com cadeado são do sistema.
 */
const props = defineProps<{
  associado: Associado
  complemento: ComplementoAssociado
  ucs: UnidadeConsumidora[] | undefined
  podeEditar: boolean
}>()

interface Linha {
  rotulo: string
  valor: string
}

const c = computed(() => props.complemento)
const cad = computed(() => cadastroDe(props.associado))
const pj = computed(() => props.associado.tipo === 'PJ')
const contatos = computed(() => contatosDoCadastro(props.associado))
const telefone = computed(() => formatarTelefone(contatos.value.principal?.telefone))
const email = computed(() => contatos.value.principal?.email || '—')
const { vinculos } = useVinculosUsina(computed(() => props.associado.id))
const geradora = computed(() => {
  const nomes = new Set([
    ...c.value.geradoras.map((g) => g.titulo),
    ...(vinculos.data.value ?? []).filter((v) => v.vigente).map((v) => v.usina.nome),
  ])
  return nomes.size ? `${[...nomes].join(', ')} — não comprova rateio` : '—'
})
const situacao = computed(() =>
  c.value.situacao
    ? `${ROTULO_SITUACAO[c.value.situacao]}${c.value.situacao === 'ATIVO' ? ' (automática)' : ''}`
    : '—',
)
const convertido = computed(() => Boolean(c.value.oportunidade))
const tipo = computed(() => `${ROTULO_TIPO[props.associado.tipo]} (${props.associado.tipo})`)

const grupos = computed(() => {
  const e = cad.value.endereco
  const comunicacao = cad.value.comunicacao
  const identificacao: Linha[] = [
    { rotulo: 'Tipo de pessoa', valor: tipo.value },
    { rotulo: pj.value ? 'Razão social' : 'Nome completo', valor: props.associado.nome },
    ...(pj.value && props.associado.nomeFantasia
      ? [{ rotulo: 'Nome fantasia', valor: props.associado.nomeFantasia }]
      : []),
    { rotulo: pj.value ? 'CNPJ' : 'CPF', valor: props.associado.documento },
    { rotulo: 'Número do cliente', valor: cad.value.numeroCliente || '—' },
    { rotulo: 'Tags', valor: cad.value.tags.join(' · ') || '—' },
    { rotulo: 'Origem do contato', valor: cad.value.origem || '—' },
  ]
  const contato: Linha[] = [
    { rotulo: 'Telefone (WhatsApp)', valor: telefone.value },
    { rotulo: 'E-mail', valor: email.value },
    ...(pj.value
      ? [
          {
            rotulo: 'Representante legal',
            valor: contatos.value.principal?.nome || '—',
          },
        ]
      : []),
    {
      rotulo: 'E-mail do financeiro',
      valor: contatos.value.financeiro?.email || '—',
    },
    ...contatos.value.outros.map((o) => ({
      rotulo: 'Outro contato',
      valor: [o.nome, o.email, o.telefone ? formatarTelefone(o.telefone) : '']
        .filter(Boolean)
        .join(' · '),
    })),
  ]
  return {
    identificacao,
    contato,
    equipe: [
      { rotulo: 'Vendedor responsável', valor: cad.value.vendedor || '—' },
      { rotulo: 'Responsáveis', valor: cad.value.responsaveis.join(', ') || '—' },
      { rotulo: 'Compartilhado com', valor: cad.value.compartilhadoCom.join(', ') || '—' },
    ],
    endereco: [
      { rotulo: 'CEP', valor: e.cep || '—' },
      { rotulo: 'Rua / logradouro', valor: e.logradouro || '—' },
      { rotulo: 'Número', valor: e.numero || '—' },
      { rotulo: 'Complemento', valor: e.complemento || '—' },
      { rotulo: 'Bairro', valor: e.bairro || '—' },
      { rotulo: 'Cidade / UF', valor: cidadeUf(e) },
    ],
    vinculos: [
      { rotulo: 'Geradora (vínculo cadastral)', valor: geradora.value },
      {
        rotulo: 'Concessionária',
        valor: cad.value.concessionaria || props.ucs?.[0]?.concessionariaNome || '—',
      },
      { rotulo: 'Dados de energia', valor: 'Por unidade consumidora (aba Unidades consumidoras)' },
    ],
    situacao: [
      { rotulo: 'Situação do cliente', valor: situacao.value },
      { rotulo: 'Data de ativação', valor: c.value.datas.ativacao || '—' },
      { rotulo: 'Data de captação', valor: c.value.datas.captacao || '—' },
      { rotulo: 'Data de assinatura', valor: c.value.datas.assinatura || '—' },
    ],
    comunicacao: [
      {
        rotulo: 'Relatório mensal por e-mail',
        valor: comunicacao.relatorioEmail ? 'Ativado' : 'Desativado',
      },
      {
        rotulo: 'Relatório mensal por WhatsApp',
        valor: comunicacao.relatorioWhatsapp ? 'Ativado' : 'Desativado',
      },
      {
        rotulo: 'Acesso ao portal',
        valor: comunicacao.portal
          ? `Ativo${c.value.ultimoAcessoPortal ? ` · último acesso ${c.value.ultimoAcessoPortal}` : ''}`
          : 'Inativo',
      },
    ],
  }
})

// Só PF: os dados pessoais do formulário (NA-02), quando preenchidos.
const pessoais = computed<Linha[]>(() => {
  const p = cad.value.pessoais
  return [
    { rotulo: 'Data de nascimento', valor: p.nascimento },
    { rotulo: 'Gênero', valor: p.genero },
    { rotulo: 'Estado civil', valor: p.estadoCivil },
    { rotulo: 'Nacionalidade', valor: p.nacionalidade },
    { rotulo: 'Naturalidade', valor: p.naturalidade },
  ].map((l) => ({ ...l, valor: l.valor || '—' }))
})
const temPessoais = computed(() => !pj.value && Object.values(cad.value.pessoais).some(Boolean))

// AD-20: identificação e contato num grupo só, e o "Contratado" da proposta aceita.
const identificacaoContato = computed<Linha[]>(() => [
  { rotulo: 'Tipo de pessoa', valor: tipo.value },
  { rotulo: pj.value ? 'Razão social' : 'Nome completo', valor: props.associado.nome },
  { rotulo: pj.value ? 'CNPJ' : 'CPF', valor: props.associado.documento },
  { rotulo: 'Telefone (WhatsApp)', valor: telefone.value },
  { rotulo: 'E-mail', valor: email.value },
  { rotulo: 'Origem do contato', valor: cad.value.origem || '—' },
  { rotulo: 'Vendedor responsável', valor: cad.value.vendedor || '—' },
])
const contratadoConvertido = computed<Linha[]>(() => {
  const k = c.value.contratado
  return [
    { rotulo: 'Consumo médio', valor: k?.consumo || '—' },
    { rotulo: 'Valor previsto a pagar', valor: k?.valor || '—' },
    { rotulo: 'Desconto', valor: k?.desconto || '—' },
    {
      rotulo: 'Vencimento preferencial',
      valor: k?.vencimentos.map((v) => `${v.uc} · dia ${v.dia}`).join(', ') || '—',
    },
    {
      rotulo: 'Situação do cliente',
      valor:
        c.value.situacao === 'AGUARDANDO_ATIVACAO'
          ? 'Aguardando 1ª fatura (não Ativo)'
          : situacao.value,
    },
  ]
})
</script>

<template>
  <div v-if="convertido" class="dados-cadastrais">
    <AvisoCaixa tom="sucesso" suave>
      Cadastro criado automaticamente em {{ c.conversaoEm }} pela conclusão das assinaturas da
      oportunidade {{ c.oportunidade }}. Dados, contatos, UC, documentos, proposta, conversas e
      histórico foram preservados — sem recadastro.
      <template #acao>
        <RouterLink :to="{ name: 'oportunidades' }" class="ver-oportunidade">
          Ver oportunidade
        </RouterLink>
      </template>
    </AvisoCaixa>
    <div class="grade">
      <section class="grupo" aria-labelledby="grupo-identificacao-contato">
        <h2 id="grupo-identificacao-contato">Identificação e contato</h2>
        <dl>
          <div v-for="l in identificacaoContato" :key="l.rotulo" class="linha estreita">
            <dt>{{ l.rotulo }}</dt>
            <dd>{{ l.valor }}</dd>
          </div>
        </dl>
      </section>
      <section class="grupo" aria-labelledby="grupo-contratado-convertido">
        <h2 id="grupo-contratado-convertido">Contratado</h2>
        <dl>
          <div v-for="l in contratadoConvertido" :key="l.rotulo" class="linha estreita">
            <dt>{{ l.rotulo }}</dt>
            <dd>{{ l.valor }}</dd>
          </div>
        </dl>
      </section>
    </div>
  </div>

  <div v-else class="dados-cadastrais">
    <div class="acoes">
      <p>Todos os campos do cadastro. Campos com cadeado são preenchidos pelo sistema.</p>
      <span class="espaco" />
      <BotaoAcao
        v-if="podeEditar"
        :icone="editar19"
        :para="{ name: 'associado-editar', params: { id: associado.id } }"
      >
        Editar cadastro
      </BotaoAcao>
    </div>

    <div class="grade">
      <div class="coluna">
        <section class="grupo" aria-labelledby="grupo-identificacao">
          <h2 id="grupo-identificacao">Identificação</h2>
          <dl>
            <div v-for="l in grupos.identificacao" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section class="grupo" aria-labelledby="grupo-contato">
          <h2 id="grupo-contato">Contato</h2>
          <dl>
            <div v-for="(l, i) in grupos.contato" :key="`${l.rotulo}-${i}`" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section class="grupo" aria-labelledby="grupo-equipe">
          <h2 id="grupo-equipe">Equipe Em Conta</h2>
          <dl>
            <div v-for="l in grupos.equipe" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section v-if="c.contratado" class="grupo" aria-labelledby="grupo-contratado">
          <div class="titulo-contratado">
            <h2 id="grupo-contratado">Contratado</h2>
            <span v-if="c.contratado.proposta">{{ c.contratado.proposta }}</span>
          </div>
          <dl>
            <div class="linha com-nota">
              <dt>Consumo médio</dt>
              <dd>
                <strong>{{ c.contratado.consumo }}</strong>
                <span v-if="c.contratado.consumoNota">{{ c.contratado.consumoNota }}</span>
              </dd>
            </div>
            <div class="linha com-nota">
              <dt>Valor previsto a pagar</dt>
              <dd>
                <strong>{{ c.contratado.valor }}</strong>
                <span v-if="c.contratado.valorNota">{{ c.contratado.valorNota }}</span>
              </dd>
            </div>
            <div class="linha com-nota">
              <dt>Desconto</dt>
              <dd>
                <strong>{{ c.contratado.desconto }}</strong>
                <span v-if="c.contratado.descontoNota">{{ c.contratado.descontoNota }}</span>
              </dd>
            </div>
          </dl>
          <div class="vencimentos">
            <p>Data de vencimento preferencial (por UC)</p>
            <ul>
              <li v-for="v in c.contratado.vencimentos" :key="v.uc">
                {{ v.uc }} <strong>dia {{ v.dia }}</strong>
              </li>
            </ul>
          </div>
          <div class="aviso-vencimento">
            <img :src="informacao17" alt="" />
            <p>
              Vencimento escolhido pelo associado na proposta, sempre posterior à data da fatura da
              concessionária. É sugerido automaticamente ao gerar cobranças e pode ser ajustado.
            </p>
          </div>
        </section>
      </div>

      <div class="coluna">
        <section class="grupo" aria-labelledby="grupo-endereco">
          <h2 id="grupo-endereco">Endereço da sede</h2>
          <dl>
            <div v-for="l in grupos.endereco" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section class="grupo" aria-labelledby="grupo-vinculos">
          <h2 id="grupo-vinculos">Vínculos</h2>
          <dl>
            <div v-for="l in grupos.vinculos" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section class="grupo" aria-labelledby="grupo-situacao">
          <h2 id="grupo-situacao">Situação e datas</h2>
          <dl>
            <div v-for="l in grupos.situacao" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <img :src="cadeado13" alt="Preenchido pelo sistema" class="cadeado" />
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section v-if="temPessoais" class="grupo" aria-labelledby="grupo-pessoais">
          <h2 id="grupo-pessoais">Dados pessoais</h2>
          <dl>
            <div v-for="l in pessoais" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
        <section class="grupo" aria-labelledby="grupo-comunicacao">
          <h2 id="grupo-comunicacao">Comunicação e acesso</h2>
          <dl>
            <div v-for="l in grupos.comunicacao" :key="l.rotulo" class="linha">
              <dt>{{ l.rotulo }}</dt>
              <dd>{{ l.valor }}</dd>
            </div>
          </dl>
        </section>
      </div>
    </div>

    <AvisoCaixa v-if="pj" tom="info" suave class="aviso-pf">
      Para PF, a seção “Dados pessoais” (nascimento, gênero, estado civil, naturalidade,
      nacionalidade) aparece aqui, apenas para perfis autorizados.
    </AvisoCaixa>
  </div>
</template>

<style scoped>
/* Conteúdo — Dados cadastrais (AD-07): blocos a 16 px; grade de duas colunas a 16 px. */
.dados-cadastrais {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.acoes {
  display: flex;
  gap: 10px;
  align-items: center;
}

.acoes p {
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
  gap: 16px;
  align-items: flex-start;
}

.coluna {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.grade > .grupo {
  flex: 1 0 0;
  min-width: 0;
}

.grupo {
  padding: 18px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 17px;
  font-weight: 600;
  line-height: normal;
}

dl {
  margin: 0;
}

.linha {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 9px 0;
  line-height: normal;
}

.linha:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

dt {
  flex: 0 0 190px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.estreita {
  align-items: flex-start;
}

.estreita dt {
  flex-basis: 180px;
}

dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.cadeado {
  display: block;
  flex-shrink: 0;
}

.titulo-contratado {
  display: flex;
  gap: 8px;
  align-items: center;
  padding-bottom: 6px;
  line-height: normal;
  white-space: nowrap;
}

.titulo-contratado span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.com-nota {
  align-items: flex-start;
}

.com-nota dd {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.com-nota strong {
  font-weight: 600;
}

.com-nota dd span {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}

.linha.com-nota:last-child {
  border-bottom: 1px solid var(--cor-borda);
}

.vencimentos {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: 10px;
  line-height: normal;
}

.vencimentos p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.vencimentos ul {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.vencimentos li {
  display: flex;
  gap: 6px;
  padding: 4px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-fundo);
  color: var(--cor-texto);
  font-size: 12px;
}

.vencimentos strong {
  color: var(--cor-destaque-forte);
  font-weight: 600;
}

/* O espaçador de 100 px do quadro antes do aviso ficou com os 8 px do respiro dele (ver FD-01). */
.aviso-vencimento {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--cor-info-suave);
}

.aviso-vencimento img {
  display: block;
  flex-shrink: 0;
}

.aviso-vencimento p {
  flex: 1 0 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 12px;
  line-height: normal;
}

.aviso-pf :deep(p) {
  font-size: 13px;
}

.ver-oportunidade {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
</style>
