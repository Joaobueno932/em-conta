# Fidelidade ao Figma — procedimento obrigatório
Fonte da verdade: arquivo Figma "Em Conta — Protótipo", fileKey IlVXijVBwWrqfmjVX8QdDz, lido pelo MCP do Figma. Meta: réplica pixel a pixel. Nunca estime medidas por imagem.

1. Localizar: use get_metadata para achar cada seção pelo nome (se o emoji não bater, busque pelo texto). Antes de codar, liste TODOS os frames de cada seção (telas, estados vazio/carregando/erro, overlays, modais, painéis, toasts) com o nodeId.
2. Ler: para cada frame, get_design_context + get_screenshot. Siga exatamente textos, ordem dos campos, espaçamentos, larguras, ícones, estados e microcopy.
3. Construir: use só os tokens (src/app/tokens.css) e os componentes de src/shared/components. Se faltar um componente, crie-o em src/shared com todas as variantes; não crie estilo solto na página.
4. Dados: confira o contrato OpenAPI em em-conta-backend/contract. Ligue à API onde houver endpoint. Onde não houver, a UI fica completa com dados de um arquivo *.mock.ts isolado, e a lacuna vai para docs/lacunas-backend.md (frame, nodeId, endpoint necessário, campos). Não invente endpoint no código real.
5. Rotas, permissões, filtros na URL e testes seguem o padrão já usado em associados e usinas.
6. Verificar: com o Playwright MCP, capture cada estado em 1672×941 e compare com o get_screenshot do frame. Liste as diferenças (espaçamento, cor, fonte, raio, alinhamento, texto), corrija e capture de novo até zerar. Salve os pares referência | implementação em design/evidencias/<modulo>/.
7. Fechar: testes Vitest dos estados principais, npm run verify verde, commits pequenos. Termine com uma tabela: frame → rota/componente → status (fiel / divergência justificada) → lacunas de backend.
