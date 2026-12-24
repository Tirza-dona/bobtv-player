# Central de listas BOB-TV: junta as FONTES suas, tira duplicado, publica lista.m3u
import pathlib
import urllib.request

base = pathlib.Path(__file__).resolve().parent

def ler_fontes():
    urls = []
    for linha in (base / "FONTES.txt").read_text(encoding="utf-8").splitlines():
        linha = linha.strip()
        if linha and not linha.startswith("#"):
            urls.append(linha)
    return urls

def baixar(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 BOB-TV-Central"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read().decode("utf-8", "replace")

def main():
    vistos = set()
    saida = ["#EXTM3U"]
    for url in ler_fontes():
        try:
            texto = baixar(url)
        except Exception as e:
            print("FALHOU", url, e)
            continue
        pendente = ""
        for linha in texto.splitlines():
            linha = linha.strip()
            if linha.startswith("#EXTINF"):
                pendente = linha
            elif linha and not linha.startswith("#") and linha not in vistos:
                vistos.add(linha)
                if pendente:
                    saida.append(pendente)
                saida.append(linha)
                pendente = ""
    (base / "lista.m3u").write_text("\n".join(saida) + "\n", encoding="utf-8")
    print("canais na lista:", len(vistos))

if __name__ == "__main__":
    main()
