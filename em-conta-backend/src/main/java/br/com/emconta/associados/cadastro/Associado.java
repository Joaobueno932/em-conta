package br.com.emconta.associados.cadastro;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Associado PF ou PJ. Tipo e documento identificam o cadastro e não são editáveis. Não há exclusão:
 * o registro é necessário à autoria e ao histórico (RN-CLI-08).
 */
@Entity
@Table(name = "associado")
public class Associado {

    public static final int TAMANHO_MAXIMO_NOME = 200;
    private static final LocalDate NASCIMENTO_MINIMO = LocalDate.of(1900, 1, 1);

    /** Dados pessoais e endereço: o histórico registra que mudaram, sem os valores. */
    static final Set<String> CAMPOS_SEM_VALORES =
            Set.of("endereco", "nascimento", "genero", "estadoCivil", "nacionalidade", "naturalidade");

    /** Preferências de comunicação (Sim/Não no histórico). */
    static final Set<String> PREFERENCIAS = Set.of("relatorioEmail", "relatorioWhatsapp", "acessoPortal");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 2, updatable = false)
    private TipoPessoa tipo;

    @Column(nullable = false, length = 14, updatable = false)
    private String documento;

    /** Nome completo (PF) ou razão social (PJ). */
    @Column(nullable = false, length = TAMANHO_MAXIMO_NOME)
    private String nome;

    /** Somente PJ. */
    @Column(name = "nome_fantasia", length = TAMANHO_MAXIMO_NOME)
    private String nomeFantasia;

    @Column(name = "numero_cliente", length = 30)
    private String numeroCliente;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private OrigemContato origem;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private Concessionaria concessionaria;

    @Column(name = "endereco_cep", length = 8)
    private String cep;

    @Column(name = "endereco_logradouro", length = 150)
    private String logradouro;

    @Column(name = "endereco_numero", length = 20)
    private String numero;

    @Column(name = "endereco_complemento", length = 80)
    private String complemento;

    @Column(name = "endereco_bairro", length = 80)
    private String bairro;

    @Column(name = "endereco_cidade", length = 100)
    private String cidade;

    @Column(name = "endereco_uf", length = 2)
    private String uf;

    /** Dados pessoais: somente PF. */
    private LocalDate nascimento;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private Genero genero;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "estado_civil", length = 20)
    private EstadoCivil estadoCivil;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private Nacionalidade nacionalidade;

    @Column(length = 100)
    private String naturalidade;

    @Column(name = "relatorio_email", nullable = false)
    private boolean relatorioEmail;

    @Column(name = "relatorio_whatsapp", nullable = false)
    private boolean relatorioWhatsapp;

    @Column(name = "acesso_portal", nullable = false)
    private boolean acessoPortal;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "criado_por", nullable = false)
    private long criadoPor;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Column(name = "atualizado_por", nullable = false)
    private long atualizadoPor;

    /** Gravado só por {@link ModeloComercialAssociado}; a edição da ficha não o altera. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "modelo_comercial", length = 20, insertable = false, updatable = false)
    private br.com.emconta.associados.ModeloComercial modeloComercial;

    @Version
    private long versao;

    protected Associado() {}

    public br.com.emconta.associados.ModeloComercial getModeloComercial() {
        return modeloComercial;
    }

    static Associado novo(
            TipoPessoa tipo,
            String documentoCanonico,
            String nome,
            String nomeFantasia,
            Complemento complemento,
            long autor,
            Instant agora) {
        Associado associado = new Associado();
        associado.tipo = tipo;
        associado.documento = documentoCanonico;
        associado.aplicarDados(nome, nomeFantasia);
        associado.aplicarComplemento(complemento, agora);
        associado.criadoEm = agora;
        associado.criadoPor = autor;
        associado.atualizadoEm = agora;
        associado.atualizadoPor = autor;
        return associado;
    }

    void alterarDados(String nome, String nomeFantasia, Complemento complemento, long autor, Instant agora) {
        aplicarDados(nome, nomeFantasia);
        aplicarComplemento(complemento, agora);
        atualizadoEm = agora;
        atualizadoPor = autor;
    }

    /** Correção do CPF/CNPJ, só pela pendência (já conferido e normalizado por quem chama). */
    void corrigirDocumento(String canonico, long autor, Instant agora) {
        documento = canonico;
        atualizadoEm = agora;
        atualizadoPor = autor;
    }

    /** Registra a alteração de dados ligados ao associado (equipe, tags, campos) sem mudar os próprios. */
    void tocar(long autor, Instant agora) {
        atualizadoEm = agora;
        atualizadoPor = autor;
    }

    private void aplicarDados(String nome, String nomeFantasia) {
        this.nome = Textos.obrigatorio(
                "nome", nome, TAMANHO_MAXIMO_NOME, tipo == TipoPessoa.PF ? "o nome completo" : "a razão social");
        if (tipo == TipoPessoa.PF && Textos.limpar(nomeFantasia) != null) {
            throw FalhaCadastro.campoInvalido("nomeFantasia", "Nome fantasia se aplica somente a pessoa jurídica.");
        }
        this.nomeFantasia = Textos.opcional("nomeFantasia", nomeFantasia, TAMANHO_MAXIMO_NOME);
    }

    private void aplicarComplemento(Complemento dados, Instant agora) {
        Complemento c = dados == null ? Complemento.VAZIO : dados;
        numeroCliente = Textos.opcional("numeroCliente", c.numeroCliente(), 30);
        origem = c.origem();
        concessionaria = c.concessionaria();
        Complemento.Endereco e = c.endereco() == null
                ? new Complemento.Endereco(null, null, null, null, null, null, null)
                : c.endereco();
        cep = Textos.cep("endereco.cep", e.cep());
        logradouro = Textos.opcional("endereco.logradouro", e.logradouro(), 150);
        numero = Textos.opcional("endereco.numero", e.numero(), 20);
        complemento = Textos.opcional("endereco.complemento", e.complemento(), 80);
        bairro = Textos.opcional("endereco.bairro", e.bairro(), 80);
        cidade = Textos.opcional("endereco.cidade", e.cidade(), 100);
        uf = Textos.uf("endereco.uf", e.uf());
        aplicarDadosPessoais(c.dadosPessoais(), agora);
        Complemento.Comunicacao comunicacao =
                c.comunicacao() == null ? new Complemento.Comunicacao(false, false, false) : c.comunicacao();
        relatorioEmail = comunicacao.relatorioEmail();
        relatorioWhatsapp = comunicacao.relatorioWhatsapp();
        acessoPortal = comunicacao.acessoPortal();
    }

    private void aplicarDadosPessoais(Complemento.DadosPessoais dados, Instant agora) {
        Complemento.DadosPessoais p =
                dados == null ? new Complemento.DadosPessoais(null, null, null, null, null) : dados;
        String naturalidadeLimpa = Textos.opcional("dadosPessoais.naturalidade", p.naturalidade(), 100);
        boolean informados = Stream.of(
                        p.nascimento(), p.genero(), p.estadoCivil(), p.nacionalidade(), naturalidadeLimpa)
                .anyMatch(Objects::nonNull);
        if (tipo == TipoPessoa.PJ && informados) {
            throw FalhaCadastro.campoInvalido("dadosPessoais", "Dados pessoais se aplicam somente a pessoa física.");
        }
        // Data de negócio sem fuso definido (ver arquitetura.md): o dia UTC basta para barrar datas futuras.
        LocalDate hoje = LocalDate.ofInstant(agora, ZoneOffset.UTC);
        if (p.nascimento() != null
                && (p.nascimento().isAfter(hoje) || p.nascimento().isBefore(NASCIMENTO_MINIMO))) {
            throw FalhaCadastro.campoInvalido("dadosPessoais.nascimento", "Data de nascimento inválida.");
        }
        nascimento = p.nascimento();
        genero = p.genero();
        estadoCivil = p.estadoCivil();
        nacionalidade = p.nacionalidade();
        naturalidade = naturalidadeLimpa;
    }

    /**
     * Valores do complemento como o histórico os mostra, na ordem do formulário. Endereço e dados pessoais
     * entram só para indicar que mudaram (ver {@link #CAMPOS_SEM_VALORES}).
     */
    Map<String, String> complementoParaHistorico() {
        Map<String, String> valores = new LinkedHashMap<>();
        valores.put("numeroCliente", numeroCliente);
        valores.put("origem", origem == null ? null : origem.rotulo());
        valores.put("concessionaria", concessionaria == null ? null : concessionaria.nome());
        valores.put("endereco", juntar(cep, logradouro, numero, complemento, bairro, cidade, uf));
        valores.put("nascimento", nascimento == null ? null : nascimento.toString());
        valores.put("genero", genero == null ? null : genero.name());
        valores.put("estadoCivil", estadoCivil == null ? null : estadoCivil.name());
        valores.put("nacionalidade", nacionalidade == null ? null : nacionalidade.name());
        valores.put("naturalidade", naturalidade);
        valores.put("relatorioEmail", simNao(relatorioEmail));
        valores.put("relatorioWhatsapp", simNao(relatorioWhatsapp));
        valores.put("acessoPortal", simNao(acessoPortal));
        return valores;
    }

    private static String simNao(boolean valor) {
        return valor ? "Sim" : "Não";
    }

    /** Só para comparar: nulo quando nenhuma parte foi informada. */
    private static String juntar(String... partes) {
        if (Stream.of(partes).allMatch(Objects::isNull)) {
            return null;
        }
        return String.join(
                "\u001f",
                Stream.of(partes).map(parte -> parte == null ? "" : parte).toList());
    }

    public Long getId() {
        return id;
    }

    public TipoPessoa getTipo() {
        return tipo;
    }

    public String getDocumento() {
        return documento;
    }

    public String getNome() {
        return nome;
    }

    public String getNomeFantasia() {
        return nomeFantasia;
    }

    public String getNumeroCliente() {
        return numeroCliente;
    }

    public OrigemContato getOrigem() {
        return origem;
    }

    public Concessionaria getConcessionaria() {
        return concessionaria;
    }

    public Complemento.Endereco getEndereco() {
        return new Complemento.Endereco(cep, logradouro, numero, complemento, bairro, cidade, uf);
    }

    /** {@code null} para PJ. */
    public Complemento.DadosPessoais getDadosPessoais() {
        return tipo == TipoPessoa.PF
                ? new Complemento.DadosPessoais(nascimento, genero, estadoCivil, nacionalidade, naturalidade)
                : null;
    }

    public Complemento.Comunicacao getComunicacao() {
        return new Complemento.Comunicacao(relatorioEmail, relatorioWhatsapp, acessoPortal);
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
