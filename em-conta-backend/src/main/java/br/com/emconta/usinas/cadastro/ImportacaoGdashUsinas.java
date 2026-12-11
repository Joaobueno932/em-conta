package br.com.emconta.usinas.cadastro;

import br.com.emconta.associados.CicloAssociados;
import br.com.emconta.usinas.VinculosImportados;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ImportacaoGdashUsinas implements VinculosImportados {

    private final JdbcClient jdbc;
    private final VinculosUsina vinculos;
    private final CicloAssociados ciclo;
    private final CalendarioNegocio calendario;

    ImportacaoGdashUsinas(
            JdbcClient jdbc, VinculosUsina vinculos, CicloAssociados ciclo, CalendarioNegocio calendario) {
        this.jdbc = jdbc;
        this.vinculos = vinculos;
        this.ciclo = ciclo;
        this.calendario = calendario;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> usinasPorNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return List.of();
        }
        return jdbc.sql("select id from usina where chave_nome = :c order by id")
                .param("c", Campos.chaveNome(nome.strip()))
                .query(Long.class)
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> instituicaoPorNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return Optional.empty();
        }
        return jdbc.sql("select id from instituicao where chave_nome = :c")
                .param("c", Campos.chaveNome(nome.strip()))
                .query(Long.class)
                .optional();
    }

    /**
     * A recusa é conferida antes de gravar: não desfaz a transação da linha, para as outras usinas da mesma UC (locação)
     * e o próprio associado seguirem.
     */
    @Override
    @Transactional(noRollbackFor = Recusa.class)
    public Acao vincular(long autor, long usinaId, long ucId, LocalDate inicio) {
        List<Long> vigente = jdbc.sql("select usina_id from vinculo_uc_usina where uc_id = :uc and fim is null")
                .param("uc", ucId)
                .query(Long.class)
                .list();
        if (vigente.contains(usinaId)) {
            return Acao.JA_VINCULADA;
        }
        Long associadoId = jdbc.sql("select associado_id from unidade_consumidora where id = :uc")
                .param("uc", ucId)
                .query(Long.class)
                .single();
        // Fora da locação, uma usina por vez na UC (regra de 11/12/2026).
        boolean locacao = ciclo.locacao(associadoId);
        if (!vigente.isEmpty() && !locacao) {
            return Acao.VINCULADA_A_OUTRA;
        }
        // Confere antes: uma recusa dentro do cadastro de vínculos marcaria a transação da linha para desfazer.
        if (inicio == null || inicio.isAfter(calendario.hoje())) {
            throw new Recusa("Data de início do vínculo ausente ou futura");
        }
        Optional<String> impedimento = ciclo.impedimentoVinculo(associadoId, usinaId);
        if (impedimento.isPresent()) {
            throw new Recusa(impedimento.get());
        }
        Optional<LocalDate> ultimoFim = jdbc.sql("select max(fim) from vinculo_uc_usina where uc_id = :uc"
                        + (locacao ? " and usina_id = :u" : " and :u = :u") + " having max(fim) is not null")
                .param("uc", ucId)
                .param("u", usinaId)
                .query(LocalDate.class)
                .optional();
        if (ultimoFim.isPresent() && inicio.isBefore(ultimoFim.get())) {
            throw new Recusa("Início do vínculo sobrepõe um vínculo anterior da UC");
        }
        try {
            vinculos.criar(autor, usinaId, ucId, inicio);
            return Acao.CRIADO;
        } catch (FalhaUsinas f) {
            throw new Recusa(f.getMessage());
        }
    }
}
