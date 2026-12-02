# Fidelidade ao Figma — procedimento obrigatório
Fonte da verdade: arquivo Figma "Em Conta — Protótipo", fileKey IlVXijVBwWrqfmjVX8QdDz, lido pelo MCP figma. Meta: réplica pixel a pixel. Nunca estime medidas por imagem.

1. Localizar: use get_metadata para achar cada seção pelo nome (se o emoji não bater, busque pelo texto). Antes de codar, liste TODOS os frames de cada seção (telas, estados vazio/carregando/erro, overlays, modais, painéis, toasts) com o nodeId.
2. Ler: para cada frame, get_design_context; a imagem de referência é o PNG recortado do export (seção "Cota do MCP"), nunca o get_screenshot. Siga exatamente textos, ordem dos campos, espaçamentos, larguras, ícones, estados e microcopy.
3. Construir: use só os tokens (src/app/tokens.css) e os componentes de src/shared/components. Se faltar um componente, crie-o em src/shared com todas as variantes; não crie estilo solto na página.
4. Dados: confira o contrato OpenAPI em em-conta-backend/contract. Ligue à API onde houver endpoint. Onde não houver, a UI fica completa com dados de um arquivo *.mock.ts isolado, e a lacuna vai para docs/lacunas-backend.md (frame, nodeId, endpoint necessário, campos). Não invente endpoint no código real.
5. Rotas, permissões, filtros na URL e testes seguem o padrão já usado em associados e usinas.
6. Verificar: com o Playwright MCP, capture cada estado em 1672×941 e compare com a imagem de referência do frame (o PNG em design/figma-extraido/<seção>/). Liste as diferenças (espaçamento, cor, fonte, raio, alinhamento, texto), corrija e capture de novo até zerar. Salve os pares referência | implementação em design/evidencias/<modulo>/.
7. Fechar: testes Vitest dos estados principais, npm run verify verde, commits pequenos. Termine com uma tabela: frame → rota/componente → status (fiel / divergência justificada) → lacunas de backend.

## Cota do MCP
O MCP figma tem limite de 200 chamadas por dia e 10 por minuto.

- get_metadata: uma vez por seção.
- get_design_context: uma vez por frame.
- get_screenshot: não usar. A referência visual é o PNG recortado do export vetorial:
  - design/figma-export/ tem um PDF por seção, com o nome da seção (o Windows troca ":" por "_"); cada PDF é uma página do tamanho da seção. A pasta fica fora do Git.
  - `python scripts/figma_render.py "<nome da seção ou nodeId>"` renderiza o PDF a 2x e recorta um PNG por quadro em design/figma-extraido/<seção>/, nas posições e tamanhos do get_metadata guardado no cache, com um indice.json. `--no <nodeId>` recorta um nó interno (popover, janela) e `--escala` muda a resolução. Requer PyMuPDF (`pip install pymupdf`). A pasta também fica fora do Git.
- Cache: salve o retorno de cada frame em design/figma-cache/<nodeId>.md (no nome do arquivo, troque ":" por "-", que o Windows não aceita) e reutilize esse arquivo em vez de chamar o MCP de novo. A pasta fica fora do Git (.gitignore).
- Perto do limite: pare, registre em docs/progresso-figma.md o que foi feito e o que falta, e avise o João.
