<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import {
  ROTULO_TIPO_AVISO,
  TIPOS_DE_MODELO,
  type Modelo,
  type TipoAviso,
  type TipoContrato,
} from './documentos-api'

/**
 * Janelas da listagem de modelos (OD-01 a OD-04, pelo PDF com as janelas já lidas): novo modelo
 * (nome e tipo de contrato; começa em branco no editor), renomear e o painel do histórico de
 * versões, com a disponível, o rascunho e as anteriores (só leitura).
 */
export type JanelaModelo = 'novo' | 'renomear' | 'historico'
const props = defineProps<{ janela: JanelaModelo | null; modelo: Modelo | null }>()
const emit = defineEmits<{
  fechar: []
  criar: [nome: string, tipo: TipoContrato, tipoAviso?: TipoAviso]
  renomear: [nome: string, tipoAviso?: TipoAviso]
  abrirVersao: [numero: number]
}>()

const nome = ref('')
const tipo = ref<TipoContrato>('Adesão')
const tipoAviso = ref<TipoAviso | ''>('')
const tentou = ref(false)
watch(
  () => props.janela,
  (j) => {
    tentou.value = false
    nome.value = j === 'renomear' ? (props.modelo?.nome ?? '') : ''
    tipo.value = 'Adesão'
    tipoAviso.value = j === 'renomear' ? (props.modelo?.tipoAviso ?? '') : ''
  },
)
/** O aviso de inadimplência diz qual aviso da régua é (o contato registrado no envio leva esse tipo). */
const ehAviso = computed(() =>
  props.janela === 'novo'
    ? tipo.value === 'Aviso de inadimplência'
    : props.modelo?.tipo === 'Aviso de inadimplência',
)
const OPCOES_AVISO = [
  { valor: '', rotulo: 'Escolha o aviso' },
  ...(Object.keys(ROTULO_TIPO_AVISO) as TipoAviso[]).map((t) => ({
    valor: t,
    rotulo: ROTULO_TIPO_AVISO[t],
  })),
]
const erro = computed(() => (nome.value.trim().length >= 3 ? null : 'Informe o nome do modelo.'))
const erroAviso = computed(() =>
  ehAviso.value && !tipoAviso.value ? 'Escolha qual aviso da régua este modelo é.' : null,
)
function confirmar() {
  tentou.value = true
  if (erro.value || erroAviso.value) return
  const aviso = ehAviso.value && tipoAviso.value ? tipoAviso.value : undefined
  if (props.janela === 'novo') emit('criar', nome.value.trim(), tipo.value, aviso)
  else emit('renomear', nome.value.trim(), aviso)
}
const SITUACAO = { DISPONIVEL: 'Disponível', RASCUNHO: 'Rascunho', ANTERIOR: 'Anterior' }
</script>

<template>
  <JanelaFigma
    :aberta="janela === 'novo' || janela === 'renomear'"
    :titulo="janela === 'novo' ? 'Novo modelo' : 'Renomear modelo'"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <AvisoCaixa v-if="tentou && erro" tom="erro" compacto
      >Corrija o campo destacado para continuar.</AvisoCaixa
    >
    <CampoEntrada
      v-model="nome"
      rotulo="Nome do modelo"
      obrigatorio
      placeholder="Ex.: Aditivo de inclusão de UC"
      :erro="tentou ? erro : null"
    />
    <CampoEscolhaFiltro
      v-if="janela === 'novo'"
      v-model="tipo"
      rotulo="Tipo de documento"
      formulario
      obrigatorio
      :opcoes="TIPOS_DE_MODELO.map((t) => ({ valor: t, rotulo: t }))"
    />
    <CampoEscolhaFiltro
      v-if="ehAviso"
      v-model="tipoAviso"
      rotulo="Aviso da régua"
      formulario
      obrigatorio
      :opcoes="OPCOES_AVISO"
    />
    <AvisoCaixa v-if="tentou && erroAviso" tom="erro" compacto>{{ erroAviso }}</AvisoCaixa>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      {{
        janela === 'novo'
          ? 'O modelo começa como rascunho v1. Só versões disponibilizadas podem ser usadas em contratos.'
          : 'O novo nome vale para as próximas emissões; contratos já emitidos preservam o nome da versão usada.'
      }}
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="confirmar">
        {{ janela === 'novo' ? 'Criar e abrir editor' : 'Salvar nome' }}
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="janela === 'historico'"
    titulo="Histórico de versões"
    :subtitulo="modelo?.nome"
    lateral
    :espaco="10"
    @fechar="emit('fechar')"
  >
    <ol class="versoes">
      <li v-for="v in modelo?.versoes ?? []" :key="v.numero" :class="`versao--${v.situacao}`">
        <span class="numero">v{{ v.numero }}</span>
        <span class="textos">
          <strong>{{ SITUACAO[v.situacao] }}{{ v.nota ? ` · ${v.nota}` : '' }}</strong>
          <span>{{ v.data }} · {{ v.autor }}</span>
        </span>
        <BotaoAcao variante="texto" @click="emit('abrirVersao', v.numero)">
          {{ v.situacao === 'RASCUNHO' ? 'Editar' : 'Ver' }}
        </BotaoAcao>
      </li>
    </ol>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      Versões anteriores ficam preservadas e só podem ser consultadas. Contratos emitidos guardam a
      referência da versão usada.
    </AvisoCaixa>
  </JanelaFigma>
</template>

<style scoped>
.espaco {
  flex: 1 0 0;
}

.versoes {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}

.versoes li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 0;
  border-bottom: 1px solid var(--cor-borda);
  line-height: normal;
}

.numero {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 13px;
  font-weight: 600;
}

.versao--DISPONIVEL .numero {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.versao--RASCUNHO .numero {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
}

.textos strong {
  font-size: 14px;
  font-weight: 500;
}

.textos span {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
