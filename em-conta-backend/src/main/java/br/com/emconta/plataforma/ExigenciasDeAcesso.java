package br.com.emconta.plataforma;

import java.util.List;

/**
 * O que a cadeia de segurança da API interna exige de uma rota, lido das mesmas regras que o filtro aplica (o
 * módulo de acesso implementa). A documentação OpenAPI usa isto para mostrar a permissão real de cada operação.
 */
public interface ExigenciasDeAcesso {

    enum Tipo {
        /** Sem sessão. */
        PUBLICA,
        /** Qualquer sessão válida. */
        AUTENTICADA,
        /** Sessão com uma das permissões. */
        PERMISSAO,
        /** Ninguém (negação por padrão). */
        NEGADA
    }

    record Exigencia(Tipo tipo, List<String> permissoes) {}

    /**
     * Exigência da primeira regra que casa com o método e o caminho (com as variáveis já trocadas por valores, ex.:
     * {@code /api/v1/usuarios/1}). Sem regra, {@link Tipo#NEGADA}.
     */
    Exigencia para(String metodo, String caminho);
}
