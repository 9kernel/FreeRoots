# Avaliação de modelos

Ainda não há medições locais de latência, RAM, energia ou precisão para BioCLIP no Android. Os resultados publicados nas fichas e artigos dependem dos conjuntos de avaliação dos autores e não representam uma validação do FreeRoots.

A avaliação deve fixar revisão e hash dos pesos, pré-processamento, conjunto de nomes e dispositivo. Separar imagens por observação e, quando possível, por local e data. Verificar sobreposição com treinamento. Incluir árvores tropicais, ornamentais, introduzidas e mudas de diferentes continentes, com imagens licenciadas e atribuições.

Comparar top-1 e top-5 por espécie, gênero e região, incluindo taxa de abstenção e espécies fora do catálogo. Medir tempo de inicialização, latência fria e quente, pico de memória, tamanho, energia e falhas. Repetir com os mesmos dados antes e depois de quantizar. Uma conversão só será habilitada após comparação numérica e ensaio em aparelhos modestos.

O benchmark de estação de trabalho registra inicialização, latências de inferência, pico de RSS nas unidades da plataforma, top-1 e top-5 dos táxons presentes e resultados por região. Compare os relatórios com o comando `compare`. O processo precisa ser repetido em Android para medir energia, operadores, memória e estabilidade. O ambiente desta execução não dispõe de PyTorch, OpenCLIP, ONNX Runtime ou de um conjunto de imagens licenciado para avaliação. A conversão, quantização, geração de embeddings e inferência real permanecem sem validação. Os testes locais das ferramentas cobrem apenas catálogo e integridade.
