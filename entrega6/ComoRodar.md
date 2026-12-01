# Etapa 6 — Gerador de Código (Quinas → Java)

O compilador agora passa por todas as etapas: **léxico → sintático → semântico → geração de código**.
Se o programa `.qui` não tiver erros, é gerado um arquivo `.java` equivalente, que pode ser compilado e executado.

## 1. Como compilar e rodar

É preciso ter o JDK 17 ou superior (`javac --version`). Dentro da pasta `entrega6/`, compile o compilador:

```bash
javac -encoding UTF-8 Main.java semantico/*.java gerador/*.java quinas/lexer/*.java quinas/parser/*.java quinas/node/*.java quinas/analysis/*.java
```

Gere o código e já execute o programa traduzido:

```bash
java Main -executar teste.qui        # imprime 840,5
java Main -executar alta_ordem.qui   # imprime V (todas as verificacoes internas deram certo)
java Main erros.qui                  # mostra os erros semanticos e NAO gera codigo
```

O arquivo gerado vai para `saida/<NomeDoArquivo>.java`, por exemplo `teste.qui` → `saida/Teste.java`. Ele também pode ser compilado e executado à mão:

```bash
javac saida/Teste.java
java -cp saida Teste
```

Opções:

| Opção | Efeito |
|-------|--------|
| `-executar` | compila o `.java` gerado e executa o programa |
| `-codigo` | imprime o código Java gerado no terminal |
| `-o <pasta>` | grava o `.java` em outra pasta (padrão: `saida/` ao lado do `.qui`) |
| `-t` | imprime os estados da tabela de símbolos (como na etapa 5) |
| `-v` | mostra cada operação na tabela de símbolos |
| `-ast` | imprime a árvore sintática abstrata |

Exemplo: `java Main -codigo -executar alta_ordem.qui`

## 2. Arquivos novos ou alterados

| Arquivo | Conteúdo |
|---------|----------|
| `gerador/GeradorJava.java` | Gerador de código: percorre a AST e escreve o programa Java |
| `Main.java` | Chama o gerador depois da análise semântica e tem as opções `-executar`, `-codigo` e `-o` |
| `semantico/AnalisadorSemantico.java` | Igual à etapa 5; só expõe o tipo de cada nó (`tipoDe`) e as funções de conversão de tipos para o gerador |
| `alta_ordem.qui` | Exemplo que usa todos os casos do gerador |
| `saida/Teste.java`, `saida/AltaOrdem.java` | Código gerado para os dois exemplos |

## 3. Como cada construção é traduzida

| Quinas | Java gerado |
|--------|-------------|
| `numero` / `booleano` | `double` / `boolean` |
| `V` / `F` | `true` / `false` |
| `12`, `0b101`, `2,5` | `12.0`, `5.0`, `2.5` |
| `[ numero Dobro [ numero xx ] : [ ... ] ]` | `static double Dobro(final double xx) { ... }` |
| parâmetro-função `numero Op [ numero ]` | parâmetro de uma interface gerada `Funcao_N_N`, chamado com `Op.aplicar(...)` |
| função passada como argumento: `Aplica [ Dobro \| 3 ]` | referência de método: `Aplica(Teste::Dobro, 3.0)` |
| constante `[ numero XX [ e ] ]` | `final double XX = e;` |
| guarda no fim de uma função ou bloco | `if (...) { return ...; } else if ... else { return ...; }` |
| guarda dentro de uma expressão | operador ternário `cond ? a : b` |
| bloco no fim de uma função ou guarda | declarações de constantes seguidas de `return` |
| bloco dentro de uma expressão | lambda executada na hora: `((DoubleSupplier) () -> { ... }).getAsDouble()` |
| `+ - . /` | `+ - * /` |
| `//` (divisão inteira) / `\` (resto) | `divisaoInteira(a, b)` = ⌊a/b⌋ / `resto(a, b)` = a − b·⌊a/b⌋ |
| `´` (potência) | `Math.pow(a, b)` |
| `<<` `>>` `==` | `<` `>` `==` |
| `v` `^` `¬` | `\|\|` `&&` `!` |
| `-x` (negativo) | `-x` |
| `++` (função de entrada) | `main` chama a função e imprime o resultado: números sem casas decimais quando são inteiros, vírgula decimal, e booleanos como `V`/`F` |

### Nomes

- Funções, parâmetros e constantes mantêm o nome do programa Quinas.
- Em Java, uma variável local não pode ocultar outra do mesmo método, nem dentro de uma lambda. Por isso, quando um bloco interno redeclara uma constante (por exemplo `BASE` no `teste.qui`), a interna vira `BASE_2`. A regra do aninhamento mais próximo da etapa 5 continua valendo.
- Parâmetros com nome de palavra reservada do Java recebem `_` no final: `int` vira `int_`, `for` vira `for_`.

### Garantias

- O código só é gerado se a análise semântica não encontrar erros, então tipos, quantidade de argumentos e assinaturas já foram verificados.
- A avaliação continua preguiçosa onde a linguagem precisa: guardas viram `if`/ternário e só o ramo escolhido é calculado. É isso que permite recursão como em `Fatorial` e `EhPotenciaDeDois`.
