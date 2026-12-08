package br.com.emconta.portal.web;

import br.com.emconta.integracoes.ArmazenamentoObjetos;
import br.com.emconta.portal.nucleo.ContasCliente.ClienteAtual;
import br.com.emconta.portal.nucleo.FalhaCliente;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Apoio dos controllers da API do cliente: a pessoa autenticada e a entrega de arquivos. */
final class Cliente {

    private Cliente() {}

    static ClienteAtual atual() {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao == null || !(autenticacao.getPrincipal() instanceof ClienteAtual cliente)) {
            throw FalhaCliente.naoAutenticado("NAO_AUTENTICADO", "Entre para continuar.");
        }
        return cliente;
    }

    /** Associado ativo (o filtro já barrou a requisição sem associado nas rotas de dados). */
    static long associado() {
        Long associado = atual().associadoId();
        if (associado == null) {
            throw FalhaCliente.conflito("ASSOCIADO_NAO_SELECIONADO", "Escolha o associado que você quer acompanhar.");
        }
        return associado;
    }

    static String ip(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    /** PDF em memória, com cabeçalhos que impedem cache compartilhado e interpretação como outro tipo. */
    static ResponseEntity<byte[]> pdf(byte[] conteudo, String nome) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(nome, StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(conteudo);
    }

    /** Arquivo do armazenamento em streaming, com tipo fixo, {@code nosniff} e CSP restritiva. */
    static void arquivo(HttpServletResponse resposta, ArmazenamentoObjetos.Objeto objeto, String mime, String nome)
            throws IOException {
        try (objeto) {
            resposta.setStatus(HttpStatus.OK.value());
            resposta.setContentType(mime);
            if (objeto.tamanho() >= 0) {
                resposta.setContentLengthLong(objeto.tamanho());
            }
            resposta.setHeader("X-Content-Type-Options", "nosniff");
            resposta.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
            resposta.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
            resposta.setHeader(
                    HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment()
                            .filename(nome == null ? "arquivo" : nome, StandardCharsets.UTF_8)
                            .build()
                            .toString());
            objeto.conteudo().transferTo(resposta.getOutputStream());
        }
    }
}
