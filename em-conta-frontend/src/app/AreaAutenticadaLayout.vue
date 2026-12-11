<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter, type RouteLocationRaw } from 'vue-router'

import {
  chavesAtendimento,
  iniciais,
  INTERVALO_MS,
  listarFila,
} from '@/features/atendimento/atendimento-api'
import { sair, temPermissao, useSessao } from '@/features/auth/auth-api'
import {
  chavesConfiguracoes,
  definirTema,
  obterPreferencias,
  type Tema,
} from '@/features/configuracoes/configuracoes-api'
import { chavesNotificacoes, listarNotificacoes } from '@/features/notificacoes/notificacoes-api'
import PainelNotificacoes from '@/features/notificacoes/PainelNotificacoes.vue'
import { rotuloPerfis } from '@/features/usuarios/usuarios-api'
import { describeApiError } from '@/shared/api/errors'
import ajuda18 from '@/shared/assets/figma/ajuda-18-texto2.svg'
import ajuda24 from '@/shared/assets/figma/ajuda-24-texto.svg'
import check17 from '@/shared/assets/figma/check-17-destaque-forte.svg'
import lua18 from '@/shared/assets/figma/lua-18-texto.svg'
import monitor18 from '@/shared/assets/figma/monitor-18-texto.svg'
import sair18 from '@/shared/assets/figma/sair-18-erro.svg'
import setaDireita14 from '@/shared/assets/figma/seta-direita-14-texto3.svg'
import sino18 from '@/shared/assets/figma/sino-18-texto2.svg'
import sol18 from '@/shared/assets/figma/sol-18-destaque-forte.svg'
import tema18 from '@/shared/assets/figma/tema-18-texto2.svg'
import usuario18 from '@/shared/assets/figma/usuario-18-texto.svg'
import arabesco from '@/shared/assets/figma/arabesco-900.svg'
import automacao24 from '@/shared/assets/figma/automacao-24-texto.svg'
import busca24 from '@/shared/assets/figma/busca-24-texto2.svg'
import casa24 from '@/shared/assets/figma/casa-24-destaque.svg'
import configuracoesFundo24 from '@/shared/assets/figma/configuracoes-fundo-24.png'
import configuracoes24 from '@/shared/assets/figma/configuracoes-24.png'
import creditos24 from '@/shared/assets/figma/creditos-24-texto.svg'
import documento24 from '@/shared/assets/figma/documento-24-texto.svg'
import fone24 from '@/shared/assets/figma/fone-24-texto.svg'
import link24 from '@/shared/assets/figma/link-24-texto.svg'
import maleta24 from '@/shared/assets/figma/maleta-24-texto.svg'
import om26 from '@/shared/assets/figma/om-26.png'
import painelLateral24 from '@/shared/assets/figma/painel-lateral-24-texto.svg'
import pessoas24 from '@/shared/assets/figma/pessoas-24-texto.svg'
import setaAbaixo24 from '@/shared/assets/figma/seta-abaixo-24-texto2.svg'
import setaAcima from '@/shared/assets/figma/seta-acima-19-destaque-forte.svg'
import sino30 from '@/shared/assets/figma/sino-30-texto2.svg'
import solar24 from '@/shared/assets/figma/solar-24-texto.svg'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import AvisosFlutuantes from '@/shared/components/AvisosFlutuantes.vue'
import MarcaEmConta from '@/shared/components/MarcaEmConta.vue'

import { descartarSessao } from './guards'
import { useHttpClient } from './injection'
import { useTema, type PreferenciaTema } from './tema'

/**
 * Estrutura da área autenticada pelo quadro do Painel (2:282, lido pelo MCP figma): lateral de
 * 295 px com todos os itens do protótipo e barra superior de 73 px com o arabesco do Figma ao fundo.
 * Módulos que ainda não têm telas (O&M, Créditos, Automações, Integrações) levam à página "Em breve".
 * Os ícones SVG entram como máscara pintada com a cor do texto, para seguirem o estado ativo sem
 * redesenhar o arquivo; O&M e Configurações são as imagens do protótipo. A busca do cabeçalho
 * procura associados, a única entidade da busca que existe hoje. O sino abre o painel de
 * notificações e o menu do usuário traz o tema (Claro, Escuro, Sistema).
 */
const http = useHttpClient()
const router = useRouter()
const route = useRoute()
const queryClient = useQueryClient()
const { data: usuario } = useSessao()
const pode = (p: string) => !!usuario.value && temPermissao(usuario.value, p)

interface Item {
  chave: string
  rotulo: string
  /** Linha menor sob o rótulo ("APIs e Webhooks"). */
  descricao?: string
  /** SVG pintado pela cor do item, ou as imagens do protótipo (O&M, Configurações). */
  icone: string | 'om' | 'configuracoes'
  para: RouteLocationRaw
  ativo: (caminho: string) => boolean
  grupo: 'principal' | 'plataforma' | 'conectividade' | 'rodape'
  permissao?: string
}
const emBreve = (modulo: string): RouteLocationRaw => ({ name: 'em-breve', params: { modulo } })
const naRota = (prefixo: RegExp) => (c: string) => prefixo.test(c)
const ITENS: Item[] = [
  {
    chave: 'inicio',
    rotulo: 'Painel',
    icone: casa24,
    para: { name: 'inicio' },
    ativo: (c) => c === '/',
    grupo: 'principal',
  },
  {
    chave: 'atendimento',
    rotulo: 'Atendimento',
    icone: fone24,
    para: { name: 'atendimento' },
    ativo: naRota(/^\/atendimento/),
    grupo: 'principal',
    permissao: 'atendimento:consultar',
  },
  {
    chave: 'funil',
    rotulo: 'Funil de vendas',
    icone: maleta24,
    para: { name: 'funil' },
    ativo: naRota(/^\/funil/),
    grupo: 'plataforma',
  },
  {
    chave: 'associados',
    rotulo: 'Associados',
    icone: pessoas24,
    para: { name: 'associados' },
    // Ativo também na ficha, no cadastro e nas UCs (rotas irmãs, não filhas).
    ativo: naRota(/^\/associados/),
    grupo: 'plataforma',
    permissao: 'associados:consultar',
  },
  {
    chave: 'financeiro',
    rotulo: 'Financeiro',
    icone: documento24,
    para: { name: 'faturas' },
    ativo: naRota(/^\/financeiro/),
    grupo: 'plataforma',
  },
  {
    // O protótipo chama o módulo de "Geradoras" no menu; as páginas continuam tratando de usinas.
    chave: 'usinas',
    rotulo: 'Geradoras',
    icone: solar24,
    para: { name: 'usinas' },
    ativo: naRota(/^\/(usinas|fazendas)/),
    grupo: 'plataforma',
    permissao: 'usinas:consultar',
  },
  {
    chave: 'om',
    rotulo: 'O&M',
    icone: 'om',
    para: emBreve('om'),
    ativo: naRota(/^\/em-breve\/om/),
    grupo: 'plataforma',
  },
  {
    chave: 'creditos',
    rotulo: 'Gestão de Créditos',
    icone: creditos24,
    para: emBreve('creditos'),
    ativo: naRota(/^\/em-breve\/creditos/),
    grupo: 'plataforma',
  },
  {
    chave: 'documentos',
    rotulo: 'Documentos',
    icone: documento24,
    para: { name: 'documentos' },
    ativo: naRota(/^\/documentos/),
    grupo: 'plataforma',
  },
  {
    chave: 'automacoes',
    rotulo: 'Automações',
    icone: automacao24,
    para: emBreve('automacoes'),
    ativo: naRota(/^\/em-breve\/automacoes/),
    grupo: 'conectividade',
  },
  {
    chave: 'integracoes',
    rotulo: 'Integrações',
    descricao: 'APIs e Webhooks',
    icone: link24,
    para: emBreve('integracoes'),
    ativo: naRota(/^\/em-breve\/integracoes/),
    grupo: 'conectividade',
  },
  {
    chave: 'configuracoes',
    rotulo: 'Configurações',
    icone: 'configuracoes',
    para: { name: 'configuracoes' },
    // Minha conta, senha e usuários ficam dentro de Configurações (URLs antigas preservadas).
    ativo: naRota(/^\/(configuracoes|conta|admin)(\/|$)/),
    grupo: 'rodape',
  },
  {
    chave: 'ajuda',
    rotulo: 'Ajuda',
    icone: ajuda24,
    para: { name: 'ajuda' },
    ativo: naRota(/^\/ajuda(\/|$)/),
    grupo: 'rodape',
  },
]
/** Submenus de Associados e Financeiro (NavSubitem das pranchas, lido pelo MCP figma), abertos no módulo. */
type Subitem = {
  rotulo: string
  para: RouteLocationRaw
  ativo: (caminho: string) => boolean
  permissao?: string
}
const SUBMENUS: Record<string, Subitem[]> = {
  funil: [
    {
      rotulo: 'Visão geral',
      para: { name: 'funil' },
      ativo: (c) => c === '/funil' || c.startsWith('/funil?'),
    },
    {
      rotulo: 'Oportunidades',
      para: { name: 'oportunidades' },
      ativo: (c) => c.startsWith('/funil/oportunidades'),
    },
    {
      rotulo: 'Metas',
      para: { name: 'metas' },
      ativo: (c) => c.startsWith('/funil/metas'),
    },
    {
      rotulo: 'Comissões',
      para: { name: 'comissoes' },
      ativo: (c) => c.startsWith('/funil/comissoes'),
    },
  ],
  associados: [
    {
      rotulo: 'Visão geral',
      para: { name: 'associados-visao-geral' },
      ativo: (c) => c.startsWith('/associados/visao-geral'),
    },
    {
      rotulo: 'Todos os associados',
      para: { name: 'associados' },
      ativo: (c) =>
        c.startsWith('/associados') &&
        !/^\/associados\/(visao-geral|contratos|pendencias|historico)(\/|$)/.test(c),
    },
    {
      rotulo: 'Contratos',
      para: { name: 'contratos' },
      ativo: (c) => c.startsWith('/associados/contratos'),
    },
    {
      rotulo: 'Pendências cadastrais',
      para: { name: 'pendencias' },
      ativo: (c) => c.startsWith('/associados/pendencias'),
    },
    {
      rotulo: 'Histórico de alterações',
      para: { name: 'historico-alteracoes' },
      ativo: (c) => c.startsWith('/associados/historico'),
    },
  ],
  financeiro: [
    {
      rotulo: 'Faturas',
      para: { name: 'faturas' },
      ativo: (c) => c.startsWith('/financeiro/faturas'),
    },
    {
      rotulo: 'Cobranças',
      para: { name: 'cobrancas' },
      ativo: (c) => c.startsWith('/financeiro/cobrancas'),
    },
    {
      rotulo: 'Links de renegociação',
      para: { name: 'links' },
      ativo: (c) => c.startsWith('/financeiro/links'),
    },
    {
      rotulo: 'Inadimplência',
      para: { name: 'inadimplencia' },
      ativo: (c) => c.startsWith('/financeiro/inadimplencia'),
      permissao: 'inadimplencia:consultar',
    },
  ],
}
const GRUPOS = [
  { grupo: 'principal' },
  { grupo: 'plataforma', titulo: 'Plataforma' },
  { grupo: 'conectividade', titulo: 'Conectividade' },
] as const
const doGrupo = (grupo: Item['grupo']) =>
  ITENS.filter((i) => i.grupo === grupo && (!i.permissao || pode(i.permissao)))
const rodape = computed(() => doGrupo('rodape'))
const mascara = (icone: string) => ({ '--icone': `url("${icone}")` })

// Contador do Atendimento: conversas aguardando (o mesmo dado e a mesma consulta da fila).
const fila = useQuery({
  queryKey: chavesAtendimento.fila('AGUARDANDO', '', 0),
  queryFn: () => listarFila(http, 'AGUARDANDO', '', 0),
  enabled: computed(() => pode('atendimento:consultar')),
  refetchInterval: INTERVALO_MS,
})
const aguardando = computed(() => fila.data.value?.contagens.aguardando ?? 0)

// Menu recolhido: preferência só deste navegador (conveniência; a falta dela não muda nada).
const CHAVE = 'em-conta:menu-recolhido'
const lerPreferencia = () => {
  try {
    return localStorage.getItem(CHAVE) === '1'
  } catch {
    return false
  }
}
const recolhido = ref(lerPreferencia())
watch(recolhido, (v) => {
  try {
    localStorage.setItem(CHAVE, v ? '1' : '0')
  } catch {
    /* sem armazenamento: vale só nesta visita */
  }
})

// Sino: painel de notificações (NT-01..NT-09).
const notificacoesAbertas = ref(false)
// Só o contador: a lista é lida quando o painel abre.
const contadorNotificacoes = useQuery({
  queryKey: [...chavesNotificacoes.todas, 'contador'],
  queryFn: () => listarNotificacoes(http, true, 1),
  refetchInterval: 60_000,
})
const naoLidas = computed(() => contadorNotificacoes.data.value?.naoLidas ?? 0)

// Tema (UM-02..UM-04): Claro, Escuro ou o do sistema.
const tema = useTema()
const submenuTema = ref(false)
const OPCOES_TEMA: { valor: PreferenciaTema; rotulo: string; icone: string }[] = [
  { valor: 'claro', rotulo: 'Claro', icone: sol18 },
  { valor: 'escuro', rotulo: 'Escuro', icone: lua18 },
  { valor: 'sistema', rotulo: 'Usar tema do sistema', icone: monitor18 },
]
// O tema também fica na conta (GET/PUT /usuarios/eu/preferencias): vale em qualquer navegador. A
// escolha local é aplicada na hora; a gravação no servidor não bloqueia a troca.
const preferencias = useQuery({
  queryKey: chavesConfiguracoes.tema,
  queryFn: () => obterPreferencias(http),
  staleTime: Infinity,
})
watch(
  () => preferencias.data.value?.tema,
  (salvo) => {
    const valor = salvo?.toLowerCase() as PreferenciaTema | undefined
    if (valor && valor !== tema.preferencia.value) tema.escolher(valor)
  },
)
function escolherTema(valor: PreferenciaTema) {
  tema.escolher(valor)
  submenuTema.value = false
  void definirTema(http, valor.toUpperCase() as Tema)
    .then((p) => queryClient.setQueryData(chavesConfiguracoes.tema, p))
    .catch(() => {
      /* sem servidor: vale a escolha deste navegador */
    })
}

// Menu do usuário: fecha com Esc ou clique fora e devolve o foco ao botão.
const menuConta = ref(false)
watch(menuConta, (aberto) => {
  if (!aberto) submenuTema.value = false
})
const areaConta = ref<HTMLElement | null>(null)
const botaoConta = ref<HTMLButtonElement | null>(null)
function fecharConta(devolverFoco = false) {
  if (!menuConta.value) return
  menuConta.value = false
  if (devolverFoco) void nextTick(() => botaoConta.value?.focus())
}
function cliqueFora(evento: MouseEvent) {
  if (menuConta.value && areaConta.value && !areaConta.value.contains(evento.target as Node))
    fecharConta()
}
onMounted(() => document.addEventListener('click', cliqueFora))
onBeforeUnmount(() => document.removeEventListener('click', cliqueFora))
watch(
  () => route.fullPath,
  () => fecharConta(),
)

// O conteúdo rola dentro do layout, não na janela: outra página abre no topo (o "Salvar" no fim de
// um formulário não deixa a página seguinte rolada). Trocar só a query (abas, filtros) não rola.
const conteudo = ref<HTMLElement | null>(null)
watch(
  () => route.path,
  () => conteudo.value?.scrollTo?.({ top: 0 }),
)

// Busca do cabeçalho: abre a listagem de associados já filtrada (mesmo filtro da página).
const podeBuscar = computed(() => pode('associados:consultar'))
const termoBusca = ref('')
function buscar() {
  const busca = termoBusca.value.trim().slice(0, 100)
  void router.push({ name: 'associados', query: busca ? { busca } : {} })
}

const saindo = ref(false)
const erroSaida = ref<string | null>(null)

async function encerrar() {
  saindo.value = true
  erroSaida.value = null
  try {
    await sair(http)
    // Nenhum dado da sessão anterior permanece em cache para o próximo usuário.
    descartarSessao(queryClient)
    await router.replace({ name: 'entrar', query: { motivo: 'saiu' } })
  } catch (error) {
    erroSaida.value = describeApiError(error)
  } finally {
    saindo.value = false
  }
}
</script>

<template>
  <div v-if="usuario" class="estrutura" :class="{ recolhido }">
    <aside id="menu-lateral" class="lateral">
      <RouterLink :to="{ name: 'inicio' }" class="marca" aria-label="Em Conta — Painel">
        <MarcaEmConta />
      </RouterLink>
      <nav class="navegacao" aria-label="Principal">
        <template v-for="g in GRUPOS" :key="g.grupo">
          <p
            v-if="'titulo' in g && doGrupo(g.grupo).length"
            :id="`grupo-${g.grupo}`"
            class="titulo-grupo"
          >
            {{ g.titulo }}
          </p>
          <ul
            v-if="doGrupo(g.grupo).length"
            class="grupo"
            :aria-labelledby="'titulo' in g ? `grupo-${g.grupo}` : undefined"
          >
            <li v-for="i in doGrupo(g.grupo)" :key="i.chave">
              <RouterLink
                :to="i.para"
                class="item"
                :class="{ ativo: i.ativo(route.path), 'item--duplo': i.descricao }"
                :aria-current="i.ativo(route.path) ? 'page' : undefined"
                :aria-describedby="
                  i.chave === 'atendimento' && aguardando ? 'contagem-aguardando' : undefined
                "
                :title="recolhido ? i.rotulo : undefined"
              >
                <span v-if="i.icone === 'om'" class="icone-imagem">
                  <img class="om" :src="om26" alt="" width="26" height="26" />
                </span>
                <span v-else class="icone-nav" :style="mascara(i.icone)" aria-hidden="true" />
                <span class="textos-item">
                  <span class="rotulo">{{ i.rotulo }}</span>
                  <span v-if="i.descricao" class="descricao">{{ i.descricao }}</span>
                </span>
                <span
                  v-if="i.chave === 'atendimento' && aguardando"
                  class="contador"
                  aria-hidden="true"
                  >{{ aguardando }}</span
                >
                <img
                  v-if="SUBMENUS[i.chave] && i.ativo(route.path)"
                  class="chevron-grupo"
                  :src="setaAcima"
                  alt=""
                />
              </RouterLink>
              <ul
                v-if="SUBMENUS[i.chave] && i.ativo(route.path)"
                class="submenu"
                :aria-label="i.rotulo"
              >
                <li
                  v-for="s in SUBMENUS[i.chave]!.filter((x) => !x.permissao || pode(x.permissao))"
                  :key="s.rotulo"
                >
                  <RouterLink
                    :to="s.para"
                    class="subitem"
                    :class="{ ativo: s.ativo(route.path) }"
                    :aria-current="s.ativo(route.path) ? 'page' : undefined"
                  >
                    <span class="indicador" aria-hidden="true" />
                    {{ s.rotulo }}
                  </RouterLink>
                </li>
              </ul>
            </li>
          </ul>
        </template>
        <span v-if="aguardando" id="contagem-aguardando" class="visualmente-oculto"
          >Conversas na fila: {{ aguardando }}</span
        >
        <ul class="grupo grupo--rodape">
          <li v-for="i in rodape" :key="i.chave">
            <RouterLink
              :to="i.para"
              class="item"
              :class="{ ativo: i.ativo(route.path) }"
              :aria-current="i.ativo(route.path) ? 'page' : undefined"
              :title="recolhido ? i.rotulo : undefined"
            >
              <span v-if="i.icone === 'configuracoes'" class="icone-imagem">
                <img :src="configuracoesFundo24" alt="" width="24" height="24" />
                <img :src="configuracoes24" alt="" width="24" height="24" />
              </span>
              <span v-else class="icone-nav" :style="mascara(i.icone)" aria-hidden="true" />
              <span class="textos-item"
                ><span class="rotulo">{{ i.rotulo }}</span></span
              >
            </RouterLink>
          </li>
        </ul>
      </nav>
    </aside>

    <div class="principal">
      <img class="arabesco" :src="arabesco" alt="" width="900" height="320" />
      <header class="topo">
        <button
          type="button"
          class="recolher"
          aria-controls="menu-lateral"
          :aria-expanded="!recolhido"
          :aria-label="recolhido ? 'Expandir menu' : 'Recolher menu'"
          :title="recolhido ? 'Expandir menu' : 'Recolher menu'"
          @click="recolhido = !recolhido"
        >
          <img :src="painelLateral24" alt="" width="24" height="24" />
        </button>
        <form v-if="podeBuscar" class="busca-global" role="search" @submit.prevent="buscar">
          <label for="busca-global" class="visualmente-oculto">Busca rápida de associados</label>
          <img :src="busca24" alt="" width="24" height="24" />
          <input
            id="busca-global"
            v-model="termoBusca"
            type="search"
            maxlength="100"
            autocomplete="off"
            placeholder="Buscar associados por nome ou CPF/CNPJ…"
          />
        </form>
        <span class="espaco" />
        <!-- O sino do quadro já traz o ponto (o ícone não muda, ver Notas); a contagem vai no rótulo. -->
        <button
          type="button"
          class="notificacoes"
          :aria-label="naoLidas ? `Notificações: ${naoLidas} não lidas` : 'Notificações'"
          title="Notificações"
          aria-haspopup="dialog"
          :aria-expanded="notificacoesAbertas"
          @click="notificacoesAbertas = true"
        >
          <img :src="sino30" alt="" width="30" height="30" />
        </button>
        <div ref="areaConta" class="conta" @keydown.esc="fecharConta(true)">
          <button
            ref="botaoConta"
            type="button"
            class="botao-conta"
            aria-haspopup="true"
            :aria-expanded="menuConta"
            aria-controls="menu-conta"
            @click="menuConta = !menuConta"
          >
            <span class="avatar" aria-hidden="true">{{ iniciais(usuario.nome) }}</span>
            <span class="nome">{{ usuario.nome }}</span>
            <span class="visualmente-oculto">: menu da conta</span>
            <img :src="setaAbaixo24" alt="" width="24" height="24" :class="{ virada: menuConta }" />
          </button>
          <!-- Menu do usuário (UM-01, 243:54964, MCP figma): cabeçalho com avatar, e-mail e perfil;
               Tema abre o submenu Claro/Escuro/Sistema (UM-02..UM-04) à esquerda. -->
          <div v-if="menuConta" id="menu-conta" class="menu-conta">
            <div class="cabecalho-menu">
              <span class="avatar-menu" aria-hidden="true">{{ iniciais(usuario.nome) }}</span>
              <span class="dados-menu">
                <strong>{{ usuario.nome }}</strong>
                <span>{{ usuario.email }}</span>
                <span class="perfil-menu">{{ rotuloPerfis(usuario.perfis) }}</span>
              </span>
            </div>
            <ul>
              <li>
                <RouterLink :to="{ name: 'minha-conta' }" class="opcao">
                  <img :src="usuario18" alt="" width="18" height="18" />
                  Minha conta
                </RouterLink>
              </li>
              <li>
                <RouterLink :to="{ name: 'preferencias-notificacoes' }" class="opcao">
                  <img :src="sino18" alt="" width="18" height="18" />
                  Preferências de notificações
                </RouterLink>
              </li>
              <li class="com-submenu">
                <button
                  type="button"
                  class="opcao"
                  :class="{ aberta: submenuTema }"
                  aria-haspopup="true"
                  :aria-expanded="submenuTema"
                  aria-controls="submenu-tema"
                  @click="submenuTema = !submenuTema"
                >
                  <img :src="tema18" alt="" width="18" height="18" />
                  Tema
                  <span class="espaco" />
                  <span class="valor-opcao">{{ tema.rotulo.value }}</span>
                  <img :src="setaDireita14" alt="" width="14" height="14" />
                </button>
                <ul v-if="submenuTema" id="submenu-tema" class="submenu-tema" aria-label="Tema">
                  <li v-for="t in OPCOES_TEMA" :key="t.valor">
                    <button
                      type="button"
                      class="opcao"
                      :class="{ ativa: tema.preferencia.value === t.valor }"
                      :aria-pressed="tema.preferencia.value === t.valor"
                      @click="escolherTema(t.valor)"
                    >
                      <img :src="t.icone" alt="" width="18" height="18" />
                      {{ t.rotulo }}
                      <template v-if="tema.preferencia.value === t.valor">
                        <span class="espaco" />
                        <img :src="check17" alt="" width="17" height="17" />
                        <span class="ativo-tema">Ativo</span>
                      </template>
                    </button>
                  </li>
                </ul>
              </li>
              <li>
                <RouterLink :to="{ name: 'configuracoes' }" class="opcao">
                  <span class="icone-imagem pequeno">
                    <img :src="configuracoesFundo24" alt="" width="18" height="18" />
                    <img :src="configuracoes24" alt="" width="18" height="18" />
                  </span>
                  Configurações
                </RouterLink>
              </li>
              <li>
                <RouterLink :to="{ name: 'ajuda' }" class="opcao">
                  <img :src="ajuda18" alt="" width="18" height="18" />
                  Ajuda
                </RouterLink>
              </li>
              <li class="separador" role="separator" />
              <li>
                <button type="button" class="opcao sair" :disabled="saindo" @click="encerrar">
                  <img :src="sair18" alt="" width="18" height="18" />
                  {{ saindo ? 'Saindo…' : 'Sair' }}
                </button>
              </li>
            </ul>
          </div>
        </div>
      </header>
      <AlertaMensagem v-if="erroSaida" tipo="erro">{{ erroSaida }}</AlertaMensagem>
      <div ref="conteudo" class="conteudo">
        <RouterView />
      </div>
      <AvisosFlutuantes />
      <PainelNotificacoes v-model:aberto="notificacoesAbertas" />
    </div>
  </div>
</template>

<style scoped>
.estrutura {
  display: grid;
  grid-template-columns: var(--largura-lateral) minmax(0, 1fr);
  height: 100vh;
  height: 100dvh;
}

.estrutura.recolhido {
  grid-template-columns: var(--largura-lateral-recolhida) minmax(0, 1fr);
}

/* Sidebar (2:283): 40 px no topo, 28 px à esquerda, 14 px à direita, 26 px embaixo e 4 px entre os
   itens. */
.lateral {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-height: 0;
  overflow-y: auto;
  padding: 40px 14px 26px 28px;
  border-right: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
}

.recolhido .lateral {
  padding: 40px 12px 26px;
}

/* Logo/Lockup, com 26 px (mais os dois gaps de 4 px) até o primeiro item. */
.marca {
  display: flex;
  margin-bottom: 30px;
  text-decoration: none;
}

.recolhido .marca {
  justify-content: center;
}

.recolhido .marca :deep(.textos) {
  display: none;
}

.navegacao {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 4px;
}

.grupo {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 0;
  padding: 0;
  list-style: none;
}

/* Flex, divisória e 8 px antes de Configurações e Ajuda. */
.grupo--rodape {
  margin-top: auto;
  padding-top: 16px;
  border-top: 1px solid var(--cor-borda);
}

/* Section: 22 px acima, 8 px abaixo, 12 px à esquerda; 14 px Semi Bold com 0,84 px de espaço. */
.titulo-grupo {
  margin: 0;
  padding: 22px 0 8px 12px;
  color: var(--cor-texto-3);
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 0.84px;
  line-height: normal;
  text-transform: uppercase;
}

.recolhido .titulo-grupo {
  height: 0;
  margin: 10px 0;
  padding: 0;
  overflow: hidden;
  border-top: 1px solid var(--cor-borda);
}

/* Nav Item: 42 px (9 px acima e abaixo, 16/12 nas laterais), raio de 12 px, ícone de 24 px a 14 px
   do texto. A borda do item ativo fica dentro da medida. */
.item {
  position: relative;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  gap: 14px;
  min-height: 42px;
  padding: 8px 11px 8px 15px;
  border: 1px solid transparent;
  border-radius: 12px;
  color: var(--cor-texto);
  font-size: 18px;
  line-height: normal;
  text-decoration: none;
}

.item:hover {
  background: var(--cor-superficie-2);
}

.item.ativo {
  border-color: var(--cor-destaque-borda);
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 600;
}

.icone-nav {
  flex-shrink: 0;
  width: 24px;
  height: 24px;
  background: currentColor;
  mask: var(--icone) center / 24px 24px no-repeat;
}

.item.ativo .icone-nav {
  background: var(--cor-destaque);
}

/* O&M (26 px a 1 px à esquerda, cortado em 24) e Configurações (duas imagens sobrepostas). */
.icone-imagem {
  position: relative;
  flex-shrink: 0;
  width: 24px;
  height: 24px;
  overflow: hidden;
}

.icone-imagem img {
  position: absolute;
  top: 0;
  left: 0;
  display: block;
}

.icone-imagem img.om {
  left: -1px;
}

.textos-item {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.rotulo {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.descricao {
  color: var(--cor-texto-3);
  font-size: 14px;
  font-weight: 400;
}

/* Badge do Atendimento: 32 px, a 12 px da direita. */
.contador {
  position: absolute;
  top: calc(50% + 2px);
  right: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  min-width: 32px;
  height: 32px;
  padding: 0 4px;
  box-sizing: border-box;
  border-radius: 16px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 15px;
  font-weight: 500;
  transform: translateY(-50%);
}

.item.ativo .contador {
  background: var(--cor-superficie);
}

.chevron-grupo {
  display: block;
  margin-right: -2.8px;
}

/* Submenu de Associados: itens de 36 px com o traço de 2 × 20 px à esquerda (NavSubitem). */
.submenu {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 4px 0 0;
  padding: 2px 0 0 22px;
  list-style: none;
}

.subitem {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px 8px 22px;
  border-radius: 8px;
  color: var(--cor-texto-2);
  font-size: 15px;
  line-height: normal;
  text-decoration: none;
  white-space: nowrap;
}

.subitem:hover {
  background: var(--cor-superficie-2);
}

.subitem .indicador {
  flex-shrink: 0;
  width: 2px;
  height: 20px;
  border-radius: 1px;
  background: var(--cor-borda);
}

.subitem.ativo {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.subitem.ativo .indicador {
  background: var(--cor-destaque);
}

.recolhido .submenu,
.recolhido .chevron-grupo {
  display: none;
}

.recolhido .item {
  justify-content: center;
  padding: 8px 0;
}

/* Rótulo oculto só visualmente: o link mantém o nome acessível. */
.recolhido .textos-item {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
}

.recolhido .contador {
  top: -6px;
  right: -4px;
  min-width: 22px;
  height: 22px;
  font-size: 12px;
  transform: none;
}

.principal {
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}

/* Decor/Swirl (2:435): 900 × 320 no canto superior direito, atrás do cabeçalho e do título. */
.arabesco {
  position: absolute;
  top: 0;
  right: 0;
  z-index: -1;
  display: block;
  pointer-events: none;
}

/* Topbar (2:440): 12 px acima e abaixo, 26/32 nas laterais, 22 px entre os blocos. */
.topo {
  box-sizing: border-box;
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 22px;
  height: var(--altura-topo);
  padding: 12px 32px 12px 26px;
  border-bottom: 1px solid var(--cor-borda);
}

button.recolher {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  padding: 0;
  border: 1px solid var(--cor-borda);
  border-radius: 22px;
  background: var(--cor-superficie);
  cursor: pointer;
}

button.recolher:hover {
  background: var(--cor-superficie-2);
}

button.recolher img {
  display: block;
}

.recolhido button.recolher img {
  transform: scaleX(-1);
}

/* Search Field: 405 px, 22 px nas laterais, lupa de 24 px a 14 px do texto de 15 px. */
.busca-global {
  position: relative;
  display: flex;
  flex: 0 1 405px;
  align-items: center;
  min-width: 0;
}

.busca-global img {
  position: absolute;
  left: 23px;
  display: block;
  pointer-events: none;
}

.busca-global input {
  box-sizing: border-box;
  width: 100%;
  height: 48px;
  padding: 0 22px 0 61px;
  border: 1px solid var(--cor-borda);
  border-radius: 22px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
}

.busca-global input::placeholder {
  color: var(--cor-texto-3);
}

.espaco {
  flex: 1 0 0;
}

button.notificacoes {
  display: block;
  flex-shrink: 0;
  padding: 0;
  border: none;
  background: none;
  line-height: 0;
  cursor: pointer;
}

.conta {
  position: relative;
}

button.botao-conta {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--cor-texto);
  font: inherit;
  font-size: 18px;
  font-weight: 600;
  line-height: normal;
  cursor: pointer;
}

button.botao-conta img {
  display: block;
}

button.botao-conta img.virada {
  transform: scaleY(-1);
}

.avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 22px;
  background: var(--cor-avatar);
  color: var(--cor-texto-sobre-destaque);
  font-size: 17px;
  font-weight: 500;
}

/* Menu do usuário (243:54964): 282 px, 6 px de respiro, raio 14, itens de 36 px com texto de 14 px. */
.menu-conta {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 10;
  width: 282px;
  box-sizing: border-box;
  padding: 6px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 12px 32px rgb(0 0 0 / 18%);
}

.menu-conta ul {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.cabecalho-menu {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 2px;
  padding: 10px 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
}

.avatar-menu {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 50px;
  height: 50px;
  border-radius: 25px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 17px;
  font-weight: 500;
}

.dados-menu {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.dados-menu strong {
  font-size: 14px;
  font-weight: 600;
}

.dados-menu span {
  overflow: hidden;
  color: var(--cor-texto-2);
  font-size: 12px;
  text-overflow: ellipsis;
}

.dados-menu .perfil-menu {
  color: var(--cor-destaque-forte);
  font-size: 11px;
  font-weight: 500;
}

.opcao {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  box-sizing: border-box;
  padding: 9px 12px;
  border: none;
  border-radius: 8px;
  background: none;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  text-align: left;
  text-decoration: none;
}

.opcao:hover,
.opcao.aberta {
  background: var(--cor-superficie-2);
}

.opcao.sair {
  color: var(--cor-erro-icone);
}

.valor-opcao {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}

.icone-imagem.pequeno {
  position: relative;
  width: 18px;
  height: 18px;
}

.icone-imagem.pequeno img {
  position: absolute;
  inset: 0;
}

.separador {
  width: 256px;
  height: 1px;
  margin: 0 auto;
  background: var(--cor-borda);
}

.com-submenu {
  position: relative;
}

/* Submenu — Tema (243:55115): 254 px à esquerda do menu, item ativo em verde com "Ativo". */
.submenu-tema {
  position: absolute;
  top: 0;
  right: calc(100% + 12px);
  width: 254px;
  box-sizing: border-box;
  padding: 6px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  box-shadow: 0 12px 32px rgb(0 0 0 / 18%);
}

.submenu-tema .opcao.ativa {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 600;
}

.ativo-tema {
  color: var(--cor-destaque-forte);
  font-size: 11px;
  font-weight: 500;
}

.conteudo {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

/* Telas menores: o menu ocupa só os ícones (preferência do usuário vale acima de 64rem). */
@media (max-width: 64rem) {
  .estrutura,
  .estrutura.recolhido {
    grid-template-columns: var(--largura-lateral-recolhida) minmax(0, 1fr);
  }

  .lateral {
    padding: 24px 12px 16px;
  }

  .marca {
    justify-content: center;
  }

  .marca :deep(.textos) {
    display: none;
  }

  .titulo-grupo {
    height: 0;
    margin: 10px 0;
    padding: 0;
    overflow: hidden;
    border-top: 1px solid var(--cor-borda);
  }

  .item {
    justify-content: center;
    padding: 8px 0;
  }

  .textos-item {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip: rect(0 0 0 0);
  }

  .contador {
    top: -6px;
    right: -4px;
    min-width: 22px;
    height: 22px;
    font-size: 12px;
    transform: none;
  }

  .submenu,
  .chevron-grupo,
  button.recolher {
    display: none;
  }

  .topo {
    gap: 12px;
    padding: 0 16px;
  }

  button.botao-conta .nome {
    display: none;
  }
}

/* Celular: a navegação vira uma faixa no topo, para o conteúdo usar a largura toda. */
@media (max-width: 40rem) {
  .estrutura,
  .estrutura.recolhido {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto minmax(0, 1fr);
  }

  .lateral {
    flex-direction: row;
    align-items: center;
    padding: 4px 8px;
    overflow: auto hidden;
    border-right: none;
    border-bottom: 1px solid var(--cor-borda);
  }

  .marca {
    margin: 0 8px 0 0;
  }

  .navegacao,
  .grupo {
    flex-direction: row;
    align-items: center;
  }

  .navegacao {
    flex: 1;
    gap: 2px;
  }

  .titulo-grupo {
    display: none;
  }

  .grupo--rodape {
    margin: 0 0 0 auto;
    padding: 0;
    border: none;
  }

  .item {
    width: 48px;
    height: 48px;
  }

  .topo {
    height: 56px;
  }

  .busca-global input {
    height: 40px;
    padding-left: 48px;
    font-size: 14px;
  }

  .busca-global img {
    left: 14px;
  }

  .notificacoes,
  .arabesco {
    display: none;
  }
}
</style>
