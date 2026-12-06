package br.com.emconta.documentos.nucleo;

import br.com.emconta.documentos.CampoDocumento;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bloco do documento: {@code TITULO} e {@code PARAGRAFO} têm texto, que pode ter campos {@code {{chave}}}; {@code UCS}
 * é a tabela repetível de UCs, uma linha por UC, com as colunas escolhidas entre os campos do grupo de UCs.
 */
public record Bloco(Tipo tipo, String texto, List<String> colunas) {

    public enum Tipo {
        TITULO,
        PARAGRAFO,
        UCS
    }

    static final int MAXIMO_BLOCOS = 300;
    static final int MAXIMO_TITULO = 300;
    static final int MAXIMO_PARAGRAFO = 10_000;
    static final Pattern CAMPO = Pattern.compile("\\{\\{\\s*([a-z0-9_]+)\\s*}}");

    /** Confere a estrutura; campos desconhecidos são permitidos no rascunho e só barram a disponibilização. */
    public static List<Bloco> validar(List<Bloco> blocos) {
        if (blocos == null || blocos.isEmpty()) {
            throw FalhaDocumento.campoInvalido("blocos", "O documento precisa de ao menos um bloco.");
        }
        if (blocos.size() > MAXIMO_BLOCOS) {
            throw FalhaDocumento.campoInvalido("blocos", "Use no máximo " + MAXIMO_BLOCOS + " blocos.");
        }
        List<Bloco> limpos = new ArrayList<>();
        for (int i = 0; i < blocos.size(); i++) {
            Bloco b = blocos.get(i);
            String campo = "blocos." + i;
            if (b == null || b.tipo() == null) {
                throw FalhaDocumento.campoInvalido(campo, "Informe o tipo do bloco.");
            }
            switch (b.tipo()) {
                case TITULO, PARAGRAFO -> {
                    String texto = b.texto() == null ? "" : b.texto().strip();
                    int maximo = b.tipo() == Tipo.TITULO ? MAXIMO_TITULO : MAXIMO_PARAGRAFO;
                    if (texto.length() > maximo) {
                        throw FalhaDocumento.campoInvalido(campo, "Use no máximo " + maximo + " caracteres.");
                    }
                    limpos.add(new Bloco(b.tipo(), texto, null));
                }
                case UCS -> {
                    List<String> colunas = b.colunas() == null ? List.of() : b.colunas();
                    if (colunas.isEmpty() || colunas.size() > 8) {
                        throw FalhaDocumento.campoInvalido(campo, "Escolha de 1 a 8 colunas para a tabela de UCs.");
                    }
                    for (String coluna : colunas) {
                        boolean valida = CampoDocumento.porChave(coluna)
                                .filter(c -> c.grupo() == CampoDocumento.Grupo.UCS
                                        || c.grupo() == CampoDocumento.Grupo.CONDICOES)
                                .isPresent();
                        if (!valida) {
                            throw FalhaDocumento.campoInvalido(
                                    campo, "Coluna da tabela de UCs fora do catálogo de campos.");
                        }
                    }
                    limpos.add(new Bloco(Tipo.UCS, null, List.copyOf(colunas)));
                }
            }
        }
        return limpos;
    }

    /** Chaves usadas no texto que não estão no catálogo (ex.: digitadas à mão). */
    public static Set<String> camposDesconhecidos(List<Bloco> blocos) {
        Set<String> desconhecidos = new LinkedHashSet<>();
        for (Bloco b : blocos) {
            if (b.texto() == null) {
                continue;
            }
            Matcher m = CAMPO.matcher(b.texto());
            while (m.find()) {
                if (CampoDocumento.porChave(m.group(1)).isEmpty()) {
                    desconhecidos.add(m.group(1));
                }
            }
        }
        return desconhecidos;
    }
}
