package br.com.emconta.acesso.usuarios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Matriz de perfis aprovada em 10/12/2026 (docs/seguranca.md). Cada teste confere a lista exata de um perfil: uma
 * permissão a mais ou a menos quebra o teste, para que toda mudança na matriz seja deliberada.
 */
class PerfilTests {

    private static final Set<String> ATENDIMENTO = Set.of(
            "atendimento:consultar",
            "atendimento:assumir",
            "atendimento:responder",
            "atendimento:transferir",
            "atendimento:encerrar",
            "atendimento:vincular-associado",
            "atendimento:classificar",
            "respostas-rapidas:consultar");

    @Test
    void existemSoOsQuatroPerfisAprovados() {
        assertThat(Perfil.values())
                .extracting(Enum::name)
                .containsExactly("ADMINISTRADOR", "FINANCEIRO", "VENDAS", "GESTAO_CREDITOS");
    }

    @Test
    void administradorTemTodasAsPermissoes() {
        assertThat(Perfil.ADMINISTRADOR.permissoes()).isEqualTo(EnumSet.allOf(Permissao.class));
    }

    @Test
    void financeiro() {
        assertThat(autoridades(Perfil.FINANCEIRO))
                .containsExactlyInAnyOrderElementsOf(com(
                        ATENDIMENTO,
                        "equipe:consultar",
                        "associados:consultar",
                        "associados:consultar-historico",
                        "associados:anotar",
                        "ucs:consultar",
                        "usinas:consultar",
                        "instituicoes:consultar",
                        "faturas-concessionaria:consultar",
                        "pendencias:consultar",
                        "contratos:consultar",
                        "metas:consultar",
                        "cobrancas:consultar",
                        "cobrancas:emitir",
                        "cobrancas:cancelar",
                        "cobrancas:disponibilizar",
                        "cobrancas-gdash:baixar",
                        "inadimplencia:consultar",
                        "inadimplencia:tratar"));
    }

    @Test
    void vendas() {
        assertThat(autoridades(Perfil.VENDAS))
                .containsExactlyInAnyOrderElementsOf(com(
                        ATENDIMENTO,
                        "equipe:consultar",
                        "associados:consultar",
                        "associados:cadastrar",
                        "associados:editar",
                        "associados:consultar-historico",
                        "associados:anotar",
                        "associados:consultar-documentos",
                        "associados:enviar-documentos",
                        "ucs:consultar",
                        "ucs:cadastrar",
                        "usinas:consultar",
                        "vinculos-usina:consultar",
                        "pendencias:consultar",
                        "contratos:consultar",
                        "contratos:enviar",
                        "contratos:cancelar",
                        "funil:consultar",
                        "funil:editar",
                        "metas:consultar",
                        "simulador:usar"));
    }

    @Test
    void gestaoDeCreditos() {
        assertThat(autoridades(Perfil.GESTAO_CREDITOS))
                .containsExactlyInAnyOrderElementsOf(com(
                        ATENDIMENTO,
                        "equipe:consultar",
                        "associados:consultar",
                        "associados:consultar-historico",
                        "associados:anotar",
                        "associados:consultar-documentos",
                        "ucs:consultar",
                        "ucs:cadastrar",
                        "ucs:editar",
                        "usinas:consultar",
                        "usinas:cadastrar",
                        "usinas:editar",
                        "usinas:consultar-historico",
                        "instituicoes:consultar",
                        "instituicoes:cadastrar",
                        "instituicoes:editar",
                        "instituicoes:alterar-situacao",
                        "vinculos-usina:consultar",
                        "vinculos-usina:criar",
                        "vinculos-usina:encerrar",
                        "faturas-concessionaria:consultar",
                        "faturas-concessionaria:importar",
                        "faturas-concessionaria:conferir",
                        "pendencias:consultar",
                        "pendencias:tratar"));
    }

    /** Comissões, auditoria financeira, metas (edição), portal e configuração do atendimento: só o administrador. */
    @Test
    void permissoesExclusivasDoAdministrador() {
        Set<Permissao> exclusivas = EnumSet.of(
                Permissao.COMISSOES_CONSULTAR,
                Permissao.COMISSOES_APROVAR,
                Permissao.COMISSOES_PAGAR,
                Permissao.AUDITORIA_CONSULTAR_FINANCEIRO,
                Permissao.METAS_EDITAR,
                Permissao.PORTAL_GERENCIAR_ACESSOS,
                Permissao.ATENDIMENTO_CONSULTAR_INDICADORES,
                Permissao.TRIAGEM_CONFIGURAR);
        for (Perfil perfil : Perfil.values()) {
            if (perfil != Perfil.ADMINISTRADOR) {
                assertThat(perfil.permissoes()).as(perfil.name()).doesNotContainAnyElementsOf(exclusivas);
            }
        }
    }

    private static Set<String> autoridades(Perfil perfil) {
        return perfil.permissoes().stream().map(Permissao::autoridade).collect(Collectors.toSet());
    }

    private static Set<String> com(Set<String> base, String... outras) {
        Set<String> todas = new java.util.HashSet<>(base);
        todas.addAll(Arrays.asList(outras));
        return todas;
    }
}
