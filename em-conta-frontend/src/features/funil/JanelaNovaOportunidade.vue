<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import {
  criarOportunidade,
  duplicidade,
  ORIGENS,
  RESPONSAVEIS_FUNIL,
  type Oportunidade,
  type Origem,
} from './funil.mock'

/**
 * "Nova oportunidade" (OV-V01 a OV-V03, pelo PDF com os campos já lidos): nome e telefone
 * obrigatórios; CPF, e-mail, origem e responsável opcionais. Telefone de quem já tem cadastro abre o
 * aviso de possível duplicidade — nada é sobrescrito.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ criada: [o: Oportunidade] }>()
const router = useRouter()

const nome = ref('')
const telefone = ref('')
const cpf = ref('')
const email = ref('')
const origem = ref<Origem>('WhatsApp')
const responsavel = ref('')
const tentou = ref(false)
const duplicado = ref<ReturnType<typeof duplicidade>>(undefined)
watch(aberta, (v) => {
  if (!v) return
  nome.value = telefone.value = cpf.value = email.value = responsavel.value = ''
  origem.value = 'WhatsApp'
  tentou.value = false
  duplicado.value = undefined
})

const erros = computed(() => ({
  nome: nome.value.trim() ? null : 'Informe o nome do potencial cliente.',
  telefone: telefone.value.replace(/\D/g, '').length >= 10 ? null : 'Telefone incompleto.',
}))
const quantos = computed(() => Object.values(erros.value).filter(Boolean).length)

function salvar() {
  tentou.value = true
  if (quantos.value) return
  duplicado.value = duplicidade(telefone.value)
  if (duplicado.value) return
  const o = criarOportunidade({
    nome: nome.value.trim(),
    telefone: telefone.value,
    cpf: cpf.value,
    email: email.value,
    origem: origem.value,
    responsavel: responsavel.value,
  })
  aberta.value = false
  emit('criada', o)
}
function verCadastro() {
  aberta.value = false
  void router.push({ name: 'associados', query: { busca: duplicado.value?.nome } })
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
      Possível duplicidade: o telefone {{ telefone }} já está vinculado a um cadastro existente.
    </AvisoCaixa>
    <AvisoCaixa v-else-if="tentou && quantos" tom="erro" compacto>
      Corrija {{ quantos === 1 ? 'o campo destacado' : `os ${quantos} campos destacados` }} para
      salvar.
    </AvisoCaixa>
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
      <p class="existente">
        <strong>{{ duplicado.nome }}</strong> · {{ duplicado.descricao }}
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
            ...RESPONSAVEIS_FUNIL.map((r) => ({ valor: r, rotulo: r })),
          ]"
        />
      </div>
      <AvisoCaixa tom="info" suave :icone="informacao18">
        A oportunidade não cria cadastro em Associados. Isso só acontece após a assinatura do
        contrato.
      </AvisoCaixa>
    </template>
    <template #rodape>
      <span class="espaco" />
      <template v-if="duplicado">
        <BotaoAcao @click="verCadastro">Ver cadastro existente</BotaoAcao>
        <BotaoAcao variante="primario" @click="duplicado = undefined">Voltar e revisar</BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" @click="salvar">Salvar oportunidade</BotaoAcao>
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
