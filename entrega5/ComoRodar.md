# Etapa 5 — Tabela de Símbolos e Analisador Semântico

## 1. Como compilar e rodar

É preciso ter o JDK 17 ou superior (`javac --version`). A gramática (`grupo_2.sable`) é a mesma da etapa 4, e o código gerado pelo SableCC já está em `quinas/`. Se a gramática for alterada, gere de novo com:

```bash
java -jar sablecc.jar grupo_2.sable
```

Compile dentro da pasta `entrega5/`:

```bash
javac -encoding UTF-8 Main.java semantico/*.java quinas/lexer/*.java quinas/parser/*.java quinas/node/*.java quinas/analysis/*.java
```

Rode passando um arquivo `.qui`:

```bash
java Main teste.qui      # programa correto
java Main erros.qui      # programa com vários erros semânticos
```

Opções:

| Opção  | Efeito |
|--------|--------|
| `-ast` | imprime também a árvore sintática abstrata (como na etapa 4) |
| `-v`   | mostra cada operação na tabela de símbolos (abrir/fechar escopo, inserir, verificar, remover) |
| `-q`   | mostra só os avisos, os erros e o resultado (sem os estados da tabela) |

Exemplo: `java Main -v teste.qui`

## 2. Arquivos novos

| Arquivo | Conteúdo |
|---------|----------|
| `semantico/TabelaSimbolos.java` | Tabela hash com encadeamento separado e pilha de escopos |
| `semantico/Simbolo.java` | Item da tabela: nome, categoria, tipo, nível do escopo, linha/coluna |
| `semantico/Tipo.java` | Tipos da linguagem: `numero`, `booleano` e tipos de função (retorno + parâmetros) |
| `semantico/AnalisadorSemantico.java` | Percorre a AST (`DepthFirstAdapter`) e faz as verificações |
| `Main.java` | Léxico → sintático → semântico |
| `teste.qui` / `erros.qui` | Programa correto / programa com um exemplo de cada erro |

## 3. Tabela de símbolos

Segue o modelo dos slides (Louden, cap. 6.3):

- **Tabela hash** com `SIZE = 211` (número primo) e a função de hash dos slides, com α = 16 (`SHIFT = 4`):
  `temp = ((temp << SHIFT) + c) % SIZE`.
- **Encadeamento separado**: cada bucket guarda uma lista de itens.
- **Inserir** coloca o item no início da lista. Assim, uma declaração mais interna oculta a externa de mesmo nome, sem apagá-la.
- **Verificar** devolve o primeiro item com o nome procurado, ou seja, a declaração visível mais próxima (regra do aninhamento mais próximo).
- **Remover**: ao fechar um escopo, retira apenas os itens inseridos nele, e as declarações anteriores voltam a aparecer (comportamento de pilha).

Escopos da linguagem Quinas:

| Nível | Escopo | O que é inserido |
|-------|--------|------------------|
| 0 | global | todas as funções (marcando a de entrada `++`) |
| 1 | função | parâmetros de valor (`numero xx`) e parâmetros-função (`numero Op [numero]`) |
| 2+ | bloco `[ ... ]` | constantes (`[ numero XX [ exp ] ]`); blocos aninhados abrem novos níveis |

Antes de fechar cada escopo, o programa imprime o estado da tabela (`índice -> item -> item`), como nas figuras dos slides.

## 4. Verificações semânticas

**Declarações e escopo**

1. Função declarada mais de uma vez.
2. Parâmetro repetido na mesma função.
3. Constante repetida no mesmo bloco.
4. Uso de parâmetro, constante ou função não declarados.
5. Constante usada antes da sua declaração, inclusive na própria expressão.
6. Funções são inseridas numa primeira passada, então podem ser usadas antes de declaradas no arquivo (recursão e recursão mútua).
7. Ocultar um nome de escopo externo é permitido (aninhamento mais próximo) e gera só um **aviso**.

**Ponto de entrada**

8. Deve existir exatamente uma função marcada com `++`.
9. A função de entrada não pode ter parâmetros.

**Tipos**

10. O tipo do corpo da função deve ser igual ao tipo de retorno declarado.
11. O tipo da expressão de uma constante deve ser igual ao tipo declarado.
12. Operadores:
    - `+ - . / // \ ´` e `-` unário: operandos `numero`, resultado `numero`.
    - `<< >>`: operandos `numero`, resultado `booleano`.
    - `v ^ ¬`: operandos `booleano`, resultado `booleano`.
    - `==`: os dois lados do mesmo tipo, resultado `booleano`.
13. Guardas: toda condição deve ser `booleano`, e todos os resultados, incluindo o `#`, devem ter o mesmo tipo.
14. Chamadas:
    - O número de argumentos deve bater com o de parâmetros.
    - Cada argumento deve ter o tipo do parâmetro.
    - Onde se espera uma função, deve-se passar o nome de uma função com a **mesma assinatura**.
    - Onde se espera um valor, não se pode passar uma função sem chamá-la.
15. Divisão (`/`, `//`, `\`) por um literal zero gera um **aviso**.

Os erros são acumulados: a análise não para no primeiro erro. Uma expressão que já deu erro recebe um tipo interno `<erro>`, o que evita mensagens em cascata. No final aparecem os avisos e os erros em ordem de linha, e o programa sai com código 1 se houver erro.
