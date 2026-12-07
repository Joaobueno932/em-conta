package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Area;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dados da empresa (uma linha só). A edição confere a versão lida, grava e registra na auditoria um item por campo
 * alterado, com antes e depois. Razão social e CNPJ são obrigatórios (decisão provisória de 06/12/2026); a
 * linha inicial nasce vazia e a primeira gravação precisa deles. A justificativa é opcional; sem ela, fica "Edição dos dados da empresa".
 */
@Service
public class Empresas {

    static final String JUSTIFICATIVA_PADRAO = "Edição dos dados da empresa.";

    public record Dados(
            String razaoSocial,
            String nomeFantasia,
            String cnpj,
            String email,
            String telefone,
            String endereco,
            String cidade,
            String uf,
            String cep) {

        Map<String, String> campos() {
            Map<String, String> campos = new LinkedHashMap<>();
            campos.put("razaoSocial", razaoSocial);
            campos.put("nomeFantasia", nomeFantasia);
            campos.put("cnpj", cnpj);
            campos.put("email", email);
            campos.put("telefone", telefone);
            campos.put("endereco", endereco);
            campos.put("cidade", cidade);
            campos.put("uf", uf);
            campos.put("cep", cep);
            return campos;
        }
    }

    public record Empresa(Dados dados, Instant atualizadoEm, Long atualizadoPor, long versao) {}

    private final JdbcClient jdbc;
    private final AuditoriaConfiguracao auditoria;
    private final Clock clock;

    Empresas(JdbcClient jdbc, AuditoriaConfiguracao auditoria, Clock clock) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Empresa obter() {
        return ler(false);
    }

    @Transactional
    public Empresa alterar(long autor, long versao, Dados informados, String justificativa) {
        Dados dados = new Dados(
                Textos.obrigatorio("razaoSocial", informados.razaoSocial(), 200, "Informe a razão social."),
                Textos.opcional("nomeFantasia", informados.nomeFantasia(), 150),
                Textos.obrigatorio("cnpj", Textos.cnpj(informados.cnpj()), 14, "Informe o CNPJ."),
                Textos.email(informados.email()),
                Textos.telefone(informados.telefone()),
                Textos.opcional("endereco", informados.endereco(), 300),
                Textos.opcional("cidade", informados.cidade(), 100),
                Textos.uf(informados.uf()),
                Textos.cep(informados.cep()));
        String motivo = Textos.opcional("justificativa", justificativa, 500);
        Empresa atual = ler(true);
        if (atual.versao() != versao) {
            throw FalhaConfiguracao.conflitoConcorrente();
        }
        Map<String, String> antes = atual.dados().campos();
        Map<String, String> depois = dados.campos();
        if (antes.equals(depois)) {
            return atual;
        }
        Instant agora = clock.instant();
        jdbc.sql("update empresa set razao_social = :razao, nome_fantasia = :fantasia, cnpj = :cnpj, email = :email,"
                        + " telefone = :telefone, endereco = :endereco, cidade = :cidade, uf = :uf, cep = :cep,"
                        + " atualizado_em = :agora, atualizado_por = :autor, versao = versao + 1 where id = 1")
                .param("razao", dados.razaoSocial())
                .param("fantasia", dados.nomeFantasia())
                .param("cnpj", dados.cnpj())
                .param("email", dados.email())
                .param("telefone", dados.telefone())
                .param("endereco", dados.endereco())
                .param("cidade", dados.cidade())
                .param("uf", dados.uf())
                .param("cep", dados.cep())
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .update();
        depois.forEach((campo, valor) -> {
            if (!Objects.equals(antes.get(campo), valor)) {
                auditoria.registrar(
                        agora,
                        autor,
                        Area.EMPRESA,
                        "EMPRESA",
                        campo,
                        antes.get(campo),
                        valor,
                        motivo == null ? JUSTIFICATIVA_PADRAO : motivo);
            }
        });
        return ler(false);
    }

    private Empresa ler(boolean travar) {
        return jdbc.sql("select * from empresa where id = 1" + (travar ? " for update" : ""))
                .query((rs, linha) -> new Empresa(
                        new Dados(
                                rs.getString("razao_social"),
                                rs.getString("nome_fantasia"),
                                rs.getString("cnpj"),
                                rs.getString("email"),
                                rs.getString("telefone"),
                                rs.getString("endereco"),
                                rs.getString("cidade"),
                                rs.getString("uf"),
                                rs.getString("cep")),
                        rs.getTimestamp("atualizado_em") == null
                                ? null
                                : rs.getTimestamp("atualizado_em").toInstant(),
                        (Long) rs.getObject("atualizado_por", Long.class),
                        rs.getLong("versao")))
                .single();
    }
}
