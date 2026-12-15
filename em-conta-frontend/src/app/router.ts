import { createRouter, createWebHistory, type RouteRecordRaw, type RouterHistory } from 'vue-router'

import AssociadoPage from '@/features/associados/AssociadoPage.vue'
import AssociadosPage from '@/features/associados/AssociadosPage.vue'
import ContratoPage from '@/features/associados/contratos/ContratoPage.vue'
import ContratosPage from '@/features/associados/contratos/ContratosPage.vue'
import NovoContratoPage from '@/features/associados/contratos/NovoContratoPage.vue'
import HistoricoAlteracoesPage from '@/features/associados/historico/HistoricoAlteracoesPage.vue'
import PendenciasPage from '@/features/associados/pendencias/PendenciasPage.vue'
import EditarAssociadoPage from '@/features/associados/EditarAssociadoPage.vue'
import NovoAssociadoPage from '@/features/associados/NovoAssociadoPage.vue'
import UcFormPage from '@/features/associados/UcFormPage.vue'
import VisaoGeralAssociadosPage from '@/features/associados/VisaoGeralAssociadosPage.vue'
import AtendimentoDetalhePage from '@/features/atendimento/AtendimentoDetalhePage.vue'
import AtendimentoPage from '@/features/atendimento/AtendimentoPage.vue'
import DashboardAtendimentoPage from '@/features/atendimento/dashboard/DashboardAtendimentoPage.vue'
import HistoricoGeralPage from '@/features/atendimento/HistoricoGeralPage.vue'
import MensagemEmMassaPage from '@/features/atendimento/massa/MensagemEmMassaPage.vue'
import RespostasRapidasPage from '@/features/atendimento/RespostasRapidasPage.vue'
import SetoresEtiquetasPage from '@/features/atendimento/SetoresEtiquetasPage.vue'
import TriagemPage from '@/features/atendimento/TriagemPage.vue'
import AjudaArtigoPage from '@/features/ajuda/AjudaArtigoPage.vue'
import AjudaPage from '@/features/ajuda/AjudaPage.vue'
import AtalhosPage from '@/features/configuracoes/AtalhosPage.vue'
import AuditoriaPage from '@/features/configuracoes/AuditoriaPage.vue'
import FeriadosPage from '@/features/configuracoes/FeriadosPage.vue'
import RevisaoFinanceiraPage from '@/features/configuracoes/RevisaoFinanceiraPage.vue'
import TermosAppPage from '@/features/configuracoes/TermosAppPage.vue'
import ConfiguracoesLayout from '@/features/configuracoes/ConfiguracoesLayout.vue'
import EmpresaPage from '@/features/configuracoes/EmpresaPage.vue'
import MinhaContaPage from '@/features/configuracoes/MinhaContaPage.vue'
import ParametrosPage from '@/features/configuracoes/ParametrosPage.vue'
import PerfisPermissoesPage from '@/features/configuracoes/PerfisPermissoesPage.vue'
import PreferenciasNotificacoesPage from '@/features/configuracoes/PreferenciasNotificacoesPage.vue'
import SimuladorConfiguracaoPage from '@/features/configuracoes/SimuladorConfiguracaoPage.vue'
import AcessoNegadoPage from '@/features/auth/AcessoNegadoPage.vue'
import FazendaFormPage from '@/features/usinas/FazendaFormPage.vue'
import FazendasPage from '@/features/usinas/FazendasPage.vue'
import InstituicoesPage from '@/features/usinas/InstituicoesPage.vue'
import UsinaPage from '@/features/usinas/UsinaPage.vue'
import UsinasPage from '@/features/usinas/UsinasPage.vue'
import AlterarSenhaPage from '@/features/auth/AlterarSenhaPage.vue'
import DefinicaoSenhaPage from '@/features/auth/DefinicaoSenhaPage.vue'
import LoginPage from '@/features/auth/LoginPage.vue'
import RecuperarSenhaPage from '@/features/auth/RecuperarSenhaPage.vue'
import ConferenciaImportacaoPage from '@/features/financeiro/faturas/ConferenciaImportacaoPage.vue'
import FaturaPage from '@/features/financeiro/faturas/FaturaPage.vue'
import LoteFaturasPage from '@/features/financeiro/faturas/LoteFaturasPage.vue'
import CobrancaPage from '@/features/financeiro/cobrancas/CobrancaPage.vue'
import CobrancasPage from '@/features/financeiro/cobrancas/CobrancasPage.vue'
import GerarCobrancaPage from '@/features/financeiro/cobrancas/GerarCobrancaPage.vue'
import GerarLotePage from '@/features/financeiro/cobrancas/GerarLotePage.vue'
import LinkPage from '@/features/financeiro/cobrancas/LinkPage.vue'
import LinksPage from '@/features/financeiro/cobrancas/LinksPage.vue'
import CobrancasGdashPage from '@/features/financeiro/cobrancas/CobrancasGdashPage.vue'
import RenegociacaoPage from '@/features/financeiro/cobrancas/RenegociacaoPage.vue'
import FaturasPage from '@/features/financeiro/faturas/FaturasPage.vue'
import IndicadoresInadimplenciaPage from '@/features/financeiro/inadimplencia/IndicadoresInadimplenciaPage.vue'
import InadimplenciaPage from '@/features/financeiro/inadimplencia/InadimplenciaPage.vue'
import DocumentosPage from '@/features/documentos/DocumentosPage.vue'
import EditorModeloPage from '@/features/documentos/EditorModeloPage.vue'
import PreviaModeloPage from '@/features/documentos/PreviaModeloPage.vue'
import ComissoesPage from '@/features/funil/ComissoesPage.vue'
import MetasPage from '@/features/funil/MetasPage.vue'
import OportunidadesPage from '@/features/funil/OportunidadesPage.vue'
import VisaoGeralFunilPage from '@/features/funil/VisaoGeralFunilPage.vue'
import EmBrevePage from '@/features/inicio/EmBrevePage.vue'
import InicioPage from '@/features/inicio/InicioPage.vue'
import SystemStatusPage from '@/features/system-status/SystemStatusPage.vue'
import UsuarioPage from '@/features/usuarios/UsuarioPage.vue'
import UsuariosPage from '@/features/usuarios/UsuariosPage.vue'

import AreaAutenticadaLayout from './AreaAutenticadaLayout.vue'

/** Rotas sem `meta.acesso` exigem sessão (ver guards.ts). */
export const routes: RouteRecordRaw[] = [
  {
    path: '/',
    component: AreaAutenticadaLayout,
    children: [
      { path: '', name: 'inicio', component: InicioPage },
      {
        // Configurações agrupa a conta, a senha e os usuários. Os filhos com caminho absoluto
        // mantêm as URLs que já existiam (/conta/senha, /admin/usuarios).
        path: 'configuracoes',
        component: ConfiguracoesLayout,
        children: [
          { path: '', name: 'configuracoes', redirect: { name: 'minha-conta' } },
          { path: 'conta', name: 'minha-conta', component: MinhaContaPage },
          { path: '/conta/senha', name: 'alterar-senha', component: AlterarSenhaPage },
          {
            path: '/admin/usuarios',
            name: 'usuarios',
            component: UsuariosPage,
            meta: { permissao: 'usuarios:consultar' },
          },
          {
            path: '/admin/usuarios/:id(\\d+)',
            name: 'usuario',
            component: UsuarioPage,
            props: true,
            meta: { permissao: 'usuarios:consultar' },
          },
          // CF-XX: perfis reais (GET /v1/perfis, exige usuarios:consultar) e os propostos.
          {
            path: 'perfis',
            name: 'perfis-permissoes',
            component: PerfisPermissoesPage,
            meta: { permissao: 'usuarios:consultar' },
          },
          {
            path: 'empresa',
            name: 'empresa',
            component: EmpresaPage,
            meta: { permissao: 'configuracoes:consultar' },
          },
          {
            path: 'preferencias',
            name: 'preferencias-notificacoes',
            component: PreferenciasNotificacoesPage,
          },
          {
            path: 'parametros',
            name: 'parametros',
            component: ParametrosPage,
            meta: { permissao: 'configuracoes:consultar' },
          },
          {
            path: 'simulador',
            name: 'configuracao-simulador',
            component: SimuladorConfiguracaoPage,
            meta: { permissao: 'simulador:configurar' },
          },
          {
            path: 'feriados',
            name: 'feriados',
            component: FeriadosPage,
            meta: { permissao: 'configuracoes:consultar' },
          },
          {
            path: 'termos-app',
            name: 'termos-app',
            component: TermosAppPage,
            meta: { permissao: 'portal:publicar-termos' },
          },
          {
            path: 'auditoria',
            name: 'auditoria',
            component: AuditoriaPage,
            meta: { permissao: 'auditoria:consultar' },
          },
          {
            path: 'revisao-financeira',
            name: 'revisao-financeira',
            component: RevisaoFinanceiraPage,
            meta: { permissao: 'auditoria:consultar-financeiro' },
          },
          { path: 'atalhos', name: 'atalhos', component: AtalhosPage },
        ],
      },
      // Central de ajuda (HP-01..HP-06): conteúdo demonstrativo.
      { path: 'ajuda', name: 'ajuda', component: AjudaPage },
      { path: 'ajuda/artigos/:id', name: 'ajuda-artigo', component: AjudaArtigoPage, props: true },
      {
        path: 'associados',
        name: 'associados',
        component: AssociadosPage,
        meta: { permissao: 'associados:consultar' },
      },
      {
        path: 'associados/visao-geral',
        name: 'associados-visao-geral',
        component: VisaoGeralAssociadosPage,
        meta: { permissao: 'associados:consultar' },
      },
      {
        path: 'associados/contratos',
        name: 'contratos',
        component: ContratosPage,
        meta: { permissao: 'contratos:consultar' },
      },
      {
        path: 'associados/contratos/novo',
        name: 'contrato-novo',
        component: NovoContratoPage,
        meta: { permissao: 'contratos:enviar' },
      },
      {
        path: 'associados/contratos/:id(\\d+)',
        name: 'contrato',
        component: ContratoPage,
        props: true,
        meta: { permissao: 'contratos:consultar' },
      },
      {
        path: 'associados/pendencias',
        name: 'pendencias',
        component: PendenciasPage,
        meta: { permissao: 'associados:consultar' },
      },
      {
        path: 'associados/historico',
        name: 'historico-alteracoes',
        component: HistoricoAlteracoesPage,
        meta: { permissao: 'associados:consultar-historico' },
      },
      {
        path: 'associados/novo',
        name: 'associado-novo',
        component: NovoAssociadoPage,
        meta: { permissao: 'associados:cadastrar' },
      },
      {
        path: 'associados/:id(\\d+)',
        name: 'associado',
        component: AssociadoPage,
        props: true,
        meta: { permissao: 'associados:consultar' },
      },
      {
        path: 'associados/:id(\\d+)/editar',
        name: 'associado-editar',
        component: EditarAssociadoPage,
        props: true,
        meta: { permissao: 'associados:editar' },
      },
      {
        path: 'associados/:id(\\d+)/ucs/nova',
        name: 'uc-nova',
        component: UcFormPage,
        props: true,
        meta: { permissao: 'ucs:cadastrar' },
      },
      {
        path: 'associados/:id(\\d+)/ucs/:ucId(\\d+)/editar',
        name: 'uc-editar',
        component: UcFormPage,
        props: true,
        meta: { permissao: 'ucs:editar' },
      },
      {
        path: 'usinas',
        name: 'usinas',
        component: UsinasPage,
        meta: { permissao: 'usinas:consultar' },
      },
      {
        // "Nova usina" é uma janela sobre a listagem (OV-U06).
        path: 'usinas/nova',
        name: 'usina-nova',
        redirect: { name: 'usinas', query: { nova: '1' } },
      },
      {
        path: 'usinas/:id(\\d+)',
        name: 'usina',
        component: UsinaPage,
        props: true,
        meta: { permissao: 'usinas:consultar' },
      },
      {
        // A edição acontece na aba Informações do detalhe (UI-02).
        path: 'usinas/:id(\\d+)/editar',
        name: 'usina-editar',
        redirect: (to) => ({
          name: 'usina',
          params: { id: to.params.id },
          query: { aba: 'informacoes', editar: '1' },
        }),
      },
      {
        path: 'fazendas',
        name: 'fazendas',
        component: FazendasPage,
        meta: { permissao: 'usinas:consultar' },
      },
      {
        path: 'fazendas/nova',
        name: 'fazenda-nova',
        component: FazendaFormPage,
        meta: { permissao: 'usinas:cadastrar' },
      },
      {
        path: 'fazendas/:id(\\d+)/editar',
        name: 'fazenda-editar',
        component: FazendaFormPage,
        props: true,
        meta: { permissao: 'usinas:editar' },
      },
      {
        path: 'instituicoes',
        name: 'instituicoes',
        component: InstituicoesPage,
        meta: { permissao: 'instituicoes:consultar' },
      },
      {
        path: 'atendimento',
        name: 'atendimento',
        component: AtendimentoPage,
        meta: { permissao: 'atendimento:consultar' },
      },
      {
        path: 'atendimento/historico',
        name: 'atendimento-historico',
        component: HistoricoGeralPage,
        meta: { permissao: 'atendimento:consultar' },
      },
      {
        path: 'atendimento/historico/:id(\\d+)',
        name: 'atendimento-detalhe',
        component: AtendimentoDetalhePage,
        props: true,
        meta: { permissao: 'atendimento:consultar' },
      },
      // Dashboard: indicadores da API (o bloco Comercial segue ilustrativo). Mensagem em massa:
      // demonstração, sem endpoint (lacunas-backend.md).
      {
        path: 'atendimento/dashboard',
        name: 'atendimento-dashboard',
        component: DashboardAtendimentoPage,
        meta: { permissao: 'atendimento:consultar-indicadores' },
      },
      {
        path: 'atendimento/mensagens-em-massa',
        name: 'atendimento-massa',
        component: MensagemEmMassaPage,
        meta: { permissao: 'atendimento:consultar' },
      },
      {
        path: 'atendimento/respostas-rapidas',
        name: 'atendimento-respostas-rapidas',
        component: RespostasRapidasPage,
        meta: { permissao: 'respostas-rapidas:consultar' },
      },
      {
        path: 'atendimento/setores-etiquetas',
        name: 'atendimento-setores-etiquetas',
        component: SetoresEtiquetasPage,
        meta: { permissao: 'atendimento:consultar' },
      },
      {
        path: 'atendimento/triagem',
        name: 'atendimento-triagem',
        component: TriagemPage,
        meta: { permissao: 'atendimento:consultar' },
      },
      { path: 'acesso-negado', name: 'acesso-negado', component: AcessoNegadoPage },
      // Financeiro — Faturas: API (faturas-api.ts), com as permissões de faturas da concessionária.
      { path: 'financeiro', redirect: { name: 'faturas' } },
      {
        path: 'financeiro/faturas',
        name: 'faturas',
        component: FaturasPage,
        meta: { permissao: 'faturas-concessionaria:consultar' },
      },
      {
        path: 'financeiro/faturas/:id(\\d+)',
        name: 'fatura',
        component: FaturaPage,
        meta: { permissao: 'faturas-concessionaria:consultar' },
      },
      {
        path: 'financeiro/faturas/importacoes/:associadoId(\\d+)/:ucId(\\d+)/:importacaoId(\\d+)',
        name: 'fatura-importacao',
        component: ConferenciaImportacaoPage,
        meta: { permissao: 'faturas-concessionaria:consultar' },
      },
      {
        path: 'financeiro/faturas/lotes/:id(\\d+)',
        name: 'fatura-lote',
        component: LoteFaturasPage,
        meta: { permissao: 'faturas-concessionaria:consultar' },
      },
      // Cobranças, links e renegociação (M12): dados da API.
      {
        path: 'financeiro/cobrancas',
        name: 'cobrancas',
        component: CobrancasPage,
        meta: { permissao: 'cobrancas:consultar' },
      },
      {
        path: 'financeiro/cobrancas/nova',
        name: 'cobranca-nova',
        component: GerarCobrancaPage,
        meta: { permissao: 'cobrancas:emitir' },
      },
      {
        path: 'financeiro/cobrancas/lote',
        name: 'cobrancas-lote',
        component: GerarLotePage,
        meta: { permissao: 'cobrancas:emitir' },
      },
      {
        path: 'financeiro/cobrancas/:id(\\d+)',
        name: 'cobranca',
        component: CobrancaPage,
        meta: { permissao: 'cobrancas:consultar' },
      },
      {
        path: 'financeiro/links',
        name: 'links',
        component: LinksPage,
        meta: { permissao: 'cobrancas:consultar' },
      },
      // Histórico de cobranças importado do GDASH: somente leitura, com baixa manual (10/12/2026).
      {
        path: 'financeiro/historico-gdash',
        name: 'cobrancas-gdash',
        component: CobrancasGdashPage,
        meta: { permissao: 'cobrancas:consultar' },
      },
      // Acompanhamento de inadimplência pela régua (11/12/2026).
      {
        path: 'financeiro/inadimplencia',
        name: 'inadimplencia',
        component: InadimplenciaPage,
        meta: { permissao: 'inadimplencia:consultar' },
      },
      {
        path: 'financeiro/inadimplencia/indicadores',
        name: 'inadimplencia-indicadores',
        component: IndicadoresInadimplenciaPage,
        meta: { permissao: 'inadimplencia:consultar' },
      },
      {
        path: 'financeiro/links/renegociar',
        name: 'renegociacao',
        component: RenegociacaoPage,
        meta: { permissao: 'cobrancas:emitir' },
      },
      {
        path: 'financeiro/links/:id(\\d+)',
        name: 'link',
        component: LinkPage,
        meta: { permissao: 'cobrancas:consultar' },
      },
      // Funil de vendas (M10) e Documentos: dados da API.
      {
        path: 'funil',
        name: 'funil',
        component: VisaoGeralFunilPage,
        meta: { permissao: 'funil:consultar' },
      },
      {
        path: 'funil/oportunidades',
        name: 'oportunidades',
        component: OportunidadesPage,
        meta: { permissao: 'funil:consultar' },
      },
      // Metas e comissões (M13): dados da API.
      {
        path: 'funil/metas',
        name: 'metas',
        component: MetasPage,
        meta: { permissao: 'metas:consultar' },
      },
      {
        path: 'funil/comissoes',
        name: 'comissoes',
        component: ComissoesPage,
        meta: { permissao: 'comissoes:consultar' },
      },
      {
        path: 'documentos',
        name: 'documentos',
        component: DocumentosPage,
        meta: { permissao: 'documentos:consultar' },
      },
      // Itens da lateral cujos módulos ainda não têm telas (ver EmBrevePage.vue).
      { path: 'em-breve/:modulo', name: 'em-breve', component: EmBrevePage },
    ],
  },
  // Editor e prévia de modelos em tela cheia, sem a lateral (DE, PV).
  {
    path: '/documentos/modelos/:id(\\d+)/editar',
    name: 'editor-modelo',
    component: EditorModeloPage,
    meta: { permissao: 'documentos:consultar' },
  },
  {
    path: '/documentos/modelos/:id(\\d+)/previa',
    name: 'previa-modelo',
    component: PreviaModeloPage,
    meta: { permissao: 'documentos:consultar' },
  },
  { path: '/entrar', name: 'entrar', component: LoginPage, meta: { acesso: 'visitante' } },
  {
    path: '/recuperar-senha',
    name: 'recuperar-senha',
    component: RecuperarSenhaPage,
    meta: { acesso: 'visitante' },
  },
  {
    path: '/redefinir-senha',
    name: 'redefinir-senha',
    component: DefinicaoSenhaPage,
    props: { finalidade: 'REDEFINICAO_SENHA' },
    meta: { acesso: 'publico' },
  },
  {
    path: '/convite',
    name: 'convite',
    component: DefinicaoSenhaPage,
    props: { finalidade: 'CONVITE' },
    meta: { acesso: 'publico' },
  },
  {
    path: '/sistema/status',
    name: 'system-status',
    component: SystemStatusPage,
    meta: { acesso: 'publico' },
  },
  { path: '/:pathMatch(.*)*', name: 'nao-encontrada', redirect: '/' },
]

export function createAppRouter(
  history: RouterHistory = createWebHistory(import.meta.env.BASE_URL),
) {
  return createRouter({ history, routes })
}
