<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import {
  criarOportunidade,
  duplicidadeDe,
  ORIGENS,
  type Duplicidade,
  type Oportunidade,
  type Origem,
} from './funil-api'

/**
 * "Nova oportunidade" (OV-V01 a OV-V03, pelo PDF com os campos já lidos): nome e telefone
 * obrigatórios; CPF, e-mail, origem e responsável opcionais. Telefone ou CPF de quem já tem cadastro
 * (ou de outra oportunidade aberta) abre o aviso de duplicidade devolvido pela API — nada é criado
 * nem sobrescrito.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ criada: [o: Oportunidade] }>()
const router = useRouter()
const http = useHttpClient()
const equipe = useQuery({ queryKey: ['funil', 'equipe'], queryFn: () => listarEquipe(http) })

const nome = ref('')
const telefone = ref('')
const cpf = ref('')
const email = ref('')
const origem = ref<Origem>('WhatsApp')
const responsavel = ref('')
const tentou = ref(false)
const salvando = ref(false)
const erro = ref<string | null>(null)
const duplicado = ref<Duplicidade | null>(null)
watch(aberta, (v) => {
  if (!v) return
  nome.value = telefone.value = cpf.value = email.value = responsavel.value = ''
  origem.value = 'WhatsApp'
  tentou.value = false
  duplicado.value = null
  erro.value = null
})

const erros = computed(() => ({
  nome: nome.value.trim().length >= 3 ? null : 'Informe o nome do potencial cliente.',
  telefone: telefone.value.replace(/\D/g, '').length >= 10 ? null : 'Telefone incompleto.',
}))
const quantos = computed(() => Object.values(erros.value).filter(Boolean).length)

async function salvar() {
  tentou.value = true
  erro.value = null
  if (quantos.value || salvando.value) return
  salvando.value = true
  try {
    const o = await criarOportunidade(http, {
      nome: nome.value,
      telefone: telefone.value,
      cpf: cpf.value,
      email: email.value,
      origem: origem.value,
      responsavelId: responsavel.value ? Number(responsavel.value) : null,
    })
    aberta.value = false
    emit('criada', o)
  } catch (e) {
    duplicado.value = duplicidadeDe(e)
    if (!duplicado.value) erro.value = describeApiError(e)
  } finally {
    salvando.value = false
  }
}
function verCadastro() {
  const d = duplicado.value
  aberta.value = false
  if (d?.associadoId) void router.push({ name: 'associado', params: { id: d.associadoId } })
  else if (d?.oportunidadeId)
    void router.push({ name: 'oportunidades', query: { op: String(d.oportunidadeId) } })
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Nova oportunidade"
    :largura="560"
    :espaco="12"
    @fechar="aberta = false"
  >
    <AvisoCaixa v-if="duplicado" tom="alerta" compacto>
      Possível duplicidade: {{ duplicado.mensagem }}
    </AvisoCaixa>
    <AvisoCaixa v-else-if="tentou && quantos" tom="erro" compacto>
      Corrija {{ quantos === 1 ? 'o campo destacado' : `os ${quantos} campos destacados` }} para
      salvar.
    </AvisoCaixa>
    <AvisoCaixa v-else-if="erro" tom="erro" compacto>{{ erro }}</AvisoCaixa>
    <div class="dupla">
      <CampoEntrada
        v-model="nome"
        rotulo="Nome completo"
        obrigatorio
        :erro="tentou ? erros.nome : null"
      />
      <CampoEntrada
        v-model="telefone"
        rotulo="Telefone (WhatsApp)"
        tipo="tel"
        obrigatorio
        placeholder="(67) 9 0000-0000"
        :erro="tentou ? erros.telefone : null"
      />
    </div>
    <template v-if="duplicado">
      <p v-if="duplicado.nome" class="existente">
        <strong>{{ duplicado.nome }}</strong> · associado cadastrado
      </p>
      <p class="nota">
        Nada será sobrescrito. A regra para uma nova negociação de quem já é associado ainda não
        está definida.
      </p>
    </template>
    <template v-else>
      <div class="dupla">
        <CampoEntrada v-model="cpf" rotulo="CPF (opcional)" />
        <CampoEntrada v-model="email" rotulo="E-mail (opcional)" tipo="email" />
      </div>
      <div class="dupla">
        <CampoEscolhaFiltro
          v-model="origem"
          rotulo="Origem"
          formulario
          :opcoes="ORIGENS.map((o) => ({ valor: o, rotulo: o }))"
        />
        <CampoEscolhaFiltro
          v-model="responsavel"
          rotulo="Responsável (opcional)"
          formulario
          :opcoes="[
            { valor: '', rotulo: 'Sem responsável' },
            ...(equipe.data.value ?? []).map((u) => ({ valor: String(u.id), rotulo: u.nome })),
          ]"
        />
      </div>
      <AvisoCaixa tom="info" suave :icone="informacao18">
        A oportunidade não cria cadastro em Associados. A conversão acontece quando o contrato
        ligado é assinado.
      </AvisoCaixa>
    </template>
    <template #rodape>
      <span class="espaco" />
      <template v-if="duplicado">
        <BotaoAcao @click="verCadastro">Ver cadastro existente</BotaoAcao>
        <BotaoAcao variante="primario" @click="duplicado = null">Voltar e revisar</BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :desabilitado="salvando" @click="salvar"
          >Salvar oportunidade</BotaoAcao
        >
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.dupla {
  display: flex;
  gap: 14px;
}

.dupla > * {
  flex: 1 0 0;
  min-width: 0;
}

.existente {
  margin: 0;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  font-size: 13px;
  line-height: normal;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}
</style>
