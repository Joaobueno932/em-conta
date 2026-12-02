<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import check19 from '@/shared/assets/figma/check-19-branco.svg'
import conversa19 from '@/shared/assets/figma/conversa-19-destaque.svg'
import documento20 from '@/shared/assets/figma/documento-20-texto2b.svg'
import enviar24 from '@/shared/assets/figma/enviar-24-branco.svg'
import fechar18 from '@/shared/assets/figma/fechar-18-texto2.svg'
import historico24 from '@/shared/assets/figma/historico-24-texto.svg'
import informacao24 from '@/shared/assets/figma/informacao-24-texto2.svg'
import lapis19 from '@/shared/assets/figma/lapis-19-destaque.svg'
import lido18 from '@/shared/assets/figma/lido-18-destaque.svg'
import pessoa20 from '@/shared/assets/figma/pessoa-20-texto2b.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2b.svg'
import seta19 from '@/shared/assets/figma/seta-abaixo-19-texto2.svg'
import setaDireita19 from '@/shared/assets/figma/seta-direita-19-destaque.svg'
import setaEsquerda24 from '@/shared/assets/figma/seta-esquerda-24-texto.svg'
import usuarios20 from '@/shared/assets/figma/usuarios-20-texto2.svg'
import usuarios24 from '@/shared/assets/figma/usuarios-24-destaque.svg'
import { avisar } from '@/shared/components/use-avisos'

import JanelasMassa from './JanelasMassa.vue'
import {
  ATENDENTES_MASSA,
  CONTATOS,
  enviarEmMassa,
  FILAS,
  filtrarContatos,
  FORA_DA_SELECAO,
  LIMITE_MENSAGEM,
  listarEnvios,
  MENSAGEM_PADRAO,
  type Contato,
  type Envio,
} from './massa.mock'

/**
 * Mensagens em massa (MM-01 e MM-02, lidos pelo MCP figma), aberta por "Ver opções" no Atendimento:
 * destinatários por situação, fila e atendente (com o ajuste em "Selecionar Destinatários"), a
 * mensagem com "Editar" (Cancelar/Salvar), a prévia no WhatsApp, o resumo e "Enviar para N
 * contatos", que registra no "Histórico de envios" e avisa pelo toast MM-OV-01. Sem endpoint:
 * contatos, envio e histórico são ilustrativos (massa.mock.ts).
 */
const router = useRouter()
const queryClient = useQueryClient()

const emAtendimento = ref(true)
const aguardando = ref(true)
const fila = ref('Financeiro')
const atendente = ref('')
const candidatos = computed(() =>
  filtrarContatos({
    situacoes: [
      ...(emAtendimento.value ? (['EM_ATENDIMENTO'] as const) : []),
      ...(aguardando.value ? (['AGUARDANDO'] as const) : []),
    ],
    fila: fila.value,
    atendente: atendente.value,
  }),
)
// Começa com todos os do filtro (menos os tirados no quadro 832:66393); mudar o filtro refaz a lista.
const selecionados = ref<number[]>(
  candidatos.value.map((c) => c.id).filter((id) => !FORA_DA_SELECAO.includes(id)),
)
watch(candidatos, (lista) => (selecionados.value = lista.map((c) => c.id)))
const destinatarios = computed(() =>
  candidatos.value.filter((c) => selecionados.value.includes(c.id)),
)

const mensagem = ref(MENSAGEM_PADRAO)
const rascunho = ref('')
const editando = ref(false)
function editar() {
  rascunho.value = mensagem.value
  editando.value = true
}
function salvarMensagem() {
  if (!rascunho.value.trim()) return
  mensagem.value = rascunho.value.trim()
  editando.value = false
}
const contador = computed(
  () =>
    `${(editando.value ? rascunho.value : mensagem.value).length} / ${LIMITE_MENSAGEM.toLocaleString('pt-BR')}`,
)
const horaPrevia = computed(() => {
  const d = new Date()
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
})

const janela = ref<'selecionar' | 'visualizar' | 'historico' | null>(null)
const visualizados = ref<Contato[]>([])
const envios = useQuery({ queryKey: ['massa', 'envios'], queryFn: listarEnvios })
function verEnvio(envio: Envio) {
  visualizados.value = CONTATOS.filter((c) => envio.destinatarios.includes(c.id))
  janela.value = 'visualizar'
}
function salvarSelecao(ids: number[]) {
  selecionados.value = ids
  janela.value = null
}

const envio = useMutation({
  mutationFn: () =>
    enviarEmMassa({
      mensagem: mensagem.value,
      destinatarios: destinatarios.value.map((c) => c.id),
      atendentes: atendente.value || 'Todos',
      fila: fila.value || 'Todas',
    }),
  onSuccess: () => {
    void queryClient.invalidateQueries({ queryKey: ['massa', 'envios'] })
    avisar('Mensagem em massa enviada', 'Dados da mensagem registrados no histórico.')
  },
})
const podeEnviar = computed(
  () => !editando.value && destinatarios.value.length > 0 && !!mensagem.value.trim(),
)
</script>

<template>
  <main class="pagina pagina--area-util massa">
    <header class="cabecalho-massa">
      <RouterLink
        :to="{ name: 'atendimento' }"
        class="voltar"
        aria-label="Voltar ao atendimento"
        title="Voltar ao atendimento"
      >
        <img :src="setaEsquerda24" alt="" width="24" height="24" />
      </RouterLink>
      <div class="titulos">
        <h1>Mensagens em massa</h1>
        <p>Envie um comunicado para vários contatos de uma só vez.</p>
      </div>
      <button type="button" class="botao-borda" @click="janela = 'historico'">
        <img :src="historico24" alt="" width="24" height="24" />
        Histórico de envios
      </button>
    </header>

    <div class="corpo">
      <section class="cartao-massa configuracao" aria-labelledby="t-destinatarios">
        <div>
          <h2 id="t-destinatarios">Destinatários</h2>
          <p class="apoio">Quem vai receber este comunicado.</p>
        </div>
        <div class="situacoes" role="group" aria-label="Situação dos atendimentos">
          <label class="marcacao"
            ><input v-model="emAtendimento" type="checkbox" /> Em atendimento</label
          >
          <label class="marcacao"
            ><input v-model="aguardando" type="checkbox" /> Aguardando atendimento</label
          >
        </div>
        <div class="campos">
          <label class="campo-massa">
            <span>Fila</span>
            <span class="caixa-selecao">
              <select v-model="fila">
                <option value="">Todas as filas</option>
                <option v-for="f in FILAS" :key="f" :value="f">{{ f }}</option>
              </select>
              <img :src="seta19" alt="" width="19" height="19" />
            </span>
          </label>
          <label class="campo-massa">
            <span>Atendente</span>
            <span class="caixa-selecao">
              <select v-model="atendente">
                <option value="">Todos os atendentes</option>
                <option v-for="a in ATENDENTES_MASSA" :key="a" :value="a">{{ a }}</option>
              </select>
              <img :src="seta19" alt="" width="19" height="19" />
            </span>
          </label>
        </div>
        <div class="selecionados">
          <img :src="usuarios24" alt="" width="24" height="24" />
          <strong>{{ destinatarios.length }} contatos selecionados</strong>
          <span class="espaco" />
          <button type="button" class="link-sublinhado" @click="janela = 'selecionar'">
            Ver destinatários
            <img :src="setaDireita19" alt="" width="19" height="19" />
          </button>
        </div>
        <hr />
        <div class="titulo-mensagem">
          <h2>Mensagem</h2>
          <span class="espaco" />
          <button v-if="!editando" type="button" class="link-sublinhado" @click="editar">
            <img :src="lapis19" alt="" width="19" height="19" />
            Editar
          </button>
          <template v-else>
            <button type="button" class="botao-borda pequeno" @click="editando = false">
              <img :src="fechar18" alt="" width="18" height="18" />
              Cancelar
            </button>
            <button
              type="button"
              class="botao-verde pequeno"
              :disabled="!rascunho.trim()"
              @click="salvarMensagem"
            >
              <img :src="check19" alt="" width="19" height="19" />
              Salvar
            </button>
          </template>
        </div>
        <label for="mensagem-massa" class="rotulo-conteudo">Conteúdo</label>
        <textarea
          id="mensagem-massa"
          :value="editando ? rascunho : mensagem"
          :readonly="!editando"
          :class="{ leitura: !editando }"
          :maxlength="LIMITE_MENSAGEM"
          rows="3"
          @input="rascunho = ($event.target as HTMLTextAreaElement).value"
        ></textarea>
        <p class="contador">{{ contador }}</p>
        <p class="nota">O mesmo texto será enviado aos contatos selecionados.</p>
      </section>

      <section class="cartao-massa previa" aria-labelledby="t-previa">
        <h2 id="t-previa">Prévia da mensagem</h2>
        <span class="canal"><img :src="conversa19" alt="" width="19" height="19" />WhatsApp</span>
        <div class="fundo-whatsapp">
          <div class="balao">
            <p>{{ editando ? rascunho : mensagem }}</p>
            <span class="meta"
              >{{ horaPrevia }} <img :src="lido18" alt="" width="18" height="18"
            /></span>
          </div>
        </div>
        <hr />
        <h2>Resumo do envio</h2>
        <dl class="resumo">
          <div>
            <dt><img :src="usuarios20" alt="" width="20" height="20" />Destinatários</dt>
            <dd>{{ destinatarios.length }} contatos</dd>
          </div>
          <div>
            <dt><img :src="documento20" alt="" width="20" height="20" />Fila</dt>
            <dd>{{ fila || 'Todas' }}</dd>
          </div>
          <div>
            <dt><img :src="pessoa20" alt="" width="20" height="20" />Atendentes</dt>
            <dd>{{ atendente || 'Todos' }}</dd>
          </div>
          <div>
            <dt><img :src="relogio20" alt="" width="20" height="20" />Envio</dt>
            <dd>Agora</dd>
          </div>
        </dl>
      </section>
    </div>

    <footer class="rodape-massa">
      <img :src="informacao24" alt="" width="24" height="24" />
      <span>Revise os destinatários e a mensagem antes de enviar.</span>
      <span class="espaco" />
      <button type="button" class="botao-borda voltar-rodape" @click="router.back()">Voltar</button>
      <button
        type="button"
        class="botao-verde enviar"
        :disabled="!podeEnviar || envio.isPending.value"
        @click="envio.mutate()"
      >
        <img :src="enviar24" alt="" width="24" height="24" />
        Enviar para {{ destinatarios.length }} contatos
      </button>
    </footer>
    <p class="dados-ilustrativos">Dados ilustrativos</p>

    <JanelasMassa
      :janela
      :candidatos
      :selecionados
      :envios="envios.data.value ?? []"
      :visualizados
      @fechar="janela = null"
      @salvar="salvarSelecao"
      @ver-envio="verEnvio"
    />
  </main>
</template>

<style scoped>
/* Content (19:4633): 12 px entre blocos; cartões de 22 px de respiro, raio 14 e sombra 0 4 18. */
.massa {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.cabecalho-massa {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 0 4px 0 20px;
}

.voltar {
  display: inline-flex;
}

.titulos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

h1 {
  margin: 0;
  font-size: 40px;
  font-weight: 700;
  letter-spacing: -0.8px;
  line-height: normal;
}

.titulos p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 17px;
}

.botao-borda,
.botao-verde {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 10px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
  white-space: nowrap;
}

.botao-verde {
  border: none;
  background: linear-gradient(90deg, #2db04e, #1c8a3a);
  color: #fff;
}

.botao-verde:disabled {
  background: var(--cor-texto-3);
  cursor: not-allowed;
}

.pequeno {
  gap: 8px;
  padding: 8px 14px;
  font-size: 14px;
}

.corpo {
  display: flex;
  flex: 1 0 auto;
  align-items: stretch;
  gap: 16px;
}

.cartao-massa {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 22px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 4px 18px rgb(20 64 31 / 6%);
}

.configuracao {
  flex: 1 0 0;
  min-width: 0;
}

.previa {
  flex: 0 0 490px;
  gap: 12px;
}

h2 {
  margin: 0;
  font-size: 21px;
  font-weight: 600;
}

.apoio {
  margin: 2px 0 0;
  color: var(--cor-texto-2);
  font-size: 16px;
}

.situacoes {
  display: flex;
  gap: 40px;
}

.marcacao {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 17px;
  font-weight: 400;
  cursor: pointer;
}

.marcacao input {
  width: 26px;
  height: 26px;
  margin: 0;
  accent-color: var(--cor-destaque);
}

.campos {
  display: flex;
  gap: 28px;
}

.campo-massa {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  font-size: 15px;
  font-weight: 400;
}

.caixa-selecao {
  position: relative;
  display: flex;
}

.caixa-selecao select {
  width: 100%;
  padding: 13px 44px 13px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 400;
  appearance: none;
}

.caixa-selecao img {
  position: absolute;
  top: 50%;
  right: 16px;
  transform: translateY(-50%);
  pointer-events: none;
}

.selecionados {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 20px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
}

.selecionados strong {
  font-size: 17px;
  font-weight: 500;
}

.espaco {
  flex: 1 0 0;
}

.link-sublinhado {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font-size: 15px;
  font-weight: 500;
  text-decoration: underline;
}

hr {
  width: 100%;
  margin: 0;
  border: none;
  border-top: 1px solid var(--cor-borda);
}

.titulo-mensagem {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rotulo-conteudo {
  font-size: 16px;
  font-weight: 400;
}

textarea {
  flex-shrink: 0;
  height: 96px;
  box-sizing: border-box;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 16px;
  resize: none;
}

textarea.leitura {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.contador {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.canal {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.fundo-whatsapp {
  display: flex;
  justify-content: flex-end;
  padding: 22px 24px;
  border-radius: 12px;
  background: #f1eee6;
}

.balao {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 6px;
  padding: 12px 14px 8px 16px;
  border-radius: 10px;
  background: #dcf5d9;
}

.balao p {
  margin: 0;
  font-size: 16px;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.meta {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.resumo {
  margin: 0;
}

.resumo div {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.resumo dt {
  display: flex;
  align-items: center;
  gap: 12px;
  width: calc(95px + 32px);
  color: var(--cor-texto-2);
  font-size: 14px;
}

.resumo dd {
  margin: 0;
  font-size: 15px;
}

.rodape-massa {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 4px 4px 0 18px;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.voltar-rodape {
  padding: 14px 34px;
}

.enviar {
  gap: 12px;
  padding: 15px 30px;
  font-size: 19px;
  filter: drop-shadow(0 6px 7px rgb(26 140 64 / 25%));
}

.dados-ilustrativos {
  margin: -8px 0 0 18px;
  color: var(--cor-texto-3);
  font-size: 12px;
  font-style: italic;
}

@media (max-width: 72rem) {
  .corpo {
    flex-direction: column;
  }

  .previa {
    flex-basis: auto;
  }
}
</style>
