package br.com.emconta.plataforma.auditoria;

import java.time.Instant;
import java.util.List;

/**
 * Fonte da auditoria unificada (GET /auditoria). Cada módulo que guarda trilha própria (segurança, configurações,
 * cadastro) publica um bean desta interface; quem consulta junta as fontes pela data, sem acessar tabelas alheias.
 */
public interface FonteAuditoria {

    enum Tipo {
        SEGURANCA,
        CONFIGURACOES,
        CADASTRO
    }

    /** Filtros comuns; período em [desde, ate). {@code area} só vale para a fonte que a reconhece. */
    record Filtro(String area, Long autorId, Instant desde, Instant ate) {}

    /**
     * Um registro já sem dado sensível (sem senha, token, documento completo ou conteúdo alterado do cadastro).
     * {@code id} é único dentro do tipo.
     */
    record Registro(
            Tipo tipo,
            long id,
            Instant ocorridoEm,
            Long autorId,
            String area,
            String acao,
            String referencia,
            String referenciaRotulo,
            String campo,
            String antes,
            String depois,
            String justificativa,
            String detalhes) {}

    Tipo tipo();

    long contar(Filtro filtro);

    /** Os {@code limite} mais recentes que atendem ao filtro, do mais novo ao mais antigo. */
    List<Registro> recentes(Filtro filtro, int limite);
}
