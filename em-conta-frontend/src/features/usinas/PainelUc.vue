<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { formatarDataHora, listarUcs, obterUc } from '@/features/associados/associados-api'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import editar15 from '@/shared/assets/figma/editar-15-texto2.svg'

import EncerrarVinculoPainel from './EncerrarVinculoPainel.vue'
import { formatarDataNegocio, type VinculoUsina } from './usinas-api'

/**
 * Detalhe da UC vinculada (OV-U12, lido pelo MCP figma): painel lateral de 560 px com
 * identificação, associado e vínculo cadastral, o registro do vínculo e o link para o cadastro do
 * associado. Endereço e UCs do associado vêm da API de UCs (com a permissão de consulta). O
 * encerramento do vínculo, que existe no backend e não tem quadro, fica no fim do painel.
 */
const props = defineProps<{
  vinculo: VinculoUsina | null
  podeVerUcs: boolean
  podeVerAssociado: boolean
  podeEncerrar: boolean
}>()
const emit = defineEmits<{ fechar: [] }>()

const http = useHttpClient()
const encerrando = ref(false)
watch(
  () => props.vinculo?.id,
  () => (encerrando.value = false),
)

const associadoId = computed(() => props.vinculo?.uc.associadoId ?? 0)
const uc = useQuery({
  queryKey: computed(() => ['associados', associadoId.value, 'ucs', props.vinculo?.uc.id]),
  queryFn: () => obterUc(http, associadoId.value, props.vinculo!.uc.id),
  enabled: computed(() => !!props.vinculo && props.podeVerUcs),
})
const ucsDoAssociado = useQuery({
  queryKey: computed(() => ['associados', associadoId.value, 'ucs']),
  queryFn: () => listarUcs(http, associadoId.value),
  enabled: computed(() => !!props.vinculo && props.podeVerUcs),
})
const resumoUcs = computed(() => {
  const lista = ucsDoAssociado.data.value
  if (!lista) return '—'
  return `${lista.length} (${lista.map((u) => u.numero).join(', ')})`
})
</script>

<template>
  <JanelaFigma
    :aberta="!!vinculo"
    :titulo="vinculo ? `UC ${vinculo.uc.numero}` : ''"
    :subtitulo="vinculo ? `Unidade consumidora · ${vinculo.uc.concessionariaNome}` : ''"
    lateral
    :largura-lateral="560"
    titulo-detalhe
    @fechar="emit('fechar')"
  >
    <template v-if="vinculo">
      <section class="grupo">
        <h3>Identificação</h3>
        <dl>
          <div>
            <dt>Número da UC</dt>
            <dd>{{ vinculo.uc.numero }}</dd>
          </div>
          <div>
            <dt>Concessionária</dt>
            <dd>{{ vinculo.uc.concessionariaNome }}</dd>
          </div>
          <div>
            <dt>Endereço</dt>
            <dd>{{ uc.data.value?.endereco || '—' }}</dd>
          </div>
        </dl>
      </section>
      <section class="grupo">
        <h3>Associado</h3>
        <dl>
          <div>
            <dt>Nome</dt>
            <dd>{{ vinculo.uc.associadoNome }} ({{ vinculo.uc.associadoTipo }})</dd>
          </div>
          <div>
            <dt>UCs do associado</dt>
            <dd>{{ resumoUcs }}</dd>
          </div>
        </dl>
      </section>
      <section class="grupo">
        <h3>Vínculo cadastral</h3>
        <dl>
          <div>
            <dt>Usina</dt>
            <dd>{{ vinculo.usina.nome }} ({{ vinculo.usina.codigo }})</dd>
          </div>
          <div>
            <dt>{{ vinculo.vigente ? 'Desde' : 'Período' }}</dt>
            <dd>
              {{ formatarDataNegocio(vinculo.inicio) }}
              <template v-if="!vinculo.vigente"> a {{ formatarDataNegocio(vinculo.fim) }}</template>
              · {{ vinculo.criadoPor.nome }}
            </dd>
          </div>
          <div v-if="vinculo.motivoEncerramento">
            <dt>Motivo do encerramento</dt>
            <dd>{{ vinculo.motivoEncerramento }}</dd>
          </div>
        </dl>
      </section>
      <div class="evento">
        <span class="marcador"><img :src="editar15" alt="" /></span>
        <span class="texto">
          {{ vinculo.criadoPor.nome }} vinculou a UC à {{ vinculo.usina.nome }}
        </span>
        <time :datetime="vinculo.criadoEm">
          {{ formatarDataHora(vinculo.criadoEm).replace(',', '') }}
        </time>
      </div>
      <AvisoCaixa tom="info" suave>
        Situações operacional, contratual e financeira da UC são consultadas no cadastro do
        associado; o vínculo cadastral não as altera.
      </AvisoCaixa>
      <RouterLink
        v-if="podeVerAssociado"
        class="link-associado"
        :to="{ name: 'associado', params: { id: vinculo.uc.associadoId } }"
      >
        Abrir cadastro do associado
      </RouterLink>
      <template v-if="podeEncerrar && vinculo.vigente">
        <EncerrarVinculoPainel
          v-if="encerrando"
          :vinculo
          @concluido="emit('fechar')"
          @cancelado="encerrando = false"
        />
        <BotaoAcao v-else class="encerrar" @click="encerrando = true">
          Encerrar vínculo da UC
        </BotaoAcao>
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.grupo {
  line-height: normal;
}

h3 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 600;
}

dl {
  margin: 0;
}

dl div {
  display: flex;
  padding: 8px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

dt {
  flex-shrink: 0;
  width: 170px;
  color: var(--cor-texto-2);
}

dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-weight: 500;
}

.evento {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 10px 0;
  line-height: normal;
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
  font-size: 14px;
}

time {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: nowrap;
}

.link-associado {
  align-self: flex-start;
  color: var(--cor-destaque);
  font-size: 13px;
  font-weight: 600;
  line-height: normal;
}

.encerrar {
  align-self: flex-start;
}
</style>
