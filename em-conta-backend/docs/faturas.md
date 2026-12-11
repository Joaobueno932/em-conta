# Faturas da concessionária por UC

Primeiro recorte do domínio 09 (Faturamento): RN-FAT-02 (receber faturas Energisa por fontes
autorizadas), RN-FAT-05 (organizar dados e arquivos por UC e competência, com validação de importação)
e US-FAT-02 (importar faturas Energisa e conferir). Fontes: especificação funcional v1.3 e o protótipo
(*Em Conta — Protótipo*, telas "Financeiro — Faturas", "Importar faturas", "Possível duplicidade",
"UC não localizada" e "Inserir dados manualmente").

A fatura registrada é a **origem** da futura cobrança Em Conta. Este recorte termina no registro:
não calcula cobrança, não gera título, não confirma pagamento, não ativa o associado e não decide
aptidão de faturamento.

## Fluxo

1. Na ficha do associado, aba **Unidades consumidoras**, o operador abre **Faturas** da UC e envia o
   PDF.
2. O servidor confere o arquivo, guarda o original no armazenamento privado e abre a importação
   `AGUARDANDO_CONFERENCIA`, com o resultado das verificações.
3. Na conferência, o operador abre o original, confere ou informa os dados e confirma. O servidor
   valida de novo e registra a fatura da UC e competência (`CONFIRMADA`), ou deixa a importação
   `EM_CONFLITO` se já houver fatura para o par. A importação também pode ser descartada
   (`DESCARTADA`).

Nada é apagado: importações descartadas, em conflito e seus arquivos permanecem, com o histórico.

## O que é validado no servidor

| Verificação | Resultado |
|---|---|
| UC da rota pertence ao associado da rota | senão 404 `UC_NAO_ENCONTRADA` |
| Tipo declarado `application/pdf` e extensão `.pdf` | senão 400 `ARQUIVO_INVALIDO` |
| Tamanho (padrão 10 MB, `EMCONTA_FATURA_LIMITE_ARQUIVO`) | acima: 413 `ARQUIVO_MUITO_GRANDE` |
| Cabeçalho `%PDF-` no primeiro 1 KB, estrutura lida pelo PDFBox, sem senha de abertura | senão 400 `ARQUIVO_INVALIDO` |
| Páginas (padrão até 20, `EMCONTA_FATURA_MAXIMO_PAGINAS`) | acima: 400 `ARQUIVO_INVALIDO` |
| Camada de texto (PDF digitalizado como imagem não tem) | sem texto: 400 `ARQUIVO_INVALIDO` |
| Campo "Número da UC" da fatura (layout reconhecido) | outra UC: `ucNoDocumento = NAO_ENCONTRADA`, confirmação recusada (409 `UC_DIVERGENTE`, citando o número do campo); campo não lido ou layout não reconhecido: `NAO_IDENTIFICADA`, confirmação recusada (409 `UC_NAO_IDENTIFICADA`) até a identificação manual da UC |
| UC informada manualmente (só com `NAO_IDENTIFICADA`) | diferente da selecionada, sem os zeros à esquerda ou com a leitura tendo identificado outra UC: 409 `UC_DIVERGENTE`, nada gravado; ausente ou com caracteres inválidos: 400 `DADOS_INVALIDOS` (`ucImpressa`); UC já conferida: 409 `UC_JA_CONFERIDA` |
| Competência e valor da conta na confirmação | ausentes ou inválidos: 400 `DADOS_INVALIDOS` com `campos` |

Os limites de tamanho e páginas são técnicos e **provisórios**: os limites oficiais de importação não
foram definidos (pendência do protótipo).

**Número da UC**: a UC é conferida **só pelo campo "Número da UC"** do layout reconhecido. O número que
aparece em outro trecho (código de débito automático, avisos, boleto) não valida o vínculo. A
comparação retira apenas pontos e hífen, a única variação de formato do exemplo (`1.234.567.890-12`
corresponde a `123456789012`); zeros à esquerda e qualquer outro caractere contam (barra não é
ignorada). Importações anteriores a esta regra (V19) mantêm a conferência com que foram registradas. O
texto só existe em memória durante a leitura; nada do conteúdo é gravado no banco nem no log, só o
valor lido no campo da UC (`uc_documento`).

## Campos

Respaldados pelo protótipo (conta da concessionária e dados energéticos):

| Campo | Obrigatório | Coluna |
|---|---|---|
| Competência (mês de referência, `AAAA-MM`) | sim | `competencia CHAR(7)` |
| Valor da conta da concessionária (R$, 2 casas) | sim | `valor_conta DECIMAL(12,2)` |
| Vencimento da conta | não | `vencimento DATE` |
| Período de leitura (início e fim) | não | `leitura_inicio`, `leitura_fim DATE` |
| Consumo (kWh, até 3 casas) | não | `consumo_kwh DECIMAL(12,3)` |
| Energia compensada (kWh, até 3 casas) | não | `energia_compensada_kwh DECIMAL(12,3)` |
| Tarifa (R$/kWh, até 6 casas; M12) | não | `tarifa_kwh DECIMAL(10,6)` |

A UC e a concessionária vêm da importação. Dado não identificado fica nulo e aparece como "Não
identificado", **nunca zero**. As regras conferidas são só de formato (casas decimais, sinal, datas,
fim da leitura não anterior ao início); nenhuma regra de negócio sobre os valores foi definida.

**Origem de cada campo** (`origem_dados`): `EXTRAIDO` (igual ao extraído do documento), `CORRIGIDO`
(extraído e alterado na conferência; o valor extraído continua na importação), `INFORMADO` (não
extraído, informado na conferência) e `NAO_IDENTIFICADO`.

## Extração automática

**Layout comprovado: DANF3E da Energisa MS** (`leitura = ENERGISA_MS_DANF3E`, classe `LayoutEnergisaMs`),
com um exemplo real de outubro/2026: grupo B1 residencial, bifásico, compensação GD I, duas páginas. O
documento é reconhecido pelo título "DANF3E - DOCUMENTO AUXILIAR DA NOTA FISCAL DE ENERGIA", pela razão
social "ENERGISA MATO GROSSO DO SUL" e pelo CNPJ 15.413.826/0001-50 na página 1.

Os rótulos das caixas do cabeçalho são imagens; a ordem do texto no PDF embaralha as caixas e cola
valores vizinhos. Por isso o texto é lido em segmentos ordenados por posição e cada valor é localizado
pela posição da caixa no exemplo (tolerância de 8 pt) e aceito só no formato visto nele. Quando o mesmo
dado aparece em outro lugar do documento, as duas fontes precisam coincidir:

| Campo | Onde | Formato aceito | Conferido com |
|---|---|---|---|
| Número da UC | caixa "Número da UC" | `9.999.999.999-99` (grupos de três e dois dígitos) | — |
| Competência | caixa "REF: MÊS / ANO" | `Outubro / 2026` (nome do mês) | — |
| Valor da conta | caixa "TOTAL A PAGAR" | `R$ 191,93` (sem separador de milhar) | linha "TOTAL:" dos itens |
| Vencimento | caixa "VENCIMENTO" | `dd/mm/aaaa` | "VENCIMENTO" do boleto |
| Leitura (início e fim) | caixa "Datas de Leituras" | `dd/mm/aaaa` | "Leitura Anterior/Atual" da página 2 |
| Consumo (kWh) | item "Consumo em kWh", coluna Quant. | `279,00` | coluna Consumo kWh da tabela do medidor |
| Energia compensada (kWh) | item "Energia Atv Injetada …", coluna Quant. | `229,00` | — |
| Tarifa (R$/kWh) | item "Consumo em kWh", coluna "Preço unit (R$) com tributos" (seis casas; TUSD e TE numa linha só, como no exemplo; em duas linhas, terminadas em "TUSD" e "TE", soma os dois preços e exige quantidades iguais (amostra sintética); outras repetições viram pendência) | `1,309830` | — |

"Referência: 08/2026" da página 2 é dos indicadores de qualidade e **não** é usada como competência.

**Pendências de extração** (`pendencias`: campo → motivo): campo fora do formato comprovado, mais de um
valor na caixa, fontes divergentes ou mais de uma linha "Energia Atv Injetada" (somar não foi
demonstrado) ficam em branco e sinalizados na conferência. Campo que não consta fica em branco sem
pendência ("Não identificado"). Nada é registrado sem a confirmação do operador, que pode corrigir
qualquer campo (origem `CORRIGIDO`, com o extraído preservado na importação).

**Layout não reconhecido** (`LAYOUT_NAO_HOMOLOGADO`): nada é extraído e a UC fica `NAO_IDENTIFICADA`.
A fatura só pode ser registrada depois da identificação manual da UC.

### Identificação manual da UC

Quando a leitura não identifica o campo "Número da UC" (layout não reconhecido, ou layout reconhecido com
o campo ausente ou fora do formato), quem tem `faturas-concessionaria:importar` abre o original e informa
a UC como impressa (`POST …/importacoes/{importacaoId}/identificacao-uc`, com `versao` e `ucImpressa`).
O servidor:

- só aceita a identificação com `ucNoDocumento = NAO_IDENTIFICADA` e a importação em aberto. Se a leitura
  identificou **outra** UC (`NAO_ENCONTRADA`), nada a substitui e a confirmação continua bloqueada; se já
  identificou esta UC, a identificação é desnecessária (`UC_JA_CONFERIDA`);
- compara a UC informada com a selecionada pela mesma regra da leitura: só pontos e hífen são
  ignorados; zeros à esquerda e demais caracteres contam;
- se corresponder, grava o valor informado, o autor e o instante (`uc_informada`, `uc_informada_por`,
  `uc_informada_em`), registra o evento `UC_IDENTIFICADA_MANUALMENTE` e muda a `versao`; se não
  corresponder, nada é gravado.

A leitura original (`ucNoDocumento`, `ucDocumento`) não muda. Os dados da fatura continuam sendo
conferidos e confirmados pelo operador, e a fatura registrada traz a origem da UC em
`origem.numeroUc`: `EXTRAIDO` (campo da fatura) ou `INFORMADO` (identificação manual). Duplicidade,
conflito de competência e armazenamento do original seguem as mesmas regras.

**Testes**: `src/test/resources/faturamento/energisa-ms-danf3e-b1.tsv` é uma réplica anonimizada da
camada de texto do exemplo (posição, tamanho e texto de cada segmento; nome, endereço, CPF, UC, nota
fiscal, chave de acesso, medidor e demais identificadores trocados por fictícios; sem as imagens). O
`PdfTeste` gera o PDF a partir dela, com marcadores para a UC, o código de débito automático, o
vencimento do boleto e o total. Faturas reais nunca entram no repositório; para conferir uma localmente
(sem imprimir valores): copie-a para `target/` e rode
`LayoutEnergisaMsAmostraRealTests` com `-Dfatura.real=<caminho>`.

## Reimportação, duplicidade e conflito

| Situação | Comportamento |
|---|---|
| O mesmo arquivo (SHA-256) enviado de novo enquanto a importação está em aberto nesta UC | 200 com `repetida: true` e a mesma importação; evento `ARQUIVO_REENVIADO`; nada é duplicado |
| O mesmo arquivo já registrado como fatura (nesta ou em outra UC) | 409 `FATURA_JA_IMPORTADA` com `faturaId`, `importacaoId`, `ucId`; nada é gravado |
| Outro arquivo para UC e competência que já têm fatura | Na confirmação: 409 `CONFLITO_COMPETENCIA` com `faturaExistenteId` e `divergencias` (campo, existente, importado; lista vazia = mesmos dados). A importação fica `EM_CONFLITO` (gravado), a fatura existente **não muda** |
| Importação em conflito | Pode ser descartada ou confirmada de novo (com a nova `versao`) se a competência foi digitada errada |

Registrar a segunda via como nova versão da fatura **não está disponível**: a política de substituição
e de revisão após cobrança emitida é decisão pendente.

## Concorrência

- Importação e confirmação travam a linha da UC (`SELECT ... FOR UPDATE` pela API pública
  `UnidadesConsumidoras`), como os vínculos de usina; a confirmação trava também a importação.
- Índices únicos são a garantia final: uma fatura por UC e competência
  (`fatura_uc_competencia_uk`), um documento por fatura (`fatura_sha256_uk`) e uma importação em aberto
  por UC e arquivo (`fatura_importacao_aberta_uk`, coluna gerada).
- Confirmação e descarte exigem a `versao` lida: versão antiga é 409 `CONFLITO_CONCORRENTE`.
- Coberto por teste: quatro confirmações simultâneas da mesma competência registram uma fatura e deixam
  três importações em conflito; quatro envios simultâneos do mesmo arquivo criam uma importação; duas
  confirmações simultâneas da mesma importação registram uma fatura.

## Armazenamento e acesso ao documento

- O original vai para o armazenamento S3/MinIO dos anexos (`ARMAZENAMENTO_*`, ver
  [atendimento.md](atendimento.md)), chave `faturas-concessionaria/<uuid>`; o nome do arquivo nunca
  entra na chave. Sem armazenamento configurado: 503 `ARMAZENAMENTO_NAO_CONFIGURADO`.
- O arquivo é lido e validado **antes** de ser gravado; inválidos não chegam ao armazenamento. Se o
  registro falhar depois da gravação, o objeto é removido; se até a remoção falhar, fica um objeto sem
  referência (o log registra só o tipo da falha).
- `GET …/importacoes/{id}/arquivo` entrega o PDF em streaming, só pela UC e associado da rota
  (conhecer o id não basta), com `nosniff`, CSP restritiva, `Cache-Control: private, no-store` e nome
  higienizado.
- A leitura usa o PDFBox sem renderizar; os avisos dele (fontes, estrutura) não vão para o log.

## Rastreabilidade

`fatura_importacao` guarda arquivo (nome higienizado, tamanho, SHA-256, chave, páginas), verificações,
dados extraídos e conferidos, conflito, autor e instantes. `fatura_evento` (somente inclusão) registra
`IMPORTADA`, `ARQUIVO_REENVIADO`, `CONFLITO_DETECTADO`, `FATURA_REGISTRADA` e `DESCARTADA` com autor e
instante UTC. A conferência mostra esse histórico.

## Financeiro — Faturas (M11, V36)

Decisões provisórias de 06/12/2026 (ver decisoes-provisorias.md):

- **Lista geral** (`GET /api/v1/faturas`): junta as faturas **vigentes**, as importações em aberto e os
  arquivos de lote que não viraram importação, da mais recente. Cada linha tem duas situações
  independentes: **processamento** (`ARQUIVO`, `MANUAL`, `FALHA`) e **conferência** (`CONFERIDA`,
  `PENDENTE`, `DIVERGENCIA` — conflito com fatura registrada ou outra UC no campo — e
  `UC_NAO_LOCALIZADA`). Filtros: busca (UC, titular, nome do arquivo ou número lido), competência,
  processamento, conferência e associado.
- **Versões e segunda via**: uma importação em conflito (mesma UC e competência de uma fatura
  registrada) pode virar a nova versão (`POST …/importacoes/{id}/segunda-via`). A vigente passa a
  substituída e é preservada; a nova (versão 2, 3…) fica com a conferência **pendente**. Só uma versão é
  vigente por UC e competência (índice `fatura_vigente_uk`). O detalhe (`GET /api/v1/faturas/{id}`) traz
  todas as vias e a trilha (`fatura_registro_evento`).
- **Inserção manual** (`POST /api/v1/faturas`): numa UC cadastrada, sem arquivo; origem `MANUAL`, campos
  `INFORMADO` ou `NAO_IDENTIFICADO`. Sem energia compensada, a conferência fica pendente; com ela, quem
  digitou conferiu. Já havendo fatura vigente da UC e competência, nada é gravado
  (`FATURA_JA_REGISTRADA`): a segunda via só entra por arquivo. O documento de origem não é guardado.
- **Conferência separada** (`POST /api/v1/faturas/{id}/conferencia`, permissão nova
  `faturas-concessionaria:conferir`): a fatura pendente passa a conferida, com autor e instante. A
  confirmação de uma importação continua sendo a conferência dos dados de quem registra.
- **Reprocessamento** (`POST …/importacoes/{id}/reprocessamento`): lê de novo o original guardado da
  importação em aberto e refaz a extração e a conferência da UC pelo campo; o que o operador informou
  continua valendo só se a leitura seguir sem identificar o campo.
- **Lote** (`POST /api/v1/faturas/lotes`, até 20 PDFs): cada arquivo é tratado sozinho e tem o seu estado
  (`IMPORTADO`, `REPETIDO`, `JA_REGISTRADO`, `UC_NAO_LOCALIZADA`, `FALHA`). A UC é localizada pelo campo
  "Número da UC" no cadastro (mesma comparação da leitura); achando uma só, abre a importação dela, que
  segue para a conferência. Sem UC única, o original fica guardado e o arquivo pode ser ligado a uma UC
  (`POST …/lotes/{id}/arquivos/{arquivoId}/uc`, com `ucId` ou sem ele para localizar de novo). Arquivos
  com falha ou sem UC notificam quem enviou ("importação de fatura com erro").
- **Busca de UCs** (`GET /api/v1/faturas/ucs?busca=`), para a inserção manual e para ligar o arquivo.

## Rotas e permissões

| Método e caminho (base `/api/v1/associados/{id}/ucs/{ucId}/faturas`) | Permissão |
|---|---|
| `GET` (faturas vigentes e importações da UC) | `faturas-concessionaria:consultar` |
| `GET /importacoes/{importacaoId}`, `GET /importacoes/{importacaoId}/arquivo` | `faturas-concessionaria:consultar` |
| `POST /importacoes` (multipart `arquivo`) | `faturas-concessionaria:importar` |
| `POST /importacoes/{importacaoId}/identificacao-uc`, `…/confirmacao`, `…/segunda-via`, `…/reprocessamento`, `…/descarte` | `faturas-concessionaria:importar` |
| `GET /api/v1/faturas`, `GET /api/v1/faturas/{id}`, `GET /api/v1/faturas/ucs`, `GET /api/v1/faturas/lotes/{id}` | `faturas-concessionaria:consultar` |
| `POST /api/v1/faturas` (manual), `POST /api/v1/faturas/lotes`, `POST …/lotes/{id}/arquivos/{arquivoId}/uc` | `faturas-concessionaria:importar` |
| `POST /api/v1/faturas/{id}/conferencia` | `faturas-concessionaria:conferir` |

Pela matriz aprovada em 10/12/2026, consultar fica com Administrador, Financeiro e Gestão de créditos; importar e
conferir, com Administrador e Gestão de créditos ([seguranca.md](seguranca.md#matriz-de-perfis-aprovada-em-10122026)).

## Pendências e o que depende de uma fatura real

- **Layouts sem exemplo** (não reconhecidos, não registram): Energisa MS grupo A (A4, com demanda e
  postos ponta/fora ponta), B2 rural e B3 comercial, UC com mais de uma linha de energia injetada (GD II,
  autoconsumo remoto com mais de uma origem), fatura sem compensação, conta com valor a partir de
  R$ 1.000,00 (separador de milhar) e segunda via. Cada um precisa de um PDF original para ter as
  posições e formatos comprovados.
- XML da concessionária: o protótipo cita "PDF ou XML (sujeito à confirmação do suporte)"; sem formato
  confirmado nem exemplo, só PDF é aceito.
- Formatos e limites oficiais de importação; captura automática junto à concessionária (fonte
  autorizada).
- Revisão de cobrança já emitida quando chega uma segunda via (depende do M12); critérios de
  divergência que bloqueiam a cobrança (ex.: endereço da UC).
- ~~Aptidão de faturamento e cálculo da cobrança (DP-11)~~: M12, só modelo Associação (ver cobrancas.md). GDI/GDII segue em aberto.
