package br.com.emconta.associados;

import br.com.emconta.associados.cadastro.ClassificacaoUcCadastro;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * API pública da classificação tarifária da UC para os outros módulos: o lote por planilha (importação) e a fatura lida
 * (faturamento). A fatura só preenche a classificação vazia; divergência abre pendência no associado.
 */
@Component
public class ClassificacoesUc {

    /** O que a fatura lida fez na classificação da UC. */
    public enum ResultadoFatura {
        PREENCHIDA,
        IGUAL,
        DIVERGENTE
    }

    private final ClassificacaoUcCadastro cadastro;

    ClassificacoesUc(ClassificacaoUcCadastro cadastro) {
        this.cadastro = cadastro;
    }

    public Optional<ClassificacaoTarifaria> classificacao(long ucId) {
        return cadastro.classificacao(ucId);
    }

    /** Lote: grava a informada, mesmo que a UC já tenha outra. @return true se mudou */
    public boolean definir(long autor, long ucId, ClassificacaoTarifaria classificacao) {
        return cadastro.definir(autor, ucId, classificacao);
    }

    /** Classificação lida numa fatura da UC, na competência {@code AAAA-MM}. */
    public ResultadoFatura conferirPelaFatura(long autor, long ucId, ClassificacaoTarifaria lida, String competencia) {
        return ResultadoFatura.valueOf(
                cadastro.conferirPelaFatura(autor, ucId, lida, competencia).name());
    }
}
