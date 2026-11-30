# Importação dos dados municipais

Scripts e fontes que geraram a migration `V5__dados_das_cidades.sql` (cidades, rotas,
coletas e os 947 bairros) e o relatório `docs/levantamento-dados-municipais.md`.

Servem para **conferir** de onde veio cada dado e para **refazer a importação** quando
uma prefeitura publicar dados novos. A V5 já foi aplicada nos bancos: dados novos entram
sempre numa **nova** migration (`V7__...`), nunca editando a V5.

| Arquivo | Conteúdo |
|---|---|
| `fontes/goiania.json` | Linhas do PDF da Comurg extraídas pela posição das colunas: `[bairro, freq. orgânica, turno orgânica, freq. seletiva, turno seletiva, página, y]`. Só as colunas da coleta seletiva são usadas. |
| `fontes/trindade.txt` | Texto original de Trindade (coleta diurna e noturna por dia da semana). |
| `dados_fontes.py` | Transcrição fiel das imagens de Aparecida de Goiânia e Senador Canedo. |
| `levantamento.py` | Leitura, normalização e análise (bairros repetidos, dois turnos, nomes parecidos). |
| `gerar_dados_cidades.py` | Gera a V5 e o relatório de levantamento. |

## Como gerar

```bash
cd docs/importacao
python3 gerar_dados_cidades.py . ../..
```

O primeiro argumento é a pasta com as fontes (esta), e o segundo é a raiz do repositório.
O script sobrescreve a V5 e o relatório. Use isso só para **conferir** (o `git diff` deve
ficar vazio). Para dados novos, copie a saída para uma nova migration e restaure a V5.

O teste `ImportacaoColetaPorCidadeTest` confere a V5 gerada: quantidade de bairros por
cidade, bairro sem repetição na cidade, bairro só em rota da própria cidade, dias e turnos
válidos e a faixa dos turnos de cada cidade.

`levantamento.py`, executado sozinho, grava `consolidado.json` nesta pasta para análise.
Esse arquivo é ignorado pelo Git.
