package br.com.emconta.usinas.cadastro;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Usina (cadastro, US-CLI-03). Identificada pelo código gerado ({@code USN-0001}); o nome não é único (nome
 * repetido gera aviso). O complemento cadastral (responsável, coordenadas, potência, inversores e se recebe
 * novos clientes) é opcional; tags e estimativa mensal ficam em {@link ComplementoUsinas}. Sem CNPJ nem
 * situação operacional, e nada aqui é dado energético medido. Sem exclusão: o registro sustenta vínculos e
 * histórico.
 */
@Entity
@Table(name = "usina")
public class Usina {

    public static final int TAMANHO_MAXIMO_NOME = 150;
    public static final int TAMANHO_MAXIMO_MARCA = 60;
    public static final int MAXIMO_INVERSORES = 100_000;
    private static final BigDecimal POTENCIA_MAXIMA = new BigDecimal("999999999.999");
    private static final BigDecimal LATITUDE_MAXIMA = BigDecimal.valueOf(90);
    private static final BigDecimal LONGITUDE_MAXIMA = BigDecimal.valueOf(180);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = TAMANHO_MAXIMO_NOME)
    private String nome;

    @Column(name = "chave_nome", nullable = false, length = TAMANHO_MAXIMO_NOME)
    private String chaveNome;

    @Column(name = "fazenda_id")
    private Long fazendaId;

    @Column(length = 8)
    private String cep;

    @Column(length = 300)
    private String endereco;

    @Column(length = 100)
    private String cidade;

    @Column(length = 2)
    private String uf;

    @Column(length = 500)
    private String observacoes;

    /** Só para usina sem fazenda; com fazenda, a instituição é a dela (CHECK no banco). */
    @Column(name = "instituicao_id")
    private Long instituicaoId;

    @Column(name = "responsavel_id")
    private Long responsavelId;

    @Column(precision = 8, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "potencia_kwp", precision = 12, scale = 3)
    private BigDecimal potenciaKwp;

    @Column(name = "marca_inversores", length = TAMANHO_MAXIMO_MARCA)
    private String marcaInversores;

    @Column(name = "quantidade_inversores")
    private Integer quantidadeInversores;

    @Column(name = "recebe_novos_clientes", nullable = false)
    private boolean recebeNovosClientes = true;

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

    protected Usina() {}

    static Usina nova(DadosUsina dados, ComplementoUsina complemento, long autor, Instant agora) {
        Usina usina = new Usina();
        usina.aplicar(dados);
        usina.aplicar(complemento);
        usina.criadoEm = agora;
        usina.criadoPor = autor;
        usina.atualizadoEm = agora;
        usina.atualizadoPor = autor;
        return usina;
    }

    void alterar(DadosUsina dados, ComplementoUsina complemento, long autor, Instant agora) {
        aplicar(dados);
        aplicar(complemento);
        atualizadoEm = agora;
        atualizadoPor = autor;
    }

    /** Cópia desligada do banco, só para comparar antes e depois de uma edição. */
    Usina copia() {
        Usina copia = new Usina();
        copia.id = id;
        copia.nome = nome;
        copia.chaveNome = chaveNome;
        copia.fazendaId = fazendaId;
        copia.cep = cep;
        copia.endereco = endereco;
        copia.cidade = cidade;
        copia.uf = uf;
        copia.observacoes = observacoes;
        copia.instituicaoId = instituicaoId;
        copia.responsavelId = responsavelId;
        copia.latitude = latitude;
        copia.longitude = longitude;
        copia.potenciaKwp = potenciaKwp;
        copia.marcaInversores = marcaInversores;
        copia.quantidadeInversores = quantidadeInversores;
        copia.recebeNovosClientes = recebeNovosClientes;
        return copia;
    }

    private void aplicar(DadosUsina dados) {
        nome = Campos.obrigatorio("nome", dados.nome(), TAMANHO_MAXIMO_NOME, "o nome da usina");
        chaveNome = Campos.chaveNome(nome);
        fazendaId = dados.fazendaId();
        cep = Campos.cep(dados.cep());
        endereco = Campos.opcional("endereco", dados.endereco(), 300);
        cidade = Campos.opcional("cidade", dados.cidade(), 100);
        uf = Campos.uf(dados.uf());
        observacoes = Campos.opcional("observacoes", dados.observacoes(), 500);
        if (dados.fazendaId() != null && dados.instituicaoId() != null) {
            throw FalhaUsinas.regraViolada(
                    "INSTITUICAO_DEFINIDA_PELA_FAZENDA",
                    "instituicaoId",
                    "Usina com fazenda usa a instituição da fazenda. Não informe a instituição, ou retire a fazenda.");
        }
        // Cadastro e edição gravam sempre fazenda ou instituição; usinas antigas sem nenhuma das duas continuam
        // legíveis, e a primeira edição pede uma delas.
        if (dados.fazendaId() == null && dados.instituicaoId() == null) {
            throw FalhaUsinas.regraViolada(
                    "INSTITUICAO_OBRIGATORIA",
                    "instituicaoId",
                    "Usina sem fazenda precisa de instituição. Escolha a instituição ou uma fazenda.");
        }
        instituicaoId = dados.instituicaoId();
    }

    /** O responsável é conferido pelo cadastro (usuário ativo); aqui só os valores. */
    private void aplicar(ComplementoUsina complemento) {
        responsavelId = complemento.responsavelId();
        aplicarCoordenadas(complemento.latitude(), complemento.longitude());
        potenciaKwp = potencia(complemento.potenciaKwp());
        marcaInversores = Campos.opcional("marcaInversores", complemento.marcaInversores(), TAMANHO_MAXIMO_MARCA);
        Integer quantidade = complemento.quantidadeInversores();
        if (quantidade != null && (quantidade < 1 || quantidade > MAXIMO_INVERSORES)) {
            throw FalhaUsinas.campoInvalido(
                    "quantidadeInversores", "Informe um número inteiro entre 1 e " + MAXIMO_INVERSORES + ".");
        }
        quantidadeInversores = quantidade;
        recebeNovosClientes = !Boolean.FALSE.equals(complemento.recebeNovosClientes());
    }

    /** As duas juntas, em graus decimais; arredondadas a 6 casas (cerca de 10 cm). */
    private void aplicarCoordenadas(BigDecimal lat, BigDecimal lon) {
        if (lat == null && lon == null) {
            latitude = null;
            longitude = null;
            return;
        }
        if (lat == null
                || lon == null
                || lat.abs().compareTo(LATITUDE_MAXIMA) > 0
                || lon.abs().compareTo(LONGITUDE_MAXIMA) > 0) {
            throw FalhaUsinas.campoInvalido(
                    "coordenadas",
                    "Informe latitude (−90 a 90) e longitude (−180 a 180) em graus decimais, por exemplo"
                            + " -20.4697, -54.6201.");
        }
        latitude = lat.setScale(6, RoundingMode.HALF_UP);
        longitude = lon.setScale(6, RoundingMode.HALF_UP);
    }

    private static BigDecimal potencia(BigDecimal valor) {
        if (valor == null) {
            return null;
        }
        if (valor.signum() <= 0 || valor.compareTo(POTENCIA_MAXIMA) > 0) {
            throw FalhaUsinas.campoInvalido("potenciaKwp", "Informe a potência em kWp, maior que zero.");
        }
        if (valor.stripTrailingZeros().scale() > 3) {
            throw FalhaUsinas.campoInvalido("potenciaKwp", "Use no máximo 3 casas decimais.");
        }
        return valor.setScale(3, RoundingMode.UNNECESSARY);
    }

    public static String codigo(long id) {
        return "USN-%04d".formatted(id);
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

    public Long getFazendaId() {
        return fazendaId;
    }

    public String getCep() {
        return cep;
    }

    public String getEndereco() {
        return endereco;
    }

    public String getCidade() {
        return cidade;
    }

    public String getUf() {
        return uf;
    }

    public String getObservacoes() {
        return observacoes;
    }

    /** A instituição direta (só de usina sem fazenda); a efetiva sai de {@link ConsultaUsinas}. */
    public Long getInstituicaoId() {
        return instituicaoId;
    }

    public Long getResponsavelId() {
        return responsavelId;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public BigDecimal getPotenciaKwp() {
        return potenciaKwp;
    }

    public String getMarcaInversores() {
        return marcaInversores;
    }

    public Integer getQuantidadeInversores() {
        return quantidadeInversores;
    }

    public boolean isRecebeNovosClientes() {
        return recebeNovosClientes;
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
