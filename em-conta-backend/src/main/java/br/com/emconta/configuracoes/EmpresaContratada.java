package br.com.emconta.configuracoes;

import br.com.emconta.configuracoes.nucleo.Empresas;
import org.springframework.stereotype.Component;

/** API pública: razão social e CNPJ (formatado) da empresa, para os documentos gerados por outros módulos. */
@Component
public class EmpresaContratada {

    public record Dados(String razaoSocial, String cnpj) {}

    private final Empresas empresas;

    EmpresaContratada(Empresas empresas) {
        this.empresas = empresas;
    }

    public Dados dados() {
        Empresas.Dados d = empresas.obter().dados();
        String cnpj = d.cnpj();
        return new Dados(
                d.razaoSocial(),
                cnpj == null || cnpj.length() != 14
                        ? cnpj
                        : cnpj.substring(0, 2) + "." + cnpj.substring(2, 5) + "." + cnpj.substring(5, 8) + "/"
                                + cnpj.substring(8, 12) + "-" + cnpj.substring(12));
    }
}
