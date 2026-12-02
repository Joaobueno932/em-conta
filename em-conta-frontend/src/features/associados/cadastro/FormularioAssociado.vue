<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { RouteLocationRaw } from 'vue-router'

import AvatarIniciais from '@/shared/components/AvatarIniciais.vue'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CampoSistema from '@/shared/components/CampoSistema.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import LinhaInterruptor from '@/shared/components/LinhaInterruptor.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import { avisar } from '@/shared/components/use-avisos'
import carregando18 from '@/shared/assets/figma/carregando-18-branco.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import externo18 from '@/shared/assets/figma/externo-18-destaque.svg'
import mais15 from '@/shared/assets/figma/mais-15-destaque-forte.svg'
import mais17 from '@/shared/assets/figma/mais-circulo-17-texto3.svg'
import mais18 from '@/shared/assets/figma/mais-circulo-18-destaque.svg'
import mais20 from '@/shared/assets/figma/mais-20-branco.svg'
import usina19 from '@/shared/assets/figma/usina-19-texto2.svg'

import { CONCESSIONARIAS } from '../associados-api'
import { EQUIPE_DEMO } from '../detalhe/associado-demo.mock'
import {
  camposPersonalizados,
  criarTag,
  ESTADOS_CIVIS,
  GENEROS,
  NACIONALIDADES,
  ORIGENS_CONTATO,
  tagsExistentes,
  USINAS_CADASTRO,
  type CampoPersonalizado,
} from './cadastro-demo.mock'
import type { DadosCadastro } from './dados-cadastro'
import JanelaCampoPersonalizado from './JanelaCampoPersonalizado.vue'
import JanelaGerenciarCampos from './JanelaGerenciarCampos.vue'
import JanelaSelecionarUsuarios from './JanelaSelecionarUsuarios.vue'

/**
 * Formulário de associado (NA-01 a NA-05 e ED-01, lidos pelo MCP figma): cartão de 1040 px com 24 ×
 * 28 px de respiro e 22 px entre as seções (título de 16 px SemiBold, subtítulo de 13 px, linhas de
 * dois campos a 20 px e a linha divisória a partir de Contato). PF troca o endereço da sede pelo
 * residencial, tira representante e e-mail do financeiro e acrescenta os dados pessoais. Os overlays
 * de equipe, tags e campos personalizados abrem daqui. Na edição, tipo e documento ficam travados.
 */
const dados = defineModel<DadosCadastro>({ required: true })
const props = defineProps<{
  edicao?: boolean
  erros: Record<string, string>
  erroGeral: string
  /** NA-05: o envio falhou sem erro de campo; oferece "Tentar novamente". */
  falhaEnvio?: boolean
  salvando: boolean
  cancelarPara: RouteLocationRaw
  situacao: { cliente: string; ativacao: string; captacao: string; assinatura: string }
}>()
const emit = defineEmits<{ salvar: [] }>()

const pj = computed(() => dados.value.tipo === 'PJ')
const opcoes = (lista: readonly string[]) => lista.map((v) => ({ valor: v, rotulo: v }))
const erro = (campo: string) => props.erros[campo] ?? null

// Tags (859:79724).
const tagsAbertas = ref(false)
const novaTag = ref('')
function adicionarTag(tag: string) {
  if (!dados.value.tags.includes(tag)) dados.value.tags = [...dados.value.tags, tag]
}
function criarEAdicionar() {
  const tag = novaTag.value.trim()
  if (!tag) return
  criarTag(tag)
  adicionarTag(tag)
  novaTag.value = ''
}
function removerTag(tag: string) {
  dados.value.tags = dados.value.tags.filter((t) => t !== tag)
}

// Responsáveis e Compartilhar com (859:79792, 859:79965).
const janelaEquipe = ref<'responsaveis' | 'compartilhar' | null>(null)
function salvarEquipe(nomes: string[]) {
  if (janelaEquipe.value === 'responsaveis') dados.value.responsaveis = nomes
  else dados.value.compartilhadoCom = nomes
  janelaEquipe.value = null
}

// Campos personalizados (875:73431, 875:81761, 875:73520).
const campoEmEdicao = ref<CampoPersonalizado | null>(null)
const janelaCampo = ref(false)
const gerenciarAberta = ref(false)
const ativos = computed(() => camposPersonalizados().filter((c) => c.ativo))
function abrirCampo(campo: CampoPersonalizado | null) {
  campoEmEdicao.value = campo
  gerenciarAberta.value = false
  janelaCampo.value = true
}
function campoSalvo(nome: string) {
  janelaCampo.value = false
  avisar('Registrado com sucesso', `Campo personalizado “${nome}” salvo.`)
}

const totalErros = computed(() => Object.keys(props.erros).length)

// O envio fica no fim do formulário: com erro, o aviso do topo (NA-03, NA-05) entra na tela e
// recebe o foco, para o leitor de tela anunciá-lo.
const avisoErro = ref<HTMLElement | null>(null)
watch(
  () => `${props.erroGeral}|${Object.keys(props.erros).join(',')}`,
  async (assinatura) => {
    if (assinatura === '|') return
    await nextTick()
    avisoErro.value?.scrollIntoView?.({ block: 'start' })
    avisoErro.value?.focus({ preventScroll: true })
  },
)
</script>

<template>
  <form
    class="formulario-associado"
    novalidate
    :aria-busy="salvando"
    @submit.prevent="!salvando && emit('salvar')"
  >
    <div v-if="erroGeral || totalErros" ref="avisoErro" tabindex="-1" class="aviso-erro">
      <AvisoCaixa
        tom="erro"
        :acao="falhaEnvio ? 'Tentar novamente' : undefined"
        @acao="emit('salvar')"
      >
        {{
          erroGeral ||
          `Corrija ${totalErros} ${totalErros === 1 ? 'campo' : 'campos'} para salvar o cadastro.`
        }}
        <template v-if="$slots.aviso" #acao><slot name="aviso" /></template>
      </AvisoCaixa>
    </div>

    <fieldset class="secao" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">Tipo de pessoa</span>
        <span v-if="edicao" class="subtitulo-secao">
          O tipo de pessoa não pode ser alterado depois do cadastro.
        </span>
      </legend>
      <div class="linha">
        <CartaoOpcao
          v-model="dados.tipo"
          valor="PF"
          nome="tipo-pessoa"
          titulo="Pessoa física (PF)"
          descricao="Cliente identificado por CPF"
          :desabilitado="edicao"
        />
        <CartaoOpcao
          v-model="dados.tipo"
          valor="PJ"
          nome="tipo-pessoa"
          titulo="Pessoa jurídica (PJ)"
          descricao="Cliente identificado por CNPJ"
          :desabilitado="edicao"
        />
      </div>
    </fieldset>

    <fieldset class="secao" :disabled="salvando">
      <legend class="cabecalho-secao"><span class="titulo-secao">Identificação</span></legend>
      <div class="linha">
        <CampoEntrada
          v-model="dados.nome"
          :rotulo="pj ? 'Razão social' : 'Nome completo'"
          obrigatorio
          :maximo="200"
          :placeholder="pj ? 'Ex.: Agropecuária Aurora Ltda.' : 'Ex.: Larissa Moreira Santos'"
          :erro="erro('nome')"
        />
        <CampoEntrada
          v-model="dados.documento"
          :rotulo="pj ? 'CNPJ' : 'CPF'"
          obrigatorio
          :maximo="40"
          :placeholder="pj ? '00.000.000/0000-00' : '000.000.000-00'"
          :somente-leitura="edicao"
          :ajuda="edicao ? 'Documento de identificação não editável.' : undefined"
          :erro="erro('documento')"
        />
      </div>
      <div class="linha">
        <CampoEntrada
          v-model="dados.numeroCliente"
          rotulo="Número do cliente"
          placeholder="Código na concessionária"
          ajuda="Opcional"
        />
        <CampoEscolhaFiltro
          v-model="dados.origem"
          rotulo="Origem do contato"
          :opcoes="opcoes(ORIGENS_CONTATO)"
          placeholder="Selecione uma opção"
          entrada
        />
      </div>
      <div class="linha">
        <div class="campo-tags">
          <span id="rotulo-tags" class="rotulo">Tags</span>
          <PainelFlutuante
            v-model:aberto="tagsAbertas"
            rotulo="Gerenciar Tags"
            titulo="Gerenciar Tags"
            :largura="481"
            alinhamento="esquerda"
          >
            <template #gatilho>
              <div class="caixa-tags">
                <button
                  v-for="tag in dados.tags"
                  :key="tag"
                  type="button"
                  class="tag"
                  :title="`Remover ${tag}`"
                  @click="removerTag(tag)"
                >
                  {{ tag }}
                </button>
                <button
                  type="button"
                  class="abrir-tags"
                  aria-labelledby="rotulo-tags"
                  aria-haspopup="dialog"
                  :aria-expanded="tagsAbertas"
                  @click.stop="tagsAbertas = !tagsAbertas"
                >
                  <span v-if="!dados.tags.length" class="vazio-tags">Adicionar tag</span>
                  <img :src="mais17" alt="" />
                </button>
              </div>
            </template>
            <div class="criar-tag">
              <CampoEntrada
                v-model="novaTag"
                rotulo="Criar Tag"
                @keydown.enter.prevent="criarEAdicionar"
              />
              <button
                type="button"
                class="botao-criar"
                aria-label="Criar tag"
                @click="criarEAdicionar"
              >
                <img :src="mais20" alt="" />
              </button>
            </div>
            <p class="rotulo-existentes">Tags Existentes</p>
            <div class="existentes">
              <button
                v-for="tag in tagsExistentes()"
                :key="tag"
                type="button"
                class="tag-existente"
                :aria-pressed="dados.tags.includes(tag)"
                @click="adicionarTag(tag)"
              >
                {{ tag }} <img :src="mais15" alt="" />
              </button>
            </div>
          </PainelFlutuante>
        </div>
        <span />
      </div>
    </fieldset>

    <fieldset class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">Contato</span>
        <span class="subtitulo-secao">Usados para cobrança, relatórios e atendimento.</span>
      </legend>
      <div class="linha">
        <CampoEntrada
          v-model="dados.telefone"
          rotulo="Telefone (WhatsApp)"
          tipo="tel"
          :maximo="30"
          placeholder="+55 (00) 00000-0000"
          :erro="erro('telefone')"
        />
        <CampoEntrada
          v-model="dados.email"
          rotulo="E-mail"
          tipo="email"
          :maximo="254"
          placeholder="nome@email.com"
          :erro="erro('email')"
        />
      </div>
      <div v-if="pj" class="linha">
        <CampoEntrada
          v-model="dados.representante"
          rotulo="Representante legal"
          :maximo="150"
          placeholder="Nome completo"
          :erro="erro('representante')"
        />
        <CampoEntrada
          v-model="dados.emailFinanceiro"
          rotulo="E-mail do financeiro"
          tipo="email"
          :maximo="254"
          placeholder="financeiro@empresa.com.br"
          :erro="erro('emailFinanceiro')"
        />
      </div>
    </fieldset>

    <fieldset class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao"><span class="titulo-secao">Equipe Em Conta</span></legend>
      <div class="linha">
        <CampoEscolhaFiltro
          v-model="dados.vendedor"
          rotulo="Vendedor responsável"
          :opcoes="opcoes(EQUIPE_DEMO)"
          placeholder="Selecione uma opção"
          formulario
        />
        <div class="campo-equipe">
          <span class="rotulo">Responsáveis</span>
          <div class="avatares">
            <AvatarIniciais v-for="nome in dados.responsaveis" :key="nome" :nome :tamanho="38" />
            <button
              type="button"
              class="adicionar-pessoa"
              aria-label="Selecionar responsáveis"
              @click="janelaEquipe = 'responsaveis'"
            >
              <img :src="mais17" alt="" />
            </button>
          </div>
        </div>
      </div>
      <div class="linha">
        <div class="campo-equipe">
          <span class="rotulo">Compartilhado com</span>
          <div class="avatares">
            <AvatarIniciais
              v-for="nome in dados.compartilhadoCom"
              :key="nome"
              :nome
              :tamanho="38"
            />
            <button
              type="button"
              class="adicionar-pessoa"
              aria-label="Compartilhar com"
              @click="janelaEquipe = 'compartilhar'"
            >
              <img :src="mais17" alt="" />
            </button>
          </div>
        </div>
        <span />
      </div>
    </fieldset>

    <fieldset class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">{{ pj ? 'Endereço da sede' : 'Endereço residencial' }}</span>
        <span class="subtitulo-secao">
          Endereços das unidades consumidoras são informados em cada UC.
        </span>
      </legend>
      <div class="linha">
        <CampoEntrada v-model="dados.cep" rotulo="CEP" placeholder="00000-000" />
        <CampoEntrada
          v-model="dados.logradouro"
          rotulo="Rua / logradouro"
          placeholder="Escreva aqui…"
        />
      </div>
      <div class="linha">
        <CampoEntrada v-model="dados.numero" rotulo="Número" placeholder="Nº" />
        <CampoEntrada
          v-model="dados.complemento"
          rotulo="Complemento"
          placeholder="Ap, bloco, fundos…"
        />
      </div>
      <div class="linha">
        <CampoEntrada v-model="dados.bairro" rotulo="Bairro" placeholder="Escreva aqui…" />
        <CampoEntrada
          v-model="dados.cidadeUf"
          rotulo="Cidade / UF"
          placeholder="Digite para buscar"
        />
      </div>
    </fieldset>

    <fieldset v-if="!pj" class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">Dados pessoais</span>
        <span class="subtitulo-secao">
          Opcionais. Dados sensíveis: não aparecem na listagem nem na exportação padrão (LGPD).
        </span>
      </legend>
      <div class="linha">
        <CampoEntrada
          v-model="dados.pessoais.nascimento"
          rotulo="Data de nascimento"
          placeholder="DD/MM/AAAA"
        />
        <CampoEscolhaFiltro
          v-model="dados.pessoais.genero"
          rotulo="Gênero"
          :opcoes="opcoes(GENEROS)"
          placeholder="Selecione uma opção"
          formulario
        />
      </div>
      <div class="linha">
        <CampoEscolhaFiltro
          v-model="dados.pessoais.estadoCivil"
          rotulo="Estado civil"
          :opcoes="opcoes(ESTADOS_CIVIS)"
          placeholder="Selecione uma opção"
          formulario
        />
        <CampoEscolhaFiltro
          v-model="dados.pessoais.nacionalidade"
          rotulo="Nacionalidade"
          :opcoes="opcoes(NACIONALIDADES)"
          placeholder="Selecione uma opção"
          formulario
        />
      </div>
      <div class="linha">
        <CampoEntrada
          v-model="dados.pessoais.naturalidade"
          rotulo="Naturalidade"
          placeholder="Cidade / UF"
        />
        <span />
      </div>
    </fieldset>

    <fieldset class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">Vínculos iniciais</span>
        <span class="subtitulo-secao"
          >Opcionais. Podem ser feitos depois, na página do associado.</span
        >
      </legend>
      <div class="linha">
        <CampoEscolhaFiltro
          v-model="dados.usina"
          rotulo="Usina (vínculo cadastral)"
          :opcoes="opcoes(USINAS_CADASTRO)"
          :icone="usina19"
          placeholder="Selecione uma opção"
          formulario
        />
        <CampoEscolhaFiltro
          v-model="dados.concessionaria"
          rotulo="Concessionária"
          :opcoes="CONCESSIONARIAS.map((c) => ({ valor: c.rotulo, rotulo: c.rotulo }))"
          placeholder="Selecione uma opção"
          formulario
        />
      </div>
      <AvisoCaixa tom="info">
        Nº da instalação, ligação, consumo médio, desconto, investidor e valor da fatura de locação
        são dados de cada unidade consumidora e ficam na aba Unidades consumidoras. Vínculo com
        usina não comprova rateio.
      </AvisoCaixa>
    </fieldset>

    <section class="secao dividida" aria-labelledby="titulo-situacao">
      <div class="cabecalho-secao">
        <span id="titulo-situacao" class="titulo-secao">Situação e datas</span>
        <span class="subtitulo-secao"
          >Preenchidas automaticamente pelo sistema — não editáveis.</span
        >
      </div>
      <div class="linha">
        <CampoSistema
          rotulo="Situação do cliente"
          :valor="situacao.cliente"
          ajuda="Ativo somente com a 1ª fatura Em Conta acima de R$ 0,00"
        />
        <CampoSistema
          rotulo="Data de ativação"
          :valor="situacao.ativacao"
          ajuda="Data da 1ª fatura acima de R$ 0,00"
        />
      </div>
      <div class="linha">
        <CampoSistema
          rotulo="Data de captação"
          :valor="situacao.captacao"
          ajuda="Data do cadastro"
        />
        <CampoSistema
          rotulo="Data de assinatura"
          :valor="situacao.assinatura"
          ajuda="Do 1º Termo de Adesão assinado"
        />
      </div>
    </section>

    <fieldset class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">Comunicação e acesso</span>
      </legend>
      <LinhaInterruptor
        v-model="dados.relatorioEmail"
        rotulo="Enviar relatório mensal de geração por e-mail"
      />
      <LinhaInterruptor
        v-model="dados.relatorioWhatsapp"
        rotulo="Enviar relatório mensal de geração por WhatsApp"
      />
      <LinhaInterruptor
        v-model="dados.portal"
        rotulo="Criar acesso ao portal para o associado acompanhar a economia"
      />
    </fieldset>

    <fieldset class="secao dividida" :disabled="salvando">
      <legend class="cabecalho-secao">
        <span class="titulo-secao">Campos personalizados</span>
      </legend>
      <div v-if="ativos.length" class="personalizados">
        <template v-for="campo in ativos" :key="campo.id">
          <CampoEscolhaFiltro
            v-if="campo.tipo === 'Sim/Não'"
            :model-value="dados.personalizados[campo.id] ?? ''"
            :rotulo="campo.nome"
            :opcoes="opcoes(['Sim', 'Não'])"
            placeholder="Selecione uma opção"
            formulario
            @update:model-value="
              dados.personalizados = { ...dados.personalizados, [campo.id]: $event }
            "
          />
          <CampoEntrada
            v-else
            :model-value="dados.personalizados[campo.id] ?? ''"
            :rotulo="campo.nome"
            :obrigatorio="campo.obrigatorio"
            :placeholder="campo.tipo === 'Data' ? 'DD/MM/AAAA' : campo.descricao || 'Escreva aqui…'"
            :erro="erro(`personalizado-${campo.id}`)"
            @update:model-value="
              dados.personalizados = { ...dados.personalizados, [campo.id]: $event }
            "
          />
        </template>
      </div>
      <div class="links-campos">
        <button type="button" class="link-campo" @click="abrirCampo(null)">
          <img :src="mais18" alt="" /> Criar campo personalizado
        </button>
        <button type="button" class="link-campo" @click="gerenciarAberta = true">
          <img :src="externo18" alt="" /> Gerenciar campos personalizados
        </button>
      </div>
    </fieldset>

    <div class="acoes">
      <BotaoAcao :para="cancelarPara">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        tipo="submit"
        :icone="salvando ? carregando18 : check19"
        :desabilitado="salvando"
      >
        {{ salvando ? 'Salvando…' : edicao ? 'Salvar alterações' : 'Salvar associado' }}
      </BotaoAcao>
    </div>

    <JanelaSelecionarUsuarios
      :aberta="janelaEquipe !== null"
      :titulo="janelaEquipe === 'compartilhar' ? 'Compartilhar com' : 'Selecionar Responsáveis'"
      :botao="janelaEquipe === 'compartilhar' ? 'Salvar compartilhamento' : 'Salvar responsáveis'"
      :selecionados="janelaEquipe === 'compartilhar' ? dados.compartilhadoCom : dados.responsaveis"
      @fechar="janelaEquipe = null"
      @salvar="salvarEquipe"
    />
    <JanelaCampoPersonalizado
      :aberta="janelaCampo"
      :campo="campoEmEdicao"
      @fechar="janelaCampo = false"
      @salvo="campoSalvo"
    />
    <JanelaGerenciarCampos
      :aberta="gerenciarAberta"
      @fechar="gerenciarAberta = false"
      @novo="abrirCampo(null)"
      @editar="abrirCampo"
    />
  </form>
</template>

<style scoped>
/* Card — Formulário (NA-01): 1040 px, 24 × 28 px de respiro e 22 px entre as seções. */
.formulario-associado {
  display: flex;
  flex-direction: column;
  gap: 22px;
  width: min(1040px, 100%);
  box-sizing: border-box;
  padding: 24px 28px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
}

.secao {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
  margin: 0;
  padding: 0;
  border: none;
}

.secao.dividida {
  padding-top: 20px;
  border-top: 1px solid var(--cor-borda);
}

/* O <legend> flutuante sai da borda do fieldset e vira item do flex, a 14 px dos campos. */
.cabecalho-secao {
  display: flex;
  flex-direction: column;
  gap: 2px;
  float: left;
  width: 100%;
  padding: 0;
  line-height: normal;
}

.titulo-secao {
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
}

.subtitulo-secao {
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 400;
}

.linha {
  display: flex;
  gap: 20px;
  align-items: flex-start;
}

.linha > * {
  flex: 1 0 0;
  min-width: 0;
}

.rotulo {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
}

.campo-tags,
.campo-equipe {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.campo-equipe {
  gap: 8px;
}

/* A âncora do popover é inline-flex; aqui ela ocupa a coluna, como a caixa do quadro. */
.campo-tags :deep(.painel-flutuante-ancora) {
  display: flex;
}

.caixa-tags {
  display: flex;
  flex: 1 0 0;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

.tag {
  padding: 3px 8px;
  border: none;
  border-radius: 6px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  cursor: pointer;
}

.abrir-tags {
  display: flex;
  flex: 1 0 auto;
  gap: 6px;
  align-items: center;
  justify-content: space-between;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.abrir-tags img {
  display: block;
  margin-left: auto;
}

.vazio-tags {
  color: var(--cor-texto-3);
  font-size: 14px;
  line-height: normal;
}

.criar-tag {
  display: flex;
  gap: 10px;
  align-items: flex-end;
}

.criar-tag > :first-child {
  flex: 1 0 0;
}

.botao-criar {
  display: flex;
  padding: 10px;
  border: none;
  border-radius: 10px;
  background: var(--cor-destaque);
  cursor: pointer;
}

.botao-criar img,
.tag-existente img,
.adicionar-pessoa img,
.link-campo img {
  display: block;
}

.rotulo-existentes {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
}

.existentes {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding-bottom: 24px;
}

.tag-existente {
  display: flex;
  gap: 4px;
  align-items: center;
  padding: 5px 8px 5px 12px;
  border: none;
  border-radius: 6px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
}

.avatares {
  display: flex;
  align-items: center;
}

.avatares > * + * {
  margin-left: -8px;
}

.adicionar-pessoa {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  padding: 0;
  border: 1px dashed var(--cor-borda);
  border-radius: 50%;
  background: var(--cor-superficie);
  cursor: pointer;
}

.personalizados {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px 20px;
}

.links-campos {
  display: flex;
  gap: 24px;
}

.link-campo {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
}

.acoes {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
  padding-top: 18px;
  border-top: 1px solid var(--cor-borda);
}

/* "Corrija 2 campos" (NA-03) e "Não foi possível salvar" (NA-05): o aviso com borda vermelha. */
.aviso-erro {
  align-self: stretch;
  /* Com a trilha e o título da página ainda à vista, como em NA-03. */
  scroll-margin-top: 140px;
}

.aviso-erro:focus {
  outline: none;
}
</style>
