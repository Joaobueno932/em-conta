package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.plataforma.auditoria.FonteAuditoria;
import br.com.emconta.plataforma.auditoria.FonteAuditoria.Filtro;
import br.com.emconta.plataforma.auditoria.FonteAuditoria.Registro;
import br.com.emconta.plataforma.auditoria.FonteAuditoria.Tipo;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Auditoria unificada (decisão provisória de 06/12/2026): segurança, configurações e cadastro numa consulta só,
 * filtrável por tipo. Cada módulo publica a sua {@link FonteAuditoria}; aqui as fontes escolhidas são juntadas pela
 * data, da mais recente para a mais antiga. Para a página n, cada fonte entrega os (n + 1) × tamanho mais recentes,
 * por isso a paginação vai até {@link #REGISTROS_NAVEGAVEIS} registros (o total continua exato).
 */
@Service
public class AuditoriaUnificada {

    public static final int REGISTROS_NAVEGAVEIS = 5_000;

    private static final Comparator<Registro> RECENTES = Comparator.comparing(Registro::ocorridoEm)
            .thenComparing(Registro::tipo)
            .thenComparingLong(Registro::id)
            .reversed();

    private final List<FonteAuditoria> fontes;

    AuditoriaUnificada(List<FonteAuditoria> fontes) {
        this.fontes = fontes;
    }

    @Transactional(readOnly = true)
    public Page<Registro> listar(Tipo tipo, Filtro filtro, int pagina, int tamanho) {
        int limite = Math.min((pagina + 1) * tamanho, REGISTROS_NAVEGAVEIS);
        List<FonteAuditoria> escolhidas =
                fontes.stream().filter(f -> tipo == null || f.tipo() == tipo).toList();
        long total = escolhidas.stream().mapToLong(f -> f.contar(filtro)).sum();
        List<Registro> itens = escolhidas.stream()
                .flatMap(f -> f.recentes(filtro, limite).stream())
                .sorted(RECENTES)
                .skip((long) pagina * tamanho)
                .limit(tamanho)
                .toList();
        return new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total);
    }
}
