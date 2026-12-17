# Plano de testes da V2

- Executar `scripts/test.sh --connected`, `scripts/lint.sh` e `scripts/validate-translations.sh`.
- Verificar migrações de todas as versões anteriores, preservação de UUIDs e histórico, e ida e volta de backup e exportação.
- Cobrir cadastro sem espécie ou GPS, distinção de observação e plantio, prevenção de duplicação e retomada de sessão.
- Cobrir notas vazias, texto, fotos e áudio, cancelamento e recuperação de falhas de mídia.
- Verificar tipos de evento, conversão de unidades, regas retrospectivas, correções, recorrências e conclusão duplicada.
- Verificar calendário em viradas de mês e ano, fusos horários, filtros e paginação.
- Verificar permissões negadas, ausência de rede, arquivos inválidos e limites de armazenamento.
- Exercitar navegação e estado após rotação, RTL, tema escuro, fontes ampliadas e leitores de tela.
- Verificar integridade e licenças antes de disponibilizar qualquer modelo. Registrar métricas somente quando medidas.

## Cobertura automatizada nesta revisão

- Testes JVM cobrem geodesia, unidades, recorrência, rotas e o índice botânico experimental.
- Testes Room cobrem migrações de 1, 2 e 3 para 4, vínculos de grupos, correções, valores desconhecidos, recorrência, exportação com privacidade e backup criptografado.
- Testes de anexos cobrem gravação, falha compensada, reenvio idempotente e mídia herdada por correções. A sessão de plantio testa retomada com identificador pendente.
- Testes de interface verificam navegação principal, cadastro, regiões offline e ajuda. O teste de escala usa dados sintéticos em uma base temporária.
- As ferramentas Python têm testes de catálogo, integridade e validação de código de versão. Não há credenciais reais nesses testes.

## Verificação manual pendente

Testar TalkBack, teclado, fontes ampliadas, RTL, rotação, contraste e telas pequenas em aparelhos físicos. Exercitar GPS negado ou indisponível, câmera, microfone, armazenamento cheio e interrupção de operações em diferentes fabricantes. Validar energia e desempenho em campo. A avaliação de modelos exige conjuntos licenciados e aparelhos adequados.
