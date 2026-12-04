<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { formatarData, formatarDataHora } from '@/features/associados/associados-api'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import casaRaio26 from '@/shared/assets/figma/casa-raio-26-destaque.svg'
import editar15 from '@/shared/assets/figma/editar-15-texto2.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'

import {
  chavesUsinas,
  formatarDataNegocio,
  historicoUsina,
  listarVinculos,
  localizacao,
  nomeInstituicao,
  potenciaFormatada,
  ROTULO_CAMPO_USINAS,
  type RegistroHistoricoUsinas,
  type Usina,
} from './usinas-api'

/**
 * Aba "Visão geral" da usina (UV-01 a UV-03, lidos pelo MCP figma): quatro cartões de número, o
 * aviso de que são dados cadastrais, as cinco primeiras UCs vinculadas e, na coluna de 400 px,
 * as informações principais e os três últimos registros do histórico. Concessionárias e último
 * vínculo saem dos vínculos vigentes (até 100).
 */
const props = defineProps<{
  usina: Usina
  podeVerVinculos: boolean
  podeVincular: boolean
  podeHistorico: boolean
}>()
const emit = defineEmits<{ vincular: [] }>()

const http = useHttpClient()

const vigentes = useQuery({
  queryKey: computed(() => [...chavesUsinas.vinculos(props.usina.id), 'VIGENTES', 0, 100]),
  queryFn: () => listarVinculos(http, props.usina.id, 'VIGENTES', 0, 100),
  enabled: computed(() => props.podeVerVinculos),
})
const historico = useQuery({
  queryKey: computed(() => [...chavesUsinas.historico(props.usina.id), 'recentes']),
  queryFn: () => historicoUsina(http, props.usina.id, 0, 3),
  enabled: computed(() => props.podeHistorico),
})

const itens = computed(() => vigentes.data.value?.itens ?? [])
const concessionarias = computed(() => [
  ...new Set(itens.value.map((v) => v.uc.concessionariaNome).filter(Boolean)),
])
const ultimo = computed(
  () => [...itens.value].sort((a, b) => b.inicio.localeCompare(a.inicio) || b.id - a.id)[0],
)
const potencia = computed(() => {
  const u = props.usina
  if (u.potenciaKwp == null) return 'Não informado'
  const base = potenciaFormatada(u.potenciaKwp)
  const inversores = [
    u.quantidadeInversores != null && `${u.quantidadeInversores} inversores`,
    u.marcaInversores,
  ]
    .filter(Boolean)
    .join(' ')
  return inversores ? `${base} · ${inversores}` : base
})

function textoDoRegistro(r: RegistroHistoricoUsinas): string {
  const quem = r.autor.nome
  switch (r.acao) {
    case 'USINA_CADASTRADA':
      return `${quem} cadastrou a usina`
    case 'USINA_ALTERADA': {
      const campos = r.alteracoes?.map((a) => ROTULO_CAMPO_USINAS[a.campo] ?? a.campo) ?? []
      return campos.length
        ? `${quem} alterou ${campos.join(', ').toLowerCase()}`
        : `${quem} atualizou as informações`
    }
    case 'VINCULO_CRIADO':
      return `${quem} vinculou a UC ${r.referencia ?? ''}`.trim()
    case 'VINCULO_ENCERRADO':
      return `${quem} encerrou o vínculo da UC ${r.referencia ?? ''}`.trim()
    default:
      return `${quem} atualizou o cadastro`
  }
}
</script>

<template>
  <div class="visao-geral">
    <div class="indicadores">
      <CartaoValor
        rotulo="UCs vinculadas"
        :valor="usina.ucsVinculadas"
        legenda="Vínculos cadastrais ativos no cadastro"
        definicao="Unidades consumidoras com vínculo cadastral vigente com esta usina."
      />
      <CartaoValor
        rotulo="Associados distintos"
        :valor="usina.associadosDistintos"
        legenda="Uma pessoa pode ter várias UCs"
        definicao="Titulares diferentes entre as UCs vinculadas."
      />
      <CartaoValor
        rotulo="Concessionárias"
        :valor="concessionarias.length || '—'"
        :legenda="concessionarias.length ? concessionarias.join(', ') : 'Sem UCs vinculadas'"
        definicao="Distribuidoras das UCs vinculadas."
      />
      <CartaoValor
        rotulo="Último vínculo"
        :valor="ultimo ? formatarDataNegocio(ultimo.inicio) : '—'"
        :legenda="ultimo ? `por ${ultimo.criadoPor.nome}` : 'Nenhum vínculo registrado'"
        definicao="Início do vínculo cadastral mais recente."
      />
    </div>

    <AvisoCaixa tom="info" suave :icone="informacao17" class="aviso-numeros">
      Os números refletem cadastro e vínculos. Não indicam produção, capacidade disponível, rateio
      efetivado ou ativação (RN-CLI-06).
    </AvisoCaixa>

    <div class="conteudo">
      <section v-if="podeVerVinculos" class="cartao cartao-ucs" aria-labelledby="titulo-ucs">
        <div class="titulo">
          <h2 id="titulo-ucs">Unidades consumidoras vinculadas</h2>
          <span class="espaco" />
          <RouterLink v-if="usina.ucsVinculadas" class="link" :to="{ query: { aba: 'ucs' } }">
            Ver todas ({{ usina.ucsVinculadas }})
          </RouterLink>
        </div>
        <p v-if="vigentes.isPending.value" class="carregando" role="status">Carregando…</p>
        <div v-else-if="!itens.length" class="vazio">
          <EstadoSemResultados
            titulo="Nenhuma UC vinculada"
            texto="Esta usina ainda não possui unidades consumidoras vinculadas."
            :icone="casaRaio26"
            :escala="0.8"
            :acao="podeVincular ? 'Vincular unidade consumidora' : undefined"
            @acao="emit('vincular')"
          />
        </div>
        <table v-else class="tabela-ucs">
          <colgroup>
            <col style="width: 150px" />
            <col style="width: 250px" />
            <col style="width: 170px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">Número da UC</th>
              <th scope="col">Associado</th>
              <th scope="col">Vínculo cadastral desde</th>
              <th scope="col" class="col-acoes">Ações</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="v in itens.slice(0, 5)" :key="v.id">
              <td class="uc">{{ v.uc.numero }}</td>
              <td>
                <span class="associado">
                  {{ v.uc.associadoNome }}
                  <small>{{ v.uc.associadoTipo }}</small>
                </span>
              </td>
              <td>{{ formatarDataNegocio(v.inicio) }}</td>
              <td class="col-acoes">
                <RouterLink
                  class="ver"
                  :to="{ query: { aba: 'ucs', uc: String(v.id) } }"
                  :aria-label="`Ver detalhes da UC ${v.uc.numero}`"
                >
                  Ver detalhes
                </RouterLink>
              </td>
            </tr>
          </tbody>
        </table>
      </section>

      <div class="lateral">
        <section class="cartao cartao-principais" aria-labelledby="titulo-principais">
          <div class="titulo titulo--compacto">
            <h2 id="titulo-principais">Informações principais</h2>
            <span class="espaco" />
            <RouterLink class="link" :to="{ query: { aba: 'informacoes' } }">
              Ver informações
            </RouterLink>
          </div>
          <dl>
            <div>
              <dt>Identificador</dt>
              <dd>{{ usina.codigo }}</dd>
            </div>
            <div>
              <dt>Localização</dt>
              <dd>{{ localizacao(usina.cidade, usina.uf) }}</dd>
            </div>
            <div>
              <dt>Endereço</dt>
              <dd :class="{ 'sem-valor': !usina.endereco }">{{ usina.endereco || '—' }}</dd>
            </div>
            <div>
              <dt>Responsável</dt>
              <dd :class="{ 'sem-valor': !usina.responsavel }">
                {{ usina.responsavel?.nome ?? '—' }}
              </dd>
            </div>
            <div>
              <dt>Instituição</dt>
              <dd :class="{ 'sem-valor': !usina.instituicao }">
                {{ nomeInstituicao(usina.instituicao) }}
              </dd>
            </div>
            <div>
              <dt>Potência</dt>
              <dd>{{ potencia }}</dd>
            </div>
            <div>
              <dt>Fazenda</dt>
              <dd :class="{ 'sem-valor': !usina.fazenda }">{{ usina.fazenda?.nome ?? '—' }}</dd>
            </div>
            <div>
              <dt>Cadastrada em</dt>
              <dd>{{ formatarData(usina.criadoEm) }} · {{ usina.criadoPor.nome }}</dd>
            </div>
          </dl>
        </section>

        <section v-if="podeHistorico" class="cartao" aria-labelledby="titulo-historico">
          <h2 id="titulo-historico">Histórico cadastral</h2>
          <p v-if="historico.isPending.value" class="carregando" role="status">Carregando…</p>
          <p v-else-if="!historico.data.value?.itens.length" class="carregando">Nenhum registro.</p>
          <ol v-else class="linha-do-tempo">
            <li v-for="r in historico.data.value.itens" :key="r.id">
              <span class="marcador"><img :src="editar15" alt="" /></span>
              <span class="texto">{{ textoDoRegistro(r) }}</span>
              <time :datetime="r.ocorridoEm">{{
                formatarDataHora(r.ocorridoEm).replace(',', '')
              }}</time>
            </li>
          </ol>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.visao-geral {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.indicadores {
  display: flex;
  gap: 12px;
}

/* O aviso desta aba tem 10 px de respiro vertical (UV-01). */
.aviso-numeros {
  padding-block: 10px;
}

.conteudo {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.cartao {
  display: flex;
  flex-direction: column;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
  line-height: normal;
}

.cartao-ucs {
  flex: 1 0 0;
  min-width: 0;
}

.lateral {
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  gap: 16px;
  width: 400px;
}

.titulo {
  display: flex;
  align-items: center;
  padding-bottom: 10px;
}

.titulo--compacto {
  padding-bottom: 6px;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
}

.espaco {
  flex: 1 0 0;
}

.link {
  color: var(--cor-destaque);
  font-size: 13px;
  font-weight: 600;
}

.carregando {
  margin: 10px 0 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.vazio {
  padding: 40px 0;
}

.tabela-ucs {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
}

th {
  padding: 11px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

th:first-child,
td:first-child {
  padding-left: 14px;
}

th:first-child {
  border-radius: 6px 0 0 6px;
}

th:last-child {
  border-radius: 0 6px 6px 0;
}

th:last-child,
td:last-child {
  padding-right: 14px;
}

td {
  padding: 12px 0;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
}

.uc {
  font-weight: 600;
}

.associado {
  display: flex;
  flex-direction: column;
  gap: 1px;
  font-size: 14px;
  font-weight: 500;
}

.associado small {
  color: var(--cor-texto-2);
  font-size: 11px;
  font-weight: 400;
}

.col-acoes {
  text-align: right;
}

.ver {
  color: var(--cor-destaque);
  font-weight: 600;
  text-decoration: none;
}

.cartao-principais {
  gap: 4px;
}

dl {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 0;
}

dl div {
  display: flex;
  gap: 8px;
  padding: 6px 0;
  font-size: 13px;
}

dt {
  flex-shrink: 0;
  width: 130px;
  color: var(--cor-texto-2);
}

dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-weight: 500;
}

dd.sem-valor {
  color: var(--cor-texto-3);
}

.linha-do-tempo {
  margin: 0;
  padding: 0;
  list-style: none;
}

.linha-do-tempo li {
  display: flex;
  gap: 12px;
  align-items: flex-start;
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

.marcador img {
  display: block;
}

.texto {
  flex: 1 0 0;
  min-width: 0;
  font-size: 14px;
}

time {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: nowrap;
}
</style>
