package br.com.emconta.usinas.cadastro;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * Instituição: o investidor dono das fazendas (RN-CLI-07; regra confirmada em 04/12/2026). Identificada pelo
 * código gerado ({@code INS-0001}); o nome é único (sem acentos e caixa). Sem exclusão: inativar só é possível
 * sem fazenda nem usina ligada, e o nome continua nos registros antigos.
 */
@Entity
@Table(name = "instituicao")
public class Instituicao {

    public static final int TAMANHO_MAXIMO_NOME = 150;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = TAMANHO_MAXIMO_NOME)
    private String nome;

    @Column(name = "chave_nome", nullable = false, length = TAMANHO_MAXIMO_NOME)
    private String chaveNome;

    @Column(nullable = false)
    private boolean ativa = true;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "criado_por", nullable = false)
    private long criadoPor;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Column(name = "atualizado_por", nullable = false)
    private long atualizadoPor;

    @Version
    private long versao;

    protected Instituicao() {}

    static Instituicao nova(String nome, long autor, Instant agora) {
        Instituicao instituicao = new Instituicao();
        instituicao.aplicarNome(nome);
        instituicao.criadoEm = agora;
        instituicao.criadoPor = autor;
        instituicao.atualizadoEm = agora;
        instituicao.atualizadoPor = autor;
        return instituicao;
    }

    void renomear(String nome, long autor, Instant agora) {
        aplicarNome(nome);
        atualizadoEm = agora;
        atualizadoPor = autor;
    }

    void alterarSituacao(boolean ativa, long autor, Instant agora) {
        this.ativa = ativa;
        atualizadoEm = agora;
        atualizadoPor = autor;
    }

    private void aplicarNome(String valor) {
        nome = Campos.obrigatorio("nome", valor, TAMANHO_MAXIMO_NOME, "o nome da instituição");
        chaveNome = Campos.chaveNome(nome);
    }

    public static String codigo(long id) {
        return "INS-%04d".formatted(id);
    }

    public String codigo() {
        return codigo(id);
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getChaveNome() {
        return chaveNome;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public long getCriadoPor() {
        return criadoPor;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }

    public long getAtualizadoPor() {
        return atualizadoPor;
    }

    public long getVersao() {
        return versao;
    }
}
