"""Recorta um PNG por quadro a partir do PDF vetorial de uma seção do Figma.

O PDF exportado de cada seção (design/figma-export/<nome da seção>.pdf) tem uma única página do
tamanho da seção. As posições e os tamanhos dos quadros vêm do get_metadata guardado no cache
(design/figma-cache/), então a imagem de referência sai sem gastar get_screenshot do MCP figma.

    python scripts/figma_render.py "⚡ Usinas — Listagem"
    python scripts/figma_render.py 199:41694 --no 200:45558 --escala 3

Saída: design/figma-extraido/<seção>/<quadro> (<nodeId>).png e um indice.json com nodeId, nome,
posição e tamanho de cada recorte. Requer PyMuPDF (pip install pymupdf).
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

import pymupdf

RAIZ = Path(__file__).resolve().parent.parent
CACHE = RAIZ / "design" / "figma-cache"
EXPORTS = RAIZ / "design" / "figma-export"
SAIDA = RAIZ / "design" / "figma-extraido"

# O Windows não aceita estes caracteres em nomes de arquivo; o export do Figma troca por "_".
PROIBIDOS = re.compile(r'[<>:"/\\|?*]')


def nome_de_arquivo(nome: str) -> str:
    return PROIBIDOS.sub("_", nome).strip()


def ler_metadados(arquivo: Path) -> ET.Element | None:
    """Lê o XML do get_metadata, ignorando o texto que o MCP acrescenta depois dele."""
    texto = arquivo.read_text(encoding="utf-8")
    inicio = re.search(r"<(canvas|section|frame)\b", texto)
    if not inicio:
        return None
    raiz = inicio.group(1)
    fim = texto.rfind(f"</{raiz}>")
    if fim < 0:
        return None
    xml = texto[inicio.start() : fim + len(raiz) + 3]
    xml = re.sub(r"&(?!amp;|lt;|gt;|quot;|apos;|#)", "&amp;", xml)
    return ET.fromstring(xml)


def achar_secao(alvo: str, arquivos: list[Path]) -> tuple[ET.Element, Path]:
    def normal(nome: str) -> str:
        return re.sub(r"[^\w—:·-]+", " ", nome, flags=re.UNICODE).strip().casefold()

    for arquivo in arquivos:
        raiz = ler_metadados(arquivo)
        if raiz is None:
            continue
        for secao in raiz.iter("section"):
            if secao.get("id") == alvo or normal(secao.get("name", "")) == normal(alvo):
                return secao, arquivo
    sys.exit(f"Seção não encontrada nos metadados: {alvo}")


def achar_pdf(secao: ET.Element, pasta: Path) -> Path:
    """Escolhe o PDF da seção; com nomes repetidos ("…-1.pdf"), o que tem o tamanho dela."""
    base = nome_de_arquivo(secao.get("name", ""))
    candidatos = sorted(pasta.glob(f"{glob_literal(base)}*.pdf"))
    candidatos = [c for c in candidatos if re.fullmatch(rf"{re.escape(base)}(-\d+)?", c.stem)]
    if not candidatos:
        sys.exit(f"PDF não encontrado em {pasta}: {base}.pdf")
    largura, altura = float(secao.get("width", 0)), float(secao.get("height", 0))
    for pdf in candidatos:
        with pymupdf.open(pdf) as doc:
            pagina = doc[0].rect
        if abs(pagina.width - largura) < 2 and abs(pagina.height - altura) < 2:
            return pdf
    print(f"Aviso: nenhum PDF tem o tamanho da seção ({largura:.0f}×{altura:.0f}); usando {candidatos[0].name}")
    return candidatos[0]


def glob_literal(texto: str) -> str:
    return re.sub(r"([\[\]*?])", r"[\1]", texto)


def recortes(secao: ET.Element, nos: list[str]) -> list[dict]:
    """Quadros filhos diretos da seção ou, com --no, os nós pedidos em qualquer profundidade."""

    def caixa(no: ET.Element, x0: float, y0: float) -> dict:
        return {
            "nodeId": no.get("id"),
            "nome": no.get("name", ""),
            "x": x0 + float(no.get("x", 0)),
            "y": y0 + float(no.get("y", 0)),
            "largura": float(no.get("width", 0)),
            "altura": float(no.get("height", 0)),
        }

    if not nos:
        return [caixa(filho, 0, 0) for filho in secao if filho.tag == "frame"]

    achados: list[dict] = []

    def percorrer(no: ET.Element, x0: float, y0: float) -> None:
        for filho in no:
            atual = caixa(filho, x0, y0)
            if filho.get("id") in nos:
                achados.append(atual)
            percorrer(filho, atual["x"], atual["y"])

    percorrer(secao, 0, 0)
    faltando = set(nos) - {a["nodeId"] for a in achados}
    if faltando:
        sys.exit(f"Nós fora da seção: {', '.join(sorted(faltando))}")
    return achados


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("secao", help="nome da seção (como no Figma) ou nodeId")
    parser.add_argument("--no", action="append", default=[], help="nodeId a recortar (repetível)")
    parser.add_argument("--metadados", type=Path, help="arquivo do get_metadata (padrão: o cache)")
    parser.add_argument("--pdfs", type=Path, default=EXPORTS)
    parser.add_argument("--saida", type=Path, default=SAIDA)
    parser.add_argument("--escala", type=float, default=2)
    args = parser.parse_args()

    arquivos = [args.metadados] if args.metadados else sorted(CACHE.glob("*.md"))
    secao, origem = achar_secao(args.secao, arquivos)
    pdf = achar_pdf(secao, args.pdfs)
    destino = args.saida / nome_de_arquivo(secao.get("name", ""))
    destino.mkdir(parents=True, exist_ok=True)

    arquivo_indice = destino / "indice.json"
    anteriores = []
    if arquivo_indice.exists():
        anteriores = json.loads(arquivo_indice.read_text(encoding="utf-8")).get("quadros", [])

    indice = []
    with pymupdf.open(pdf) as doc:
        pagina = doc[0]
        matriz = pymupdf.Matrix(args.escala, args.escala)
        for r in recortes(secao, args.no):
            area = pymupdf.Rect(r["x"], r["y"], r["x"] + r["largura"], r["y"] + r["altura"])
            arquivo = f"{nome_de_arquivo(r['nome'])} ({r['nodeId'].replace(':', '-')}).png"
            pagina.get_pixmap(matrix=matriz, clip=area, alpha=False).save(destino / arquivo)
            indice.append({**r, "arquivo": arquivo})
            print(arquivo)

    # Recortes avulsos (--no) se somam aos que já estavam no índice.
    novos = {r["nodeId"] for r in indice}
    quadros = [q for q in anteriores if q["nodeId"] not in novos] + indice
    resumo = {
        "secao": secao.get("name"),
        "nodeId": secao.get("id"),
        "pdf": pdf.name,
        "metadados": origem.name,
        "quadros": quadros,
    }
    arquivo_indice.write_text(json.dumps(resumo, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"{len(indice)} recorte(s) em {destino}")


if __name__ == "__main__":
    main()
