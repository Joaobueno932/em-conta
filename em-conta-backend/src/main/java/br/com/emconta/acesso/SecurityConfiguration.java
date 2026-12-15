package br.com.emconta.acesso;

import br.com.emconta.acesso.sessao.SessaoUsuarioFilter;
import br.com.emconta.acesso.sessao.SessoesUsuario;
import br.com.emconta.acesso.usuarios.Permissao;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Segurança da API: tudo é negado, exceto o que está explicitamente liberado abaixo.
 *
 * <p>Autenticação por sessão no servidor (Spring Session JDBC, cookie HttpOnly). O login é feito pelo
 * {@code AutenticacaoController}; não há formulário, HTTP Basic nem usuário padrão. A cada requisição
 * o {@link SessaoUsuarioFilter} recarrega situação e permissões do banco. CSRF fica ativo em métodos
 * mutáveis, com token em cookie legível pelo SPA ({@code XSRF-TOKEN}) e enviado no cabeçalho
 * {@code X-XSRF-TOKEN}.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class SecurityConfiguration {

    private static final String[] OPENAPI_PATHS = {
        "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
    };

    private static final String WEBHOOK_WHATSAPP = "/api/v1/integracoes/whatsapp/webhook";
    private static final String WEBHOOK_DEVEX = "/api/v1/integracoes/devex/webhook";

    private static final String[] AUTH_PUBLICOS = {
        "/api/v1/auth/login",
        "/api/v1/auth/logout",
        "/api/v1/auth/senha/recuperacao",
        "/api/v1/auth/senha/redefinicao",
        "/api/v1/auth/tokens/validacao",
        "/api/v1/auth/convites/aceitacao"
    };

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JsonMapper jsonMapper,
            SessoesUsuario sessoes,
            CookieCsrfTokenRepository csrfTokenRepository,
            @Value("${emconta.security.openapi-public:false}") boolean openApiPublic,
            RegrasAutorizacao registro) {
        http.authorizeHttpRequests(auth -> {
            // Cada regra é aplicada ao filtro e gravada em RegrasAutorizacao (a documentação lê de lá).
            registro.limpar();
            RegrasAutorizacao.Gravador regras = registro.gravador(auth);
            auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
            regras.requestMatchers(HttpMethod.GET, "/api/v1/system/status").permitAll();
            regras.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                    .permitAll();
            if (openApiPublic) {
                regras.requestMatchers(HttpMethod.GET, OPENAPI_PATHS).permitAll();
            }

            // Sessão e credenciais (CSRF continua exigido nos POSTs).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll();
            regras.requestMatchers(HttpMethod.POST, AUTH_PUBLICOS).permitAll();
            regras.requestMatchers(HttpMethod.GET, "/api/v1/auth/sessao").authenticated();
            regras.requestMatchers(HttpMethod.POST, "/api/v1/auth/senha/alteracao")
                    .authenticated();

            // Minha conta: só a própria, para qualquer sessão válida. Antes das regras de "/usuarios/*".
            regras.requestMatchers(
                            "/api/v1/usuarios/eu", "/api/v1/usuarios/eu/foto", "/api/v1/usuarios/eu/preferencias")
                    .authenticated();
            // Notificações: cada usuário só vê e marca as próprias.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/notificacoes", "/api/v1/notificacoes/preferencias")
                    .authenticated();
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/notificacoes/preferencias/*")
                    .authenticated();
            regras.requestMatchers(HttpMethod.POST, "/api/v1/notificacoes/leitura", "/api/v1/notificacoes/*/leitura")
                    .authenticated();

            // Modelos de documento: consulta (inclui a prévia, que não grava), edição e disponibilização.
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/documentos/campos",
                            "/api/v1/documentos/modelos",
                            "/api/v1/documentos/modelos/*",
                            "/api/v1/documentos/modelos/*/versoes/*/previa")
                    .hasAuthority(Permissao.DOCUMENTOS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/documentos/previa")
                    .hasAuthority(Permissao.DOCUMENTOS_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST, "/api/v1/documentos/modelos", "/api/v1/documentos/modelos/*/rascunho")
                    .hasAuthority(Permissao.DOCUMENTOS_EDITAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.PUT, "/api/v1/documentos/modelos/*", "/api/v1/documentos/modelos/*/rascunho")
                    .hasAuthority(Permissao.DOCUMENTOS_EDITAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/documentos/modelos/*/disponibilizacao")
                    .hasAuthority(Permissao.DOCUMENTOS_DISPONIBILIZAR.autoridade());

            // Configurações: empresa e parâmetros; auditoria somente leitura.
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/empresa",
                            "/api/v1/parametros",
                            "/api/v1/parametros/*/historico",
                            "/api/v1/feriados")
                    .hasAuthority(Permissao.CONFIGURACOES_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/empresa", "/api/v1/parametros/*", "/api/v1/feriados/*")
                    .hasAuthority(Permissao.CONFIGURACOES_EDITAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/feriados", "/api/v1/feriados/*/exclusao")
                    .hasAuthority(Permissao.CONFIGURACOES_EDITAR.autoridade());
            // Configuração do simulador: a vigente serve ao simulador; versões e edição, a quem configura.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/configuracoes/simulador")
                    .hasAnyAuthority(
                            Permissao.SIMULADOR_USAR.autoridade(), Permissao.SIMULADOR_CONFIGURAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/configuracoes/simulador/versoes",
                            "/api/v1/configuracoes/simulador/versoes/*")
                    .hasAuthority(Permissao.SIMULADOR_CONFIGURAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/configuracoes/simulador")
                    .hasAuthority(Permissao.SIMULADOR_CONFIGURAR.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/auditoria")
                    .hasAuthority(Permissao.AUDITORIA_CONSULTAR.autoridade());
            // Relatório de revisão do administrador (cancelamentos, vencimentos e baixas manuais do GDASH).
            regras.requestMatchers(
                            HttpMethod.GET, "/api/v1/auditoria/financeiro", "/api/v1/auditoria/financeiro/exportacao")
                    .hasAuthority(Permissao.AUDITORIA_CONSULTAR_FINANCEIRO.autoridade());

            // Administração de usuários: uma permissão por ação.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/usuarios", "/api/v1/usuarios/*", "/api/v1/perfis")
                    .hasAuthority(Permissao.USUARIOS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/usuarios", "/api/v1/usuarios/*/convite")
                    .hasAuthority(Permissao.USUARIOS_CONVIDAR.autoridade());
            regras.requestMatchers(HttpMethod.PATCH, "/api/v1/usuarios/*")
                    .hasAuthority(Permissao.USUARIOS_EDITAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/usuarios/*/perfis")
                    .hasAuthority(Permissao.USUARIOS_ATRIBUIR_PERFIS.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/usuarios/*/desativacao", "/api/v1/usuarios/*/reativacao")
                    .hasAuthority(Permissao.USUARIOS_ALTERAR_SITUACAO.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/equipe")
                    .hasAuthority(Permissao.EQUIPE_CONSULTAR.autoridade());

            // Catálogos do cadastro de associados, antes das regras genéricas de "/associados/*".
            regras.requestMatchers(
                            HttpMethod.GET, "/api/v1/associados/tags", "/api/v1/associados/campos-personalizados")
                    .hasAuthority(Permissao.ASSOCIADOS_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/associados/campos-personalizados",
                            "/api/v1/associados/campos-personalizados/*/ativacao",
                            "/api/v1/associados/campos-personalizados/*/desativacao",
                            "/api/v1/associados/campos-personalizados/*/exclusao")
                    .hasAuthority(Permissao.ASSOCIADOS_CONFIGURAR_CAMPOS.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/associados/campos-personalizados/*")
                    .hasAuthority(Permissao.ASSOCIADOS_CONFIGURAR_CAMPOS.autoridade());
            // A tag nasce no formulário de cadastro ou de edição.
            regras.requestMatchers(HttpMethod.POST, "/api/v1/associados/tags")
                    .hasAnyAuthority(
                            Permissao.ASSOCIADOS_CADASTRAR.autoridade(), Permissao.ASSOCIADOS_EDITAR.autoridade());

            // Associados, contatos e UCs. "*" casa um único segmento do caminho.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/associados", "/api/v1/associados/*")
                    .hasAuthority(Permissao.ASSOCIADOS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/associados")
                    .hasAuthority(Permissao.ASSOCIADOS_CADASTRAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.PUT,
                            "/api/v1/associados/*",
                            "/api/v1/associados/*/contatos/*",
                            "/api/v1/associados/*/modelo-comercial",
                            "/api/v1/associados/*/situacao",
                            "/api/v1/associados/*/dados-comerciais")
                    .hasAuthority(Permissao.ASSOCIADOS_EDITAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST, "/api/v1/associados/*/contatos", "/api/v1/associados/*/contatos/*/remocao")
                    .hasAuthority(Permissao.ASSOCIADOS_EDITAR.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/associados/*/historico")
                    .hasAuthority(Permissao.ASSOCIADOS_CONSULTAR_HISTORICO.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/associados/*/ucs", "/api/v1/associados/*/ucs/*")
                    .hasAuthority(Permissao.UCS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/associados/*/ucs")
                    .hasAuthority(Permissao.UCS_CADASTRAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/associados/*/ucs/*")
                    .hasAuthority(Permissao.UCS_EDITAR.autoridade());

            // Notas da linha do tempo: a leitura acompanha o histórico do associado.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/associados/*/notas")
                    .hasAuthority(Permissao.ASSOCIADOS_CONSULTAR_HISTORICO.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/associados/*/notas")
                    .hasAuthority(Permissao.ASSOCIADOS_ANOTAR.autoridade());

            // Vínculos de usina vistos pela ficha do associado (rota do módulo de usinas).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/associados/*/vinculos-usina")
                    .hasAuthority(Permissao.VINCULOS_USINA_CONSULTAR.autoridade());

            // Documentos do associado: o conteúdo acompanha a consulta; a remoção, o envio.
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/associados/*/documentos",
                            "/api/v1/associados/*/documentos/*/conteudo")
                    .hasAuthority(Permissao.ASSOCIADOS_CONSULTAR_DOCUMENTOS.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/associados/*/documentos",
                            "/api/v1/associados/*/documentos/*/remocao")
                    .hasAuthority(Permissao.ASSOCIADOS_ENVIAR_DOCUMENTOS.autoridade());
            // Quais documentos o cliente vê no app/portal (M14): quem envia documentos decide.
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/associados/*/documentos/*/visibilidade-cliente")
                    .hasAuthority(Permissao.ASSOCIADOS_ENVIAR_DOCUMENTOS.autoridade());

            // Histórico de alterações entre associados (rota do módulo de associados).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/historico", "/api/v1/historico/*")
                    .hasAuthority(Permissao.ASSOCIADOS_CONSULTAR_HISTORICO.autoridade());

            // Faturas da concessionária da UC (rotas do módulo de faturamento).
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/associados/*/ucs/*/faturas",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*/arquivo")
                    .hasAuthority(Permissao.FATURAS_CONCESSIONARIA_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/associados/*/ucs/*/faturas/importacoes",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*/identificacao-uc",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*/confirmacao",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*/segunda-via",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*/reprocessamento",
                            "/api/v1/associados/*/ucs/*/faturas/importacoes/*/descarte")
                    .hasAuthority(Permissao.FATURAS_CONCESSIONARIA_IMPORTAR.autoridade());

            // Contratos (M9).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/contratos/candidatos")
                    .hasAuthority(Permissao.CONTRATOS_ENVIAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/contratos",
                            "/api/v1/contratos/motivos-cancelamento",
                            "/api/v1/contratos/*",
                            "/api/v1/contratos/*/documento")
                    .hasAuthority(Permissao.CONTRATOS_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/contratos",
                            "/api/v1/contratos/previa",
                            "/api/v1/contratos/*/envio",
                            "/api/v1/contratos/*/assinaturas/simulacao")
                    .hasAuthority(Permissao.CONTRATOS_ENVIAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/contratos/*/cancelamento")
                    .hasAuthority(Permissao.CONTRATOS_CANCELAR.autoridade());

            // Funil de vendas (M10).
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/oportunidades",
                            "/api/v1/oportunidades/*",
                            "/api/v1/funil/resumo",
                            "/api/v1/funil/configuracao")
                    .hasAuthority(Permissao.FUNIL_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/oportunidades", "/api/v1/oportunidades/**")
                    .hasAuthority(Permissao.FUNIL_EDITAR.autoridade());

            // Metas e comissões (M13).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/metas", "/api/v1/metas/**")
                    .hasAuthority(Permissao.METAS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/metas").hasAuthority(Permissao.METAS_EDITAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/metas/*").hasAuthority(Permissao.METAS_EDITAR.autoridade());
            regras.requestMatchers(HttpMethod.DELETE, "/api/v1/metas/*")
                    .hasAuthority(Permissao.METAS_EDITAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET, "/api/v1/comissoes", "/api/v1/comissoes/**", "/api/v1/comercial/resultado")
                    .hasAuthority(Permissao.COMISSOES_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/comissoes/*/pagamento")
                    .hasAuthority(Permissao.COMISSOES_PAGAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/comissoes/sincronizacao",
                            "/api/v1/comissoes/aprovacao",
                            "/api/v1/comissoes/*/estorno")
                    .hasAuthority(Permissao.COMISSOES_APROVAR.autoridade());

            // Cobranças, links e renegociação (M12).
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/cobrancas/contexto",
                            "/api/v1/cobrancas/lotes/ucs",
                            "/api/v1/integracoes/devex/eventos")
                    .hasAuthority(Permissao.COBRANCAS_EMITIR.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/cobrancas",
                            "/api/v1/cobrancas/exportacao",
                            "/api/v1/cobrancas/diferencas-tarifa/exportacao",
                            "/api/v1/cobrancas/*",
                            "/api/v1/cobrancas/*/pdf",
                            "/api/v1/links",
                            "/api/v1/links/*",
                            "/api/v1/renegociacoes/associados",
                            "/api/v1/renegociacoes/associados/*/debitos")
                    .hasAuthority(Permissao.COBRANCAS_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/cobrancas",
                            "/api/v1/cobrancas/lotes",
                            "/api/v1/cobrancas/lotes/conferencia",
                            "/api/v1/cobrancas/*/nova-tentativa",
                            "/api/v1/links",
                            "/api/v1/integracoes/devex/eventos/*/reprocessamento")
                    .hasAuthority(Permissao.COBRANCAS_EMITIR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST, "/api/v1/cobrancas/*/cancelamento", "/api/v1/cobrancas/*/vencimento")
                    .hasAuthority(Permissao.COBRANCAS_CANCELAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/cobrancas/*/disponibilizacao")
                    .hasAuthority(Permissao.COBRANCAS_DISPONIBILIZAR.autoridade());

            // Cobranças históricas do GDASH: consulta com as cobranças; baixa manual com permissão própria.
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/cobrancas-gdash",
                            "/api/v1/cobrancas-gdash/exportacao",
                            "/api/v1/cobrancas-gdash/*")
                    .hasAuthority(Permissao.COBRANCAS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/cobrancas-gdash/*/baixa-manual")
                    .hasAuthority(Permissao.COBRANCAS_GDASH_BAIXAR.autoridade());

            // Acompanhamento de inadimplência: consulta do quadro e dos casos; tratamento (mover, contato, ação...).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/inadimplencia/**")
                    .hasAuthority(Permissao.INADIMPLENCIA_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/inadimplencia/**")
                    .hasAuthority(Permissao.INADIMPLENCIA_TRATAR.autoridade());

            // Portal do cliente, lado da equipe (M14). A API do cliente (/api/v1/cliente/**) tem cadeia própria.
            regras.requestMatchers(
                            HttpMethod.GET, "/api/v1/portal/associados/*/acessos", "/api/v1/portal/associados/*/trilha")
                    .hasAuthority(Permissao.PORTAL_GERENCIAR_ACESSOS.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/portal/associados/*/convites",
                            "/api/v1/portal/associados/*/convites/*/cancelamento",
                            "/api/v1/portal/associados/*/acessos/*/revogacao")
                    .hasAuthority(Permissao.PORTAL_GERENCIAR_ACESSOS.autoridade());
            regras.requestMatchers("/api/v1/portal/termos").hasAuthority(Permissao.PORTAL_PUBLICAR_TERMOS.autoridade());

            // Pendências cadastrais (M7).
            regras.requestMatchers(HttpMethod.GET, "/api/v1/pendencias", "/api/v1/pendencias/*")
                    .hasAuthority(Permissao.PENDENCIAS_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/pendencias",
                            "/api/v1/pendencias/verificacao",
                            "/api/v1/pendencias/*/atribuicao",
                            "/api/v1/pendencias/*/resolucao",
                            "/api/v1/pendencias/*/correcao-documento")
                    .hasAuthority(Permissao.PENDENCIAS_TRATAR.autoridade());

            // Financeiro — Faturas: lista geral, detalhe com versões, inserção manual, lote e conferência.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/faturas", "/api/v1/faturas/*", "/api/v1/faturas/lotes/*")
                    .hasAuthority(Permissao.FATURAS_CONCESSIONARIA_CONSULTAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/faturas",
                            "/api/v1/faturas/lotes",
                            "/api/v1/faturas/lotes/*/arquivos/*/uc")
                    .hasAuthority(Permissao.FATURAS_CONCESSIONARIA_IMPORTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/faturas/*/conferencia")
                    .hasAuthority(Permissao.FATURAS_CONCESSIONARIA_CONFERIR.autoridade());

            // Qualquer outra rota de associados sem regra acima é negada, mesmo com sessão.
            regras.requestMatchers("/api/v1/associados/**").denyAll();

            // Instituições, fazendas, usinas e vínculos. Regras específicas antes das genéricas.
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/fazendas/*/historico",
                            "/api/v1/usinas/*/historico",
                            "/api/v1/instituicoes/*/historico")
                    .hasAuthority(Permissao.USINAS_CONSULTAR_HISTORICO.autoridade());
            // Opções para escolher e filtrar a instituição em fazendas e usinas: quem consulta, cadastra ou edita
            // usinas (fazendas usam as mesmas permissões), sem precisar de instituicoes:consultar.
            regras.requestMatchers(HttpMethod.GET, "/api/v1/instituicoes/opcoes")
                    .hasAnyAuthority(
                            Permissao.USINAS_CONSULTAR.autoridade(),
                            Permissao.USINAS_CADASTRAR.autoridade(),
                            Permissao.USINAS_EDITAR.autoridade(),
                            Permissao.INSTITUICOES_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/instituicoes", "/api/v1/instituicoes/*")
                    .hasAuthority(Permissao.INSTITUICOES_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/instituicoes")
                    .hasAuthority(Permissao.INSTITUICOES_CADASTRAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/instituicoes/*")
                    .hasAuthority(Permissao.INSTITUICOES_EDITAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST, "/api/v1/instituicoes/*/inativacao", "/api/v1/instituicoes/*/reativacao")
                    .hasAuthority(Permissao.INSTITUICOES_ALTERAR_SITUACAO.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/usinas/*/vinculos")
                    .hasAuthority(Permissao.VINCULOS_USINA_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/vinculos-usina/ucs-candidatas")
                    .hasAuthority(Permissao.VINCULOS_USINA_CRIAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/usinas/*/vinculos")
                    .hasAuthority(Permissao.VINCULOS_USINA_CRIAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/usinas/*/vinculos/*/encerramento")
                    .hasAuthority(Permissao.VINCULOS_USINA_ENCERRAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/fazendas",
                            "/api/v1/fazendas/*",
                            "/api/v1/usinas",
                            "/api/v1/usinas/*")
                    .hasAuthority(Permissao.USINAS_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/fazendas", "/api/v1/usinas")
                    .hasAuthority(Permissao.USINAS_CADASTRAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/fazendas/*", "/api/v1/usinas/*")
                    .hasAuthority(Permissao.USINAS_EDITAR.autoridade());
            regras.requestMatchers(
                            "/api/v1/fazendas/**",
                            "/api/v1/usinas/**",
                            "/api/v1/vinculos-usina/**",
                            "/api/v1/instituicoes/**")
                    .denyAll();

            // Atendimento pelo WhatsApp.
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/atendimento/indicadores/ao-vivo",
                            "/api/v1/atendimento/indicadores/periodo")
                    .hasAuthority(Permissao.ATENDIMENTO_CONSULTAR_INDICADORES.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/atendimento/canal",
                            "/api/v1/atendimento/presenca",
                            "/api/v1/atendimento/atendimentos",
                            "/api/v1/atendimento/atendimentos/*",
                            "/api/v1/atendimento/atendimentos/*/linha-do-tempo",
                            "/api/v1/atendimento/atendimentos/*/linha-do-tempo/situacoes",
                            "/api/v1/atendimento/atendimentos/*/eventos",
                            "/api/v1/atendimento/atendimentos/*/midia",
                            "/api/v1/atendimento/atendimentos/*/anexos/*/conteudo",
                            "/api/v1/atendimento/atendimentos/*/exportacao",
                            "/api/v1/atendimento/historico",
                            "/api/v1/atendimento/setores",
                            "/api/v1/atendimento/etiquetas",
                            "/api/v1/atendimento/triagem")
                    .hasAuthority(Permissao.ATENDIMENTO_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/triagem")
                    .hasAuthority(Permissao.TRIAGEM_CONFIGURAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/atendimentos/*/classificacao")
                    .hasAuthority(Permissao.ATENDIMENTO_CLASSIFICAR.autoridade());

            // Cadastros de setores e etiquetas (a lista acompanha atendimento:consultar, acima).
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/setores")
                    .hasAuthority(Permissao.SETORES_CADASTRAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/setores/*")
                    .hasAuthority(Permissao.SETORES_EDITAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/atendimento/setores/*/ativacao",
                            "/api/v1/atendimento/setores/*/desativacao")
                    .hasAuthority(Permissao.SETORES_ALTERAR_SITUACAO.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/etiquetas")
                    .hasAuthority(Permissao.ETIQUETAS_CADASTRAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/etiquetas/*")
                    .hasAuthority(Permissao.ETIQUETAS_EDITAR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/atendimento/etiquetas/*/ativacao",
                            "/api/v1/atendimento/etiquetas/*/desativacao")
                    .hasAuthority(Permissao.ETIQUETAS_ALTERAR_SITUACAO.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/presenca")
                    .hasAuthority(Permissao.ATENDIMENTO_CONSULTAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/atendimentos/*/assuncao")
                    .hasAuthority(Permissao.ATENDIMENTO_ASSUMIR.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/atendimento/atendimentos/*/mensagens",
                            "/api/v1/atendimento/presenca/atividade",
                            "/api/v1/atendimento/atendimentos/*/notas",
                            "/api/v1/atendimento/atendimentos/*/digitando",
                            "/api/v1/atendimento/atendimentos/*/anexos",
                            "/api/v1/atendimento/atendimentos/*/anexos/*/nova-tentativa")
                    .hasAuthority(Permissao.ATENDIMENTO_RESPONDER.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/atendimentos/*/transferencia")
                    .hasAuthority(Permissao.ATENDIMENTO_TRANSFERIR.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/atendimento/responsaveis")
                    .hasAuthority(Permissao.ATENDIMENTO_TRANSFERIR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/atendimentos/*/encerramento")
                    .hasAuthority(Permissao.ATENDIMENTO_ENCERRAR.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/atendimentos/*/associado")
                    .hasAuthority(Permissao.ATENDIMENTO_VINCULAR_ASSOCIADO.autoridade());
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/atendimento/atendimentos/*/associados-sugeridos",
                            "/api/v1/atendimento/associados")
                    .hasAuthority(Permissao.ATENDIMENTO_VINCULAR_ASSOCIADO.autoridade());
            regras.requestMatchers(HttpMethod.GET, "/api/v1/atendimento/webhook-falhas")
                    .hasAuthority(Permissao.ATENDIMENTO_REPROCESSAR.autoridade());
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/webhook-eventos/*/reprocessamento")
                    .hasAuthority(Permissao.ATENDIMENTO_REPROCESSAR.autoridade());

            // Respostas rápidas (catálogo interno de textos; não são templates da Meta).
            regras.requestMatchers(
                            HttpMethod.GET,
                            "/api/v1/atendimento/respostas-rapidas",
                            "/api/v1/atendimento/respostas-rapidas/*")
                    .hasAuthority(Permissao.RESPOSTAS_RAPIDAS_CONSULTAR.autoridade());
            // Escrita: pessoais com atendimento:responder (só as próprias); compartilhadas exigem
            // atendimento:gerenciar-respostas, conferido no serviço.
            regras.requestMatchers(HttpMethod.POST, "/api/v1/atendimento/respostas-rapidas")
                    .hasAnyAuthority(
                            Permissao.ATENDIMENTO_GERENCIAR_RESPOSTAS.autoridade(),
                            Permissao.ATENDIMENTO_RESPONDER.autoridade());
            regras.requestMatchers(HttpMethod.PUT, "/api/v1/atendimento/respostas-rapidas/*")
                    .hasAnyAuthority(
                            Permissao.ATENDIMENTO_GERENCIAR_RESPOSTAS.autoridade(),
                            Permissao.ATENDIMENTO_RESPONDER.autoridade());
            regras.requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/atendimento/respostas-rapidas/*/ativacao",
                            "/api/v1/atendimento/respostas-rapidas/*/desativacao")
                    .hasAnyAuthority(
                            Permissao.ATENDIMENTO_GERENCIAR_RESPOSTAS.autoridade(),
                            Permissao.ATENDIMENTO_RESPONDER.autoridade());

            // Webhook da Meta: sem sessão; cada evento é autenticado pela assinatura no controller.
            regras.requestMatchers(HttpMethod.GET, WEBHOOK_WHATSAPP).permitAll();
            regras.requestMatchers(HttpMethod.POST, WEBHOOK_WHATSAPP).permitAll();
            // Webhook da Devex: só esta rota, só POST; assinatura plugável no controller (desligada por ora).
            regras.requestMatchers(HttpMethod.POST, WEBHOOK_DEVEX).permitAll();

            // Negação por padrão: rota nova sem regra explícita acima não é acessível nem para administrador.
            auth.anyRequest().denyAll();
        });
        // CSRF vale para tudo, exceto o webhook (chamado pela Meta, autenticado por assinatura HMAC).
        http.csrf(csrf -> csrf.spa()
                .csrfTokenRepository(csrfTokenRepository)
                .ignoringRequestMatchers(WEBHOOK_WHATSAPP, WEBHOOK_DEVEX));
        http.addFilterBefore(new SessaoUsuarioFilter(sessoes), AuthorizationFilter.class);
        http.exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, e) -> naoAutenticado(jsonMapper, request, response))
                .accessDeniedHandler((request, response, e) -> {
                    if (e instanceof CsrfException) {
                        writeProblem(
                                jsonMapper,
                                request,
                                response,
                                HttpStatus.FORBIDDEN,
                                "CSRF_INVALIDO",
                                "Token CSRF ausente ou inválido. Recarregue a página e tente novamente.");
                    } else {
                        writeProblem(
                                jsonMapper,
                                request,
                                response,
                                HttpStatus.FORBIDDEN,
                                "ACESSO_NEGADO",
                                "Você não tem permissão para esta ação.");
                    }
                }));
        // Sem formulário, Basic ou logout padrão: login e logout são endpoints JSON próprios.
        http.formLogin(AbstractHttpConfigurer::disable);
        http.httpBasic(AbstractHttpConfigurer::disable);
        http.logout(AbstractHttpConfigurer::disable);
        http.rememberMe(AbstractHttpConfigurer::disable);
        // Evita criar sessão para guardar a requisição de visitantes anônimos.
        http.requestCache(AbstractHttpConfigurer::disable);
        return http.build();
    }

    /** Diferencia ausência de sessão, sessão expirada e sessão revogada pelo servidor. */
    private static void naoAutenticado(JsonMapper jsonMapper, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (request.getAttribute(SessaoUsuarioFilter.ATRIBUTO_SESSAO_ENCERRADA) != null) {
            writeProblem(
                    jsonMapper,
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "SESSAO_ENCERRADA",
                    "Sua sessão foi encerrada. Entre novamente.");
        } else if (request.getRequestedSessionId() != null && !request.isRequestedSessionIdValid()) {
            writeProblem(
                    jsonMapper,
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "SESSAO_EXPIRADA",
                    "Sua sessão expirou. Entre novamente.");
        } else {
            writeProblem(
                    jsonMapper,
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "NAO_AUTENTICADO",
                    "Autenticação necessária.");
        }
    }

    private static void writeProblem(
            JsonMapper jsonMapper,
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String codigo,
            String detail)
            throws IOException {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "about:blank");
        problem.put("title", status.getReasonPhrase());
        problem.put("status", status.value());
        problem.put("detail", detail);
        problem.put("instance", request.getRequestURI());
        problem.put("codigo", codigo);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }
}
