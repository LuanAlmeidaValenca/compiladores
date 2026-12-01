import quinas.lexer.*;
import quinas.parser.*;
import quinas.node.*;
import quinas.analysis.*;
import semantico.AnalisadorSemantico;
import gerador.GeradorJava;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

public class Main {
    public static void main(String[] args) {
        String caminhoArquivo = null;
        String pastaSaida = null;
        boolean mostrarAST = false;    // -ast      : imprime a arvore sintatica abstrata
        boolean mostrarTabela = false; // -t        : imprime os estados da tabela de simbolos
        boolean verboso = false;       // -v        : mostra cada operacao na tabela de simbolos
        boolean mostrarCodigo = false; // -codigo   : imprime o codigo Java gerado
        boolean executar = false;      // -executar : compila e executa o codigo Java gerado

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("-ast")) mostrarAST = true;
            else if (a.equals("-t")) mostrarTabela = true;
            else if (a.equals("-v")) { verboso = true; mostrarTabela = true; }
            else if (a.equals("-codigo")) mostrarCodigo = true;
            else if (a.equals("-executar")) executar = true;
            else if (a.equals("-o") && i + 1 < args.length) pastaSaida = args[++i];
            else caminhoArquivo = a;
        }

        if (caminhoArquivo == null) {
            System.out.println("Uso: java Main [opcoes] <caminho_para_arquivo.qui>");
            System.out.println("  -ast       imprime a arvore sintatica abstrata");
            System.out.println("  -t         imprime os estados da tabela de simbolos");
            System.out.println("  -v         mostra cada operacao (inserir/verificar/remover) na tabela de simbolos");
            System.out.println("  -codigo    imprime o codigo Java gerado");
            System.out.println("  -executar  compila e executa o codigo Java gerado");
            System.out.println("  -o <pasta> pasta onde o .java sera gravado (padrao: pasta saida/ ao lado do .qui)");
            return;
        }

        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.setOut(out);
        System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));

        try {
            InputStreamReader isr = new InputStreamReader(
                new FileInputStream(caminhoArquivo),
                StandardCharsets.UTF_8
            );
            PushbackReader pbr = new PushbackReader(new BufferedReader(isr), 1024);

            // ignora o BOM (marca de ordem de bytes) que alguns editores gravam no inicio do UTF-8
            int primeiro = pbr.read();
            if (primeiro != -1 && primeiro != '﻿') pbr.unread(primeiro);

            Lexer lexer = new Lexer(pbr);
            Parser parser = new Parser(lexer);

            // ---------------------------------------------------------- sintatico
            System.out.println("=== Inicio da Analise Sintatica ===");
            Start arvore = parser.parse();
            System.out.println("=== Analise Sintatica Concluida com Sucesso ===\n");

            if (mostrarAST) {
                System.out.println("=== Arvore Sintatica Abstrata (AST) ===");
                arvore.apply(new ImpressorAST());
                System.out.println();
            }

            // ---------------------------------------------------------- semantico
            System.out.println("=== Inicio da Analise Semantica ===");
            AnalisadorSemantico semantico = new AnalisadorSemantico(out, mostrarTabela, verboso);
            arvore.apply(semantico);
            semantico.imprimirRelatorio();

            int erros = semantico.getQuantidadeErros();
            int avisos = semantico.getQuantidadeAvisos();
            if (erros > 0) {
                System.out.println("=== Analise Semantica Concluida com " + erros + " erro(s) e "
                        + avisos + " aviso(s) ===");
                System.out.println("Codigo nao gerado: corrija os erros semanticos.");
                System.exit(1);
            }
            System.out.println("=== Analise Semantica Concluida com Sucesso (" + avisos + " aviso(s)) ===\n");

            // ---------------------------------------------------------- geracao de codigo
            System.out.println("=== Inicio da Geracao de Codigo (Java) ===");
            Path origem = Paths.get(caminhoArquivo).toAbsolutePath();
            String nomeClasse = nomeDaClasse(origem.getFileName().toString());
            String codigo = new GeradorJava(semantico, nomeClasse, origem.getFileName().toString()).gerar(arvore);

            Path pasta = pastaSaida != null ? Paths.get(pastaSaida) : origem.getParent().resolve("saida");
            Files.createDirectories(pasta);
            Path destino = pasta.resolve(nomeClasse + ".java");
            Files.write(destino, codigo.getBytes(StandardCharsets.UTF_8));

            if (mostrarCodigo) {
                System.out.println("----------------------------------------------------------");
                System.out.print(codigo);
                System.out.println("----------------------------------------------------------");
            }
            System.out.println("Codigo gravado em: " + destino);
            System.out.println("=== Geracao de Codigo Concluida com Sucesso ===");

            if (executar) {
                System.out.println("\n=== Execucao do Programa Gerado ===");
                int status = compilarEExecutar(destino, nomeClasse);
                System.exit(status);
            }

        } catch (LexerException e) {
            System.err.println("\n[ERRO LEXICO]: " + e.getMessage());
            System.exit(1);
        } catch (ParserException e) {
            System.err.println("\n[ERRO SINTATICO]: " + e.getMessage());
            System.exit(1);
        } catch (IOException e) {
            System.err.println("\n[ERRO DE LEITURA/ESCRITA]: " + e.getMessage());
            System.exit(1);
        } catch (InterruptedException e) {
            System.err.println("\n[ERRO]: execucao interrompida");
            System.exit(1);
        }
    }

    /** "teste.qui" -> "Teste"; remove caracteres que nao podem estar em um nome de classe Java. */
    static String nomeDaClasse(String arquivo) {
        // "alta_ordem.qui" -> "AltaOrdem": cada parte separada por _ - espaco ou ponto vira Maiuscula
        StringBuilder sb = new StringBuilder();
        for (String parte : arquivo.replaceFirst("\\.[^.]*$", "").split("[^A-Za-z0-9]+")) {
            if (parte.isEmpty()) continue;
            sb.append(Character.toUpperCase(parte.charAt(0))).append(parte.substring(1));
        }
        String base = sb.toString();
        if (base.isEmpty() || !Character.isLetter(base.charAt(0))) base = "Programa" + base;
        return base;
    }

    /** Compila o .java gerado com o compilador do proprio JDK e executa a classe em outro processo. */
    static int compilarEExecutar(Path fonte, String nomeClasse) throws IOException, InterruptedException {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) {
            System.err.println("[ERRO]: compilador Java nao disponivel (e preciso rodar com um JDK, nao um JRE).");
            return 1;
        }
        Path classes = Files.createTempDirectory("quinas");
        int r = javac.run(null, null, null, "-encoding", "UTF-8", "-d", classes.toString(), fonte.toString());
        if (r != 0) {
            System.err.println("[ERRO]: o codigo gerado nao compilou.");
            return 1;
        }
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(java, "-cp", classes.toString(), nomeClasse).inheritIO().start();
        int status = p.waitFor();
        System.out.println("=== Fim da Execucao (codigo de saida " + status + ") ===");
        return status;
    }

    // Percorre a AST inteira e imprime cada no indentado
    static class ImpressorAST extends DepthFirstAdapter {
        private int nivel = 0;

        private void imprimirIndentacao() {
            for (int i = 0; i < nivel; i++) {
                System.out.print("  ");
            }
        }

        @Override
        public void defaultIn(Node node) {
            imprimirIndentacao();
            System.out.println(node.getClass().getSimpleName());
            nivel++;
        }

        @Override
        public void defaultOut(Node node) {
            nivel--;
        }

        @Override
        public void defaultCase(Node node) {
            if (node instanceof Token && !(node instanceof EOF)) {
                Token token = (Token) node;
                imprimirIndentacao();
                System.out.println(token.getClass().getSimpleName() + ": \"" + token.getText() + "\"");
            }
        }
    }
}
