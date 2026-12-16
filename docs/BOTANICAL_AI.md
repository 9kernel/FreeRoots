# Identificação botânica local

A identificação por fotografia é uma capacidade experimental em avaliação. O aplicativo principal não inclui modelos nem envia imagens a um serviço de identificação. A pesquisa manual e o catálogo GBIF existentes continuam disponíveis.

## Opções avaliadas

[BioCLIP 2](https://huggingface.co/imageomics/bioclip-2) usa ViT-L/14 e [BioCLIP 2.5 Huge](https://huggingface.co/imageomics/bioclip-2.5-vith14) usa ViT-H/14. São codificadores de imagens e texto treinados com dados amplos de organismos. A cobertura de treinamento não garante identificação confiável de cada espécie. As fichas informam distribuição desigual de táxons. O [código oficial](https://github.com/Imageomics/bioclip-2) descreve o treinamento e a avaliação.

Uma [conversão de terceiros](https://huggingface.co/Valen-Peregrine/bioclip-2.5-tflite) fornece uma torre visual TFLite e pacotes de nomes para outros grupos de organismos. Os pacotes de ordens de polinizadores não formam um catálogo mundial de árvores. A licença declarada e o hash não comprovam equivalência numérica nem desempenho em Android.

## Arquitetura proposta

Separar o codificador visual, o índice de vetores e os metadados taxonômicos. Vincular cada índice à revisão e ao pré-processamento exatos do modelo. Nome científico, identificador, fonte, licença, versão e sinônimos devem acompanhar cada táxon. A localização opcional pode ordenar sugestões e nunca excluir espécies introduzidas.

A inferência deve produzir sugestões com similaridade, sem apresentá-la como probabilidade calibrada. A escolha do usuário é necessária para alterar uma árvore. Antes de habilitar downloads, validar tamanho, SHA-256, licença, espaço e compatibilidade. Não há modelo aprovado para distribuição pelo aplicativo nesta etapa.

## Experimento isolado

A arquitetura experimental está em `core/.../BotanicalIdentification.kt`. O índice exige revisão e pré-processamento iguais, normaliza vetores e mantém a distribuição apenas como desempate. O aplicativo não registra um provedor de inferência e não oferece downloads de modelos.

As ferramentas em `tools/botanical-poc` permitem obter pesos oficiais fixados, validar SHA-256, exportar a torre visual para ONNX, quantizar, construir um catálogo com atribuição, gerar embeddings de texto e comparar relatórios. Dependem de bibliotecas opcionais de estação de trabalho. Nenhuma integra o APK.

```bash
python3 -m venv /tmp/freeroots-botany-venv
source /tmp/freeroots-botany-venv/bin/activate
pip install -r tools/botanical-poc/requirements.txt
python tools/botanical-poc/poc.py fetch bioclip2 /tmp/bioclip2
python tools/botanical-poc/poc.py catalog taxa-input.tsv /tmp/taxa.tsv
python tools/botanical-poc/poc.py convert /tmp/bioclip2 /tmp/visual.onnx
python tools/botanical-poc/poc.py quantize /tmp/visual.onnx /tmp/visual-int8.onnx
python tools/botanical-poc/poc.py embed /tmp/bioclip2 /tmp/taxa.tsv /tmp/embeddings.npz
python tools/botanical-poc/poc.py benchmark bioclip2 /tmp/visual.onnx /tmp/taxa.tsv /tmp/embeddings.npz images.tsv /tmp/before.json
python tools/botanical-poc/poc.py benchmark bioclip2 /tmp/visual-int8.onnx /tmp/taxa.tsv /tmp/embeddings.npz images.tsv /tmp/after.json
python tools/botanical-poc/poc.py compare /tmp/before.json /tmp/after.json
python -m unittest discover -s tools/botanical-poc -p 'test_*.py'
```

O TSV de táxons exige as colunas `taxon_id`, `scientific`, `family`, `genus`, `synonyms`, `common`, `distribution`, `source`, `license` e `version`. O TSV de imagens exige `path`, `taxon_id`, `region`, `source`, `license` e `observation_id`. Os caminhos são relativos ao manifesto de imagens. Use conjuntos licenciados e separados por observação. Preserve todos os arquivos auxiliares gerados pelo ONNX junto do modelo e valide seus hashes antes de distribuir. A exportação de modelos maiores pode exigir memória adicional e ajustes para dados externos do ONNX. As versões das dependências são um ponto de partida para reprodução e ainda precisam de validação integral no ambiente de experimentação.
