package br.com.emconta.documentos;

import br.com.emconta.documentos.nucleo.ModelosDocumento;
import br.com.emconta.documentos.nucleo.PreviaDocumento;
import br.com.emconta.documentos.nucleo.TextoDocumento;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * API pública para outros módulos (hoje: contratos) gerarem o documento real a partir da versão disponível de um
 * modelo, com os valores dos campos do catálogo. O PDF não é guardado aqui; quem gera guarda e preserva a versão
 * usada.
 */
@Component
public class GeracaoDocumentos {

    public enum Tipo {
        ADESAO,
        ADITIVO,
        CANCELAMENTO,
        AVISO_INADIMPLENCIA
    }

    /** {@code tipoAviso}: só no aviso de inadimplência (nome do aviso da régua, ex.: AVISO_PROTESTO); senão nulo. */
    public record Modelo(long id, String nome, Tipo tipo, int versao, String tipoAviso) {}

    public record Gerado(Modelo modelo, byte[] pdf) {}

    /** Texto simples (e-mail) da versão disponível: assunto e corpo já preenchidos. */
    public record Texto(Modelo modelo, String assunto, String corpo) {}

    /** Modelos do tipo com versão disponível, por nome. */
    @Transactional(readOnly = true)
    public List<Modelo> disponiveis(Tipo tipo) {
        return modelos
                .listar(
                        null,
                        ModelosDocumento.Tipo.valueOf(tipo.name()),
                        ModelosDocumento.FiltroSituacao.DISPONIVEL,
                        0,
                        200)
                .getContent()
                .stream()
                .map(r -> new Modelo(
                        r.id(),
                        r.nome(),
                        tipo,
                        r.versaoDisponivel(),
                        r.tipoAviso() == null ? null : r.tipoAviso().name()))
                .toList();
    }

    /** Assunto e corpo em texto simples, da versão disponível do modelo, com os valores informados. */
    @Transactional(readOnly = true)
    public Texto texto(long modeloId, Map<String, String> valores, List<Map<String, String>> ucs) {
        Modelo modelo = disponivel(modeloId)
                .orElseThrow(() -> new IllegalStateException("Modelo sem versão disponível: " + modeloId));
        ModelosDocumento.Versao versao = modelos.versao(modeloId, modelo.versao());
        TextoDocumento.Texto t = TextoDocumento.texto(modelo.nome(), versao.blocos(), valores, ucs);
        return new Texto(modelo, t.assunto(), t.corpo());
    }

    private final ModelosDocumento modelos;
    private final PreviaDocumento renderizador;

    GeracaoDocumentos(ModelosDocumento modelos, PreviaDocumento renderizador) {
        this.modelos = modelos;
        this.renderizador = renderizador;
    }

    /** Modelo com a versão disponível; vazio se não houver modelo ou versão disponível. */
    @Transactional(readOnly = true)
    public java.util.Optional<Modelo> disponivel(long modeloId) {
        try {
            ModelosDocumento.Modelo m = modelos.modelo(modeloId);
            return m.resumo().versaoDisponivel() == null
                    ? java.util.Optional.empty()
                    : java.util.Optional.of(new Modelo(
                            m.resumo().id(),
                            m.resumo().nome(),
                            Tipo.valueOf(m.resumo().tipo().name()),
                            m.resumo().versaoDisponivel(),
                            m.resumo().tipoAviso() == null
                                    ? null
                                    : m.resumo().tipoAviso().name()));
        } catch (RuntimeException naoEncontrado) {
            return java.util.Optional.empty();
        }
    }

    /** Gera o PDF da versão disponível do modelo com os valores informados (chave do campo → texto). */
    @Transactional(readOnly = true)
    public Gerado gerar(long modeloId, String titulo, Map<String, String> valores, List<Map<String, String>> ucs) {
        Modelo modelo = disponivel(modeloId)
                .orElseThrow(() -> new IllegalStateException("Modelo sem versão disponível: " + modeloId));
        ModelosDocumento.Versao versao = modelos.versao(modeloId, modelo.versao());
        return new Gerado(modelo, renderizador.documento(titulo, versao.blocos(), valores, ucs));
    }
}
