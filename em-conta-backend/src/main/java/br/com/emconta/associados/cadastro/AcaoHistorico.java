package br.com.emconta.associados.cadastro;

/** Ações registradas no histórico do associado, agrupadas pela categoria usada no filtro da tela. */
public enum AcaoHistorico {
    ASSOCIADO_CADASTRADO(CategoriaHistorico.CADASTRO),
    ASSOCIADO_ALTERADO(CategoriaHistorico.CADASTRO),
    CONTATO_ADICIONADO(CategoriaHistorico.CONTATOS),
    CONTATO_ALTERADO(CategoriaHistorico.CONTATOS),
    CONTATO_REMOVIDO(CategoriaHistorico.CONTATOS),
    UC_CADASTRADA(CategoriaHistorico.UNIDADES_CONSUMIDORAS),
    UC_ALTERADA(CategoriaHistorico.UNIDADES_CONSUMIDORAS),
    DOCUMENTO_ENVIADO(CategoriaHistorico.DOCUMENTOS),
    DOCUMENTO_REMOVIDO(CategoriaHistorico.DOCUMENTOS),
    /** Documento marcado ou desmarcado como visível ao cliente no app/portal. */
    DOCUMENTO_VISIBILIDADE_CLIENTE(CategoriaHistorico.DOCUMENTOS),
    /** Mudança de situação do ciclo (aguardando ativação, ativo, inativo, benemérito). */
    SITUACAO_ALTERADA(CategoriaHistorico.CADASTRO),
    /** Desconto, investidor, negativação ou marca "Descadastrar". */
    DADOS_COMERCIAIS_ALTERADOS(CategoriaHistorico.CADASTRO),
    /** Criado ou atualizado pela importação do GDASH. */
    IMPORTADO_GDASH(CategoriaHistorico.CADASTRO);

    private final CategoriaHistorico categoria;

    AcaoHistorico(CategoriaHistorico categoria) {
        this.categoria = categoria;
    }

    public CategoriaHistorico categoria() {
        return categoria;
    }

    public enum CategoriaHistorico {
        CADASTRO,
        CONTATOS,
        UNIDADES_CONSUMIDORAS,
        DOCUMENTOS
    }
}
